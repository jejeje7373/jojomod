package com.blockclover.relic.spell;

import com.blockclover.combat.TellShape;
import com.blockclover.combat.Tells;
import com.blockclover.relic.EndReason;
import com.blockclover.relic.RelicCast;
import com.blockclover.relic.RelicSpell;
import com.blockclover.relic.RelicSwitch;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class EmberAshStormSpell implements RelicSpell {
   private static final Map<UUID, EmberAshStormSpell.State> CASTS = new HashMap<>();
   private static final Map<UUID, List<Vec3>> QA_LAST_PATH = new HashMap<>();

   public EmberAshStormSpell() {
      ScrollTrioRuntime.attach(this);
   }

   @Override
   public String moveId() {
      return "scroll_ember_ash_storm";
   }

   @Override
   public void onRegister() {
      ScrollTrioRuntime.register();
   }

   @Override
   public void release(RelicCast cast) {
      LivingEntity caster = cast.caster();
      if (caster.level() instanceof ServerLevel level && RelicSwitch.on(level.getServer())) {
         ScrollTrioRuntime.register();
         Vec3 feet = caster.position();
         double y = ScrollServer.ground(level, feet.x, feet.z, feet.y + 0.05, 4.0);
         Vec3 start = new Vec3(feet.x, Double.isFinite(y) ? y : feet.y, feet.z);
         Vec3 aim = cast.aimAtLock() != null ? cast.aimAtLock() : ScrollServer.aim(cast, 14.0);
         List<Vec3> path = EmberAshStormRules.path(
            start, ScrollAreaRules.direction(feet, aim, caster.getYRot()), (x, z, from) -> ScrollServer.ground(level, x, z, from, 4.1)
         );
         CASTS.put(caster.getUUID(), new EmberAshStormSpell.State(level, caster, level.getGameTime(), path));
         QA_LAST_PATH.put(caster.getUUID(), path);
         if (path.size() >= 2) {
            Tells.sequence(caster, TellShape.line(start, path.getLast(), 1.25), 10, EmberAshStormRules.end(path) - 10);
         }
      }
   }

   @Override
   public void tick(RelicCast cast, int age) {
      LivingEntity caster = cast.caster();
      EmberAshStormSpell.State s = CASTS.get(caster.getUUID());
      if (s != null) {
         if (caster.level() instanceof ServerLevel level && level == s.level && caster.isAlive() && !caster.isRemoved() && RelicSwitch.on(level.getServer())) {
            long now = level.getGameTime();
            if (now != s.last) {
               s.last = now;
               int t = (int)(now - s.release);
               if (!EmberAshStormRules.moving(t, s.path)) {
                  if (t > EmberAshStormRules.end(s.path)) {
                     CASTS.remove(caster.getUUID(), s);
                  }
               } else {
                  double from = EmberAshStormRules.travelled(t - 1, s.path);
                  double to = EmberAshStormRules.travelled(t, s.path);
                  int i0 = (int)Math.floor(from / 0.25);
                  int i1 = Math.min(s.path.size() - 1, (int)Math.ceil(to / 0.25));
                  AABB box = new AABB(s.path.get(i0), s.path.get(i0));

                  for (int i = i0 + 1; i <= i1; i++) {
                     box = box.minmax(new AABB(s.path.get(i), s.path.get(i)));
                  }

                  Vec3 head = s.path.get(i1);

                  for (LivingEntity e : ScrollServer.near(caster, box.inflate(1.75, 0.0, 1.75).expandTowards(0.0, 3.0, 0.0).expandTowards(0.0, -1.5, 0.0))) {
                     if (EmberAshStormRules.swept(s.path, from, to, ScrollServer.body(caster, e))
                        && ScrollAreaRules.due(s.hits.getOrDefault(e.getUUID(), Long.MIN_VALUE), now, 8)) {
                        s.hits.put(e.getUUID(), now);
                        if (ScrollServer.hit(caster, e, "scroll_ember_ash_storm", 3.0F, head, false)) {
                           ScrollServer.burn(caster, e, EmberAshStormRules.burnStacks(e.isInWater()));
                        }
                     }
                  }
               }
            }
         } else {
            CASTS.remove(caster.getUUID(), s);
            Tells.drop(caster);
         }
      }
   }

   @Override
   public void end(RelicCast cast, EndReason reason) {
      if (CASTS.remove(cast.caster().getUUID()) != null && reason != EndReason.FINISHED) {
         Tells.drop(cast.caster());
      }
   }

   void dropIds(Set<UUID> drop) {
      for (UUID id : drop) {
         EmberAshStormSpell.State s = CASTS.remove(id);
         if (s != null) {
            Tells.drop(s.caster);
         }
      }
   }

   void clearAll() {
      CASTS.clear();
      QA_LAST_PATH.clear();
   }

   public static boolean qaActive(UUID casterId) {
      return CASTS.containsKey(casterId);
   }

   public static double qaLastPathLength(UUID casterId) {
      List<Vec3> p = QA_LAST_PATH.get(casterId);
      return p == null ? -1.0 : EmberAshStormRules.length(p);
   }

   public static List<Vec3> qaLastPath(UUID casterId) {
      return QA_LAST_PATH.getOrDefault(casterId, List.of());
   }

   private static final class State {
      final ServerLevel level;
      final LivingEntity caster;
      final long release;
      final List<Vec3> path;
      long last = Long.MIN_VALUE;
      final Map<UUID, Long> hits = new HashMap<>();

      State(ServerLevel level, LivingEntity caster, long release, List<Vec3> path) {
         this.level = level;
         this.caster = caster;
         this.release = release;
         this.path = path;
      }
   }
}
