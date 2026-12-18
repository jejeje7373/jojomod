package com.blockclover.client.combat;

import com.blockclover.client.ui.paint.CloverTexelSurface;
import java.util.Map;

final class EnemyBarPaint {
   private static final int DEEP = 3868690;
   private static final int BODY = 9179674;
   private static final int HOT = 14695713;
   private static final int LIT = 16764037;
   private static final int INK = 1314829;
   private static final int WHITE = 16774364;
   private static final int[] FILL = new int[]{
      CloverTexelSurface.mix(9179674, 14695713, 0.55),
      14695713,
      CloverTexelSurface.mix(14695713, 16764037, 0.32),
      14695713,
      CloverTexelSurface.mix(9179674, 14695713, 0.2)
   };
   private static final int[] TRACK = new int[]{1181450, 1837325, 2427665, 2427665, 3411994};
   private static final int[] CHIP = new int[]{16764037, 16773330, 16776174, 16773330, 16764037};
   private static final int[] HEAL = new int[]{3051064, 4764234, 8837756, 4764234, 3051064};
   private static final int GOLD_D = 8019756;
   private static final int GOLD_B = 11110981;
   private static final int GOLD_L = 13939816;
   private static final int GOLD_H = 15785632;
   private static final int STEEL_D = 5593689;
   private static final int STEEL_B = 8817544;
   private static final int STEEL_L = 12172728;
   private static final int STEEL_H = 15001314;
   private static final int NAME = 15525068;
   static final int M = 6;
   private static final int TOP = 11;
   private static final int FOOT = 5;
   private static final int PLATE_H = 13;
   private static final int CUT = 3;
   private static final int[] LEAN = new int[]{0, 1, 2, 1, 0};
   private static final int CELL = 6;
   private static final String[][] CROWN = new String[][]{
      new String[0], {"h...h...h", "lh.hlh.hl", "lblblblbl", "dbbbbbbbd"}, {".....h.....", "h...hlh...h", "lh.hlrlh.hl", "lblblrlblbl", "dbbbbbbbbbd"}
   };
   private static final Map<Character, Integer> CROWN_TONES = Map.of('d', 8019756, 'b', 11110981, 'l', 13939816, 'h', 15785632, 'r', 14695713);
   private static final String[] FLAG = new String[]{"shhh", "shhl", "shl.", "s...", "s..."};
   private static final Map<Character, Integer> FLAG_TONES = Map.of('s', 12172728, 'h', 16774364, 'l', 14208952);
   private static final int REACH = 7;
   private static final double POWER = 1.6;
   private static final int NAME_MAX = 148;

   private EnemyBarPaint() {
   }

   private static int plateW(int level) {
      return Math.max(13, CloverTexelSurface.measure(String.valueOf(level), "micro", null, 1) + 8);
   }

   static EnemyBarPaint.Size size(EnemyBarPaint.Spec spec) {
      int pw = plateW(spec.level);
      int len = spec.tier.len;
      int w = 12 + pw + len + 5;
      if (spec.showName && !spec.name.isEmpty()) {
         CloverTexelSurface.Text face = CloverTexelSurface.Text.of(spec.tier == EnemyBarRules.Tier.BOSS ? "text" : "micro").tracking(1);
         int tw = Math.min(148, CloverTexelSurface.measure(spec.name, face));
         w = Math.max(w, 6 + pw + 2 + tw + 6 + 6 + 1);
      }

      return new EnemyBarPaint.Size(w, 41, pw, len, 6 + (pw + len + 4 >> 1), 30);
   }

   private static boolean has(CloverTexelSurface s, int x, int y) {
      return x >= 0 && y >= 0 && x < s.w && y < s.h && s.data[y * s.w + x] != 0;
   }

   private static void edge(CloverTexelSurface s) {
      boolean[] todo = new boolean[s.data.length];

      for (int y = 0; y < s.h; y++) {
         for (int x = 0; x < s.w; x++) {
            todo[y * s.w + x] = !has(s, x, y) && (has(s, x + 1, y) || has(s, x - 1, y) || has(s, x, y + 1) || has(s, x, y - 1));
         }
      }

      for (int i = 0; i < todo.length; i++) {
         if (todo[i]) {
            s.px(i % s.w, i / s.w, 1314829);
         }
      }
   }

   static int march(double now) {
      return (int)Math.floorMod((long)Math.floor(now * 8.0), 6L);
   }

   private static int rim(EnemyBarPaint.Spec spec, boolean lit, int u, double now) {
      if (spec.stunned) {
         return (u + march(now)) % 6 < 3 ? (lit ? 16774364 : 15785632) : (lit ? 13939816 : 11110981);
      } else if (spec.armoured) {
         return u % 6 == 5 ? 5593689 : (lit ? 15001314 : 8817544);
      } else {
         return lit ? 16764037 : 14695713;
      }
   }

