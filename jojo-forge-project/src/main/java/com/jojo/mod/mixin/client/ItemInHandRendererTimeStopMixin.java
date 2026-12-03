package com.jojo.mod.mixin.client;

import com.jojo.mod.client.effect.SpinChargeClientEffects;
import com.jojo.mod.client.effect.SpinRightArmVfxRenderer;
import com.jojo.mod.client.spin.SpinClientData;
import com.jojo.mod.client.stand.ClientTimeStopState;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.MultiBufferSource.BufferSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({ItemInHandRenderer.class})
public abstract class ItemInHandRendererTimeStopMixin {
   @Inject(
      method = {"renderItem"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void jojo$beginHeldBallRender(
      LivingEntity entity,
      ItemStack stack,
      ItemDisplayContext displayContext,
      boolean leftHand,
      PoseStack poseStack,
      MultiBufferSource bufferSource,
      int packedLight,
      CallbackInfo ci
   ) {
      SpinChargeClientEffects.beginHeldBallRender(entity, stack, displayContext);
      if (SpinClientData.shouldHideHeldSteelBall(entity, stack)) {
         SpinChargeClientEffects.endHeldBallRender();
         ci.cancel();
      }
   }

   @Inject(
      method = {"renderItem"},
      at = {@At("RETURN")}
   )
   private void jojo$endHeldBallRender(
      LivingEntity entity,
      ItemStack stack,
      ItemDisplayContext displayContext,
      boolean leftHand,
      PoseStack poseStack,
      MultiBufferSource bufferSource,
      int packedLight,
      CallbackInfo ci
   ) {
      SpinChargeClientEffects.endHeldBallRender();
   }

   @Inject(
      method = {"tick"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void jojo$freezeHeldItemAnimation(CallbackInfo ci) {
      if (ClientTimeStopState.isLocalFrozen()) {
         ci.cancel();
      }
   }

   @ModifyVariable(
      method = {"renderHandsWithItems"},
      at = @At("HEAD"),
      argsOnly = true,
      ordinal = 0,
      require = 1
   )
   private float jojo$freezeHeldItemRenderPartial(float partialTick) {
      return ClientTimeStopState.getFrozenLocalRenderPartialTick(partialTick);
   }

   @Inject(
      method = {"renderHandsWithItems"},
      at = {@At("RETURN")}
   )
   private void jojo$renderFirstPersonTuskNails(float var1, PoseStack var2, BufferSource var3, LocalPlayer var4, int var5, CallbackInfo var6) {
      SpinRightArmVfxRenderer.renderFirstPersonTuskNails(var1, var2, var3, var4);
   }
}
