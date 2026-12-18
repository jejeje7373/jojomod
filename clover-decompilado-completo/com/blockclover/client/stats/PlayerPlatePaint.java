package com.blockclover.client.stats;

import net.minecraft.client.gui.GuiGraphicsExtractor;

public final class PlayerPlatePaint {
   private PlayerPlatePaint() {
   }

   public static void draw(GuiGraphicsExtractor gui, int x, int y, PlayerPlateRules.View v, boolean party) {
      emit(x, y, v, party, gui::fill);
   }

   public static void emit(int x, int y, PlayerPlateRules.View v, boolean party, PlayerPlatePaint.FillSink sink) {
      int alpha = (int)Math.round(Math.clamp(v.cover(), 0.0, 1.0) * 255.0);
      if (alpha > 0) {
         PlayerPlateRules.Config cfg = PlayerPlateRules.config();
         PlayerPlateRules.Size s = cfg.size();
         PlayerPlateRules.Colours c = cfg.colours();
         int n = s.innerWidth();
         int ih = s.innerHeight();
         PlayerPlateRules.Rim rim = party ? c.partyRim() : c.rim();
         sink.fill(x + 1, y, x + 1 + n, y + 1, argb(rim.top(), alpha));
         sink.fill(x + 1, y + s.height() - 1, x + 1 + n, y + s.height(), argb(rim.bottom(), alpha));
         sink.fill(x, y + 1, x + 1, y + 1 + ih, argb(rim.side(), alpha));
         sink.fill(x + s.width() - 1, y + 1, x + s.width(), y + 1 + ih, argb(rim.side(), alpha));
         int fill = v.fill() > 0.0 ? Math.max(1, (int)Math.round(n * v.fill())) : 0;
         if (fill > n) {
            fill = n;
         }

         int trail = Math.clamp(Math.round(n * v.trail()), 0, n);
         int healFrom = v.hasHeal() ? Math.clamp(Math.round(n * v.healFrom()), 0, n) : n;
         int[] rows = v.low() ? c.low() : (party ? c.partyFill() : c.fill());
         int front = v.low() ? c.lowFront() : c.front();
         int[] trailTones = c.trail();
         int[] healTones = c.heal();
         int[] trackTones = c.track();
         boolean hasFront = fill > 1 && fill < n;
         int bodyEnd = hasFront ? fill - 1 : fill;
         int normalEnd = Math.min(bodyEnd, healFrom);
         int healStart = Math.max(0, healFrom);
         int trackStart = Math.max(fill, trail);
         if (hasFront) {
            int fx = x + 1 + (fill - 1);
            sink.fill(fx, y + 1, fx + 1, y + 1 + ih, argb(front, alpha));
         }

         for (int r = 0; r < ih; r++) {
            int ry = y + 1 + r;
            if (normalEnd > 0) {
               sink.fill(x + 1, ry, x + 1 + normalEnd, ry + 1, argb(rows[r], alpha));
            }

            if (healStart < bodyEnd) {
               sink.fill(x + 1 + healStart, ry, x + 1 + bodyEnd, ry + 1, argb(healTones[r], alpha));
            }

            if (trail > fill) {
               sink.fill(x + 1 + fill, ry, x + 1 + trail, ry + 1, argb(trailTones[r], alpha));
            }

            if (trackStart < n) {
               sink.fill(x + 1 + trackStart, ry, x + 1 + n, ry + 1, argb(trackTones[r], alpha));
            }
         }
      }
   }

   public static int[] paintToArray(PlayerPlateRules.View v, boolean party) {
      PlayerPlateRules.Size s = PlayerPlateRules.config().size();
      int w = s.width();
      int h = s.height();
      int[] pixels = new int[w * h];
      emit(0, 0, v, party, (x0, y0, x1, y1, argb) -> {
         for (int py = y0; py < y1; py++) {
            for (int px = x0; px < x1; px++) {
               pixels[py * w + px] = argb;
            }
         }
      });
      return pixels;
   }

   private static int argb(int rgb, int alpha) {
      return alpha << 24 | rgb & 16777215;
   }

   @FunctionalInterface
   public interface FillSink {
      void fill(int var1, int var2, int var3, int var4, int var5);
   }
}
