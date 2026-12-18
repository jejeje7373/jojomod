package com.blockclover.client.magic.vfx;

import com.blockclover.client.camera.CloverTaskCamera;
import com.blockclover.client.combat.ClientWarnings;
import com.blockclover.client.magic.ClientMarsEffects;
import com.blockclover.client.magic.CloverCastRig;
import com.blockclover.client.magic.CloverEffectClock;
import com.blockclover.combat.CloverMarsStatus;
import com.blockclover.magic.CloverMarsGeometry;
import com.blockclover.magic.CloverMoveDef;
import com.blockclover.magic.CloverSampledPaths;
import com.blockclover.network.CastStartPayload;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.Map.Entry;
import java.util.function.BiConsumer;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

public final class CloverMarsWorldVisuals {
   private static final Map<ClientMarsEffects.Run, CloverMarsSource> SOURCES = new LinkedHashMap<>();
   private static final Map<String, Long> DRAWN = new LinkedHashMap<>();
   private static final Set<Integer> MOUNTED = new HashSet<>();
   static CloverMarsWorldVisuals.TitanArmObserver titanArmObserver;
   static CloverMarsWorldVisuals.BladeObserver bladeObserver;
   static CloverMarsWorldVisuals.BladeObserver pivotObserver;

   private CloverMarsWorldVisuals() {
   }

   public static void accept(ClientMarsEffects.Run run) {
      if (run.cancelled) {
         SOURCES.remove(run);
      } else {
         SOURCES.putIfAbsent(run, null);
      }
   }

   public static void remove(ClientMarsEffects.Run run) {
      SOURCES.remove(run);
   }

   public static void conceal(int owner) {
      Iterator<ClientMarsEffects.Run> it = SOURCES.keySet().iterator();

      while (it.hasNext()) {
         ClientMarsEffects.Run r = it.next();
         if (r.cast.casterId() == owner) {
            r.cancelled = true;
            it.remove();
         }
      }
   }

   public static boolean active() {
      return !SOURCES.isEmpty();
   }

   public static long drawn(String move) {
      return DRAWN.getOrDefault(move, 0L);
   }

   public static void observeTitanArms(CloverMarsWorldVisuals.TitanArmObserver observer) {
      titanArmObserver = observer;
   }

   public static void observeHarpeBlade(CloverMarsWorldVisuals.BladeObserver observer) {
      bladeObserver = observer;
   }

   public static void observeHarpePivot(CloverMarsWorldVisuals.BladeObserver observer) {
      pivotObserver = observer;
   }

   static void submitted(String move, int count) {
      DRAWN.merge(move, (long)count, Long::sum);
   }

   public static void clear() {
      SOURCES.clear();
      DRAWN.clear();
      MOUNTED.clear();
   }

   public static void settleMounts(ClientLevel level, double now) {
      MOUNTED.removeIf(id -> {
         if (level.getEntity(id) instanceof LivingEntity l) {
            CloverMarsStatus status = CloverMarsStatus.of(l);
            if (status.titanHp() > 0.0F && status.titanEnd() > now) {
               return false;
            }

            l.refreshDimensions();
         }

         return true;
      });
   }

   static void draw(ClientLevel level, double now, BiConsumer<CloverActiveCasts.Cast, Double> draw) {
      Iterator<Entry<ClientMarsEffects.Run, CloverMarsSource>> it = SOURCES.entrySet().iterator();

      while (it.hasNext()) {
         Entry<ClientMarsEffects.Run, CloverMarsSource> entry = it.next();
         ClientMarsEffects.Run r = entry.getKey();
         if (r.cast.move().equals("mars_heavy_armored_titan") && level.getEntity(r.cast.casterId()) instanceof LivingEntity rider) {
            CloverMarsStatus status = CloverMarsStatus.of(rider);
            boolean mounted = status.titanHp() > 0.0F && status.titanEnd() > now;
            if (mounted ? MOUNTED.add(rider.getId()) : MOUNTED.remove(rider.getId())) {
               rider.refreshDimensions();
            }
         }

         if (r.finished(now)) {
            it.remove();
         } else {
            Entity caster = level.getEntity(r.cast.casterId());
            boolean tellFadeOnly = caster == null && r.cast.move().equals("mars_harpe") && ClientWarnings.has(r.cast.casterId(), r.cast.start(), "mars_harpe");
            if (caster == null && !tellFadeOnly) {
               it.remove();
            } else if (tellFadeOnly || !r.cast.move().equals("mars_nemean_armor") || !CloverTaskCamera.hidesLocalPlayer(caster)) {
               CloverVfxMove geometry = CloverMoveVfxRenderer.move(r.cast.move());
               CloverMoveDef def = CloverMoveVfxRenderer.def(r.cast.move());
               if (geometry != null && def != null) {
                  CastStartPayload placed = r.drawnPlacement(now, CloverEffectClock.partial());
                  if (entry.getValue() == null) {
                     if (tellFadeOnly) {
                        ClientWarnings.drop(r.cast.casterId(), r.cast.start(), "mars_harpe");
                        it.remove();
                        continue;
                     }

                     CloverCastRig rig = CloverCastRig.of(placed);
                     if (rig == null) {
                        continue;
                     }

                     entry.setValue(new CloverMarsSource(r, def, rig));
                  }

                  double tick = r.visualTick(now);
                  Vec3 pivot = placed.origin();
                  double[] ride = CloverSampledPaths.sample(r.cast.move(), -1, "ride", tick, false);
                  if (ride != null) {
                     pivot = CloverMarsGeometry.world(pivot, placed.yaw(), new Vec3(-ride[0], 0.0, -ride[2]));
                  }

                  CloverMarsSource source = entry.getValue();
                  source.prepare(placed, pivot, now, tick, tellFadeOnly);
                  if (tellFadeOnly && source.harpeTellExpired()) {
                     it.remove();
                  } else {
                     if (pivotObserver != null && r.cast.move().equals("mars_harpe")) {
                        pivotObserver.drawn(r.cast.casterId(), now, pivot.x, pivot.y, pivot.z);
                     }

                     draw.accept(new CloverActiveCasts.Cast(r.cast.casterId(), geometry, source, r.cast.start(), pivot.x, pivot.y, pivot.z, placed.yaw()), tick);
                  }
               }
            }
         }
      }
   }

   public interface BladeObserver {
      void drawn(int var1, double var2, double var4, double var6, double var8);
   }

   public interface TitanArmObserver {
      void drawn(int var1, int var2, long var3, String var5, double var6);
   }
}
