package com.blockclover.client.ui;

import com.blockclover.client.render.CloverPipelineHealth;
import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuSampler;
import com.mojang.blaze3d.textures.GpuTextureView;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.state.gui.BlitRenderState;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.resources.Identifier;
import org.joml.Matrix3x2f;
import org.joml.Matrix4fc;
import org.joml.Vector4f;
import org.jspecify.annotations.Nullable;

public final class CloverSafeBars {
   public static final double DEFAULT_FOV_DEGREES = 70.0;
   private static final float MIN_PROJECTION_SCALE = 1.0E-4F;
   private static final float MIN_CLIP_W = 0.05F;
   private static final int ENEMY_MARGIN = 6;
   private static final int ENEMY_TOP = 11;
   private static final int ENEMY_PLATE_H = 13;

   private CloverSafeBars() {
   }

   public static boolean isUsableProjection(@Nullable Matrix4fc matrix) {
      if (matrix == null) {
         return false;
      } else {
         float m00 = matrix.m00();
         float m11 = matrix.m11();
         return Float.isFinite(m00) && Float.isFinite(m11) && Math.abs(m00) >= 1.0E-4F && Math.abs(m11) >= 1.0E-4F;
      }
   }

   @Nullable
   public static Matrix4fc resolveProjection(@Nullable Matrix4fc primary, @Nullable Matrix4fc fallback) {
      if (isUsableProjection(primary)) {
         return primary;
      } else {
         return isUsableProjection(fallback) ? fallback : null;
      }
   }

   public static double fovDegrees(@Nullable Matrix4fc projection) {
      if (!isUsableProjection(projection)) {
         return 70.0;
      } else {
         double fov = Math.toDegrees(2.0 * Math.atan(1.0 / Math.abs(projection.m11())));
         return Double.isFinite(fov) ? Math.clamp(fov, 1.0, 175.0) : 70.0;
      }
   }

   @Nullable
   public static CloverSafeBars.Projected project(double dx, double dy, double dz, Matrix4fc viewProj, int width, int height) {
      if (width > 0 && height > 0) {
         Vector4f v = new Vector4f((float)dx, (float)dy, (float)dz, 1.0F).mul(viewProj);
         if (Float.isFinite(v.w) && !(v.w <= 0.05F) && Float.isFinite(v.x) && Float.isFinite(v.y)) {
            float ndcX = v.x / v.w;
            float ndcY = v.y / v.w;
            if (Float.isFinite(ndcX) && Float.isFinite(ndcY)) {
               int x = (int)Math.round((ndcX * 0.5 + 0.5) * width);
               int y = (int)Math.round((0.5 - ndcY * 0.5) * height);
               return new CloverSafeBars.Projected(x, y, v.w, ndcX, ndcY);
            } else {
               return null;
            }
         } else {
            return null;
         }
      } else {
         return null;
      }
   }

   public static int clampTopFootY(int footY, int anchorYTexels, int texel, int bodyBottomY, int windowHeight) {
      int safeTexel = Math.max(1, texel);
      int minFootY = (anchorYTexels + 2) * safeTexel;
      return footY < minFootY && bodyBottomY > 0 && bodyBottomY < windowHeight + 64 * safeTexel ? minFootY : footY;
   }

   public static boolean intersectsViewport(int x, int y, int w, int h, int viewportWidth, int viewportHeight) {
      return w > 0 && h > 0 && viewportWidth > 0 && viewportHeight > 0 && x + w > 0 && x < viewportWidth && y + h > 0 && y < viewportHeight;
   }

   public static int packArgb(int rgb, double alpha) {
      int a = (int)Math.clamp(Math.round(alpha * 255.0), 0L, 255L);
      return a << 24 | rgb & 16777215;
   }

   public static int scaleAlpha(int argb, double cover) {
      int a = (int)Math.clamp(Math.round((argb >>> 24 & 0xFF) * cover), 0L, 255L);
      return a << 24 | argb & 16777215;
   }

   public static boolean beginRealPixels(GuiGraphicsExtractor gui, Window window) {
      if (window.getWidth() > 0 && window.getHeight() > 0) {
         float invScale = 1.0F / Math.max(1, window.getGuiScale());
         gui.pose().pushMatrix();
         gui.pose().scale(invScale, invScale);
         return true;
      } else {
         return false;
      }
   }

