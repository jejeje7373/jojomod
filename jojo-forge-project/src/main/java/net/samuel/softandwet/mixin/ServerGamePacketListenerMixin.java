package net.samuel.softandwet.mixin;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.samuel.softandwet.common.entity.SoftAndWetBubbleEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.At.Shift;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({ServerGamePacketListenerImpl.class})
public abstract class ServerGamePacketListenerMixin {
   @Shadow
   public ServerPlayer player;
   @Shadow
   private boolean clientIsFloating;

   @Inject(
      method = {"tick"},
      at = {@At(
         value = "FIELD",
         target = "Lnet/minecraft/server/network/ServerGamePacketListenerImpl;clientIsFloating:Z",
         opcode = 180
      )}
   )
   private void saw$allowCollectBubbleSuspension(CallbackInfo ci) {
      if (this.clientIsFloating && SoftAndWetBubbleEntity.isCollectCaptured(this.player)) {
         this.clientIsFloating = false;
      }
   }

   @Inject(
      method = {"handleUseItem", "handleUseItemOn"},
      at = {@At(
         value = "INVOKE",
         target = "Lnet/minecraft/server/network/ServerGamePacketListenerImpl;ackBlockChangesUpTo(I)V",
         shift = Shift.AFTER
      )},
      cancellable = true
   )
   private void saw$preventCapturedItemUse(CallbackInfo ci) {
      if (SoftAndWetBubbleEntity.isCollectCaptured(this.player)) {
         ci.cancel();
      }
   }
}