   private static int hot(EnemyBarRules.View v, int c) {
      return v.flash() > 0.0 ? CloverTexelSurface.mix(c, 16774364, 0.65 * v.flash()) : c;
   }

   private static boolean inPlate(int pw, int i, int j) {
      int cut = Math.max(0, Math.max(3 - j, j - 9));
      return j >= 0 && j < 13 && i >= cut && i < pw - cut;
   }

   static int texels(int len, double share) {
      return (int)Math.round(len * share);
   }

   static CloverTexelSurface paint(EnemyBarPaint.Spec spec, EnemyBarRules.View v, double now) {
      EnemyBarPaint.Size g = size(spec);
      CloverTexelSurface s = new CloverTexelSurface(g.w, g.h);
      int len = g.len;
      int px0 = 6;
      int py0 = 17;
      int bx = px0 + g.pw;
      int by = py0 + 2;
      int fillX = texels(len, v.fill());
      int chipX = texels(len, v.chip());
      int healFrom = v.heal() == null ? 0 : texels(len, v.heal()[0]);
      boolean elite = spec.tier.crown > 0;

      for (int r = -1; r <= 5; r++) {
         boolean inner = r >= 0 && r < 5;
         int lean = inner ? LEAN[r] : -1;

         for (int i = 0; i < len + lean + 2; i++) {
            int u = i - Math.max(0, lean);
            int c;
            if (inner && u < len) {
               boolean mark = u % 6 == 5;
               if (u < fillX) {
                  c = FILL[r];
                  if (v.heal() != null && u >= healFrom && CloverTexelSurface.hash01(u, r, 41) >= v.heal()[2]) {
                     c = u == fillX - 1 ? 14483410 : HEAL[r];
                  } else if (u == fillX - 1 && fillX < len) {
                     c = 16764037;
                  } else if (u == fillX - 2 && v.front()) {
                     c = CloverTexelSurface.mix(16764037, 14695713, 0.5);
                  } else if (mark) {
                     c = CloverTexelSurface.mix(c, 16764037, 0.5);
                  }

                  c = hot(v, c);
               } else if (u < chipX) {
                  c = mark ? 14695713 : CHIP[r];
               } else {
                  c = mark ? CloverTexelSurface.mix(TRACK[r], 9179674, 0.5) : TRACK[r];
               }
            } else {
               c = elite && u >= len ? (u == len ? 15785632 : 11110981) : hot(v, rim(spec, r == -1 || inner && u == len, i, now));
            }

            s.px(bx + i, by + 1 + r, c);
         }
      }

      if (spec.poise >= 0.0F) {
         s.rect(bx + 1, by + 8, len, 2, 3868690);
         s.rect(bx + 1, by + 8, texels(len, spec.poise), 2, spec.stunned ? 15766876 : 14922561);
      }

      if (spec.phaseAt > 0.0) {
         int x = bx + texels(len, spec.phaseAt);

         for (int r = 0; r < 5; r++) {
            s.px(x + LEAN[r], by + 1 + r, 1314829);
         }

         for (int y : new int[]{by - 1, by + 6}) {
            s.rect(x - 1, y, 3, 2, 11110981);
            s.px(x, y == by - 1 ? y : y + 1, 15785632);
            s.px(x, y == by - 1 ? y + 1 : y, 13939816);
         }
      }

      if (spec.spar > 0.0) {
         int x = bx + texels(len, spec.spar);

         for (int r = 0; r < 5; r++) {
            s.px(x + LEAN[r], by + 1 + r, 16774364);
         }

         s.sprite(x, by + 8, FLAG, FLAG_TONES);
      }

      int ring0 = elite ? 15785632 : rim(spec, true, 0, now);
      int ring1 = elite ? 11110981 : rim(spec, false, 0, now);

      for (int j = 0; j < 13; j++) {
         for (int i = 0; i < g.pw; i++) {
            if (inPlate(g.pw, i, j)) {
               boolean onRim = !inPlate(g.pw, i - 1, j) || !inPlate(g.pw, i + 1, j) || !inPlate(g.pw, i, j - 1) || !inPlate(g.pw, i, j + 1);
               s.px(
                  px0 + i,
                  py0 + j,
                  onRim ? hot(v, i + j < (13 + g.pw) / 2.0 ? ring0 : ring1) : (j < 6 ? CloverTexelSurface.mix(3868690, 9179674, 0.3) : 3868690)
               );
            }
         }
      }

      s.type(
         String.valueOf(spec.level),
         px0 + (g.pw >> 1) + 1,
         py0 + 4,
         CloverTexelSurface.Text.of("micro").colour(hot(v, 16764037)).align(CloverTexelSurface.Align.CENTRE)
      );
      if (elite) {
         String[] rows = CROWN[spec.tier.crown];
         s.sprite(px0 + (g.pw - rows[0].length() >> 1), py0 - rows.length, rows, CROWN_TONES);
      }

      if (spec.showName && !spec.name.isEmpty() && v.dead() < 0.0) {
         boolean boss = spec.tier == EnemyBarRules.Tier.BOSS;
         int cap = boss ? 7 : 5;
         CloverTexelSurface.Text face = CloverTexelSurface.Text.of(boss ? "text" : "micro").tracking(1);
         int tw = Math.min(148, CloverTexelSurface.measure(spec.name, face));
         int top = by - 4 - cap;
         int x0 = bx + 2;

         for (int y = top; y < by - 1; y++) {
            for (int x = x0; x < x0 + tw + 6 - Math.max(0, top + 2 - y); x++) {
               s.px(x, y, y == top ? (elite ? 11110981 : 14695713) : (y == top + 1 ? 3803666 : 2361100));
            }
         }

         s.type(spec.name, x0 + 3, top + 2, face.maxWidth(148).colour(elite ? 15785632 : 15525068));
      }

      if (spec.guardOpen && v.dead() < 0.0) {
         s.rect(bx + 1, by + 13, len, 2, 15785632);
         s.rect(bx + 2, by + 15, len - 2, 1, 13939816);
      }

      edge(s);
      return v.dead() >= 0.0 ? broken(s, g, v.dead(), spec.seed) : s;
   }

