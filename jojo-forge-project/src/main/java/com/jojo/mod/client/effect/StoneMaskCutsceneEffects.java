package com.jojo.mod.client.effect;

import com.jojo.mod.client.sequence.StoneMaskUseSequence;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.MultiBufferSource.BufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent.Stage;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus;
import org.joml.Matrix4f;

@EventBusSubscriber(
   modid = "jojo",
   bus = Bus.FORGE,
   value = {Dist.CLIENT}
)
public final class StoneMaskCutsceneEffects {
   private StoneMaskCutsceneEffects() {
   }

   @SubscribeEvent
   public static void onRenderLevelStage(RenderLevelStageEvent event) {
      if (event.getStage() == Stage.AFTER_ENTITIES) {
         Minecraft minecraft = Minecraft.getInstance();
         Player player = minecraft.player;
         if (minecraft.level != null
            && player != null
            && StoneMaskUseSequence.isActiveFor(player)
            && (StoneMaskUseSequence.shouldBodyEffect() || StoneMaskUseSequence.shouldFlash())) {
            float tick = (float)StoneMaskUseSequence.getTick() + event.getPartialTick();
            float bodyProgress = StoneMaskUseSequence.shouldBodyEffect() ? StoneMaskUseSequence.getBodyEffectProgress(event.getPartialTick()) : 0.0F;
            float flashBoost = StoneMaskUseSequence.shouldFlash() ? 1.0F : 0.0F;
            float intensity = Mth.clamp(0.45F + bodyProgress * 0.55F + flashBoost * 0.4F, 0.0F, 1.0F);
            Vec3 center = player.position().add(0.0, 0.035, 0.0);
            Camera camera = minecraft.gameRenderer.getMainCamera();
            PoseStack poseStack = event.getPoseStack();
            poseStack.pushPose();
            Vec3 cameraPosition = camera.getPosition();
            poseStack.translate(-cameraPosition.x, -cameraPosition.y, -cameraPosition.z);
            Matrix4f pose = poseStack.last().pose();
            BufferSource buffers = minecraft.renderBuffers().bufferSource();
            RenderType renderType = RenderType.lightning();
            VertexConsumer consumer = buffers.getBuffer(renderType);
            renderRipple(pose, consumer, center, tick, 0.0F, intensity, 1.0F, 0.02F, 0.04F);
            renderRipple(pose, consumer, center, tick, 0.52F, intensity * 0.72F, 0.16F, 0.82F, 1.0F);
            buffers.endBatch(renderType);
            poseStack.popPose();
         }
      }
   }

   private static void renderRipple(
      Matrix4f pose, VertexConsumer consumer, Vec3 center, float tick, float phase, float intensity, float red, float green, float blue
   ) {
      float progress = (tick * 0.045F + phase) % 1.0F;
      float radius = Mth.lerp(progress, 0.36F, 1.72F);
      float halfThickness = Mth.lerp(progress, 0.022F, 0.006F) * intensity;
      float alpha = (1.0F - progress) * 0.78F * intensity;
      int segments = 52;

      for (int i = 0; i < segments; i++) {
         float a0 = 6.2831855F * (float)i / (float)segments;
         float a1 = 6.2831855F * (float)(i + 1) / (float)segments;
         Vec3 outer0 = point(center, a0, radius + halfThickness);
         Vec3 outer1 = point(center, a1, radius + halfThickness);
         Vec3 inner1 = point(center, a1, Math.max(0.01F, radius - halfThickness));
         Vec3 inner0 = point(center, a0, Math.max(0.01F, radius - halfThickness));
         quadDoubleSided(pose, consumer, outer0, outer1, inner1, inner0, red, green, blue, alpha);
      }
   }

   private static Vec3 point(Vec3 center, float angle, float radius) {
      return center.add((double)(Mth.cos(angle) * radius), 0.0, (double)(Mth.sin(angle) * radius));
   }

   private static void quadDoubleSided(Matrix4f pose, VertexConsumer consumer, Vec3 a, Vec3 b, Vec3 c, Vec3 d, float red, float green, float blue, float alpha) {
      quad(pose, consumer, a, b, c, d, red, green, blue, alpha);
      quad(pose, consumer, d, c, b, a, red, green, blue, alpha);
   }

   private static void quad(Matrix4f pose, VertexConsumer consumer, Vec3 a, Vec3 b, Vec3 c, Vec3 d, float red, float green, float blue, float alpha) {
      vertex(pose, consumer, a, red, green, blue, alpha);
      vertex(pose, consumer, b, red, green, blue, alpha);
      vertex(pose, consumer, c, red, green, blue, alpha);
      vertex(pose, consumer, d, red, green, blue, alpha);
   }

   private static void vertex(Matrix4f pose, VertexConsumer consumer, Vec3 point, float red, float green, float blue, float alpha) {
      consumer.vertex(pose, (float)point.x, (float)point.y, (float)point.z).color(red, green, blue, alpha).endVertex();
   }
}
