package com.blockclover.combat;

import java.util.List;
import org.jspecify.annotations.Nullable;

public final class WarningMotion {
   private static final double EPS = 1.0E-6;
   public static final WarningMotion.Ground AIRBORNE = (x, z, hintY) -> hintY;
   private static final ThreadLocal<WarningMotion.Scratch> SCRATCH = ThreadLocal.withInitial(WarningMotion.Scratch::new);

   private WarningMotion() {
   }

   public static double wrap(double d) {
      return d - 360.0 * Math.floor((d + 180.0) / 360.0);
   }

   private static double clamp01(double v) {
      return Math.min(1.0, Math.max(0.0, v));
   }

   private static double smooth(double v) {
      double u = clamp01(v);
      return u * u * (3.0 - 2.0 * u);
   }

   private static double clamp(double v, double m) {
      return Math.min(m, Math.max(-m, v));
   }

   private static int keep(List<WarningMotion.Sample> s, int[] idx) {
      int n = 0;

      for (int i = 0; i < s.size() && (n <= 0 || !s.get(idx[n - 1]).locked()); i++) {
         if (n <= 0 || !(s.get(i).tick() < s.get(idx[n - 1]).tick() - 1.0E-6)) {
            if (n > 0 && s.get(i).tick() <= s.get(idx[n - 1]).tick() + 1.0E-6) {
               idx[n - 1] = i;
            } else {
               idx[n++] = i;
            }
         }
      }

      return n;
   }

   private static void set(double[] o, WarningMotion.Sample a) {
      o[0] = a.x();
      o[1] = a.y();
      o[2] = a.z();
      o[3] = a.yaw();
      o[4] = a.size();
      o[5] = a.size2();
   }

   private static void diff(double[] d, WarningMotion.Sample a, WarningMotion.Sample b) {
      d[0] = b.x() - a.x();
      d[1] = b.y() - a.y();
      d[2] = b.z() - a.z();
      d[3] = wrap(b.yaw() - a.yaw());
      d[4] = b.size() - a.size();
      d[5] = b.size2() - a.size2();
   }

   private static double start(List<WarningMotion.Sample> s, int[] idx, int j) {
      return Math.max(s.get(idx[j - 1]).tick(), s.get(idx[j]).tick() - 1.0);
   }

   private static boolean far(WarningMotion.Sample a, WarningMotion.Sample b) {
      double x = b.x() - a.x();
      double y = b.y() - a.y();
      double z = b.z() - a.z();
      return Math.sqrt(x * x + y * y + z * z) > 4.0;
   }

   private static void raw(List<WarningMotion.Sample> s, int[] idx, int n, double r, double[] o, double[] d) {
      WarningMotion.Sample B = s.get(idx[n - 1]);
      boolean locked = B.locked();
      if (!(r >= B.tick()) || !locked && n != 1) {
         if (r <= s.get(idx[0]).tick()) {
            set(o, s.get(idx[0]));
         } else {
            if (r >= B.tick()) {
               WarningMotion.Sample A = s.get(idx[n - 2]);
               double t0 = start(s, idx, n - 1);
               double e = Math.min(r - B.tick(), 0.08);
               double dt = B.tick() - t0;
               double k = !far(A, B) && !(dt <= 1.0E-6) ? 1.0 / dt : 0.0;
               diff(d, A, B);
               double sp = Math.sqrt(d[0] * d[0] + d[2] * d[2]) * k;
               double kc = sp > 2.0 ? 2.0 / sp : 1.0;
               o[0] = B.x() + d[0] * k * kc * e;
               o[1] = B.y();
               o[2] = B.z() + d[2] * k * kc * e;
               o[3] = B.yaw() + clamp(d[3] * k, 45.0) * e;
               o[4] = Math.max(0.0, B.size() + clamp(d[4] * k, 2.0) * e);
               o[5] = Math.max(0.0, B.size2() + clamp(d[5] * k, 2.0) * e);
            } else {
               int j = 1;

               while (r >= s.get(idx[j]).tick()) {
                  j++;
               }

               WarningMotion.Sample A = s.get(idx[j - 1]);
               double t0 = start(s, idx, j);
               double u = clamp01((r - t0) / Math.max(1.0E-6, s.get(idx[j]).tick() - t0));
               diff(d, A, s.get(idx[j]));
               set(o, A);

               for (int c = 0; c < 6; c++) {
                  o[c] += d[c] * u;
               }
            }

            double L = locked ? B.tick() : Double.POSITIVE_INFINITY;

            for (int j = 1; j < n; j++) {
               double t0 = start(s, idx, j);
               double t1 = s.get(idx[j]).tick();
               if (!(r < t0) && !(r >= t0 + 3.0) && far(s.get(idx[j - 1]), s.get(idx[j]))) {
                  double want = t1 > L - 4.0 ? 1.0 : smooth((r - t0) / Math.min(3.0, L - t0));
                  double w = want - clamp01((r - t0) / Math.max(1.0E-6, t1 - t0));
                  diff(d, s.get(idx[j - 1]), s.get(idx[j]));

                  for (int c = 0; c < 6; c++) {
                     o[c] += d[c] * w;
                  }
               }
            }
         }
      } else {
         set(o, B);
      }
   }

