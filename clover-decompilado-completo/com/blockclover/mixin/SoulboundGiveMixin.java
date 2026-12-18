package com.blockclover.mixin;

import com.blockclover.magic.SoulboundItems;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.server.commands.GiveCommand;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin({GiveCommand.class})
abstract class SoulboundGiveMixin {
   @WrapOperation(
      method = {"giveItem"},
      at = {@At(
         value = "INVOKE",
         ordinal = 0,
         target = "Lnet/minecraft/server/level/ServerPlayer;drop(Lnet/minecraft/world/item/ItemStack;Z)Lnet/minecraft/world/entity/item/ItemEntity;"
      )}
   )
   @Nullable
   private static ItemEntity blockclover$skipGrantCopy(ServerPlayer player, ItemStack copy, boolean thrown, Operation<ItemEntity> original) {
      return SoulboundItems.isBound(copy) ? null : (ItemEntity)original.call(new Object[]{player, copy, thrown});
   }
}
