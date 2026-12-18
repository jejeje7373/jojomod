package com.blockclover.client.ui.paint;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class CloverStatusIcons {
   public static final int W = 13;
   public static final int H = 16;
   private static final int COLUMNS = 101;
   private static final Map<String, int[]> ATLASES = new ConcurrentHashMap<>();

   private CloverStatusIcons() {
   }

   public static void put(String atlas, int[] pixels) {
      ATLASES.put(atlas, pixels);
   }

   public static void paint(CloverTexelSurface dst, String atlas, int row, int x, int y) {
      int[] pixels = ATLASES.get(atlas);
      if (pixels != null) {
         int stride = 1313;
         int u = 1300;
         int v = row * 2 * 16;

         for (int yy = 0; yy < 16; yy++) {
            for (int xx = 0; xx < 13; xx++) {
               int pixel = pixels[(v + yy) * stride + u + xx];
               if (pixel != 0 && dst.inside(x + xx, y + yy)) {
                  dst.data[(y + yy) * dst.w + x + xx] = pixel;
               }
            }
         }
      }
   }
}
