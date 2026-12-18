package com.blockclover.magic;

import java.util.List;

public final class CloverBookSpring {
   public static final double STEP = 0.25;
   static final double LEAN = 16.0;
   static final double MAX_LEAN = 20.0;
   static final double MAX_TURN = 50.0;
   static final double RISE = 0.04;
   static final double SWAY = 0.022;
   static final double TILT = 2.2;
   private static final double[] PERIODS = new double[]{44.0, 27.0, 17.0};
   static final double GAP = 10.0;
   static final double JUMP = 2.0;
   private static final double DEG = Math.PI / 180.0;
   private final CloverBookSpring.State state = new CloverBookSpring.State();
   private final CloverBookSpring.State next = new CloverBookSpring.State();
   private double time = Double.NaN;
   private double lastNow;
   private double lastYaw;
   private final double[] lastAt = new double[3];

   public void reset() {
      this.time = Double.NaN;
   }

   public CloverBookSpring.Pose update(CloverBookMotion spec, double now, double[] at, double yaw, double moveTick, double floatClock, double loop) {
      if (Double.isNaN(this.time)
         || now < this.lastNow
         || now - this.lastNow > 10.0
         || Math.hypot(Math.hypot(at[0] - this.lastAt[0], at[1] - this.lastAt[1]), at[2] - this.lastAt[2]) > 2.0) {
         this.rest(spec, now, at, yaw, moveTick);
      }

      double span = now - this.lastNow;
      double[] a = new double[3];

      while (this.time + 0.25 <= now) {
         double s = this.time + 0.25;
         double k = span > 0.0 ? (s - this.lastNow) / span : 1.0;

         for (int n = 0; n < 3; n++) {
            a[n] = this.lastAt[n] + (at[n] - this.lastAt[n]) * k;
         }

         advance(spec, this.state, this.state, a, this.lastYaw + wrap(yaw - this.lastYaw) * k, moveTick - (now - s));
         this.time = s;
      }

      double k = (now - this.time) / 0.25;
      if (k > 0.0) {
         double ahead = this.time + 0.25 - now;
         double e = span > 0.0 ? ahead / span : 0.0;

         for (int n = 0; n < 3; n++) {
            a[n] = at[n] + (at[n] - this.lastAt[n]) * e;
         }

         advance(spec, this.state, this.next, a, yaw + wrap(yaw - this.lastYaw) * e, moveTick + ahead);
      } else {
         this.next.set(this.state);
      }

      this.lastNow = now;
      this.lastYaw = yaw;
      System.arraycopy(at, 0, this.lastAt, 0, 3);
      return pose(spec, this.state, this.next, k, at, yaw, moveTick, floatClock, loop);
   }

   private void rest(CloverBookMotion spec, double now, double[] at, double yaw, double moveTick) {
      double[][] key = keysAt(spec.keys(), moveTick);
      double[] o = rotY(key[0], yaw);

      for (int n = 0; n < 3; n++) {
         this.state.p[n] = at[n] + o[n];
         this.state.v[n] = 0.0;
         this.state.r[n] = key[1][n];
         this.state.rv[n] = 0.0;
      }

      this.state.f = yaw;
      this.state.fv = 0.0;
      this.time = now;
      this.lastNow = now;
      this.lastYaw = yaw;
      System.arraycopy(at, 0, this.lastAt, 0, 3);
   }

   private static void advance(CloverBookMotion spec, CloverBookSpring.State s, CloverBookSpring.State out, double[] at, double yaw, double tick) {
      double w = spec.stiffness();
      double z = spec.damping();
      double maxLag = spec.maxLag();
      double[][] key = keysAt(spec.keys(), tick);
      double[] o = rotY(key[0], yaw);
      double[] q = new double[]{at[0] + o[0], at[1] + o[1], at[2] + o[2]};
      double[] p = new double[3];
      double[] v = new double[3];

      for (int n = 0; n < 3; n++) {
         v[n] = s.v[n] + (w * w * (q[n] - s.p[n]) - 2.0 * z * w * s.v[n]) * 0.25;
         p[n] = s.p[n] + v[n] * 0.25;
         double rv = s.rv[n] + (w * w * (key[1][n] - s.r[n]) - 2.0 * z * w * s.rv[n]) * 0.25;
         out.r[n] = s.r[n] + rv * 0.25;
         out.rv[n] = rv;
      }

      double fv = s.fv + (w * w * wrap(yaw - s.f) - 2.0 * z * w * s.fv) * 0.25;
      double[] d = new double[]{p[0] - q[0], p[1] - q[1], p[2] - q[2]};
      double len = Math.hypot(Math.hypot(d[0], d[1]), d[2]);
      if (len > maxLag) {
         double[] u = new double[]{d[0] / len, d[1] / len, d[2] / len};
         double outward = v[0] * u[0] + v[1] * u[1] + v[2] * u[2];

         for (int n = 0; n < 3; n++) {
            p[n] = q[n] + u[n] * maxLag;
            if (outward > 0.0) {
               v[n] -= outward * u[n];
            }
         }
      }

      System.arraycopy(p, 0, out.p, 0, 3);
      System.arraycopy(v, 0, out.v, 0, 3);
      out.f = s.f + fv * 0.25;
      out.fv = fv;
   }

