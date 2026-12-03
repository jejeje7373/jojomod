package com.jojo.mod.stand.tusk;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;

public final class TuskDamageSources {
   public static final ResourceKey<DamageType> ACT2_PLUS_NAIL = ResourceKey.create(Registries.DAMAGE_TYPE, new ResourceLocation("jojo", "tusk_act2_plus_nail"));

   private TuskDamageSources() {
   }

   public static DamageSource act2PlusNail(Level level, Entity owner) {
      Holder<DamageType> type = level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(ACT2_PLUS_NAIL);
      return new DamageSource(type, owner, owner);
   }
}
