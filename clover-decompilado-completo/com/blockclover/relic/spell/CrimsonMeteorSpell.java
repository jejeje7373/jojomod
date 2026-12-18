package com.blockclover.relic.spell;

import com.blockclover.combat.Combat;
import com.blockclover.combat.TellShape;
import com.blockclover.combat.Tells;
import com.blockclover.combat.hideout.HideoutScrollRules;
import com.blockclover.magic.CloverCastService;
import com.blockclover.relic.EndReason;
import com.blockclover.relic.RelicCast;
import com.blockclover.relic.RelicSpell;
import com.blockclover.relic.RelicSwitch;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

public final class CrimsonMeteorSpell implements RelicSpell {
   private static final Map<UUID, CrimsonMeteorSpell.State> CASTS = new HashMap<>();

   public CrimsonMeteorSpell() {
      ScrollTrioRuntime.attach(this);
   }

   @Override
   public String moveId() {
      return "scroll_crimson_meteor";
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
         CrimsonMeteorSpell.State s = new CrimsonMeteorSpell.State(level, caster, level.getGameTime());
         CASTS.put(caster.getUUID(), s);
         step(cast, level, s);
      }
   }

   @Override
   public void tick(RelicCast cast, int age) {
      LivingEntity caster = cast.caster();
      CrimsonMeteorSpell.State s = CASTS.get(caster.getUUID());
      if (s != null) {
         if (caster.level() instanceof ServerLevel level && level == s.level && caster.isAlive() && !caster.isRemoved() && RelicSwitch.on(level.getServer())) {
            step(cast, level, s);
         } else {
            CASTS.remove(caster.getUUID(), s);
            Tells.drop(caster);
         }
      }
   }

   @Override
   public void end(RelicCast cast, EndReason reason) {
      CrimsonMeteorSpell.State s = CASTS.remove(cast.caster().getUUID());
      if (s != null && reason != EndReason.FINISHED) {
         Tells.drop(cast.caster());
      }
   }

   void dropIds(Set<UUID> drop) {
      for (UUID id : drop) {
         CrimsonMeteorSpell.State s = CASTS.remove(id);
         if (s != null) {
            Tells.drop(s.caster);
         }
      }
   }

   void clearAll() {
      CASTS.clear();
   }

   private static void step(RelicCast cast, ServerLevel level, CrimsonMeteorSpell.State s) {
      long now = level.getGameTime();
      if (now != s.last) {
         s.last = now;
         int t = (int)(now - s.release);
         LivingEntity caster = cast.caster();
         if (s.fixed && t == 0) {
            Vec3 aim = ScrollServer.aim(cast, 24.0);
            s.centre = new Vec3(aim.x, CloverCastService.ground(level, aim), aim.z);
            Tells.show(caster, TellShape.circle(s.centre, 4.0), 24, "scroll_crimson_meteor");
         } else if (!s.fixed && t <= 14) {
            Vec3 spot = ScrollServer.onGround(level, caster, ScrollAreaRules.spot(caster.position(), ScrollServer.aim(cast, 24.0), 24.0, caster.getYRot()));
            TellShape shape = TellShape.circle(spot, 4.0);
            s.centre = (CrimsonMeteorRules.follows(t) ? Tells.follow(caster, shape, s.release, 24, s.release + 14L) : Tells.lock(caster, shape, s.release))
               .origin();
         }

         if (t == 24) {
            for (LivingEntity e : ScrollServer.near(caster, s.centre, 4.5, 2.0, 3.5)) {
               if (CrimsonMeteorRules.inBlast(s.centre, ScrollServer.body(caster, e))) {
                  ScrollServer.hit(caster, e, "scroll_crimson_meteor", 18.0F, s.centre, true);
                  s.burned.put(e.getUUID(), now);
               }
            }

            s.quenched = !level.getFluidState(BlockPos.containing(s.centre.x, s.centre.y - 0.05, s.centre.z)).isEmpty();
         }

         if (CrimsonMeteorRules.crater(t) && !s.quenched) {
            for (LivingEntity ex : ScrollServer.near(caster, s.centre, 4.5, 1.0, 1.5)) {
               if (CrimsonMeteorRules.inCrater(s.centre, ScrollServer.body(caster, ex))
                  && ScrollAreaRules.due(s.burned.getOrDefault(ex.getUUID(), Long.MIN_VALUE), now, 20)) {
                  s.burned.put(ex.getUUID(), now);
                  if (ScrollServer.hit(caster, ex, "scroll_crimson_meteor", 1.0F, s.centre, false)) {
                     ScrollServer.burn(caster, ex, 2);
                  }
               }
            }
         }

         if (t > 84) {
            CASTS.remove(caster.getUUID(), s);
         }
      }
   }

   public static boolean qaActive(UUID casterId) {
      return CASTS.containsKey(casterId);
   }

   private static final class State {
      final ServerLevel level;
      final LivingEntity caster;
      final long release;
      final boolean fixed;
      long last = Long.MIN_VALUE;
      Vec3 centre = Vec3.ZERO;
      boolean quenched;
      final Map<UUID, Long> burned = new HashMap<>();

      State(ServerLevel level, LivingEntity caster, long release) {
         this.level = level;
         this.caster = caster;
         this.release = release;
         this.fixed = HideoutScrollRules.usesScroll(Combat.kitOf(caster), "scroll_crimson_meteor");
      }
   }
}
