package com.blockclover.mixin;

import com.blockclover.encounter.FogGateTravel;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.Set;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.PositionMoveRotation;
import net.minecraft.world.entity.Relative;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin({ServerPlayer.class})
abstract class FogGateTravelMixin {
   @WrapOperation(
      method = {"teleport(Lnet/minecraft/world/level/portal/TeleportTransition;)Lnet/minecraft/server/level/ServerPlayer;"},
      at = {@At(
         value = "INVOKE",
         target = "Lnet/minecraft/server/network/ServerGamePacketListenerImpl;teleport(Lnet/minecraft/world/entity/PositionMoveRotation;Ljava/util/Set;)V"
      )}
   )
   private void blockclover$commitTravel(
      ServerGamePacketListenerImpl connection, PositionMoveRotation destination, Set<Relative> relatives, Operation<Void> original
   ) {
      FogGateTravel.transfer(connection.player, () -> original.call(new Object[]{connection, destination, relatives}));
   }
}
