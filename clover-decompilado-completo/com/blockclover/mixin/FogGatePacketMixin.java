package com.blockclover.mixin;

import com.blockclover.encounter.SoftWalls;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalBooleanRef;
import com.llamalad7.mixinextras.sugar.ref.LocalDoubleRef;
import java.util.Set;
import net.minecraft.network.protocol.game.ClientboundMoveVehiclePacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.PositionMoveRotation;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({ServerGamePacketListenerImpl.class})
abstract class FogGatePacketMixin {
   @Shadow
   public ServerPlayer player;

   @Inject(
      method = {"handleMovePlayer"},
      at = {@At(
         value = "INVOKE",
         target = "Lnet/minecraft/server/level/ServerPlayer;getBoundingBox()Lnet/minecraft/world/phys/AABB;"
      )}
   )
   private void blockclover$gatePlayer(
      CallbackInfo ci,
      @Local(name = {"targetX"}) LocalDoubleRef x,
      @Local(name = {"targetY"}) LocalDoubleRef y,
      @Local(name = {"targetZ"}) LocalDoubleRef z,
      @Share("fogOvershoot") LocalBooleanRef overshoot
   ) {
      if (SoftWalls.active(this.player)) {
         this.blockclover$clipGate(this.player, x, y, z, overshoot);
      }
   }

   @Inject(
      method = {"handleMoveVehicle"},
      at = {@At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/entity/Entity;getBoundingBox()Lnet/minecraft/world/phys/AABB;"
      )}
   )
   private void blockclover$gateVehicle(
      CallbackInfo ci,
      @Local(name = {"targetX"}) LocalDoubleRef x,
      @Local(name = {"targetY"}) LocalDoubleRef y,
      @Local(name = {"targetZ"}) LocalDoubleRef z,
      @Share("fogOvershoot") LocalBooleanRef overshoot
   ) {
      if (SoftWalls.active(this.player)) {
         this.blockclover$clipGate(this.player.getRootVehicle(), x, y, z, overshoot);
      }
   }

   @Unique
   private void blockclover$clipGate(Entity mover, LocalDoubleRef x, LocalDoubleRef y, LocalDoubleRef z, LocalBooleanRef overshoot) {
      Vec3 target = new Vec3(x.get(), y.get(), z.get());
      Vec3 feet = mover == this.player ? target : this.player.position().add(target.subtract(mover.position()));
      Vec3 safe = SoftWalls.clipDestination(this.player, feet);
      if (safe != feet) {
         Vec3 destination = mover == this.player ? safe : mover.position().add(safe.subtract(this.player.position()));
         x.set(destination.x);
         y.set(destination.y);
         z.set(destination.z);
         overshoot.set(safe.distanceToSqr(feet) > 1.0E-12);
      }
   }

   @Inject(
      method = {"handleMovePlayer", "handleMoveVehicle"},
      at = {@At(
         value = "INVOKE",
         target = "Lnet/minecraft/server/level/ServerPlayer;checkMovementStatistics(DDD)V"
      )}
   )
   private void blockclover$syncGateContact(CallbackInfo ci, @Share("fogOvershoot") LocalBooleanRef overshoot) {
      if (overshoot.get()) {
         Entity mover = this.player.getRootVehicle();
         mover.horizontalCollision = true;
         if (mover == this.player) {
            this.player
               .connection
               .teleport(new PositionMoveRotation(this.player.position(), Vec3.ZERO, 0.0F, 0.0F), Set.of(Relative.Y_ROT, Relative.X_ROT, Relative.DELTA_Y));
         } else {
            mover.setDeltaMovement(0.0, mover.getDeltaMovement().y, 0.0);
            this.player.connection.send(ClientboundMoveVehiclePacket.fromEntity(mover));
         }
      }
   }
}
