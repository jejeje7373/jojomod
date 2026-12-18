package com.blockclover.mixin;

import com.blockclover.scaling.PartyLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin({LivingEntity.class})
abstract class PartyHealthSaveMixin {
   @ModifyArg(
      method = {"addAdditionalSaveData"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/level/storage/ValueOutput;putFloat(Ljava/lang/String;F)V",
         ordinal = 0
      ),
      index = 1
   )
   private float blockclover$savePartyHealth(float health) {
      return this instanceof ServerPlayer p ? PartyLevel.savedHealth(p, health) : health;
   }
}
