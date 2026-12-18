package com.blockclover.mixin;

import com.blockclover.aim.CloverDoorUse;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin({ServerGamePacketListenerImpl.class})
abstract class DoorUsePacketMixin {
   @WrapOperation(
      method = {"handleUseItemOn"},
      at = {@At(
         value = "INVOKE",
         target = "Lnet/minecraft/server/level/ServerPlayerGameMode;useItemOn(Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/world/level/Level;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/InteractionHand;Lnet/minecraft/world/phys/BlockHitResult;)Lnet/minecraft/world/InteractionResult;"
      )}
   )
   private InteractionResult blockclover$checkDoorUse(
      ServerPlayerGameMode mode,
      ServerPlayer player,
      Level level,
      ItemStack item,
      InteractionHand hand,
      BlockHitResult hit,
      Operation<InteractionResult> original
   ) {
      if (!level.isLoaded(hit.getBlockPos())) {
         return InteractionResult.FAIL;
      } else {
         return (InteractionResult)(CloverDoorUse.isDoor(level.getBlockState(hit.getBlockPos()))
               && CloverDoorUse.visibleHit(player, hit.getBlockPos(), hit.getLocation()) == null
            ? InteractionResult.FAIL
            : (InteractionResult)original.call(new Object[]{mode, player, level, item, hand, hit}));
      }
   }
}
