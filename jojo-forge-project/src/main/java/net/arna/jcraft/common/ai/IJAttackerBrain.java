package net.arna.jcraft.common.ai;

import net.arna.jcraft.api.attack.enums.StunType;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.annotations.Range;

public interface IJAttackerBrain {
   int MIN_LEVEL = 0;
   int BEGINNER_LEVEL = 3;
   int INTERMEDIATE_LEVEL = 10;
   int COMPETITIVE_LEVEL = 15;
   int MAX_LEVEL = 20;

   static void planDefense(AttackerBrainInfo info) {
      info.tick();
      if (info.getCombatCtx().getAttackerCtx().blocking()) {
         info.setState(AttackerBrainInfo.State.DEFENSE);
      } else {
         MobEffectInstance stun = info.getCombatCtx().getAttackerCtx().stun();
         if (stun != null) {
            if (stun.getAmplifier() == StunType.BLOCK.ordinal()) {
               info.setState(AttackerBrainInfo.State.DEFENSE);
            } else {
               info.setState(AttackerBrainInfo.State.COMBOED);
            }
         }
      }
   }

   static void pacing(AttackerBrainInfo info, CombatInstantContext combatCtx) {
      int aiLevel = info.getAiLevel();
      RandomSource random = combatCtx.getAttackerCtx().entity().getRandom();
      if (aiLevel < 10) {
         float chanceToDoNothing = (float)(10 - aiLevel) * 0.11F;
         if (random.nextFloat() > chanceToDoNothing) {
            info.setDesiredNoAttackTime(random.nextInt(20 - aiLevel));
         }
      }
   }

   @Nullable
   static CombatInstantContext target(Mob mob, AttackerBrainInfo info) {
      LivingEntity target = mob.getTarget();
      if (target == null) {
         target = mob.getLastAttacker();
      }

      if (target == null) {
         return null;
      } else {
         if (target instanceof ServerPlayer player && (player.isCreative() || player.isSpectator())) {
            return null;
         }

         CombatInstantContext combatCtx = info.getCombatCtx();
         combatCtx.update(mob, target);
         return combatCtx;
      }
   }

   static int reactionTimeFor(@Range(from = 0L,to = 20L) int aiLevel, RandomSource random) {
      int reactionTime = 10;
      reactionTime -= aiLevel / 5;
      if (aiLevel < 20) {
         reactionTime += Math.round(random.nextFloat() * 2.0F * (float)(20 - aiLevel) / 20.0F);
      }

      return reactionTime;
   }
}
