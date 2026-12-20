package com.jojo.mod.mixin.client;

import com.jojo.mod.client.effect.TuskNativeArmState;
import com.jojo.mod.client.stand.ClientTimeStopState;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({GameRenderer.class})
public abstract class GameRendererTimeStopMixin {
   @Unique
   private boolean jojo$inRenderItemInHand;

   @ModifyVariable(
      method = {"bobHurt(Lcom/mojang/blaze3d/vertex/PoseStack;F)V", "bobView(Lcom/mojang/blaze3d/vertex/PoseStack;F)V"},
      at = @At("HEAD"),
      argsOnly = true,
      ordinal = 0,
      require = 1
   )
   private float jojo$freezeCameraBobPartial(float partialTick) {
      return ClientTimeStopState.getFrozenLocalRenderPartialTick(partialTick);
   }

   @Inject(
      method = {"renderItemInHand(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/Camera;F)V"},
      at = {@At("HEAD")}
   )
   private void jojo$enterRenderItemInHand(PoseStack poseStack, Camera camera, float partialTick, CallbackInfo ci) {
      this.jojo$inRenderItemInHand = true;
   }

   @Inject(
      method = {"renderItemInHand(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/Camera;F)V"},
      at = {@At("RETURN")}
   )
   private void jojo$exitRenderItemInHand(PoseStack poseStack, Camera camera, float partialTick, CallbackInfo ci) {
      this.jojo$inRenderItemInHand = false;
   }

   @Inject(
      method = {"bobView(Lcom/mojang/blaze3d/vertex/PoseStack;F)V"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void jojo$stabilizeFirstPersonTuskAimBob(PoseStack poseStack, float partialTick, CallbackInfo ci) {
      if (this.jojo$inRenderItemInHand && TuskNativeArmState.getAimProgress(partialTick) > 0.05F) {
         ci.cancel();
      }
   }
}
