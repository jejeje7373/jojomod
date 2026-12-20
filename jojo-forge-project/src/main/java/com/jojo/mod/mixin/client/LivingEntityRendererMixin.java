package com.jojo.mod.mixin.client;

import com.jojo.mod.client.animation.CinematicEntityPose;
import com.jojo.mod.client.animation.SpinMountedRiderModelPose;
import com.jojo.mod.client.animation.TuskAct1AimingArmPose;
import com.jojo.mod.client.animation.TuskAct1PalmAnchor;
import com.jojo.mod.client.animation.TuskAct4VHitIntroPose;
import com.jojo.mod.client.animation.TuskGlideClientState;
import com.jojo.mod.client.animation.TuskHerbalTeaPose;
import com.jojo.mod.client.animation.TuskWormholeClientState;
import com.jojo.mod.client.camera.RoadRollerFaceAnchor;
import com.jojo.mod.client.effect.SpinRightArmVfxRenderer;
import com.jojo.mod.client.effect.TuskAct4VHitClientState;
import com.jojo.mod.client.effect.VampireFrozenClientEffects;
import com.jojo.mod.client.renderer.TuskWormholeClippingVertexConsumer;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({LivingEntityRenderer.class})
public abstract class LivingEntityRendererMixin<T extends LivingEntity, M extends EntityModel<T>> {
   @Unique
   private SpinMountedRiderModelPose.Snapshot jojo$mountedRiderPoseSnapshot;
   @Unique
   private TuskHerbalTeaPose.Snapshot jojo$herbalTeaPoseSnapshot;
   @Unique
   private TuskAct4VHitIntroPose.Snapshot jojo$act4VHitIntroPoseSnapshot;
   @Unique
   private CinematicEntityPose.Snapshot jojo$cinematicPoseSnapshot;
   @Unique
   private Matrix4f jojo$entityWorldPose;
   @Unique
   private Vec3 jojo$renderedEntityWorldPosition;
   private static final float FREEZER_BODY_RED = 0.86F;
   private static final float FREEZER_BODY_GREEN = 0.98F;
   private static final float FREEZER_BODY_BLUE = 1.0F;

   @Shadow
   protected abstract RenderType getRenderType(T var1, boolean var2, boolean var3, boolean var4);

   @Shadow
   protected abstract void setupRotations(T var1, PoseStack var2, float var3, float var4, float var5);

   @Inject(
      method = {"render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V"},
      at = {@At("HEAD")}
   )
   private void jojo$captureEntityWorldPose(
      T entity, float entityYaw, float partialTick, PoseStack poseStack, MultiBufferSource bufferSource, int packedLight, CallbackInfo callbackInfo
   ) {
      this.jojo$entityWorldPose = new Matrix4f(poseStack.last().pose());
      this.jojo$renderedEntityWorldPosition = entity.getPosition(partialTick);
   }

   @Redirect(
      method = {"render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/client/renderer/entity/LivingEntityRenderer;setupRotations(Lnet/minecraft/world/entity/LivingEntity;Lcom/mojang/blaze3d/vertex/PoseStack;FFF)V"
      )
   )
   private void jojo$useHorseLockedMountedRoot(
      LivingEntityRenderer<T, M> renderer, T entity, PoseStack poseStack, float ageInTicks, float vanillaRootYaw, float partialTicks
   ) {
      float rootYaw = SpinMountedRiderModelPose.resolveRenderedRootYaw(entity, partialTicks, vanillaRootYaw);
      rootYaw = TuskGlideClientState.resolveRenderedRootYaw(entity, rootYaw);
      rootYaw = TuskWormholeClientState.resolveRenderedRootYaw(entity, rootYaw);
      rootYaw = TuskAct4VHitIntroPose.resolveRenderedRootYaw(entity, partialTicks, rootYaw);
      TuskWormholeClientState.applyRootOrientation(entity, poseStack);
      this.setupRotations(entity, poseStack, ageInTicks, rootYaw, partialTicks);
      TuskGlideClientState.applyRootPitch(entity, poseStack);
   }

   @Redirect(
      method = {"render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/client/renderer/entity/LivingEntityRenderer;getRenderType(Lnet/minecraft/world/entity/LivingEntity;ZZZ)Lnet/minecraft/client/renderer/RenderType;"
      )
   )
   private RenderType jojo$useFrozenBodyTexture(LivingEntityRenderer<T, M> renderer, T entity, boolean bodyVisible, boolean translucent, boolean glowing) {
      VampireFrozenClientEffects.markRendererMixinActive();
      return VampireFrozenClientEffects.isFrozen(entity.getId())
         ? RenderType.entityCutoutNoCull(VampireFrozenClientEffects.BODY_TINT_TEXTURE)
         : this.getRenderType(entity, bodyVisible, translucent, glowing);
   }

