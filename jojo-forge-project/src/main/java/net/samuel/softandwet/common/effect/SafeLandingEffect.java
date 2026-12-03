package net.samuel.softandwet.common.effect;

import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.LivingEntity;
import net.samuel.softandwet.util.SoftAndWetEffectTracker;

public final class SafeLandingEffect extends MobEffect {
   public SafeLandingEffect() {
      super(MobEffectCategory.BENEFICIAL, 9162216);
   }

   public boolean isDurationEffectTick(int duration, int amplifier) {
      return true;
   }

   public void applyEffectTick(LivingEntity entity, int amplifier) {
      SoftAndWetEffectTracker.tickSafeLanding(entity);
   }
}
