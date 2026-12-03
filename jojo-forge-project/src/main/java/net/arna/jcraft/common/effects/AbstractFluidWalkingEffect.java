package net.arna.jcraft.common.effects;

import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.level.material.Fluid;

public abstract class AbstractFluidWalkingEffect extends MobEffect {
   protected AbstractFluidWalkingEffect(int color) {
      super(MobEffectCategory.NEUTRAL, color);
   }

   public abstract boolean supports(Fluid var1);
}
