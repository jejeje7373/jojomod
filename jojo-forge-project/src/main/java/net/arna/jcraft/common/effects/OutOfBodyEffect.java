package net.arna.jcraft.common.effects;

import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;

public class OutOfBodyEffect extends MobEffect {
   public OutOfBodyEffect() {
      super(MobEffectCategory.NEUTRAL, 5992161);
   }

   public boolean isDurationEffectTick(int duration, int amplifier) {
      return false;
   }
}
