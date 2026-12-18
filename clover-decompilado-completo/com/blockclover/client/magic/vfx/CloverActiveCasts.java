package com.blockclover.client.magic.vfx;

import com.blockclover.client.magic.ClientCasts;
import com.blockclover.magic.CloverMoveDef;
import com.blockclover.magic.CloverRevchiKit;
import com.blockclover.network.CastStartPayload;
import com.google.common.collect.Iterables;
import it.unimi.dsi.fastutil.ints.Int2ObjectLinkedOpenHashMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap.Entry;
import it.unimi.dsi.fastutil.objects.ObjectBidirectionalIterator;
import java.util.ArrayDeque;
import java.util.LinkedHashMap;
import java.util.Map;
import org.jspecify.annotations.Nullable;

public final class CloverActiveCasts {
   public static final int MAX = 32;
   private static final Int2ObjectLinkedOpenHashMap<CloverActiveCasts.Cast> CASTS = new Int2ObjectLinkedOpenHashMap();
   private static final ArrayDeque<CloverActiveCasts.Cast> LINGER = new ArrayDeque<>();
   private static final Map<CloverActiveCasts.EffectKey, CloverActiveCasts.Cast> RELEASED = new LinkedHashMap<>();

   private CloverActiveCasts() {
   }

   public static void start(int entityId, String moveId, CloverVfxSource source, long startTick, double x, double groundY, double z, float yaw) {
      CloverVfxMove move = CloverMoveVfxRenderer.move(moveId);
      if (move != null && Double.isFinite(x + groundY + z + yaw)) {
         LINGER.removeIf(c -> c.entityId() == entityId && c.startTick() == startTick && c.move().id().equals(moveId));
         CloverActiveCasts.Cast previous = (CloverActiveCasts.Cast)CASTS.remove(entityId);
         if (previous != null && previous.startTick() < startTick && RELEASED.containsKey(new CloverActiveCasts.EffectKey(entityId, previous.startTick()))) {
            LINGER.addLast(previous);
         }

         if (previous != null
            && previous.source() instanceof CloverSekkeSource sekke
            && previous.startTick() < startTick
            && sekke.released(startTick - previous.startTick())) {
            LINGER.addLast(previous);
         }

         if (previous != null && previous.source() instanceof CloverMimosaSource && previous.startTick() < startTick) {
            LINGER.addLast(previous);
         }

         if (previous != null
            && (previous.source() instanceof CloverLotusSource || previous.source() instanceof CloverHeathSource)
            && previous.startTick() < startTick) {
            LINGER.addLast(previous);
         } else if (previous != null
            && previous.startTick() < startTick
            && (
               previous.source() instanceof ClientRevchiPrimarySource
                     && startTick - previous.startTick() >= CloverRevchiKit.binding().impact()
                     && !finished(previous, startTick)
                  || previous.source() instanceof CloverRevchiEncounterSource rev
                     && (
                        rev.holdingCutsceneBind(startTick)
                           || rev.isBinding()
                              && startTick - previous.startTick() >= CloverRevchiKit.binding().encounterImpact()
                              && !finished(previous, startTick)
                     )
                  || CloverRevchiEncounterSource.shouldLinger(previous.move().id(), startTick - previous.startTick(), previous.move().lastTick())
            )) {
            LINGER.addLast(previous);
         } else if (previous != null
            && (
               previous.move().id().startsWith("magna_")
                  || previous.source() instanceof CloverYunoShowerSource
                  || previous.source() instanceof CloverYunoCrescentSource
                  || "yuno_towering_tornado".equals(previous.move().id())
                  || "yuno_swift_white_hawk".equals(previous.move().id())
                  || "noelle_sea_dragons_waterball".equals(previous.move().id())
            )
            && previous.startTick() < startTick) {
            CloverMoveDef definition = CloverMoveVfxRenderer.def(previous.move().id());
            long age = startTick - previous.startTick();
            if (definition != null && age >= definition.beat("travel") && age <= previous.move().lastTick()) {
               LINGER.addLast(previous);
            }
         }

         while (CASTS.size() + LINGER.size() >= 32) {
            if (!LINGER.isEmpty()) {
               LINGER.removeFirst();
            } else {
               CASTS.removeFirst();
            }
         }

         CASTS.put(entityId, new CloverActiveCasts.Cast(entityId, move, source, startTick, x, groundY, z, yaw));
      }
   }

