package com.blockclover.client.ui;

import com.blockclover.client.ui.paint.CloverTexelSurface;
import com.blockclover.client.ui.paint.StatSheetLayout;
import com.blockclover.client.ui.paint.StatSheetPaint;
import net.minecraft.client.gui.GuiGraphicsExtractor;

public final class AlertBadge {
   private static final int W = 7;
   private static final int H = 13;
   private static final int LEFT = 1;
   private static final int TOP = 4;
   private static final CloverTexelSurface FRAMES = frames();
   private static final CloverUiTexture ATLAS = new CloverUiTexture("alert_badge");

   private AlertBadge() {
   }

   private static CloverTexelSurface frames() {
      CloverTexelSurface strip = new CloverTexelSurface(21, 13);

      for (int i = 0; i < 3; i++) {
         StatSheetPaint.badge(strip, i * 7 + 1, 4, StatSheetLayout.pal(), i * 0.4);
      }

      return strip;
   }

   public static void draw(GuiGraphicsExtractor g, int x, int y, double t) {
      if (ATLAS.id() == null) {
         ATLAS.upload(FRAMES);
      }

      ATLAS.draw(g, x - 1, y - 4, StatSheetPaint.badgeFrame(t) * 7, 0, 7, 13, -1);
   }

   public static int pixel(int dx, int dy, double t) {
      int x = dx + 1;
      int y = dy + 4;
      return x >= 0 && y >= 0 && x < 7 && y < 13 ? FRAMES.data[y * FRAMES.w + StatSheetPaint.badgeFrame(t) * 7 + x] : 0;
   }
}
