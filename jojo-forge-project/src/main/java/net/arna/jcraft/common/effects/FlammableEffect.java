package net.arna.jcraft.common.effects;

import net.arna.jcraft.api.registry.JStatusRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseFireBlock;

public class FlammableEffect extends MobEffect {
   public FlammableEffect() {
      super(MobEffectCategory.HARMFUL, 16737792);
   }

   public boolean isDurationEffectTick(int duration, int amplifier) {
      return duration % 5 == 0;
   }

   public void applyEffectTick(LivingEntity entity, int amplifier) {
      if (entity.isOnFire() && !entity.level().isClientSide()) {
         entity.hurt(entity.damageSources().onFire(), 1.0F);
         Level level = entity.level();
         BlockPos pos = entity.blockPosition();
         if (level.getBlockState(pos).isAir()) {
            level.setBlockAndUpdate(pos, BaseFireBlock.getState(level, pos));
         }
      }
   }

   public static boolean isFlammable(LivingEntity entity) {
      return entity.hasEffect((MobEffect)JStatusRegistry.FLAMMABLE.get());
   }
}
