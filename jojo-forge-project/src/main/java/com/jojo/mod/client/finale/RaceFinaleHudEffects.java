package com.jojo.mod.client.finale;

import com.jojo.mod.client.cinematic.JojoCinematicHudRenderer;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiEvent.Post;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus;
import org.joml.Matrix4f;

/**
 * Efectos HUD sincronizados al milisegundo para la cinematica final (0:00 -> 1:50):
 * - Speedlines radiales blancas con parpadeo cada 2-3 ticks desde 1:00.
 * - Kanjis pixel-art PNG (gogogo.png / dododo.png) con jitter +-1px, pulso de escala y fade-in/out.
 * - Barras cinematograficas 2.35:1 y banner del 1er lugar sin fugas de estado OpenGL.
 */
@EventBusSubscriber(
   modid = "jojo",
   bus = Bus.FORGE,
   value = {Dist.CLIENT}
)
public final class RaceFinaleHudEffects {
   private static final ResourceLocation TEX_GOGOGO = new ResourceLocation("jojo", "textures/gui/sfx/gogogo.png");
   private static final ResourceLocation TEX_DODODO = new ResourceLocation("jojo", "textures/gui/sfx/dododo.png");

   private RaceFinaleHudEffects() {
   }

   @SubscribeEvent(
      priority = EventPriority.LOWEST
   )
   public static void onRenderGuiPost(Post event) {
      if (!RaceFinaleClientDirector.isActive()) {
         return;
      }
      Minecraft mc = Minecraft.getInstance();
      if (mc == null || mc.level == null) {
         return;
      }

      GuiGraphics graphics = event.getGuiGraphics();
      int width = mc.getWindow().getGuiScaledWidth();
      int height = mc.getWindow().getGuiScaledHeight();
      float t = RaceFinaleClientDirector.getAudioElapsedSeconds();

      try {
         // 1. Lineas de viento radiales (Speedlines) desde 2:50 exacto, parpadeando cada 2-3 ticks
         if (t >= 170.0F && t < 228.9F) {
            float speedAlpha = computeSpeedlinesIntensity(t);
            if (speedAlpha > 0.01F) {
               renderFlickeringRadialSpeedlines(graphics, width, height, t, speedAlpha);
            }
         }

         // 2. Kanjis pixel-art PNG (PROHIBIDO drawString Unicode) con jitter +-1px y pulso
         if (t >= 170.0F && t < 228.7F) {
            float kanjiAlpha = computeKanjiMasterAlpha(t);
            if (kanjiAlpha > 0.01F) {
               renderPixelArtKanjis(graphics, width, height, t, kanjiAlpha);
            }
         }

         // 3. Barras cinematograficas negras 2.35:1
         float barFactor = smoothStep(t / 0.65F) * (t > 227.0F ? (1.0F - smoothStep((t - 227.0F) / 2.0F)) : 1.0F);
         int barH = Math.round((float)height * 0.115F * barFactor);
         if (barH > 0) {
            graphics.pose().pushPose();
            graphics.pose().translate(0.0F, 0.0F, 500.0F);
            graphics.fill(0, 0, width, barH, 0xFF000000);
            graphics.fill(0, height - barH, width, height, 0xFF000000);
            graphics.pose().popPose();
         }

         // 4. Banner limpio del ganador (3:44 -> 3:48.4)
         if (t >= 224.0F && t < 228.4F) {
            float bannerAlpha = smoothStep((t - 224.0F) / 0.60F) * (1.0F - smoothStep((t - 227.40F) / 1.00F));
            if (bannerAlpha > 0.02F) {
               String winName = JojoCinematicHudRenderer
                  .winnerDisplayName(RaceFinaleClientDirector.getWinnerSlot(), RaceFinaleClientDirector.getWinnerName())
                  .toUpperCase();
               String banner = "★ 1° LUGAR — " + winName + " ★";
               int topAnchor = Math.max(barH + 10, 18);
               graphics.pose().pushPose();
               graphics.pose().translate(width * 0.5F, (float)topAnchor, 540.0F);
               graphics.pose().scale(1.25F, 1.25F, 1.0F);
               int bw = mc.font.width(banner);
               int bgA = Math.round(bannerAlpha * 195.0F) << 24;
               int goldA = (Math.round(bannerAlpha * 255.0F) << 24) | 0xFFE35A;
               graphics.fill(-bw / 2 - 12, -5, bw / 2 + 12, 13, bgA | 0x120B04);
               graphics.fill(-bw / 2 - 12, -5, bw / 2 + 12, -4, goldA);
               graphics.drawString(mc.font, banner, -bw / 2, 0, goldA, true);
               graphics.pose().popPose();
            }
         }
      } finally {
         RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
         RenderSystem.enableDepthTest();
         RenderSystem.disableBlend();
      }
   }

