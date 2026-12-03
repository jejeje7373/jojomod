package net.arna.jcraft.common.effects;

import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.LivingEntity;

public class StandlessEffect extends MobEffect {
   public StandlessEffect() {
      super(MobEffectCategory.NEUTRAL, 0);
   }

   public boolean isDurationEffectTick(int duration, int amplifier) {
      return true;
   }

   public void applyEffectTick(LivingEntity entity, int amplifier) {
      if (!entity.level().isClientSide()) {
         StandEntity<?, ?> stand = JUtils.getStand(entity);
         if (stand != null) {
            stand.desummon();
         }
      }
   }
}