   private static boolean same(WarningMotion.Sample a, WarningMotion.Sample b) {
      return a.x() == b.x() && a.y() == b.y() && a.z() == b.z() && a.yaw() == b.yaw() && a.size() == b.size() && a.size2() == b.size2();
   }

   private static double late(List<WarningMotion.Sample> s, int[] idx, int j, double o, double t) {
      WarningMotion.Sample B = s.get(idx[j]);
      double x = t - o - 1.0 - B.tick();
      return j != 0 && !(x <= 0.0) && !B.locked() && !same(s.get(idx[j - 1]), B) ? o + x - 0.08 * (1.0 - Math.exp(-x / 0.08)) : o;
   }

   private static double offset(List<WarningMotion.Sample> s, int[] idx, int j) {
      double m = Double.NEGATIVE_INFINITY;

      for (int i = Math.max(0, j - 2); i <= j; i++) {
         m = Math.max(m, s.get(idx[i]).arrive() - s.get(idx[i]).tick());
      }

      return m;
   }

   private static double clock(List<WarningMotion.Sample> samples, int[] idx, int n, double t, double[] rb, double[] ra) {
      double o = offset(samples, idx, 0);
      rb[0] = ra[0] = samples.get(idx[0]).arrive() - o - 1.0;

      for (int j = 1; j < n; j++) {
         double arr = samples.get(idx[j]).arrive();
         double var12 = o + (offset(samples, idx, j - 1) - o) * smooth((arr - samples.get(idx[j - 1]).arrive()) / 2.0);
         o = late(samples, idx, j - 1, var12, arr);
         rb[j] = arr - o - 1.0;
         ra[j] = arr - late(samples, idx, j, o, arr) - 1.0;
      }

      WarningMotion.Sample B = samples.get(idx[n - 1]);
      o += (offset(samples, idx, n - 1) - o) * smooth((t - B.arrive()) / 2.0);
      o = late(samples, idx, n - 1, o, t);
      return t - o - 1.0;
   }

   public static double renderTick(List<WarningMotion.Sample> samples, double now, double goneAt) {
      if (samples != null && !samples.isEmpty()) {
         WarningMotion.Scratch sc = SCRATCH.get();
         sc.ensure(samples.size());
         int n = keep(samples, sc.idx);
         return clock(samples, sc.idx, n, Math.min(now, goneAt), sc.rb, sc.ra);
      } else {
         throw new IllegalArgumentException("samples must not be empty");
      }
   }

