package com.jojo.mod.client.screen;

import com.jojo.mod.client.sequence.StoneMaskUseSequence;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiEvent.Post;
import net.minecraftforge.client.event.RenderGuiOverlayEvent.Pre;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus;

@EventBusSubscriber(
   modid = "jojo",
   bus = Bus.FORGE,
   value = {Dist.CLIENT}
)
public final class StoneMaskScreenOverlay {
   private StoneMaskScreenOverlay() {
   }

   @SubscribeEvent
   public static void onRenderOverlayPre(Pre event) {
      if (StoneMaskUseSequence.shouldHideHud()) {
         ResourceLocation id = event.getOverlay().id();
         if (id.equals(VanillaGuiOverlay.HOTBAR.id())
            || id.equals(VanillaGuiOverlay.CROSSHAIR.id())
            || id.equals(VanillaGuiOverlay.PLAYER_HEALTH.id())
            || id.equals(VanillaGuiOverlay.ARMOR_LEVEL.id())
            || id.equals(VanillaGuiOverlay.FOOD_LEVEL.id())
            || id.equals(VanillaGuiOverlay.AIR_LEVEL.id())
            || id.equals(VanillaGuiOverlay.EXPERIENCE_BAR.id())
            || id.equals(VanillaGuiOverlay.JUMP_BAR.id())
            || id.equals(VanillaGuiOverlay.MOUNT_HEALTH.id())
            || id.equals(VanillaGuiOverlay.POTION_ICONS.id())
            || id.equals(VanillaGuiOverlay.ITEM_NAME.id())) {
            event.setCanceled(true);
         }
      }
   }

   @SubscribeEvent
   public static void onRenderGuiPost(Post event) {
      if (StoneMaskUseSequence.isActive()) {
         Minecraft minecraft = Minecraft.getInstance();
         int width = minecraft.getWindow().getGuiScaledWidth();
         int height = minecraft.getWindow().getGuiScaledHeight();
         float partialTick = minecraft.getFrameTime();
         float tick = (float)StoneMaskUseSequence.getTick() + partialTick;
         renderCinematicBars(event.getGuiGraphics(), width, height, tick);
         renderFlash(event.getGuiGraphics(), width, height);
         renderMaskRayEffect(event.getGuiGraphics(), width, height, tick);
      }
   }

   private static void renderCinematicBars(GuiGraphics graphics, int width, int height, float tick) {
      float intro = Mth.clamp(tick / 12.0F, 0.0F, 1.0F);
      float outro = 1.0F;
      if (StoneMaskUseSequence.getTick() >= 270) {
         outro = 1.0F - StoneMaskUseSequence.getRestoreProgress(0.0F);
      }

      float amount = intro * outro;
      int barHeight = (int)((float)height * 0.14F * amount);
      graphics.fill(0, 0, width, barHeight, -16777216);
      graphics.fill(0, height - barHeight, width, height, -16777216);
   }

   private static void renderFlash(GuiGraphics graphics, int width, int height) {
      if (StoneMaskUseSequence.shouldFlash()) {
         float p = StoneMaskUseSequence.getFlashProgress(0.0F);
         float alphaF = 1.0F - Math.abs(p - 0.5F) * 2.0F;
         alphaF = Mth.clamp(alphaF, 0.0F, 1.0F);
         int alpha = (int)(235.0F * alphaF);
         int color = alpha << 24 | 16777215;
         graphics.fill(0, 0, width, height, color);
      }
   }

   private static void renderMaskRayEffect(GuiGraphics graphics, int width, int height, float tick) {
      if (StoneMaskUseSequence.shouldBodyEffect() || StoneMaskUseSequence.shouldFlash()) {
         float bodyProgress = StoneMaskUseSequence.shouldBodyEffect() ? StoneMaskUseSequence.getBodyEffectProgress(0.0F) : 0.0F;
         float flashBoost = StoneMaskUseSequence.shouldFlash() ? 1.0F : 0.0F;
         float intensity = Mth.clamp(0.35F + bodyProgress * 0.85F + flashBoost, 0.0F, 1.0F);
         int centerX = width / 2;
         int centerY = (int)((float)height * 0.43F);
         renderRays(graphics, centerX, centerY, width, height, tick, intensity);
         renderCenterBloom(graphics, centerX, centerY, width, height, intensity);
         renderSparkles(graphics, centerX, centerY, width, height, tick, intensity);
      }
   }

   private static void renderRays(GuiGraphics graphics, int centerX, int centerY, int width, int height, float tick, float intensity) {
      PoseStack poseStack = graphics.pose();
      int rayCount = 18;
      int rayLength = Math.max(width, height);
      int rayHeight = Math.max(3, (int)((float)height * 0.018F));

      for (int i = 0; i < rayCount; i++) {
         float baseAngle = 360.0F / (float)rayCount * (float)i;
         float wave = Mth.sin(tick * 0.08F + (float)i * 1.7F) * 7.5F;
         float angle = baseAngle + wave;
         float alphaPulse = 0.55F + 0.45F * Mth.sin(tick * 0.11F + (float)i);
         int alpha = (int)(48.0F * intensity * alphaPulse);
         int color;
         if (i % 3 == 0) {
            color = alpha << 24 | 11073791;
         } else if (i % 3 == 1) {
            color = alpha << 24 | 8698111;
         } else {
            color = alpha << 24 | 14072063;
         }

         poseStack.pushPose();
         poseStack.translate((float)centerX, (float)centerY, 0.0F);
         poseStack.mulPose(Axis.ZP.rotationDegrees(angle));
         graphics.fill(0, -rayHeight / 2, rayLength, rayHeight / 2, color);
         poseStack.popPose();
      }
   }

   private static void renderCenterBloom(GuiGraphics graphics, int centerX, int centerY, int width, int height, float intensity) {
      int smallAlpha = (int)(170.0F * intensity);
      int midAlpha = (int)(92.0F * intensity);
      int largeAlpha = (int)(44.0F * intensity);
      int small = smallAlpha << 24 | 16777215;
      int mid = midAlpha << 24 | 12446719;
      int large = largeAlpha << 24 | 9795839;
      int s1 = (int)((float)height * 0.035F);
      int s2 = (int)((float)height * 0.075F);
      int s3 = (int)((float)height * 0.13F);
      graphics.fill(centerX - s3, centerY - s3, centerX + s3, centerY + s3, large);
      graphics.fill(centerX - s2, centerY - s2, centerX + s2, centerY + s2, mid);
      graphics.fill(centerX - s1, centerY - s1, centerX + s1, centerY + s1, small);
   }

   private static void renderSparkles(GuiGraphics graphics, int centerX, int centerY, int width, int height, float tick, float intensity) {
      int count = 26;

      for (int i = 0; i < count; i++) {
         float seed = (float)i * 37.19F;
         float angle = seed + tick * 0.35F;
         float radius = 35.0F + (float)(i % 9) * 24.0F + Mth.sin(tick * 0.07F + (float)i) * 12.0F;
         int x = centerX + (int)(Mth.cos(angle) * radius);
         int y = centerY + (int)(Mth.sin(angle * 0.81F) * radius * 0.62F);
         int size = 1 + i % 3;
         int alpha = (int)(110.0F * intensity * (0.5F + 0.5F * Mth.sin(tick * 0.2F + (float)i)));
         int color = alpha << 24 | 16777215;
         graphics.fill(x - size, y, x + size + 1, y + 1, color);
         graphics.fill(x, y - size, x + 1, y + size + 1, color);
      }
   }
}