   public static void remove(int entityId, long startTick) {
      CloverActiveCasts.Cast cast = (CloverActiveCasts.Cast)CASTS.get(entityId);
      if (cast != null && cast.startTick() == startTick) {
         CASTS.remove(entityId);
         CloverClashEffects.removed(cast);
      }

      LINGER.removeIf(c -> c.entityId() == entityId && c.startTick() == startTick);
   }

   @Nullable
   public static CloverActiveCasts.Cast get(int entityId) {
      return (CloverActiveCasts.Cast)CASTS.get(entityId);
   }

   static void swap(CloverActiveCasts.Cast cast, CloverVfxSource source) {
      CloverActiveCasts.Cast next = new CloverActiveCasts.Cast(
         cast.entityId(), cast.move(), source, cast.startTick(), cast.x(), cast.groundY(), cast.z(), cast.yaw()
      );
      if (CASTS.get(cast.entityId()) == cast) {
         CASTS.put(cast.entityId(), next);
      } else if (LINGER.remove(cast)) {
         LINGER.addLast(next);
      }
   }

   static void resume(CloverActiveCasts.Cast cast) {
      if (CASTS.size() + LINGER.size() >= 32) {
         if (LINGER.isEmpty()) {
            return;
         }

         LINGER.removeFirst();
      }

      LINGER.addLast(cast);
   }

   static void releasedEffect(CloverActiveCasts.Cast full, CloverActiveCasts.Cast essential) {
      RELEASED.put(new CloverActiveCasts.EffectKey(essential.entityId(), essential.startTick()), essential);
      CloverActiveCasts.Cast active = (CloverActiveCasts.Cast)CASTS.get(full.entityId());
      if (active != null && active.startTick() == full.startTick()) {
         CASTS.put(full.entityId(), full);
      } else if (ordinary(full.entityId(), full.startTick(), full.move().id()) == null && CASTS.size() + LINGER.size() < 32) {
         LINGER.addLast(full);
      }
   }

   @Nullable
   private static CloverActiveCasts.Cast ordinary(int entityId, long startTick, String moveId) {
      CloverActiveCasts.Cast active = (CloverActiveCasts.Cast)CASTS.get(entityId);
      if (active != null && active.startTick() == startTick && active.move().id().equals(moveId)) {
         return active;
      } else {
         for (CloverActiveCasts.Cast c : LINGER) {
            if (c.entityId() == entityId && c.startTick() == startTick && c.move().id().equals(moveId)) {
               return c;
            }
         }

         return null;
      }
   }

   @Nullable
   public static CloverActiveCasts.Cast get(int entityId, long startTick, String moveId) {
      CloverActiveCasts.Cast full = ordinary(entityId, startTick, moveId);
      if (full != null) {
         return full;
      } else {
         CloverActiveCasts.Cast released = RELEASED.get(new CloverActiveCasts.EffectKey(entityId, startTick));
         return released != null && released.move().id().equals(moveId) ? released : null;
      }
   }

   static void sweep(long gameTime) {
      CASTS.values().removeIf(c -> finished(c, gameTime));
      LINGER.removeIf(c -> finished(c, gameTime));
      RELEASED.values().removeIf(c -> finished(c, gameTime));
   }