   private static float computeSpeedlinesIntensity(float t) {
      float enter = smoothStep((t - 170.0F) / 0.35F);
      float exit = t >= 227.0F ? (1.0F - smoothStep((t - 227.0F) / 1.9F)) : 1.0F;
      float base;
      if (t < 200.0F) {
         base = 0.68F;
      } else if (t < 224.0F) {
         base = 0.95F;
      } else {
         base = 0.55F;
      }
      return base * enter * exit;
   }

   private static float computeKanjiMasterAlpha(float t) {
      float enter = smoothStep((t - 170.0F) / 0.75F);
      float exit = t >= 227.0F ? (1.0F - smoothStep((t - 227.0F) / 1.7F)) : 1.0F;
      return enter * exit;
   }

   public static void renderFlickeringRadialSpeedlines(
      GuiGraphics graphics, int width, int height, float t, float intensity
   ) {
      if (intensity <= 0.01F) {
         return;
      }
      graphics.pose().pushPose();
      graphics.pose().translate(0.0F, 0.0F, 420.0F);
      Matrix4f pose = graphics.pose().last().pose();

      RenderSystem.enableBlend();
      RenderSystem.defaultBlendFunc();
      RenderSystem.disableDepthTest();
      RenderSystem.setShader(GameRenderer::getPositionColorShader);

      BufferBuilder buf = Tesselator.getInstance().getBuilder();
      boolean ended = false;
      buf.begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
      try {
         float cx = width * 0.5F;
         float cy = height * 0.5F;
         float outerR = (float)Math.hypot(width, height) * 0.64F;
         // Parpadeo rapido cada 2-3 ticks (a 20 tps: cada 0.10-0.15s)
         int flickerTick = (int)(t * 20.0F) / 2;
         int rayCount = 38;

         for (int i = 0; i < rayCount; i++) {
            int h0 = hashInt(flickerTick, i);
            // Oculta ~30% de rayos de manera pseudoaleatoria por cada bucket para parpadeo JoJo autentico
            if ((h0 & 7) < 2) {
               continue;
            }
            int h1 = hashInt(flickerTick + 19, i * 3 + 5);
            float angJitter = (((h0 >> 3) & 31) / 31.0F - 0.5F) * 0.085F;
            float ang = (float)(Math.PI * 2.0 * i / rayCount) + angJitter;

            float innerFrac = 0.52F + (((h1 >> 2) & 31) / 31.0F) * 0.24F;
            float innerR = outerR * innerFrac;
            float halfTip = (0.005F + (((h1 >> 7) & 15) / 15.0F) * 0.009F) * (0.85F + 0.30F * intensity);

            float x0 = cx + Mth.cos(ang) * innerR;
            float y0 = cy + Mth.sin(ang) * innerR;
            float x1 = cx + Mth.cos(ang - halfTip) * outerR;
            float y1 = cy + Mth.sin(ang - halfTip) * outerR;
            float x2 = cx + Mth.cos(ang + halfTip) * outerR;
            float y2 = cy + Mth.sin(ang + halfTip) * outerR;

            float edgeAlpha = intensity * (0.42F + (((h0 >> 8) & 15) / 15.0F) * 0.46F);
            buf.vertex(pose, x0, y0, 0.0F).color(1.0F, 1.0F, 1.0F, 0.0F).endVertex();
            buf.vertex(pose, x1, y1, 0.0F).color(1.0F, 1.0F, 1.0F, edgeAlpha).endVertex();
            buf.vertex(pose, x2, y2, 0.0F).color(0.95F, 0.99F, 1.0F, edgeAlpha).endVertex();
         }

         BufferUploader.drawWithShader(buf.end());
         ended = true;
      } finally {
         if (!ended && buf.building()) {
            buf.discard();
         }
         RenderSystem.enableDepthTest();
         RenderSystem.disableBlend();
         graphics.pose().popPose();
      }
   }

