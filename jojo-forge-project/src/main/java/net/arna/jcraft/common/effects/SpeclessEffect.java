package net.arna.jcraft.common.effects;

import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;

public class SpeclessEffect extends MobEffect {
   public SpeclessEffect() {
      super(MobEffectCategory.NEUTRAL, 0);
   }

   public boolean isDurationEffectTick(int duration, int amplifier) {
      return true;
   }
}