   private static boolean finished(CloverActiveCasts.Cast cast, long now) {
      if (now < cast.startTick() - 200L) {
         return true;
      } else if (cast.source() instanceof CloverSekkeSource sekke) {
         return sekke.finished(now - cast.startTick());
      } else if (cast.source() instanceof ClientRevchiPrimarySource revPrimary) {
         return revPrimary.finished(now);
      } else {
         if (cast.source() instanceof CloverRevchiEncounterSource rev) {
            if (rev.holdingCutsceneBind(now)) {
               return false;
            }

            if (rev.isBinding()) {
               int extra = CloverRevchiKit.binding().encounterImpact() - CloverRevchiKit.binding().impact();
               return now - cast.startTick() > cast.move().lastTick() + extra + 1.0;
            }
         }

         if (cast.source() instanceof TomeConfinementSource conf) {
            return conf.finished(now);
         } else if (cast.source() instanceof TomeBindingSource bind) {
            return bind.finished(now);
         } else if (cast.source() instanceof TomeReversalSource revTome) {
            return revTome.finished(now);
         } else {
            return cast.source() instanceof CloverMimosaSource mimosa ? mimosa.finished(now) : now - cast.startTick() > cast.move().lastTick() + 1.0;
         }
      }
   }

   static void follow() {
      ObjectBidirectionalIterator var0 = CASTS.int2ObjectEntrySet().iterator();

      while (var0.hasNext()) {
         Entry<CloverActiveCasts.Cast> e = (Entry<CloverActiveCasts.Cast>)var0.next();
         CloverActiveCasts.Cast c = (CloverActiveCasts.Cast)e.getValue();
         if (!(c.source() instanceof CloverYunoShowerSource) && !(c.source() instanceof CloverYunoCrescentSource)) {
            CastStartPayload now = ClientCasts.current(c.entityId(), c.startTick(), c.move().id());
            if (now != null && (now.yaw() != c.yaw() || now.groundY() != c.groundY() || now.origin().x != c.x() || now.origin().z != c.z())) {
               e.setValue(
                  new CloverActiveCasts.Cast(c.entityId(), c.move(), c.source(), c.startTick(), now.origin().x, now.groundY(), now.origin().z, now.yaw())
               );
            }
         }
      }
   }

   static Iterable<CloverActiveCasts.Cast> all() {
      if (RELEASED.isEmpty()) {
         return Iterables.concat(LINGER, CASTS.values());
      } else if (RELEASED.size() <= 6 && CASTS.size() + LINGER.size() < 32) {
         Iterable<CloverActiveCasts.Cast> overflow = Iterables.filter(RELEASED.values(), c -> ordinary(c.entityId(), c.startTick(), c.move().id()) == null);
         return Iterables.concat(overflow, LINGER, CASTS.values());
      } else {
         Iterable<CloverActiveCasts.Cast> other = Iterables.filter(
            Iterables.concat(LINGER, CASTS.values()), c -> !RELEASED.containsKey(new CloverActiveCasts.EffectKey(c.entityId(), c.startTick()))
         );
         return Iterables.concat(RELEASED.values(), other);
      }
   }

   public static int count() {
      return RELEASED.isEmpty() ? CASTS.size() + LINGER.size() : Iterables.size(all());
   }

   static boolean isEmpty() {
      return CASTS.isEmpty() && LINGER.isEmpty() && RELEASED.isEmpty();
   }

   public static void conceal(int caster) {
      CloverSlamLandings.conceal(caster);
      CASTS.remove(caster);
      RELEASED.keySet().removeIf(key -> key.caster() == caster);
      LINGER.removeIf(c -> c.entityId() == caster);
   }

   public static void clear() {
      CASTS.clear();
      RELEASED.clear();
      LINGER.clear();
   }

   public record Cast(int entityId, CloverVfxMove move, CloverVfxSource source, long startTick, double x, double groundY, double z, float yaw) {
      public double tick(long gameTime, double partialTick) {
         return gameTime - this.startTick + partialTick;
      }
   }

   private record EffectKey(int caster, long start) {
   }
}
