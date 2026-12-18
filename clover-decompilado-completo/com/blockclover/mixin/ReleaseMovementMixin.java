package com.blockclover.mixin;

import com.blockclover.release.ReleaseBoundary;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import java.util.Set;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.network.protocol.game.ServerboundMoveVehiclePacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.PositionMoveRotation;
import net.minecraft.world.entity.Relative;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({ServerGamePacketListenerImpl.class})
abstract class ReleaseMovementMixin {
   @Shadow
   public ServerPlayer player;
   @Unique
   private int blockclover$clipAxes;

   @ModifyExpressionValue(
      method = {"handleMovePlayer"},
      at = {@At(
         value = "INVOKE",
         ordinal = 0,
         target = "Lnet/minecraft/server/network/ServerGamePacketListenerImpl;clampHorizontal(D)D"
      )}
   )
   private double blockclover$clipX(double x, ServerboundMovePlayerPacket packet) {
      this.blockclover$clipAxes = ReleaseBoundary.clippedAxes(this.player, x, packet.getZ(this.player.getZ()));
      return (this.blockclover$clipAxes & 1) != 0 ? this.player.getX() : x;
   }

   @ModifyExpressionValue(
      method = {"handleMovePlayer"},
      at = {@At(
         value = "INVOKE",
         ordinal = 1,
         target = "Lnet/minecraft/server/network/ServerGamePacketListenerImpl;clampHorizontal(D)D"
      )}
   )
   private double blockclover$clipZ(double z) {
      return (this.blockclover$clipAxes & 2) != 0 ? this.player.getZ() : z;
   }

   @Inject(
      method = {"handleMovePlayer"},
      at = {@At("RETURN")}
   )
   private void blockclover$correctPlayer(ServerboundMovePlayerPacket packet, CallbackInfo ci) {
      if (this.blockclover$clipAxes != 0) {
         int axes = this.blockclover$clipAxes;
         this.blockclover$clipAxes = 0;
         ReleaseBoundary.correctPlayer(this.player, this.player.position(), axes);
      }
   }

   @Inject(
      method = {"handleMoveVehicle"},
      cancellable = true,
      at = {@At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/entity/Entity;move(Lnet/minecraft/world/entity/MoverType;Lnet/minecraft/world/phys/Vec3;)V"
      )}
   )
   private void blockclover$moveVehicle(ServerboundMoveVehiclePacket packet, CallbackInfo ci) {
      if (ReleaseBoundary.blockVehicle(this.player, this.player.getRootVehicle(), packet.position().x, packet.position().z)) {
         ci.cancel();
      }
   }

   @Inject(
      method = {"teleport(Lnet/minecraft/world/entity/PositionMoveRotation;Ljava/util/Set;)V"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void blockclover$moveDirectly(PositionMoveRotation destination, Set<Relative> relatives, CallbackInfo ci) {
      if (ReleaseBoundary.blockTeleport(this.player, this.player.level(), destination.position(), relatives)) {
         ci.cancel();
      }
   }
}
