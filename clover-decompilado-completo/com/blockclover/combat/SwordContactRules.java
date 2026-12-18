package com.blockclover.combat;

public final class SwordContactRules {
   public static final double HILT_Z = 0.0;
   public static final double SHOULDER_Z = -26.0;
   public static final double TIP_Z = -36.5;
   public static final double BLADE_HALF_WIDTH = 4.82;
   public static final double POINT_HALF_WIDTH = 2.4;
   public static final int SUBSTEPS = 8;
   public static final double CUT_SPEED = 0.3;
   public static final int CUT_BEFORE_MAX = 8;
   public static final int CUT_AFTER_MAX = 4;
   public static final double CONE_GAP = 0.95;
   public static final double CONE_HALF_ANGLE = 55.0;
   public static final double CONE_BELOW = 0.6;
   public static final double CONE_ABOVE = 2.2;
   public static final int FOLLOW_LOCK_FRAMES = 6;
   public static final double FOLLOW_DEG_PER_FRAME = 7.5;
   public static final double INTERP_MS = 100.0;
   public static final double REWIND_CAP_MS = 150.0;
   public static final int DODGE_GUARD_TICKS = 10;
   private static final double PIXEL = 0.05859375;
   public static final double CHASE_GAIN = 2.5;
   public static final double CHASE_MAX = 1.0;
   public static final double CHASE_RAMP_FRAMES = 3.0;
   public static final double CHASE_SPEED = 0.5;
   public static final double CHASE_MIN_FLED = 0.1;
   public static final double CHASE_AWAY = 0.7;
   public static final double CHASE_PIN = 0.25;
   public static final double CHASE_PEEL = 0.06;
   public static final double CHASE_LIFT = 0.14;

   private SwordContactRules() {
   }

   public static double[] point(double[] pose, double y, double z, double[] feet, double yawDeg, double scale) {
      double lx = pose[0] + pose[3] * y + pose[6] * z;
      double ly = pose[1] + pose[4] * y + pose[7] * z;
      double lz = pose[2] + pose[5] * y + pose[8] * z;
      double a = Math.toRadians(180.0 - yawDeg);
      double c = Math.cos(a);
      double s = Math.sin(a);
      double k = 0.05859375 * scale;
      return new double[]{feet[0] + (c * lx + s * lz) * k, feet[1] + ly * k, feet[2] + (-s * lx + c * lz) * k};
   }

   public static double[] blend(double[] a, double[] b, double t) {
      double[] out = new double[9];

      for (int i = 0; i < 9; i++) {
         out[i] = a[i] + (b[i] - a[i]) * t;
      }

      for (int axis = 3; axis < 9; axis += 3) {
         double la = Math.sqrt(a[axis] * a[axis] + a[axis + 1] * a[axis + 1] + a[axis + 2] * a[axis + 2]);
         double lo = Math.sqrt(out[axis] * out[axis] + out[axis + 1] * out[axis + 1] + out[axis + 2] * out[axis + 2]);
         if (!(lo < 1.0E-9)) {
            for (int i = 0; i < 3; i++) {
               out[axis + i] = out[axis + i] * (la / lo);
            }
         }
      }

      return out;
   }

   public static boolean touches(double[] pose, double[] feet, double yawDeg, double scale, double[] box) {
      double[] hilt = point(pose, 0.0, 0.0, feet, yawDeg, scale);
      double[] shoulder = point(pose, 0.0, -26.0, feet, yawDeg, scale);
      double[] tip = point(pose, 0.0, -36.5, feet, yawDeg, scale);
      return segmentMeets(hilt, shoulder, box, 0.28242187500000004 * scale) || segmentMeets(shoulder, tip, box, 0.140625 * scale);
   }

