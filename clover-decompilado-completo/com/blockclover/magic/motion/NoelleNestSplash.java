package com.blockclover.magic.motion;

import com.blockclover.magic.CloverMoveCore;

public final class NoelleNestSplash {
   public static final int DURATION = 13;
   private static final double TAU = Math.PI * 2;
   private static final int WATER = 0;
   private static final int AQUA = 1;
   private static final int FOAM = 2;

   private NoelleNestSplash() {
   }

   private static NoelleNestSplash.Vertex polar(double a, double r, double h, double edge) {
      return new NoelleNestSplash.Vertex(r * Math.cos(a), r * Math.sin(a), h, edge);
   }

   private static double sag(double r, double radius) {
      return r * r / (2.0 * Math.max(1.0, radius));
   }

   public static void draw(int seed, double age, double radius, boolean skin, NoelleNestSplash.Sink sink) {
      if (!(age < 0.0) && !(age >= 13.0)) {
         double phase = (Math.PI * 2) * CloverMoveCore.hash01(seed, 0, 1);
         if (skin && age < 8.0) {
            crown(seed, age / 8.0, radius, phase, sink);
         }

         if (skin) {
            for (int wave = 0; wave < 2; wave++) {
               double t = (age - 2 * wave) / (13 - 2 * wave);
               if (!(t < 0.0)) {
                  double r = 0.17 + (wave == 0 ? 2.07 : 1.35) * (1.0 - Math.pow(1.0 - t, 1.9));
                  NoelleNestSplash.Vertex[] before = wave(0.0, r, t, phase, radius);

                  for (int j = 1; j <= 40; j++) {
                     double a = (Math.PI * 2) * j / 40.0;
                     double strength = Math.clamp((Math.sin(3.0 * a + phase + wave) + 1.25 - 1.5 * t) * 1.8, 0.0, 1.0);
                     NoelleNestSplash.Vertex[] after = wave(a, r, t, phase, radius);
                     if (strength > 0.0) {
                        sink.face(before[0], after[0], after[1], before[1], wave == 0 ? 2 : 1, strength * (1.0 - t * t) * 0.95);
                     }

                     before = after;
                  }
               }
            }
         }

         for (int i = 0; i < 16; i++) {
            spray(seed, i, age, phase, radius, sink);
         }
      }
   }

   private static NoelleNestSplash.Vertex[] wave(double a, double radius, double t, double phase, double shell) {
      double r = radius * (1.0 + 0.043 * Math.sin(3.0 * a + phase) + 0.022 * Math.sin(7.0 * a - phase));
      double w = (0.18 - 0.11 * t) * (0.7 + 0.3 * Math.cos(4.0 * a + phase));
      return new NoelleNestSplash.Vertex[]{polar(a, r - w, 0.036 - sag(r - w, shell), 0.0), polar(a, r, 0.045 - sag(r, shell), 1.0)};
   }

   private static NoelleNestSplash.Vertex[] rim(double a, double root, double lip, double lift, double phase, double shell) {
      double teeth = Math.pow(0.5 + 0.5 * Math.cos(7.0 * a + phase + 0.8 * Math.sin(3.0 * a - phase)), 3.0);
      double crest = lift * (0.13 + 0.45 * teeth + 0.05 * Math.sin(3.0 * a + phase));
      double r = lip + 0.14 * teeth * lift;
      return new NoelleNestSplash.Vertex[]{
         polar(a, root, 0.014 - sag(root, shell), 0.0),
         polar(a, r, 0.02 + 0.74 * crest - sag(r, shell), 0.69),
         polar(a, r + 0.035, 0.02 + crest - sag(r, shell), 1.0)
      };
   }

