package com.blockclover.mixin;

import com.blockclover.encounter.FightDrops;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;

@Mixin({LivingEntity.class})
abstract class FightLootMixin {
   @WrapMethod(
      method = {"dropAllDeathLoot"}
   )
   private void blockclover$loot(ServerLevel level, DamageSource damage, Operation<Void> original) {
      FightDrops.from((LivingEntity)this, () -> original.call(new Object[]{level, damage}));
   }
}