   public static boolean sweeps(double[] from, double[] to, double[] feetFrom, double[] feetTo, double yawFrom, double yawTo, double scale, double[] box) {
      for (int k = 1; k <= 8; k++) {
         double t = k / 8.0;
         double[] feet = new double[]{
            feetFrom[0] + (feetTo[0] - feetFrom[0]) * t, feetFrom[1] + (feetTo[1] - feetFrom[1]) * t, feetFrom[2] + (feetTo[2] - feetFrom[2]) * t
         };
         if (touches(blend(from, to, t), feet, yawFrom + wrap(yawTo - yawFrom) * t, scale, box)) {
            return true;
         }
      }

      return false;
   }

   static boolean segmentMeets(double[] a, double[] b, double[] box, double r) {
      double t0 = 0.0;
      double t1 = 1.0;

      for (int i = 0; i < 3; i++) {
         double lo = box[i] - r;
         double hi = box[i + 3] + r;
         double d = b[i] - a[i];
         if (Math.abs(d) < 1.0E-12) {
            if (a[i] < lo || a[i] > hi) {
               return false;
            }
         } else {
            double u = (lo - a[i]) / d;
            double v = (hi - a[i]) / d;
            if (u > v) {
               double w = u;
               u = v;
               v = w;
            }

            t0 = Math.max(t0, u);
            t1 = Math.min(t1, v);
            if (t0 > t1) {
               return false;
            }
         }
      }

      return true;
   }

   public static int[] cutWindow(double[][] tips, int firstFrame, int contactFrame, double scale) {
      int c = contactFrame - firstFrame;
      int from = c;
      int to = c;

      while (from > 0 && c - from < 8 && speed(tips, from) >= 0.3 * scale) {
         from--;
      }

      while (to + 1 < tips.length && to - c < 4 && speed(tips, to + 1) >= 0.3 * scale) {
         to++;
      }

      return new int[]{firstFrame + from, firstFrame + to};
   }

   private static double speed(double[][] tips, int i) {
      double x = tips[i][0] - tips[i - 1][0];
      double y = tips[i][1] - tips[i - 1][1];
      double z = tips[i][2] - tips[i - 1][2];
      return Math.sqrt(x * x + y * y + z * z);
   }

   public static int landsAt(int metFrame, int contactFrame) {
      return Math.max(metFrame, contactFrame);
   }

   public static boolean inCone(double[] attacker, double yawDeg, double[] box, double scale) {
      double gx = Math.max(0.0, Math.max(attacker[0] - box[3], box[0] - attacker[3]));
      double gz = Math.max(0.0, Math.max(attacker[2] - box[5], box[2] - attacker[5]));
      if (gx * gx + gz * gz > 0.9025 * scale * scale) {
         return false;
      } else {
         double feetY = attacker[1];
         if (!(box[4] < feetY - 0.6 * scale) && !(box[1] > feetY + 2.2 * scale)) {
            double ax = (attacker[0] + attacker[3]) / 2.0;
            double az = (attacker[2] + attacker[5]) / 2.0;
            double dx = (box[0] + box[3]) / 2.0 - ax;
            double dz = (box[2] + box[5]) / 2.0 - az;
            if (dx * dx + dz * dz < 1.0E-8) {
               return true;
            } else {
               double toward = Math.toDegrees(Math.atan2(-dx, dz));
               double radius = 0.5 * Math.hypot(box[3] - box[0], box[5] - box[2]);
               double widen = Math.toDegrees(Math.asin(Math.min(1.0, radius / Math.max(0.001, Math.hypot(dx, dz)))));
               return Math.abs(wrap(toward - yawDeg)) <= 55.0 + widen;
            }
         } else {
            return false;
         }
      }
   }

   public static double follow(double yawDeg, double targetYawDeg, int frame, int contactFrame, double frames) {
      if (frame > contactFrame - 6) {
         return wrap(yawDeg);
      } else {
         double turn = wrap(targetYawDeg - yawDeg);
         double max = 7.5 * frames;
         return wrap(yawDeg + Math.max(-max, Math.min(max, turn)));
      }
   }