   private static void crown(int seed, double t, double shell, double phase, NoelleNestSplash.Sink sink) {
      double alpha = 1.0 - t * t * t;
      double lift = (0.48 + Math.sin(Math.PI * t)) * alpha;
      double root = 0.18 + 0.82 * t;
      double lip = root + 0.16 + 0.35 * lift;
      NoelleNestSplash.Vertex[] before = rim(0.0, root, lip, lift, phase, shell);

      for (int i = 1; i <= 40; i++) {
         double a = (Math.PI * 2) * i / 40.0;
         NoelleNestSplash.Vertex[] after = rim(a, root, lip, lift, phase, shell);
         if (Math.sin(5.0 * a + phase) + 0.45 * Math.sin(8.0 * a - phase) > -0.9 + 1.25 * t) {
            sink.face(before[0], after[0], after[1], before[1], 1, 0.74 * alpha);
            sink.face(before[1], after[1], after[2], before[2], 2, 0.96 * alpha);
         }

         before = after;
      }

      for (int i = 0; i < 7; i++) {
         double a = ((Math.PI * 2) * (i + 0.42 * (CloverMoveCore.hash01(seed, i, 15) - 0.5)) - phase) / 7.0;
         double curl = (CloverMoveCore.hash01(seed, i, 13) - 0.5) * 0.8;
         double reach = (0.38 + 0.9 * Math.sin(Math.PI * t * 0.76)) * (0.46 + 0.98 * CloverMoveCore.hash01(seed, i, 14));
         double high = 0.42 + 0.58 * CloverMoveCore.hash01(seed, i, 16);
         NoelleNestSplash.Vertex[] base = null;

         for (int j = 0; j <= 4; j++) {
            double u = j / 4.0;
            double angle = a + curl * u;
            double r = lip + u * reach;
            double h = lift * (0.22 + high * Math.sin(u * 2.2)) - sag(r, shell);
            double w = (1.0 - u * 0.96) * (0.105 + 0.076 * Math.sin(u * Math.PI)) * (1.0 - t * t);
            NoelleNestSplash.Vertex[] tip = new NoelleNestSplash.Vertex[]{
               polar(angle - w / r, r, h, 0.0), polar(angle, r, h + 0.75 * w, 0.65), polar(angle + w / r, r, h + 0.39 * w, 1.0)
            };
            if (base != null) {
               sink.face(base[0], base[1], tip[1], tip[0], i % 3 == 0 ? 0 : 1, 0.94 * alpha);
               sink.face(base[1], base[2], tip[2], tip[1], 2, alpha);
            }

            base = tip;
         }
      }
   }

   private static NoelleNestSplash.Vertex drop(double a, double r, double lateral, double h, double edge) {
      return new NoelleNestSplash.Vertex(r * Math.cos(a) - lateral * Math.sin(a), r * Math.sin(a) + lateral * Math.cos(a), h, edge);
   }

   private static void spray(int seed, int i, double age, double phase, double shell, NoelleNestSplash.Sink sink) {
      double t = (age - 0.25 - 1.3 * CloverMoveCore.hash01(seed, i, 2)) / (8.3 + 4.0 * CloverMoveCore.hash01(seed, i, 3));
      if (!(t < 0.0) && !(t >= 1.0)) {
         double a = (Math.PI * 2) * (i + 0.7 * CloverMoveCore.hash01(seed, i, 4)) / 16.0 + phase;
         double r = 0.3 + t * (1.02 + 1.21 * CloverMoveCore.hash01(seed, i, 5));
         double h = 0.19 + t * (1.32 + CloverMoveCore.hash01(seed, i, 6)) - 0.95 * t * t - sag(r, shell);
         double w = (0.065 + 0.078 * CloverMoveCore.hash01(seed, i, 7)) * (1.0 - t * t);
         double len = w * (1.68 + CloverMoveCore.hash01(seed, i, 8));
         NoelleNestSplash.Vertex tail = drop(a, r - len * 0.8, 0.0, h - len, 0.04);
         NoelleNestSplash.Vertex tip = drop(a, r + len * 0.8, 0.0, h + len, 0.96);
         NoelleNestSplash.Vertex[] mid = new NoelleNestSplash.Vertex[]{
            drop(a, r, w, h, 0.0), drop(a, r + w * 0.7, 0.0, h - w * 0.7, 0.65), drop(a, r, -w, h, 0.0), drop(a, r - w * 0.7, 0.0, h + w * 0.7, 0.65)
         };

         for (int j = 0; j < 4; j++) {
            NoelleNestSplash.Vertex next = mid[(j + 1) % 4];
            sink.face(tail, mid[j], next, next, j == 0 ? 0 : 1, 1.0 - t * t * t);
            sink.face(mid[j], tip, next, next, j == 0 ? 1 : 2, 1.0 - t * t * t);
         }
      }
   }

   public interface Sink {
      void face(NoelleNestSplash.Vertex var1, NoelleNestSplash.Vertex var2, NoelleNestSplash.Vertex var3, NoelleNestSplash.Vertex var4, int var5, double var6);
   }

   public record Vertex(double x, double y, double z, double edge) {
   }
}
