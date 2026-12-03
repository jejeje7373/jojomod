package com.jojo.mod.spin;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;

public final class SpinDamageSources {
   public static final ResourceKey<DamageType> GOLDEN_RECTANGLE = ResourceKey.create(Registries.DAMAGE_TYPE, new ResourceLocation("jojo", "golden_rectangle"));
   public static final ResourceKey<DamageType> COMPLETE_GOLDEN_ROTATION = ResourceKey.create(
      Registries.DAMAGE_TYPE, new ResourceLocation("jojo", "complete_golden_rotation")
   );

   private SpinDamageSources() {
   }

   public static DamageSource goldenRectangle(Level level, Entity owner) {
      return ownerDirect(level, GOLDEN_RECTANGLE, owner);
   }

   public static DamageSource completeGoldenRotation(Level level, Entity owner) {
      return ownerDirect(level, COMPLETE_GOLDEN_ROTATION, owner);
   }

   private static DamageSource ownerDirect(Level level, ResourceKey<DamageType> damageType, Entity owner) {
      Holder<DamageType> type = level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(damageType);
      return new DamageSource(type, owner, owner);
   }
}