   public static void endRealPixels(GuiGraphicsExtractor gui) {
      gui.pose().popMatrix();
   }

   public static boolean blit(
      GuiGraphicsExtractor gui, @Nullable Identifier textureId, int x, int y, int width, int height, int rgb, double alpha, boolean smooth
   ) {
      if (textureId != null && width > 0 && height > 0 && !(alpha <= 0.0) && !CloverPipelineHealth.preferSolidBars()) {
         int argb = packArgb(rgb, alpha);
         if (argb >>> 24 == 0) {
            return true;
         } else {
            try {
               AbstractTexture texture = Minecraft.getInstance().getTextureManager().getTexture(textureId);
               GpuTextureView view = texture == null ? null : texture.getTextureView();
               if (view != null && !view.isClosed()) {
                  GpuSampler sampler = RenderSystem.getSamplerCache().getClampToEdge(smooth ? FilterMode.LINEAR : FilterMode.NEAREST);
                  gui.submitGuiElementRenderState(
                     new BlitRenderState(
                        RenderPipelines.GUI_TEXTURED,
                        TextureSetup.singleTexture(view, sampler),
                        new Matrix3x2f(gui.pose()),
                        x,
                        y,
                        x + width,
                        y + height,
                        0.0F,
                        1.0F,
                        0.0F,
                        1.0F,
                        argb,
                        gui.peekScissorStack()
                     )
                  );
                  return true;
               } else {
                  return false;
               }
            } catch (RuntimeException var14) {
               CloverPipelineHealth.markTexturePathFailed("GUI_TEXTURED blit (" + textureId + ")", var14);
               return false;
            }
         }
      } else {
         return false;
      }
   }

   public static void drawFramedBar(
      GuiGraphicsExtractor gui,
      int x,
      int y,
      int innerLen,
      int innerHeight,
      int unit,
      double fillShare,
      double chipShare,
      double healFromShare,
      boolean healing,
      int rimArgb,
      int trackArgb,
      int trailArgb,
      int fillLightArgb,
      int fillBodyArgb,
      int fillShadeArgb,
      int healArgb,
      int frontArgb
   ) {
      int u = Math.max(1, unit);
      int len = Math.max(1, innerLen);
      int ih = Math.max(1, innerHeight);
      int fillPx = (int)Math.clamp(Math.round(len * fillShare), 0L, (long)len);
      int chipPx = Math.clamp(Math.round(len * chipShare), fillPx, len);
      int healFromPx = (int)Math.clamp(Math.round(len * healFromShare), 0L, (long)fillPx);
      fillRect(gui, x + u, y, len * u, u, rimArgb);
      fillRect(gui, x + u, y + (ih + 1) * u, len * u, u, rimArgb);
      fillRect(gui, x, y + u, u, ih * u, rimArgb);
      fillRect(gui, x + (len + 1) * u, y + u, u, ih * u, rimArgb);
      int ix = x + u;
      int iy = y + u;
      fillRect(gui, ix, iy, len * u, ih * u, trackArgb);
      if (chipPx > fillPx) {
         fillRect(gui, ix + fillPx * u, iy, (chipPx - fillPx) * u, ih * u, trailArgb);
      }

      if (fillPx > 0) {
         if (ih >= 3) {
            fillRect(gui, ix, iy, fillPx * u, u, fillLightArgb);
            fillRect(gui, ix, iy + u, fillPx * u, (ih - 2) * u, fillBodyArgb);
            fillRect(gui, ix, iy + (ih - 1) * u, fillPx * u, u, fillShadeArgb);
         } else {
            fillRect(gui, ix, iy, fillPx * u, ih * u, fillBodyArgb);
         }

         if (healing && fillPx > healFromPx) {
            fillRect(gui, ix + healFromPx * u, iy, (fillPx - healFromPx) * u, ih * u, healArgb);
         }

         if (fillPx < len && frontArgb >>> 24 != 0) {
            fillRect(gui, ix + (fillPx - 1) * u, iy, u, ih * u, frontArgb);
         }
      }
   }

