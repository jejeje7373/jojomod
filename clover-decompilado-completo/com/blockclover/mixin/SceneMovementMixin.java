package com.blockclover.mixin;

import com.blockclover.cutscene.SceneCamera;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.At.Shift;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({ServerGamePacketListenerImpl.class})
abstract class SceneMovementMixin {
   @Shadow
   public ServerPlayer player;
   @Unique
   private int blockclover$sceneResync;

   @Inject(
      method = {"handleMovePlayer"},
      cancellable = true,
      at = {@At(
         value = "INVOKE",
         shift = Shift.AFTER,
         target = "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;Lnet/minecraft/server/level/ServerLevel;)V"
      )}
   )
   private void blockclover$holdSceneBody(ServerboundMovePlayerPacket packet, CallbackInfo ci) {
      Vec3 body = SceneCamera.heldBody(this.player);
      if (body != null) {
         ci.cancel();
         if (packet.hasPosition()
            && this.player.position().distanceToSqr(body) < 1.0E-4
            && body.distanceToSqr(packet.getX(body.x), packet.getY(body.y), packet.getZ(body.z)) > 0.0625
            && this.player.tickCount - this.blockclover$sceneResync >= 20) {
            this.blockclover$sceneResync = this.player.tickCount;
            ((ServerGamePacketListenerImpl)this).teleport(body.x, body.y, body.z, this.player.getYRot(), this.player.getXRot());
         }
      }
   }
}