   private static CloverBookSpring.Pose pose(
      CloverBookMotion spec, CloverBookSpring.State a, CloverBookSpring.State b, double k, double[] at, double yaw, double tick, double floatClock, double loop
   ) {
      double[] p = new double[3];
      double[] r = new double[3];

      for (int n = 0; n < 3; n++) {
         p[n] = a.p[n] + (b.p[n] - a.p[n]) * k;
         r[n] = a.r[n] + (b.r[n] - a.r[n]) * k;
      }

      double f = a.f + (b.f - a.f) * k;
      double[] o = rotY(keysAt(spec.keys(), tick)[0], yaw);
      double[] q = new double[]{at[0] + o[0], at[1] + o[1], at[2] + o[2]};
      double[][] fl = floatAt(floatClock, loop, spec.floatScale());
      double wt = weightAt(spec.weight(), tick);
      double[] d = rotY(new double[]{p[0] - q[0], p[1] - q[1], p[2] - q[2]}, -yaw);
      double[] fo = rotY(fl[0], yaw);
      double[] offset = new double[3];

      for (int n = 0; n < 3; n++) {
         offset[n] = (p[n] - at[n] + fo[n]) * wt;
      }

      double[] tilt = new double[]{
         (r[0] + fl[1][0] - clamp(16.0 * d[2], 20.0)) * wt,
         (r[1] + fl[1][1] + clamp(wrap(f - yaw) / (Math.PI / 180.0), 50.0)) * wt,
         (r[2] + fl[1][2] + clamp(16.0 * d[0], 20.0)) * wt
      };
      return new CloverBookSpring.Pose(offset, tilt, yaw, Math.hypot(Math.hypot(d[0], d[1]), d[2]) * wt);
   }

   static double[][] keysAt(List<CloverBookMotion.Key> keys, double tick) {
      if (keys.isEmpty()) {
         return new double[][]{new double[3], new double[3]};
      } else {
         int i = 1;

         while (i < keys.size() && tick >= keys.get(i).tick()) {
            i++;
         }

         CloverBookMotion.Key a = keys.get(i - 1);
         CloverBookMotion.Key b = keys.get(Math.min(i, keys.size() - 1));
         double k = b != a && !(tick <= a.tick()) ? ease(b.ease(), (tick - a.tick()) / (b.tick() - a.tick())) : 0.0;
         double[] o = new double[3];
         double[] r = new double[3];

         for (int n = 0; n < 3; n++) {
            o[n] = a.offset()[n] + (b.offset()[n] - a.offset()[n]) * k;
            r[n] = a.tilt()[n] + (b.tilt()[n] - a.tilt()[n]) * k;
         }

         return new double[][]{o, r};
      }
   }

   static double weightAt(List<CloverBookMotion.Weight> track, double tick) {
      if (track.isEmpty()) {
         return 1.0;
      } else {
         int i = 1;

         while (i < track.size() && tick >= track.get(i).tick()) {
            i++;
         }

         CloverBookMotion.Weight a = track.get(i - 1);
         CloverBookMotion.Weight b = track.get(Math.min(i, track.size() - 1));
         return b != a && !(tick <= a.tick()) ? a.value() + (b.value() - a.value()) * ease(b.ease(), (tick - a.tick()) / (b.tick() - a.tick())) : a.value();
      }
   }

