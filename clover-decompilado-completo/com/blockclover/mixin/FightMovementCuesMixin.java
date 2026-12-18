package com.blockclover.mixin;

import com.blockclover.encounter.FightCueOrigin;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.network.protocol.game.ServerboundInteractPacket;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemOnPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin({ServerGamePacketListenerImpl.class})
abstract class FightMovementCuesMixin {
   @Shadow
   public ServerPlayer player;

   @WrapMethod(
      method = {"handleMovePlayer"}
   )
   private void blockclover$movement(ServerboundMovePlayerPacket packet, Operation<Void> original) {
      FightCueOrigin.run(this.player, () -> original.call(new Object[]{packet}));
   }

   @WrapMethod(
      method = {"handleInteract"}
   )
   private void blockclover$interact(ServerboundInteractPacket packet, Operation<Void> original) {
      FightCueOrigin.run(this.player, () -> original.call(new Object[]{packet}));
   }

   @WrapMethod(
      method = {"handlePlayerAction"}
   )
   private void blockclover$action(ServerboundPlayerActionPacket packet, Operation<Void> original) {
      FightCueOrigin.run(this.player, () -> original.call(new Object[]{packet}));
   }

   @WrapMethod(
      method = {"handleUseItemOn"}
   )
   private void blockclover$block(ServerboundUseItemOnPacket packet, Operation<Void> original) {
      FightCueOrigin.run(this.player, () -> original.call(new Object[]{packet}));
   }

   @WrapMethod(
      method = {"handleUseItem"}
   )
   private void blockclover$item(ServerboundUseItemPacket packet, Operation<Void> original) {
      FightCueOrigin.run(this.player, () -> original.call(new Object[]{packet}));
   }
}
