package com.blockclover.mixin;

import com.blockclover.encounter.FogGateTravel;
import com.blockclover.encounter.SoftWalls;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.Set;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.PositionMoveRotation;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin({ServerGamePacketListenerImpl.class})
abstract class FogGateTeleportMixin {
   @Shadow
   public ServerPlayer player;

   @WrapMethod(
      method = {"teleport(Lnet/minecraft/world/entity/PositionMoveRotation;Ljava/util/Set;)V"}
   )
   private void blockclover$clipSpellMove(PositionMoveRotation destination, Set<Relative> relatives, Operation<Void> original) {
      if (SoftWalls.active(this.player) && !FogGateTravel.transferring(this.player)) {
         PositionMoveRotation absolute = PositionMoveRotation.calculateAbsolute(PositionMoveRotation.of(this.player), destination, relatives);
         Vec3 safe = SoftWalls.clipDestination(this.player, absolute.position());
         if (safe != absolute.position()) {
            destination = new PositionMoveRotation(safe, new Vec3(0.0, absolute.deltaMovement().y, 0.0), destination.yRot(), destination.xRot());
            relatives = Relative.rotation(relatives.contains(Relative.Y_ROT), relatives.contains(Relative.X_ROT));
         }
      }

      original.call(new Object[]{destination, relatives});
   }

   @WrapOperation(
      method = {"handleMovePlayer", "updateAwaitingTeleport"},
      at = {@At(
         value = "INVOKE",
         target = "Lnet/minecraft/server/network/ServerGamePacketListenerImpl;teleport(DDDFF)V"
      )}
   )
   private void blockclover$commitCorrection(
      ServerGamePacketListenerImpl connection, double x, double y, double z, float yaw, float pitch, Operation<Void> original
   ) {
      FogGateTravel.transfer(this.player, () -> original.call(new Object[]{connection, x, y, z, yaw, pitch}));
   }
}