   private static void renderPixelArtKanjis(
      GuiGraphics graphics, int width, int height, float t, float masterAlpha
   ) {
      RenderSystem.enableBlend();
      RenderSystem.defaultBlendFunc();
      RenderSystem.disableDepthTest();

      int tickBucket = (int)(t * 20.0F);
      float beatPop = 1.0F;
      if (Math.abs(t - 170.0F) < 0.30F || Math.abs(t - 196.0F) < 0.25F || Math.abs(t - 198.2F) < 0.25F || Math.abs(t - 200.0F) < 0.35F) {
         beatPop = 1.18F;
      }

      float topSafe = height * 0.14F;
      float botSafe = height * 0.86F;
      float bandH = Math.max(40.0F, botSafe - topSafe);

      for (int i = 0; i < 8; i++) {
         boolean isLeft = i < 4;
         int sideIdx = isLeft ? i : (i - 4);
         float xFrac = isLeft ? (0.095F + (sideIdx % 2) * 0.055F) : (0.905F - (sideIdx % 2) * 0.055F);

         float cycle = (t * 0.36F + i * 0.19F) % 1.0F;
         float baseY = botSafe - (sideIdx * 0.19F + cycle * 0.38F) * bandH;
         if (baseY < topSafe) {
            baseY += bandH * 0.80F;
         }
         float baseX = width * xFrac;

         // Jitter discreto +-1px estilo animacion JoJo
         int jx = (Math.floorMod(hashInt(tickBucket, i * 17 + 3), 3)) - 1;
         int jy = (Math.floorMod(hashInt(tickBucket, i * 31 + 9), 3)) - 1;

         float pulse = (0.90F + 0.16F * Mth.sin(t * 9.0F + i * 1.3F)) * beatPop;
         float scale = (0.72F + (i % 3) * 0.14F) * pulse;
         float itemAlpha = masterAlpha * Mth.sin(cycle * (float)Math.PI);
         if (itemAlpha <= 0.02F) {
            continue;
         }

         ResourceLocation tex = (i % 2 == 0) ? TEX_GOGOGO : TEX_DODODO;
         RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, Mth.clamp(itemAlpha, 0.0F, 1.0F));
         graphics.pose().pushPose();
         graphics.pose().translate(baseX + jx, baseY + jy, 460.0F);
         graphics.pose().scale(scale, scale, 1.0F);
         graphics.blit(tex, -16, -16, 0.0F, 0.0F, 32, 32, 32, 32);
         graphics.pose().popPose();
      }

      RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
      RenderSystem.enableDepthTest();
      RenderSystem.disableBlend();
   }

   private static int hashInt(int a, int b) {
      int h = a * 0x27D4EB2D ^ b * 0x165667B1;
      h ^= h >>> 15;
      h *= 0x85EBCA6B;
      h ^= h >>> 13;
      return h;
   }

   private static float smoothStep(float v) {
      float t = Mth.clamp(v, 0.0F, 1.0F);
      return t * t * (3.0F - 2.0F * t);
   }
}
