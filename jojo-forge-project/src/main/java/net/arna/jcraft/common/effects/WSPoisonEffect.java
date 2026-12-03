package net.arna.jcraft.common.effects;

import lombok.NonNull;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Pose;

public class WSPoisonEffect extends MobEffect {
   public WSPoisonEffect() {
      super(MobEffectCategory.HARMFUL, 13421789);
   }

   public boolean isDurationEffectTick(int duration, int amplifier) {
      return true;
   }

   public void applyEffectTick(@NonNull LivingEntity entity, int amplifier) {
      if (entity == null) {
         throw new NullPointerException("entity is marked non-null but is null");
      } else {
         if (entity instanceof Mob mob) {
            mob.setDeltaMovement(mob.getDeltaMovement().scale(0.2));
            mob.setTarget(null);
            mob.setAggressive(false);
         } else {
            entity.setPose(Pose.SWIMMING);
         }
      }
   }
}