   public static void drawEnemyFallback(
      GuiGraphicsExtractor gui,
      Font font,
      int x,
      int y,
      int t,
      int plateW,
      int len,
      int level,
      String name,
      boolean showName,
      boolean elite,
      double fill,
      double chip,
      double healFrom,
      boolean healing,
      double flash,
      boolean stunned,
      boolean armoured,
      double phaseAt,
      double spar,
      float poise,
      double cover,
      double now
   ) {
      if (!(cover <= 0.0) && t > 0) {
         int px0 = x + 6 * t;
         int py0 = y + 17 * t;
         int bx = px0 + plateW * t;
         int by = py0 + 2 * t;
         int rimRgb = stunned ? (((int)Math.floor(now * 8.0) & 1) == 0 ? 16774364 : 15785632) : (armoured ? 12172728 : (elite ? 13939816 : 14695713));
         int ink = packArgb(1314829, cover);
         int rim = packArgb(rimRgb, cover);
         int studFill = packArgb(3868690, cover);
         int track = packArgb(1837325, cover);
         int trail = packArgb(16773330, cover);
         int fillLight = packArgb(flash > 0.25 ? 16774364 : 16748640, cover);
         int fillBody = packArgb(flash > 0.25 ? 16774364 : 14695713, cover);
         int fillShade = packArgb(9179674, cover);
         int healCol = packArgb(4764234, cover);
         int frontCol = packArgb(16764037, cover);
         fillRect(gui, px0 - t, py0 - t, (plateW + 2) * t, 15 * t, ink);
         fillRect(gui, px0, py0, plateW * t, 13 * t, rim);
         fillRect(gui, px0 + t, py0 + t, Math.max(1, plateW - 2) * t, 11 * t, studFill);
         fillRect(gui, bx - t, by - t, (len + 4) * t, 9 * t, ink);
         drawFramedBar(gui, bx, by, len, 5, t, fill, chip, healFrom, healing, rim, track, trail, fillLight, fillBody, fillShade, healCol, frontCol);
         if (phaseAt > 0.0) {
            int nx = bx + (1 + (int)Math.round(len * phaseAt)) * t;
            fillRect(gui, nx, by, t, 7 * t, packArgb(15785632, cover));
         }

         if (spar > 0.0) {
            int nx = bx + (1 + (int)Math.round(len * spar)) * t;
            fillRect(gui, nx, by + t, t, 5 * t, packArgb(16774364, cover));
         }

         if (poise >= 0.0F) {
            int pLen = (int)Math.clamp((long)Math.round(len * poise), 0L, (long)len);
            fillRect(gui, bx + t, by + 8 * t, len * t, 2 * t, packArgb(3868690, cover));
            fillRect(gui, bx + t, by + 8 * t, pLen * t, 2 * t, packArgb(stunned ? 15766876 : 14922561, cover));
         }

         String lvText = String.valueOf(level);
         int lvColor = packArgb(16764037, cover);
         if (lvColor >>> 24 >= 8) {
            float scale = Math.max(0.5F, t * 0.85F);
            int tw = font.width(lvText);
            gui.pose().pushMatrix();
            gui.pose().translate(px0 + plateW * t * 0.5F - tw * scale * 0.5F, py0 + 13 * t * 0.5F - 9.0F * scale * 0.5F);
            gui.pose().scale(scale, scale);
            gui.text(font, lvText, 0, 0, lvColor, false);
            gui.pose().popMatrix();
         }

         if (showName && !name.isEmpty()) {
            String upper = name.toUpperCase(Locale.ROOT);
            int textColor = packArgb(elite ? 15785632 : 15525068, cover);
            if (textColor >>> 24 >= 8) {
               float scale = Math.max(0.5F, t * 0.85F);
               int tw = (int)Math.ceil(font.width(upper) * scale);
               int bh = Math.max(8 * t, (int)Math.ceil((9 + 2) * scale));
               int ny = by - bh - t;
               fillRect(gui, bx + t, ny, tw + 4 * t, bh, packArgb(2361100, cover));
               fillRect(gui, bx + t, ny, tw + 4 * t, t, packArgb(elite ? 11110981 : 14695713, cover));
               gui.pose().pushMatrix();
               gui.pose().translate(bx + 3 * t, ny + 2 * t);
               gui.pose().scale(scale, scale);
               gui.text(font, upper, 0, 0, textColor, false);
               gui.pose().popMatrix();
            }
         }
      }
   }

   private static void fillRect(GuiGraphicsExtractor gui, int x, int y, int w, int h, int argb) {
      if (w > 0 && h > 0 && argb >>> 24 != 0) {
         gui.fill(x, y, x + w, y + h, argb);
      }
   }

   public record Projected(int x, int y, float depth, float ndcX, float ndcY) {
   }
}