   @Redirect(
      method = {"render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/client/model/EntityModel;renderToBuffer(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;IIFFFF)V"
      )
   )
   private void jojo$renderFrozenBodyTint(
      EntityModel<T> model,
      PoseStack poseStack,
      VertexConsumer consumer,
      int packedLight,
      int packedOverlay,
      float red,
      float green,
      float blue,
      float alpha,
      T entity,
      float entityYaw,
      float partialTick,
      PoseStack renderPoseStack,
      MultiBufferSource bufferSource,
      int originalPackedLight
   ) {
      VampireFrozenClientEffects.markRendererMixinActive();
      if (this.jojo$mountedRiderPoseSnapshot == null) {
         this.jojo$mountedRiderPoseSnapshot = SpinMountedRiderModelPose.apply(entity, model, partialTick);
      }

      if (this.jojo$herbalTeaPoseSnapshot == null) {
         this.jojo$herbalTeaPoseSnapshot = TuskHerbalTeaPose.apply(entity, model, partialTick);
      }

      if (this.jojo$act4VHitIntroPoseSnapshot == null) {
         this.jojo$act4VHitIntroPoseSnapshot = TuskAct4VHitIntroPose.apply(entity, model, partialTick);
      }

      TuskAct1AimingArmPose.Snapshot aimingArmPose = TuskAct1AimingArmPose.apply(entity, model);
      if (this.jojo$cinematicPoseSnapshot == null) {
         this.jojo$cinematicPoseSnapshot = CinematicEntityPose.apply(entity, model, partialTick);
      }
      TuskAct1PalmAnchor.capture(entity, model, poseStack, partialTick, this.jojo$entityWorldPose, this.jojo$renderedEntityWorldPosition);
      RoadRollerFaceAnchor.capture(entity, model, poseStack, partialTick, this.jojo$entityWorldPose, this.jojo$renderedEntityWorldPosition);
      VertexConsumer bodyConsumer = this.jojo$entryClippingConsumer(entity, model, poseStack, consumer, partialTick);

      try {
         int effectiveLight = TuskAct4VHitClientState.shouldBoostCutsceneActorLight(entity)
            ? (TuskAct4VHitClientState.getEnemyIntroPose(entity, partialTick) != null
               ? LightTexture.pack(15, 15)
               : LightTexture.pack(Math.max(LightTexture.block(packedLight), 13), Math.max(LightTexture.sky(packedLight), 11)))
            : (CinematicEntityPose.shouldBoostLight(entity)
               ? LightTexture.pack(Math.max(LightTexture.block(packedLight), 12), Math.max(LightTexture.sky(packedLight), 12))
               : packedLight);
         if (!VampireFrozenClientEffects.isFrozen(entity.getId())) {
            model.renderToBuffer(poseStack, bodyConsumer, effectiveLight, packedOverlay, red, green, blue, alpha);
            return;
         }

         model.renderToBuffer(poseStack, bodyConsumer, effectiveLight, packedOverlay, 0.86F, 0.98F, 1.0F, 1.0F);
      } finally {
         aimingArmPose.restore();
      }
   }

   @Unique
   private VertexConsumer jojo$entryClippingConsumer(LivingEntity entity, EntityModel<?> model, PoseStack poseStack, VertexConsumer consumer, float partialTick) {
      if (entity instanceof AbstractClientPlayer player && model instanceof PlayerModel<?> playerModel) {
         HumanoidArm hand = TuskWormholeClientState.getAct3HandWormholeArm(player);
         if (hand != null) {
            SpinRightArmVfxRenderer.ArmMidpointAnchor midpoint = SpinRightArmVfxRenderer.captureArmMidpoint(
               poseStack, playerModel, player, hand, "slim".equals(player.getModelName()), partialTick
            );
            if (midpoint != null) {
               return new TuskWormholeClippingVertexConsumer(consumer, midpoint.renderPosition(), midpoint.renderNormal(), 0.205);
            }
         }
      }

      TuskWormholeClientState.BodyClipPlane clipPlane = TuskWormholeClientState.getBodyClipPlane(entity, partialTick);
      if (clipPlane != null && this.jojo$entityWorldPose != null && this.jojo$renderedEntityWorldPosition != null) {
         Vec3 relativeSurfacePosition = clipPlane.surfacePosition().subtract(this.jojo$renderedEntityWorldPosition);
         Vector3f transformedSurfacePosition = new Vector3f(
            (float)relativeSurfacePosition.x, (float)relativeSurfacePosition.y, (float)relativeSurfacePosition.z
         );
         this.jojo$entityWorldPose.transformPosition(transformedSurfacePosition);
         Vector3f transformedSurfaceNormal = new Vector3f(
            (float)clipPlane.surfaceNormal().x, (float)clipPlane.surfaceNormal().y, (float)clipPlane.surfaceNormal().z
         );
         new Matrix3f(this.jojo$entityWorldPose).invert().transpose().transform(transformedSurfaceNormal);
         transformedSurfaceNormal.normalize();
         return new TuskWormholeClippingVertexConsumer(
            consumer,
            new Vec3((double)transformedSurfacePosition.x, (double)transformedSurfacePosition.y, (double)transformedSurfacePosition.z),
            new Vec3((double)transformedSurfaceNormal.x, (double)transformedSurfaceNormal.y, (double)transformedSurfaceNormal.z),
            clipPlane.clipRadius()
         );
      } else {
         return consumer;
      }
   }

   @Inject(
      method = {"render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V"},
      at = {@At("RETURN")}
   )
   private void jojo$restoreMountedRiderPose(
      T entity, float entityYaw, float partialTick, PoseStack poseStack, MultiBufferSource bufferSource, int packedLight, CallbackInfo callbackInfo
   ) {
      if (this.jojo$cinematicPoseSnapshot != null) {
         this.jojo$cinematicPoseSnapshot.restore();
         this.jojo$cinematicPoseSnapshot = null;
      }

      if (this.jojo$act4VHitIntroPoseSnapshot != null) {
         this.jojo$act4VHitIntroPoseSnapshot.restore();
         this.jojo$act4VHitIntroPoseSnapshot = null;
      }

      if (this.jojo$herbalTeaPoseSnapshot != null) {
         this.jojo$herbalTeaPoseSnapshot.restore();
         this.jojo$herbalTeaPoseSnapshot = null;
      }

      if (this.jojo$mountedRiderPoseSnapshot != null) {
         this.jojo$mountedRiderPoseSnapshot.restore();
         this.jojo$mountedRiderPoseSnapshot = null;
      }

      this.jojo$entityWorldPose = null;
      this.jojo$renderedEntityWorldPosition = null;
   }
}