   public static WarningMotion.State drawn(List<WarningMotion.Sample> samples, double now, double seenAt, double goneAt, @Nullable WarningMotion.Ground ground) {
      if (samples != null && !samples.isEmpty()) {
         double alpha = clamp01((now - seenAt) / 4.0) * clamp01(1.0 - (now - goneAt) / 4.0);
         double t = Math.min(now, goneAt);
         WarningMotion.Scratch sc = SCRATCH.get();
         sc.ensure(samples.size());
         int[] idx = sc.idx;
         double[] rb = sc.rb;
         double[] ra = sc.ra;
         double[] p = sc.p;
         double[] q = sc.q;
         double[] e = sc.e;
         double[] c = sc.c;
         double[] d = sc.d;
         int n = keep(samples, idx);
         WarningMotion.Sample B = samples.get(idx[n - 1]);
         double L = B.locked() ? B.tick() : Double.POSITIVE_INFINITY;

         for (int k = 0; k < 6; k++) {
            c[k] = 0.0;
         }

         double r = clock(samples, idx, n, t, rb, ra);
         boolean locked = r >= L;
         if (locked) {
            set(p, B);
         } else {
            raw(samples, idx, n, r, p, d);
            double span = n > 1 ? Math.min(2.0, Math.max(0.0, L - ra[n - 1])) : 0.0;
            double prog = Math.max(t - B.arrive(), r - ra[n - 1]);
            double f = span > 0.0 ? 1.0 - smooth(prog / span) : 0.0;
            if (f > 0.0) {
               for (int j = 1; j < n; j++) {
                  double step = Math.max(samples.get(idx[j]).arrive() - samples.get(idx[j - 1]).arrive(), rb[j] - ra[j - 1]);
                  double was = 1.0 - smooth(step / 2.0);

                  for (int k = 0; k < 6; k++) {
                     c[k] *= was;
                  }

                  if (rb[j] > samples.get(idx[j - 1]).tick() || samples.get(idx[j]).locked() || ra[j] != rb[j]) {
                     raw(samples, idx, j, rb[j], q, d);
                     raw(samples, idx, j + 1, ra[j], e, d);

                     for (int k = 0; k < 6; k++) {
                        c[k] += k == 3 ? wrap(q[k] - e[k]) : q[k] - e[k];
                     }
                  }
               }

               for (int k = 0; k < 6; k++) {
                  p[k] += c[k] * f;
               }
            }
         }

         double y;
         if (ground != null && ground != AIRBORNE) {
            boolean stillPos = true;
            WarningMotion.Sample s0 = samples.get(idx[0]);

            for (int j = 1; j < n; j++) {
               WarningMotion.Sample sj = samples.get(idx[j]);
               if (sj.x() != s0.x() || sj.y() != s0.y() || sj.z() != s0.z()) {
                  stillPos = false;
                  break;
               }
            }

            if (stillPos) {
               y = ground.y(p[0], p[2], p[1]);
            } else {
               int H = 2;
               double g = Math.floor(r);
               double fr = r - g;
               y = 0.0;
               double lx = Double.NaN;
               double lz = Double.NaN;
               double lh = Double.NaN;
               double ly = 0.0;

               for (int i = 0; i <= H; i++) {
                  double m = g - i;
                  double wgt = (i == 0 ? fr : (i == H ? 1.0 - fr : 1.0)) / H;
                  if (!(wgt <= 0.0)) {
                     if (m >= L) {
                        set(q, B);
                     } else {
                        int cnt = 1;

                        while (cnt < n && samples.get(idx[cnt]).tick() <= m) {
                           cnt++;
                        }

                        raw(samples, idx, cnt, m, q, d);
                     }

                     if (q[0] != lx || q[2] != lz || q[1] != lh) {
                        lx = q[0];
                        lz = q[2];
                        lh = q[1];
                        ly = ground.y(lx, lz, lh);
                     }

                     y += ly * wgt;
                  }
               }
            }
         } else {
            y = p[1];
         }

         return new WarningMotion.State(p[0], y, p[2], wrap(p[3]), Math.max(0.0, p[4]), Math.max(0.0, p[5]), alpha, locked);
      } else {
         throw new IllegalArgumentException("samples must not be empty");
      }
   }

   @FunctionalInterface
   public interface Ground {
      double y(double var1, double var3, double var5);
   }

   public record Sample(double tick, double arrive, double x, double y, double z, double yaw, double size, double size2, boolean locked) {
   }

   private static final class Scratch {
      int[] idx = new int[8];
      double[] rb = new double[8];
      double[] ra = new double[8];
      final double[] p = new double[6];
      final double[] q = new double[6];
      final double[] e = new double[6];
      final double[] c = new double[6];
      final double[] d = new double[6];

      void ensure(int size) {
         if (size > this.idx.length) {
            this.idx = new int[size];
            this.rb = new double[size];
            this.ra = new double[size];
         }
      }
   }

   public record State(double x, double y, double z, double yaw, double size, double size2, double alpha, boolean locked) {
   }
}
