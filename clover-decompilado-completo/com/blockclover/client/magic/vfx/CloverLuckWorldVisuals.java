package com.blockclover.client.magic.vfx;

import com.blockclover.client.camera.CloverTaskCamera;
import com.blockclover.client.magic.ClientLuckEffects;
import com.blockclover.client.magic.CloverCastRig;
import com.blockclover.magic.CloverMoveDef;
import com.blockclover.network.CastStartPayload;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Map.Entry;
import java.util.function.BiConsumer;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

public final class CloverLuckWorldVisuals {
   private static final Map<ClientLuckEffects.Run, CloverLuckSource> SOURCES = new LinkedHashMap<>();
   private static final Map<String, Long> DRAWN = new LinkedHashMap<>();

   private CloverLuckWorldVisuals() {
   }

   public static void accept(ClientLuckEffects.Run run) {
      if (run.cancelled) {
         SOURCES.remove(run);
      } else {
         SOURCES.putIfAbsent(run, null);
      }
   }

   public static void remove(ClientLuckEffects.Run run) {
      SOURCES.remove(run);
   }

   public static void conceal(int owner) {
      Iterator<ClientLuckEffects.Run> it = SOURCES.keySet().iterator();

      while (it.hasNext()) {
         ClientLuckEffects.Run r = it.next();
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

   static void submitted(String move, int count) {
      DRAWN.merge(move, (long)count, Long::sum);
   }

   public static void clear() {
      SOURCES.clear();
      DRAWN.clear();
   }

   static void draw(ClientLevel level, double now, BiConsumer<CloverActiveCasts.Cast, Double> draw) {
      Iterator<Entry<ClientLuckEffects.Run, CloverLuckSource>> it = SOURCES.entrySet().iterator();

      while (it.hasNext()) {
         Entry<ClientLuckEffects.Run, CloverLuckSource> entry = it.next();
         ClientLuckEffects.Run r = entry.getKey();
         if (r.finished(now)) {
            it.remove();
         } else {
            Entity entity = level.getEntity(r.cast.casterId());
            if (entity == null) {
               it.remove();
            } else if (!"luck_thunder_god_boots".equals(r.cast.move()) && !"luck_thunder_god_gloves".equals(r.cast.move())
               || !CloverTaskCamera.hidesLocalPlayer(entity)) {
               CloverVfxMove geometry = CloverMoveVfxRenderer.move(r.cast.move());
               CloverMoveDef def = CloverMoveVfxRenderer.def(r.cast.move());
               if (geometry != null && def != null) {
                  CastStartPayload placed = r.placement(now);
                  if (entry.getValue() == null) {
                     CloverCastRig rig = CloverCastRig.of(placed);
                     if (rig == null) {
                        continue;
                     }

                     entry.setValue(new CloverLuckSource(r, def, rig));
                  }

                  double tick = r.visualTick(now);
                  Vec3 pivot = placed.origin();
                  CloverLuckSource source = entry.getValue();
                  source.prepare(placed, pivot, now);
                  draw.accept(new CloverActiveCasts.Cast(r.cast.casterId(), geometry, source, r.cast.start(), pivot.x, pivot.y, pivot.z, placed.yaw()), tick);
               }
            }
         }
      }
   }
}
