package com.blockclover.client.combat;

import com.blockclover.client.party.PartyFramesLayout;
import com.blockclover.client.ui.paint.CloverTexelSurface;
import java.util.Map;
import org.jspecify.annotations.Nullable;

final class BossBarPaint {
   private static final int INK = 1445388;
   private static final int BROWN = 5585440;
   private static final int BRONZE = 9528111;
   private static final int GOLD = 13738830;
   private static final int PALE = 15782540;
   private static final int IVORY = 16773321;
   private static final int[] EMPTY = new int[]{1313808, 2167574, 2627354, 3153184, 3285028, 3745064, 4467241};
   private static final int[] RED = new int[]{7476771, 11872563, 14830410, 13447737, 12263985, 10098214, 6820382};
   private static final int[] CHIP = new int[]{9127464, 13995077, 16373376, 15908971, 14984022, 13269309, 9523501};
   private static final int END = 29;
   private static final int CY = 35;
   private static final String[] GUARD = new String[]{
      "...................i.................",
      "..................ihi....ii..........",
      "...........iii...ihggi.iigi..........",
      "............ighi.iggbiiigi...........",
      ".............iggbibbiighii...........",
      ".....iiiiii...ibbigiggbbigghii.......",
      "......ihhgggidiiighigbiiiibbgghii....",
      ".......ibbbgggighhhhgbi....iiibbgghi.",
      "...iiiiiiiibgighirrihgi.......iiiibbi",
      ".iihhhgggggggihirhrrihiggggggbbbi....",
      "ibgggbbbbbbgbigirrrdigiibbbbbiii.....",
      ".iiiiiiiiibbiggbiddiigbi.............",
      ".........ibgiibgggggbibbiii..........",
      ".......ighii..ibbggbi.ighgbi.........",
      "......ibi....ighiibbi...ibgghi.......",
      "......ii....igi..igbi.....iiibi......",
      "............ii...ibi.........ii......",
      "..................i.................."
   };
   private static final Map<Character, Integer> METAL = Map.of('i', 1445388, 'b', 9528111, 'g', 13738830, 'h', 15782540, 'r', 12267576, 'd', 6491675);

   private BossBarPaint() {
   }

   @Nullable
   static BossBarPaint.Rect rect(
      int cols, int rows, int bottom, int top, @Nullable PartyFramesLayout.Rect party, @Nullable PartyFramesLayout.Rect quest, int stack
   ) {
      int h = 49;
      int y = rows - Math.max(102, bottom + 10) - (stack + 1) * h;
      if (y < top + 4) {
         return null;
      } else {
         int right = Math.min(cols - 6, Math.min(clearOf(y, h, party), clearOf(y, h, quest)));
         int centred = 2 * right - cols;
         int w = Math.min(Math.min(784, Math.max(320, (int)Math.round(cols * 0.56))), centred >= 320 ? centred : right - 6) & -2;
         return w < 120 ? null : new BossBarPaint.Rect(Math.min(cols - w >> 1, right - w), y, w, h);
      }
   }

   private static int clearOf(int y, int h, @Nullable PartyFramesLayout.Rect panel) {
      return panel != null && y < panel.bottom() + 3 && y + h > panel.y() ? panel.x() - 8 : Integer.MAX_VALUE;
   }

   static int trackWidth(int width) {
      return width - 58;
   }

   static double chipAt(double health, double before, double age) {
      double u = Math.clamp((age - 0.32) / 0.88, 0.0, 1.0);
      return health + Math.max(0.0, before - health) * (1.0 - u * u * (3.0 - 2.0 * u));
   }

   static int phaseLight(double age) {
      double light = Math.max(0.0, 1.0 - age / 1.05);
      return (int)Math.round(12.0 * (light * light));
   }

   private static void lettering(CloverTexelSurface s, String name, int y, String face, int colour, int tracking) {
      CloverTexelSurface.Text style = new CloverTexelSurface.Text(face, 1445388, tracking, 1, CloverTexelSurface.Align.CENTRE, null, s.w - 100);
      int cx = s.w >> 1;

      for (int dy = -1; dy <= 1; dy++) {
         for (int dx = -1; dx <= 1; dx++) {
            s.type(name, cx + dx, y + dy, style);
         }
      }

      s.type(name, cx, y, style.colour(colour));
   }

