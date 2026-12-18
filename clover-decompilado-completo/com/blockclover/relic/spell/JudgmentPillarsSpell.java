package com.blockclover.relic.spell;

import com.blockclover.combat.TellPayload;
import com.blockclover.combat.TellShape;
import com.blockclover.combat.Tells;
import com.blockclover.relic.EndReason;
import com.blockclover.relic.RelicCast;
import com.blockclover.relic.RelicSpell;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

public final class JudgmentPillarsSpell implements RelicSpell {
   private static final double RANGE = 24.0;
   private final Map<UUID, JudgmentPillarsSpell.State> casts = new HashMap<>();

   @Override
   public String moveId() {
      return "scroll_judgment_pillars";
   }

   @Override
   public void release(RelicCast cast) {
      LivingEntity caster = cast.caster();
      if (caster.level() instanceof ServerLevel level) {
         Vec3 feet = caster.position();
         double[] h = JudgmentPillarsRules.heading(feet, ScrollServer.aim(cast, 24.0));
         Vec3[] pillars = new Vec3[5];
         Vec3 first = null;
         Vec3 last = null;

         for (int shape = 0; shape < 5; shape++) {
            double x = feet.x + h[0] * JudgmentPillarsRules.distance(shape);
            double z = feet.z + h[1] * JudgmentPillarsRules.distance(shape);
            double y = ScrollServer.ground(level, x, z, feet.y + 3.0 + 0.5, 6.5);
            if (Double.isFinite(y)) {
               pillars[shape] = new Vec3(x, y, z);
               if (first == null) {
                  first = pillars[shape];
               }

               last = pillars[shape];
            }
         }

         this.casts.put(caster.getUUID(), new JudgmentPillarsSpell.State(level.getGameTime(), pillars));
         if (first != null) {
            TellShape shapex = first == last ? TellShape.circle(first, 2.0) : TellShape.line(first, last, 2.0);
            Tells.show(caster, shapex, 38, "scroll_judgment_pillars", new TellPayload.Authored("scroll_judgment_pillars", cast.start()));
         }
      }
   }

   @Override
   public void tick(RelicCast cast, int age) {
      JudgmentPillarsSpell.State s = this.casts.get(cast.caster().getUUID());
      if (s != null && cast.caster().level() instanceof ServerLevel level) {
         int t = (int)(level.getGameTime() - s.release());
         if (t >= 14 && t <= 38 && (t - 14) % 6 == 0) {
            int k = (t - 14) / 6;
            Vec3 foot = s.feet()[k];
            if (foot != null) {
               LivingEntity caster = cast.caster();

               for (LivingEntity e : ScrollServer.near(caster, foot, 2.0, 0.5, 6.0)) {
                  if (JudgmentPillarsRules.inPillar(foot, ScrollServer.body(caster, e))) {
                     ScrollServer.hit(caster, e, "scroll_judgment_pillars", 9.0F, foot, k == 4);
                  }
               }
            }
         }
      }
   }

   @Override
   public void end(RelicCast cast, EndReason reason) {
      JudgmentPillarsSpell.State s = this.casts.remove(cast.caster().getUUID());
      if (s != null && reason != EndReason.FINISHED) {
         Tells.drop(cast.caster());
      }
   }

   private record State(long release, @Nullable Vec3[] feet) {
   }
}