   public static double chaseFled(double fled, double moved, double pace, double ticksLeft) {
      return fled > 0.0 && fled >= 0.7 * moved ? fled + Math.max(0.0, pace) * Math.max(0.0, ticksLeft) : 0.0;
   }

   public static double chase(
      int strike, double frame, double contactFrame, double step, double fled, double gap, double standGap, double spent, double scale, double ticks
   ) {
      double lock = contactFrame - 6.0;
      if (strike == 0 && !(frame >= lock) && !(step <= 0.0) && !(fled < 0.1 * scale)) {
         double late = Math.max(0.0, 1.0 - (lock - frame) / 3.0);
         double gain = 2.5 * (1.0 - late * late);
         return Math.max(
            0.0, Math.min(Math.min(Math.min(step * gain, 0.5 * scale * ticks - step), 1.0 * scale - spent), Math.min(fled - spent, gap - standGap * scale))
         );
      } else {
         return 0.0;
      }
   }

   public static double[] chaseFeet(double frame, double spent, double scale) {
      double pin = Math.min(Math.max(0.0, spent), 0.25 * scale);
      double step = ease((frame - 9.0) / 4.0);
      double trail = ease((spent / scale - 0.19) / 0.06) * (1.0 - ease((frame - 11.0) / 2.0));
      return new double[]{
         pin * (1.0 - step), 0.14 * scale * Math.max(trail, Math.sin(Math.PI * step) * pin / (0.25 * scale)), pin * (1.0 - ease((frame - 5.0) / 4.0))
      };
   }

   public static double[] stepLeg(double[] hip, double[] knee, double[] sole, double[] shift) {
      double[] thigh = new double[3];
      double[] to = new double[3];
      double[] out = new double[6];
      double l1 = 0.0;
      double l2 = 0.0;
      double far = 0.0;
      double across = 0.0;
      double n = 0.0;

      for (int i = 0; i < 3; i++) {
         thigh[i] = knee[i] - hip[i];
         to[i] = sole[i] + shift[i] - hip[i];
         l1 += thigh[i] * thigh[i];
         l2 += (sole[i] - knee[i]) * (sole[i] - knee[i]);
         far += to[i] * to[i];
      }

      l1 = Math.sqrt(l1);
      l2 = Math.sqrt(l2);
      far = far == 0.0 ? 1.0 : Math.sqrt(far);
      double d = Math.max(Math.abs(l1 - l2) + 0.01, Math.min(l1 + l2 - 0.01, far));
      double along = (l1 * l1 + d * d - l2 * l2) / (2.0 * d);

      for (int i = 0; i < 3; i++) {
         across += thigh[i] * to[i] / far;
      }

      for (int i = 0; i < 3; i++) {
         thigh[i] -= to[i] / far * across;
         n += thigh[i] * thigh[i];
      }

      n = Math.sqrt(n);
      double bend = Math.sqrt(Math.max(0.0, l1 * l1 - along * along));

      for (int i = 0; i < 3; i++) {
         out[i] = hip[i] + to[i] / far * along + (n > 1.0E-8 ? thigh[i] / n * bend : 0.0);
         out[3 + i] = hip[i] + to[i] / far * d;
      }

      return out;
   }

   private static double ease(double u) {
      double t = Math.clamp(u, 0.0, 1.0);
      return t * t * (3.0 - 2.0 * t);
   }

   public static int rewindTicks(double pingMs) {
      return (int)Math.floor(Math.min(Math.max(0.0, pingMs) / 2.0 + 100.0, 150.0) / 50.0 + 1.0E-9);
   }

   public static boolean mayRewind(long now, int ticks, long lastDodgeTick) {
      return ticks > 0 && lastDodgeTick < now - 10L;
   }

   public static double wrap(double deg) {
      double d = deg % 360.0;
      if (d >= 180.0) {
         d -= 360.0;
      }

      if (d < -180.0) {
         d += 360.0;
      }

      return d;
   }
}