   static double[][] floatAt(double clock, double loop, double scale) {
      double[] ph = new double[3];

      for (int n = 0; n < 3; n++) {
         double period = loop > 0.0 ? loop / Math.max(1L, Math.round(loop / PERIODS[n])) : PERIODS[n];
         ph[n] = (Math.PI * 2) * clock / period;
      }

      double a = ph[0];
      double b = ph[1];
      double c = ph[2];
      return new double[][]{
         {
               0.022 * scale * (Math.sin(c + 0.6) * 0.5 + Math.sin(b + 4.0)),
               0.04 * scale * (0.62 * Math.sin(a) + 0.28 * Math.sin(b + 1.3) + 0.2 * Math.sin(c + 2.1)),
               0.022 * scale * (0.8 * Math.sin(a + 2.4) + 0.4 * Math.sin(c + 5.1))
         },
         {2.2 * scale * (0.7 * Math.sin(b + 0.9) + 0.4 * Math.sin(c)), 2.2 * scale * 1.4 * Math.sin(a + 1.7), 2.2 * scale * Math.sin(a + 3.3)}
      };
   }

   static double ease(String ease, double k) {
      return switch (ease) {
         case "linear" -> k;
         case "in" -> k * k;
         case "out" -> 1.0 - (1.0 - k) * (1.0 - k);
         default -> k < 0.5 ? 2.0 * k * k : 1.0 - 2.0 * (1.0 - k) * (1.0 - k);
      };
   }

   static double wrap(double a) {
      return a - (Math.PI * 2) * Math.round(a / (Math.PI * 2));
   }

   static double[] rotY(double[] v, double a) {
      double c = Math.cos(a);
      double s = Math.sin(a);
      return new double[]{v[0] * c + v[2] * s, v[1], -v[0] * s + v[2] * c};
   }

   private static double clamp(double v, double m) {
      return Math.max(-m, Math.min(m, v));
   }

   public record Pose(double[] offset, double[] tilt, double yaw, double lag) {
      public CloverBookSpring.Pose share(double share) {
         return share == 1.0
            ? this
            : new CloverBookSpring.Pose(new double[]{this.offset[0] * share, this.offset[1] * share, this.offset[2] * share}, this.tilt, this.yaw, this.lag);
      }

      public double[] matrix() {
         double x = this.tilt[0] * (Math.PI / 180.0);
         double y = this.tilt[1] * (Math.PI / 180.0);
         double z = this.tilt[2] * (Math.PI / 180.0);
         double[] local = mul(
            mul(new double[]{Math.cos(z), -Math.sin(z), 0.0, Math.sin(z), Math.cos(z), 0.0, 0.0, 0.0, 1.0}, ry(y)),
            new double[]{1.0, 0.0, 0.0, 0.0, Math.cos(x), -Math.sin(x), 0.0, Math.sin(x), Math.cos(x)}
         );
         return mul(mul(ry(this.yaw), local), ry(-this.yaw));
      }

      public double[] point(double[] q, double[] c) {
         double[] d = turn(this.matrix(), new double[]{q[0] - c[0], q[1] - c[1], q[2] - c[2]});
         return new double[]{d[0] + c[0] + this.offset[0], d[1] + c[1] + this.offset[1], d[2] + c[2] + this.offset[2]};
      }

      private static double[] ry(double a) {
         return new double[]{Math.cos(a), 0.0, Math.sin(a), 0.0, 1.0, 0.0, -Math.sin(a), 0.0, Math.cos(a)};
      }

      private static double[] mul(double[] a, double[] b) {
         double[] o = new double[9];

         for (int i = 0; i < 3; i++) {
            for (int j = 0; j < 3; j++) {
               o[i * 3 + j] = a[i * 3] * b[j] + a[i * 3 + 1] * b[3 + j] + a[i * 3 + 2] * b[6 + j];
            }
         }

         return o;
      }

      public static double[] turn(double[] r, double[] v) {
         return new double[]{r[0] * v[0] + r[1] * v[1] + r[2] * v[2], r[3] * v[0] + r[4] * v[1] + r[5] * v[2], r[6] * v[0] + r[7] * v[1] + r[8] * v[2]};
      }
   }

   private static final class State {
      final double[] p = new double[3];
      final double[] v = new double[3];
      final double[] r = new double[3];
      final double[] rv = new double[3];
      double f;
      double fv;

      void set(CloverBookSpring.State s) {
         System.arraycopy(s.p, 0, this.p, 0, 3);
         System.arraycopy(s.v, 0, this.v, 0, 3);
         System.arraycopy(s.r, 0, this.r, 0, 3);
         System.arraycopy(s.rv, 0, this.rv, 0, 3);
         this.f = s.f;
         this.fv = s.fv;
      }
   }
}
