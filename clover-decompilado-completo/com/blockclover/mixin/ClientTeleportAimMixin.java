package com.blockclover.mixin;

import com.blockclover.client.camera.CloverCameraPolicy;
import com.blockclover.client.camera.CloverShoulderAim;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({ClientPacketListener.class})
abstract class ClientTeleportAimMixin {
   @Unique
   @Nullable
   private Vec3 blockclover$beforePos;
   @Unique
   private boolean blockclover$keepShoulderAim;
   @Unique
   @Nullable
   private float[] blockclover$ackRotation;

   @Inject(
      method = {"handleMovePlayer"},
      at = {@At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/entity/player/Player;isPassenger()Z"
      )}
   )
   private void blockclover$recordPreTeleportPos(ClientboundPlayerPositionPacket packet, CallbackInfo ci) {
      LocalPlayer local = Minecraft.getInstance().player;
      this.blockclover$beforePos = local == null ? null : local.position();
      this.blockclover$keepShoulderAim = false;
      this.blockclover$ackRotation = null;
   }

   @Inject(
      method = {"handleMovePlayer"},
      at = {@At(
         value = "INVOKE",
         target = "Lnet/minecraft/network/protocol/game/ServerboundAcceptTeleportationPacket;<init>(I)V"
      )}
   )
   private void blockclover$prepareAckRotation(ClientboundPlayerPositionPacket packet, CallbackInfo ci) {
      LocalPlayer local = Minecraft.getInstance().player;
      double moveDistSq = local != null && this.blockclover$beforePos != null
         ? local.position().distanceToSqr(this.blockclover$beforePos)
         : Double.POSITIVE_INFINITY;
      this.blockclover$keepShoulderAim = local != null
         && CloverCameraPolicy.preservesLookCorrection(packet.relatives().contains(Relative.Y_ROT), packet.relatives().contains(Relative.X_ROT), moveDistSq);
      this.blockclover$ackRotation = this.blockclover$keepShoulderAim ? CloverShoulderAim.moveRotation(local) : null;
   }

   @Redirect(
      method = {"handleMovePlayer"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/entity/player/Player;getYRot()F"
      )
   )
   private float blockclover$teleportAckYRot(Player player) {
      return this.blockclover$ackRotation != null ? this.blockclover$ackRotation[0] : player.getYRot();
   }

   @Redirect(
      method = {"handleMovePlayer"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/entity/player/Player;getXRot()F"
      )
   )
   private float blockclover$teleportAckXRot(Player player) {
      return this.blockclover$ackRotation != null ? this.blockclover$ackRotation[1] : player.getXRot();
   }

   @Inject(
      method = {"handleMovePlayer"},
      at = {@At("TAIL")}
   )
   private void blockclover$finishTeleportAim(ClientboundPlayerPositionPacket packet, CallbackInfo ci) {
      LocalPlayer local = Minecraft.getInstance().player;
      if (local != null) {
         if (this.blockclover$keepShoulderAim) {
            CloverShoulderAim.sync(local);
         } else {
            CloverShoulderAim.invalidateFrame();
         }
      }

      this.blockclover$beforePos = null;
      this.blockclover$ackRotation = null;
      this.blockclover$keepShoulderAim = false;
   }
}
