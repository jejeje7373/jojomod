package com.jojo.mod.mixin;

import com.jojo.mod.stand.theworld.TheWorldRoadRollerSequence;
import com.jojo.mod.stand.theworld.TheWorldTimeStopManager;
import com.jojo.mod.stand.tusk.TuskAct4VTimeStopManager;
import com.jojo.mod.stand.tusk.TuskCombatHandler;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.network.protocol.game.ServerboundMoveVehiclePacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({ServerGamePacketListenerImpl.class})
public abstract class ServerGamePacketListenerTimeStopMixin {
   @Shadow
   public ServerPlayer player;

   @Inject(
      method = {"handleMovePlayer"},
      at = {@At(
         value = "INVOKE",
         target = "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;Lnet/minecraft/server/level/ServerLevel;)V",
         shift = At.Shift.AFTER
      )},
      cancellable = true
   )
   private void jojo$ignoreFrozenPlayerMovement(ServerboundMovePlayerPacket packet, CallbackInfo ci) {
      if (TheWorldTimeStopManager.isFrozen(this.player)
         || TheWorldRoadRollerSequence.isActive(this.player)
         || TuskAct4VTimeStopManager.shouldFreeze(this.player)
         || TuskAct4VTimeStopManager.isOwner(this.player)
         || TuskCombatHandler.isAct4VReleasePositionLocked(this.player)) {
         ci.cancel();
      }
   }

   @Inject(
      method = {"handleMoveVehicle"},
      at = {@At(
         value = "INVOKE",
         target = "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;Lnet/minecraft/server/level/ServerLevel;)V",
         shift = At.Shift.AFTER
      )},
      cancellable = true
   )
   private void jojo$ignoreFrozenVehicleMovement(ServerboundMoveVehiclePacket packet, CallbackInfo ci) {
      if (TheWorldTimeStopManager.isFrozen(this.player)
         || TheWorldRoadRollerSequence.isActive(this.player)
         || TuskAct4VTimeStopManager.shouldFreeze(this.player)
         || TuskAct4VTimeStopManager.isOwner(this.player)
         || TuskCombatHandler.isAct4VReleasePositionLocked(this.player)) {
         ci.cancel();
      }
   }
}