   private static CloverTexelSurface broken(CloverTexelSurface s, EnemyBarPaint.Size g, double t, int seed) {
      CloverTexelSurface out = new CloverTexelSurface(s.w, s.h + 24);
      int step = 12;
      int n = 1 + (int)Math.ceil((double)g.len / step);
      int by = 20;

      for (int y = 0; y < s.h; y++) {
         for (int x = 0; x < s.w; x++) {
            int c = s.data[y * s.w + x];
            if (c != 0) {
               int u = x - 6 - g.pw - (y >= by && y < by + 5 ? LEAN[y - by] : 0);
               int k = u < 0 ? 0 : Math.min(n - 1, 1 + u / step);
               int[] d = EnemyBarRules.shard(k, n, t, seed);
               int ox = x + d[0];
               int oy = y + d[1];
               if (ox >= 0 && ox < out.w && oy >= 0 && oy < out.h) {
                  out.data[oy * out.w + ox] = t < 0.12 ? -2852 : c;
               }
            }
         }
      }

      return out;
   }

   static EnemyBarPaint.Glow glowMask(EnemyBarPaint.Spec spec) {
      CloverTexelSurface base = paint(
         new EnemyBarPaint.Spec(spec.tier, spec.level, spec.name, false, spec.spar, spec.phaseAt, false, false, spec.seed),
         new EnemyBarRules.View(1.0, 1.0, 1.0, null, 0.0, 0, -1.0, false),
         0.0
      );
      int w = base.w + 14;
      int h = base.h + 14;
      float[] a = new float[w * h];

      for (int y = 0; y < base.h; y++) {
         for (int x = 0; x < base.w; x++) {
            if (base.data[y * base.w + x] != 0) {
               for (int j = -7; j <= 7; j++) {
                  for (int i = -7; i <= 7; i++) {
                     double d = Math.hypot(i, j);
                     if (!(d > 7.0)) {
                        int k = (y + 7 + j) * w + x + 7 + i;
                        float v = (float)Math.pow(1.0 - d / 7.0, 1.6);
                        if (v > a[k]) {
                           a[k] = v;
                        }
                     }
                  }
               }
            }
         }
      }

      return new EnemyBarPaint.Glow(w, h, 7, a);
   }

   static EnemyBarPaint.Tone glowTone(EnemyBarPaint.Spec spec, EnemyBarRules.View v) {
      if (v.heal() != null && v.heal()[2] < 1.0) {
         return new EnemyBarPaint.Tone(5820512, 0.6);
      } else if (spec.stunned) {
         return new EnemyBarPaint.Tone(15779936, 0.55);
      } else {
         return spec.armoured
            ? new EnemyBarPaint.Tone(13161180, 0.4)
            : new EnemyBarPaint.Tone(CloverTexelSurface.mix(14695713, 16774364, 0.5 * v.flash()), 0.5 + 0.4 * v.flash());
      }
   }

   record Glow(int w, int h, int pad, float[] alpha) {
   }

   record Size(int w, int h, int pw, int len, int ax, int ay) {
   }

   record Spec(
      EnemyBarRules.Tier tier,
      int level,
      String name,
      boolean showName,
      double spar,
      double phaseAt,
      boolean stunned,
      boolean armoured,
      int seed,
      float poise,
      boolean guardOpen
   ) {
      Spec(EnemyBarRules.Tier tier, int level, String name, boolean showName, double spar, double phaseAt, boolean stunned, boolean armoured, int seed) {
         this(tier, level, name, showName, spar, phaseAt, stunned, armoured, seed, -1.0F, false);
      }
   }

   record Tone(int colour, double strength) {
   }
}
