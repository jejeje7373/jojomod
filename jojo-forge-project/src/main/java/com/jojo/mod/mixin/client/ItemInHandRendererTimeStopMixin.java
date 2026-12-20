package com.jojo.mod.mixin.client;

import com.jojo.mod.client.effect.SpinChargeClientEffects;
import com.jojo.mod.client.effect.TuskHandAnimeVfx;
import com.jojo.mod.client.effect.TuskNativeArmState;
import com.jojo.mod.client.spin.SpinClientData;
import com.jojo.mod.client.stand.ClientTimeStopState;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({ItemInHandRenderer.class})
public abstract class ItemInHandRendererTimeStopMixin {
   @Unique
   private float jojo$renderPartialTick;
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
      float frozen = ClientTimeStopState.getFrozenLocalRenderPartialTick(partialTick);
      this.jojo$renderPartialTick = frozen;
      return frozen;
   }

   @Inject(
      method = {"renderPlayerArm"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void jojo$renderFirstPersonTuskFingerGunPose(
      PoseStack poseStack,
      MultiBufferSource buffer,
      int combinedLight,
      float equippedProgress,
      float swingProgress,
      HumanoidArm side,
      CallbackInfo ci
   ) {
      if (side != HumanoidArm.RIGHT) {
         return;
      }
      float aim = TuskNativeArmState.getAimProgress(this.jojo$renderPartialTick);
      float recoil = TuskNativeArmState.getRecoilProgress(this.jojo$renderPartialTick);
      if (aim <= 0.001F && recoil <= 0.001F) {
         return;
      }
      Minecraft mc = Minecraft.getInstance();
      if (mc == null || mc.player == null) {
         return;
      }
      AbstractClientPlayer player = mc.player;
      EntityRenderer<? super AbstractClientPlayer> rawRenderer = mc.getEntityRenderDispatcher().getRenderer(player);
      if (!(rawRenderer instanceof PlayerRenderer playerRenderer)) {
         return;
      }

      float effSwing = swingProgress * (1.0F - aim * 0.78F);
      float effEquip = equippedProgress * (1.0F - aim * 0.85F);
      float f = 1.0F;
      float f1 = Mth.sqrt(effSwing);
      float f2 = -0.3F * Mth.sin(f1 * (float)Math.PI);
      float f3 = 0.4F * Mth.sin(f1 * ((float)Math.PI * 2.0F));
      float f4 = -0.4F * Mth.sin(effSwing * (float)Math.PI);

      float baseX = f * (f2 + 0.64000005F);
      float baseY = f3 - 0.6F + effEquip * -0.6F;
      float baseZ = f4 - 0.71999997F;

      // Pose sutil al apuntar sin acercar el brazo en Z ni torcer el antebrazo, con retroceso al disparar
      poseStack.translate(
         baseX - 0.09F * aim,
         baseY + 0.06F * aim + 0.014F * recoil,
         baseZ - 0.04F * aim + 0.08F * recoil
      );
      poseStack.mulPose(Axis.YP.rotationDegrees(Mth.lerp(aim, 45.0F, 38.0F)));
      float pitchKick = -3.5F * aim + 7.5F * recoil;
      if (Math.abs(pitchKick) > 0.01F) {
         poseStack.mulPose(Axis.XP.rotationDegrees(pitchKick));
      }
      float f5 = Mth.sin(effSwing * effSwing * (float)Math.PI);
      float f6 = Mth.sin(f1 * (float)Math.PI);
      poseStack.mulPose(Axis.YP.rotationDegrees(f * f6 * 70.0F));
      poseStack.mulPose(Axis.ZP.rotationDegrees(f * f5 * -20.0F));

      RenderSystem.setShaderTexture(0, player.getSkinTextureLocation());
      poseStack.translate(f * -1.0F, 3.6F, 3.5F);
      poseStack.mulPose(Axis.ZP.rotationDegrees(f * 120.0F));
      poseStack.mulPose(Axis.XP.rotationDegrees(200.0F));
      poseStack.mulPose(Axis.YP.rotationDegrees(f * -135.0F));
      poseStack.translate(f * 5.6F, 0.0F, 0.0F);

      playerRenderer.renderRightHand(poseStack, buffer, combinedLight, player);
      TuskHandAnimeVfx.renderFirstPersonArm(poseStack, buffer, side, this.jojo$renderPartialTick, combinedLight);
      ci.cancel();
   }

   @Inject(
      method = {"renderPlayerArm"},
      at = {@At("RETURN")}
   )
   private void jojo$renderFirstPersonTuskHandVfx(
      PoseStack poseStack,
      MultiBufferSource buffer,
      int combinedLight,
      float equippedProgress,
      float swingProgress,
      HumanoidArm side,
      CallbackInfo ci
   ) {
      TuskHandAnimeVfx.renderFirstPersonArm(poseStack, buffer, side, this.jojo$renderPartialTick, combinedLight);
   }
}