   private static void guard(CloverTexelSurface s, boolean right) {
      for (int y = 0; y < GUARD.length; y++) {
         String row = GUARD[y];

         for (int x = 0; x < row.length(); x++) {
            char symbol = row.charAt(x);
            if (symbol != '.') {
               s.px(right ? s.w - 1 - x : x, 35 + y - 9, METAL.get(symbol));
            }
         }
      }
   }

   private static void diamond(CloverTexelSurface s, int x, int y, int radius, int colour) {
      for (int j = -radius; j <= radius; j++) {
         int d = radius - Math.abs(j);
         s.rect(x - d, y + j, d * 2 + 1, 1, colour);
      }
   }

   private static void phaseSeal(CloverTexelSurface s, int x, int pulse) {
      int y = 41;
      int lit = CloverTexelSurface.mix(13738830, 16773321, pulse / 12.0);
      diamond(s, x, y, 5, 1445388);
      diamond(s, x, y, 4, 9528111);
      diamond(s, x, y - 1, 3, lit);
      diamond(s, x, y, 2, 5585440);
      diamond(s, x, y, 1, 16773321);
      if (pulse > 0) {
         int reach = 5 + pulse;
         s.rect(x - reach, y, reach * 2 + 1, 1, lit);
         s.rect(x, y - 5 - (pulse >> 1), 1, 10 + (pulse >> 1), lit);
         diamond(s, x, y, 2, 16773321);
      }
   }

   static void paint(CloverTexelSurface s, String name, double fill, double chip, double[] phases, int pulse, String guardOpen) {
      int w = s.w;
      int len = trackWidth(w);
      if (!guardOpen.isEmpty()) {
         lettering(s, guardOpen, 2, "text", 15782540, 1);
      }

      lettering(s, name, 14, "display", 16773321, 2);
      int half = Math.ceilDiv(CloverTexelSurface.measure(name, "display", 2, 1), 2) + 10;

      for (int side = -1; side <= 1; side += 2) {
         int x = (w >> 1) + side * half;

         for (int i = 3; i <= 30; i++) {
            s.px(x + i * side, 19, 1445388);
            s.px(x + i * side, 18, i < 9 ? 13738830 : (i < 20 ? 9528111 : 5585440));
         }

         diamond(s, x, 18, 3, 1445388);
         diamond(s, x, 18, 2, 13738830);
         s.px(x, 17, 16773321);
         s.px(x, 18, 5585440);
      }

      int red = (int)Math.round(len * fill);
      int gold = (int)Math.round(len * chip);

      for (int row = -6; row <= 6; row++) {
         int d = Math.abs(row);
         int extra = 6 - d;
         int colour = d == 5 ? (row < 0 ? 13738830 : 9528111) : (d == 4 ? 5585440 : 1445388);
         s.rect(29 - extra, 35 + row, len + 2 * extra, 1, colour);
         if (d <= 3) {
            int j = row + 3;
            int y = 35 + row;
            s.rect(29, y, len, 1, EMPTY[j]);
            if (gold > red) {
               s.rect(29 + red, y, gold - red, 1, CHIP[j]);
            }

            if (red > 0) {
               s.rect(29, y, red, 1, RED[j]);
            }

            if (red > 0 && red < len) {
               s.px(29 + red - 1, y, d < 2 ? 16773321 : 16222810);
            }
         }
      }

      for (int i = 0; i < 2; i++) {
         int x = i == 1 ? w - 29 - 51 : 29;
         s.rect(x, 30, 51, 1, 15782540);
         s.rect(x, 40, 51, 1, 13738830);
         guard(s, i == 1);
      }

      for (int i = 0; i < phases.length; i++) {
         phaseSeal(s, 29 + (int)Math.round(len * phases[i]), i == phases.length - 1 ? pulse : 0);
      }
   }

   record Rect(int x, int y, int w, int h) {
   }
}
