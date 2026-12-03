package com.jojo.mod.client.renderer;

import com.jojo.mod.client.sequence.StoneMaskUseSequence;
import com.jojo.mod.item.StoneMaskItem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource.BufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent.Stage;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus;

@EventBusSubscriber(
   modid = "jojo",
   bus = Bus.FORGE,
   value = {Dist.CLIENT}
)
public final class StoneMaskFallingMaskRenderer {
   private StoneMaskFallingMaskRenderer() {
   }

   @SubscribeEvent
   public static void onRenderLevelStage(RenderLevelStageEvent event) {
      if (event.getStage() == Stage.AFTER_ENTITIES) {
         Minecraft minecraft = Minecraft.getInstance();
         if (minecraft.level != null && minecraft.player != null) {
            Player player = minecraft.player;
            ItemStack stack = player.getMainHandItem();
            if (stack.getItem() instanceof StoneMaskItem) {
               if (StoneMaskUseSequence.shouldRenderFallingMask()) {
                  float partialTick = event.getPartialTick();
                  float fallProgress = StoneMaskUseSequence.getGroundCameraProgress(partialTick);
                  renderFallingMask(event, player, stack, fallProgress);
               }
            }
         }
      }
   }

   private static void renderFallingMask(RenderLevelStageEvent event, Player player, ItemStack stack, float fallProgress) {
      Minecraft minecraft = Minecraft.getInstance();
      float yawRad = StoneMaskUseSequence.getLockedYRot() * 0.017453292F;
      Vec3 forward = new Vec3((double)(-Mth.sin(yawRad)), 0.0, (double)Mth.cos(yawRad)).normalize();
      Vec3 right = new Vec3((double)Mth.cos(yawRad), 0.0, (double)Mth.sin(yawRad)).normalize();
      Vec3 feet = player.position();
      float p = Mth.clamp(fallProgress, 0.0F, 1.0F);
      float dropEnd = 0.72F;
      float dropProgress = Mth.clamp(p / dropEnd, 0.0F, 1.0F);
      float dropCurve = dropProgress * dropProgress;
      float settleProgress = Mth.clamp((p - dropEnd) / (1.0F - dropEnd), 0.0F, 1.0F);
      float settleEase = smoothStep(settleProgress);
      double startY = feet.y + 1.45;
      double groundY = feet.y + 0.18;
      double y = Mth.lerp((double)dropCurve, startY, groundY);
      if (p > dropEnd) {
         double bounce = Math.sin((double)settleProgress * 3.141592653589793 * 2.6) * 0.135 * (1.0 - (double)settleProgress);
         y = groundY + Math.max(0.0, bounce);
      }

      Vec3 startPos = feet.add(forward.scale(0.54)).add(right.scale(0.05));
      Vec3 endPos = feet.add(forward.scale(0.82)).add(right.scale(-0.06));
      float driftProgress = smoothStep(Mth.clamp(p / 0.86F, 0.0F, 1.0F));
      float age = (float)(StoneMaskUseSequence.getTick() - 230) + event.getPartialTick();
      double airSway = (double)Mth.sin(age * 0.3F) * 0.028 * (1.0 - (double)p);
      Vec3 maskWorldPos = lerp(startPos, endPos, driftProgress).add(right.scale(airSway));
      maskWorldPos = new Vec3(maskWorldPos.x, y, maskWorldPos.z);
      Camera camera = event.getCamera();
      Vec3 cameraPos = camera.getPosition();
      PoseStack poseStack = event.getPoseStack();
      poseStack.pushPose();
      poseStack.translate(maskWorldPos.x - cameraPos.x, maskWorldPos.y - cameraPos.y, maskWorldPos.z - cameraPos.z);
      float impactAge = 40.0F * dropEnd;
      float postImpactAge = Math.max(0.0F, age - impactAge);
      float airborneSpin = age * 17.5F;
      float impactSpin = impactAge * 17.5F;
      float settledSpin = p <= dropEnd ? airborneSpin : impactSpin + postImpactAge * Mth.lerp(settleEase, 7.5F, 1.2F);
      float roll = Mth.lerp(settleEase, 74.0F + age * 3.0F, 95.0F);
      float pitch = Mth.lerp(settleEase, age * 12.0F, -16.0F);
      float impactRock = Mth.sin(settleProgress * 3.1415927F * 3.5F) * 8.0F * (1.0F - settleProgress);
      poseStack.mulPose(Axis.YP.rotationDegrees(-StoneMaskUseSequence.getLockedYRot() + 180.0F));
      poseStack.mulPose(Axis.XP.rotationDegrees(roll + impactRock));
      poseStack.mulPose(Axis.YP.rotationDegrees(pitch));
      poseStack.mulPose(Axis.ZP.rotationDegrees(settledSpin));
      poseStack.scale(0.7F, 0.7F, 0.7F);
      BufferSource bufferSource = minecraft.renderBuffers().bufferSource();
      int packedLight = getPackedLight(player, maskWorldPos);
      minecraft.getItemRenderer()
         .renderStatic(stack, ItemDisplayContext.FIXED, packedLight, OverlayTexture.NO_OVERLAY, poseStack, bufferSource, player.level(), player.getId());
      bufferSource.endBatch();
      poseStack.popPose();
   }

   private static int getPackedLight(Player player, Vec3 pos) {
      BlockPos blockPos = BlockPos.containing(pos);
      int blockLight = player.level().getBrightness(LightLayer.BLOCK, blockPos);
      int skyLight = player.level().getBrightness(LightLayer.SKY, blockPos);
      return LightTexture.pack(Mth.clamp(blockLight + 3, 0, 15), skyLight);
   }

   private static Vec3 lerp(Vec3 from, Vec3 to, float progress) {
      float p = Mth.clamp(progress, 0.0F, 1.0F);
      return new Vec3(
         Mth.lerp((double)p, from.x, to.x),
         Mth.lerp((double)p, from.y, to.y),
         Mth.lerp((double)p, from.z, to.z)
      );
   }

   private static float smoothStep(float value) {
      float v = Mth.clamp(value, 0.0F, 1.0F);
      return v * v * (3.0F - 2.0F * v);
   }
}
