package net.arna.jcraft.common.ai.brain;

import net.arna.jcraft.api.spec.JSpec;
import net.arna.jcraft.common.ai.AttackerBrainInfo;
import net.arna.jcraft.common.ai.CombatInstantContext;
import net.arna.jcraft.common.ai.IJAttackerBrain;
import net.minecraft.world.entity.Mob;

public interface SpecAttackerBrain extends IJAttackerBrain {
   static void tick(Mob mob, AttackerBrainInfo info) {
      CombatInstantContext combatCtx = IJAttackerBrain.target(mob, info);
      if (combatCtx != null) {
         JSpec<?, ?> spec = combatCtx.getAttackerCtx().spec();
         if (spec != null) {
            int aiLevel = info.getAiLevel();
            info.setReactionTime(IJAttackerBrain.reactionTimeFor(aiLevel, mob.getRandom()));
            plan(aiLevel, info, combatCtx);
            spec.executePlan(aiLevel, info, combatCtx);
         }
      }
   }

   static void plan(int aiLevel, AttackerBrainInfo info, CombatInstantContext combatCtx) {
      IJAttackerBrain.planDefense(info);
      IJAttackerBrain.pacing(info, combatCtx);
      JSpec<?, ?> spec = combatCtx.getAttackerCtx().spec();
      if (spec != null) {
         spec.plan(aiLevel, info, combatCtx);
      }
   }
}
