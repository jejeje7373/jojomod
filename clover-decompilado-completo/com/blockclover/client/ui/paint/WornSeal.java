package com.blockclover.client.ui.paint;

public final class WornSeal {
   public static final int SIZE = 9;
   private static final String[] ROWS = new String[]{
      "..kkkkk..", ".khlllbk.", "kllllbbbk", "kllbbbbkk", "klkbbbkdk", "klbkbkddk", "kbbdkdddk", ".kdddddk.", "..kkkkk.."
   };

   private WornSeal() {
   }

   public static void paint(CloverTexelSurface s, int x, int y, StatSheetPaint.Pal pal) {
      for (int sy = 0; sy < ROWS.length; sy++) {
         for (int sx = 0; sx < ROWS[sy].length(); sx++) {
            switch (ROWS[sy].charAt(sx)) {
               case 'b':
                  s.px(x + sx, y + sy, pal.gold.b());
               case 'c':
               case 'e':
               case 'f':
               case 'g':
               case 'i':
               case 'j':
               default:
                  break;
               case 'd':
                  s.px(x + sx, y + sy, pal.gold.d());
                  break;
               case 'h':
                  s.px(x + sx, y + sy, pal.gold.hOrL());
                  break;
               case 'k':
                  s.px(x + sx, y + sy, pal.ink);
                  break;
               case 'l':
                  s.px(x + sx, y + sy, pal.gold.l());
            }
         }
      }
   }
}
