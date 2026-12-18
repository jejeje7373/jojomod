package com.blockclover.client.character;

import java.util.List;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

final class CloakMotion {
   static final double TICK = 0.05;
   static final int UP = 0;
   static final int UP_V = 1;
   static final int TIP = 2;
   static final int TIP_V = 3;
   static final int SWAY = 4;
   static final int SWAY_V = 5;
   static final int FLUTTER = 6;
   static final int WIND = 7;
   static final int GAIT = 8;
   static final int AMOUNT = 9;
   static final int STATE_SIZE = 10;
   static final int IN_FORWARD = 0;
   static final int IN_STRAFE = 1;
   static final int IN_UP = 2;
   static final int IN_TURN = 3;
   static final int IN_GAIT = 4;
   static final int IN_AMOUNT = 5;
   static final int IN_KICK = 6;
   static final int IN_KICK_SIDE = 7;
   static final int IN_AGE = 8;
   static final int IN_SEED = 9;
   static final int INPUT_SIZE = 10;
   static final CloakMotion.Cloth HEAVY = new CloakMotion.Cloth(
      1.0, 0.52, 0.8, 0.45, 1.45, 0.95, 6.5, 0.9, 9.0, 0.3, 1.15, 1.4, 0.018, 2.6, 0.03, 0.028, 0.9, 0.42, 0.1, 0.15, 0.3, 0.25
   );
   static final CloakMotion.Cloth CLOAK = new CloakMotion.Cloth(
      1.2, 0.5, 0.95, 0.42, 1.45, 0.95, 5.8, 0.95, 8.0, 0.36, 1.2, 1.5, 0.024, 3.0, 0.045, 0.034, 1.1, 0.4, 0.13, 0.19, 0.36, 0.3
   );
   static final CloakMotion.Cloth LIGHT = new CloakMotion.Cloth(
      1.4, 0.48, 1.1, 0.4, 1.5, 1.0, 5.2, 1.0, 6.5, 0.45, 1.25, 1.6, 0.032, 3.6, 0.07, 0.042, 1.3, 0.36, 0.16, 0.24, 0.42, 0.35
   );
   static final CloakMotion.Cloth COAT = new CloakMotion.Cloth(
      1.9, 0.55, 1.5, 0.45, 1.4, 0.42, 5.0, 0.6, 8.0, 0.2, 0.7, 0.95, 0.012, 1.8, 0.03, 0.03, 1.6, 0.5, 0.06, 0.09, 0.18, 0.2
   );
   static final CloakMotion.Cloth CAPELET = new CloakMotion.Cloth(
      1.8, 0.88, 1.5, 0.85, 1.04, 0.52, 4.4, 0.24, 8.0, 0.12, 0.32, 0.34, 0.01, 0.55, 0.008, 0.01, 1.5, 0.8, 0.03, 0.04, 0.08, 0.15
   );
   static final List<CloakMotion.Fit> FITS = List.of(
      new CloakMotion.Fit("fuegoleonCoatBack", HEAVY, 22.5, 1.8, 2.3),
      new CloakMotion.Fit("kaiserCapeBack", HEAVY, 22.5, 2.4, 2.6),
      new CloakMotion.Fit("williamCoatBack", HEAVY, 22.5, 2.6, 2.0),
      new CloakMotion.Fit("nozelCapeBack", CLOAK, 22.5, 1.4, 2.0),
      new CloakMotion.Fit("charlotteCoatBack", CLOAK, 22.5, 2.4, 2.2),
      new CloakMotion.Fit("revchiCoatBack", CLOAK, 22.5, 3.0, 2.0),
      new CloakMotion.Fit("dorothyCoatBack", LIGHT, 22.5, 1.9, 2.5),
      new CloakMotion.Fit("rillCoat", COAT, 21.0, 2.9, 2.6),
      new CloakMotion.Fit("squadBullHood", CAPELET, 23.4, 18.35, 2.5),
      new CloakMotion.Fit("squadDawnBack", CAPELET, 23.9, 17.6, 2.2),
      new CloakMotion.Fit("squadLionBack", HEAVY, 23.9, 6.75, 2.5),
      new CloakMotion.Fit("squadEagleBack", CLOAK, 23.9, 5.0, 3.38),
      new CloakMotion.Fit("squadRoseBack", CLOAK, 23.9, 7.4, 3.38),
      new CloakMotion.Fit("squadMantisBack", CAPELET, 23.9, 15.8, 3.38),
      new CloakMotion.Fit("squadOrcaBack", HEAVY, 23.9, 4.35, 3.38),
      new CloakMotion.Fit("squadPeacockBack", LIGHT, 23.9, 7.1, 3.38),
      new CloakMotion.Fit("squadDeerBack", CAPELET, 23.9, 14.3, 3.38)
   );
   private static final Pattern CLOAK_BONE = Pattern.compile(
      "^squad|^(fuegoleon|kaiser|william|nozel|charlotte|revchi|dorothy)(Coat|Cape|Mantle|Feather|Train)|^rillCoat$|^(cloakMantle|captainMantle|captainTrain|nozelMantle|nozelTrain|kaiserTrain|peacockTrain|fuegoleonTrain)(Right|Left)$"
   );

   private CloakMotion() {
   }

   static boolean isCloakBone(String bone) {
      return CLOAK_BONE.matcher(bone).find();
   }

   @Nullable
   static CloakMotion.Fit fit(String bone) {
      for (CloakMotion.Fit fit : FITS) {
         if (fit.bone.equals(bone)) {
            return fit;
         }
      }

      return null;
   }

   private static double smooth(double x, double lo, double hi) {
      double t = Math.min(1.0, Math.max(0.0, (x - lo) / (hi - lo)));
      return t * t * (3.0 - 2.0 * t);
   }

   private static double ratio(double v, double half) {
      return v * v / (v * v + half * half);
   }

   private static void spring(double[] state, int i, double target, double freq, double damp) {
      double omega = (Math.PI * 2) * freq;
      double w = omega * Math.sqrt(1.0 - damp * damp);
      double decay = Math.exp(-damp * omega * 0.05);
      double d = state[i] - target;
      double k = (state[i + 1] + damp * omega * d) / w;
      double c = Math.cos(w * 0.05);
      double s = Math.sin(w * 0.05);
      state[i] = target + decay * (d * c + k * s);
      state[i + 1] = decay * ((k * w - damp * omega * d) * c - (d * w + damp * omega * k) * s);
   }

   private static void land(double[] state, int i, double rebound) {
      if (!(state[i] >= 0.0)) {
         state[i] = -state[i] * rebound;
         state[i + 1] = Math.abs(state[i + 1]) * rebound;
      }
   }

   static void step(double[] state, double[] input, CloakMotion.Cloth cloth) {
      double forward = Math.max(0.0, input[0]);
      double fall = Math.max(0.0, -input[2]);
      double rise = Math.max(0.0, input[2]);
      double age = input[8];
      double seed = input[9];
      double held = (cloth.trail * ratio(forward, cloth.v0) + cloth.lift * ratio(fall, cloth.vFall) + cloth.flare * ratio(input[3], 4.0))
         * (1.0 - 0.55 * ratio(rise, 6.0));
      double breath = cloth.idle * (1.0 + Math.sin(age * 0.105 + seed));
      double target = Math.min(cloth.maxUp, held + breath);
      state[1] += cloth.kick * input[6];
      state[3] += cloth.kick * 1.3 * input[6];
      state[5] += cloth.kick * 0.5 * input[6] * input[7];
      spring(state, 0, target, cloth.freq, cloth.damp);
      land(state, 0, cloth.rebound);
      spring(state, 2, Math.min(cloth.maxTip, state[0] * cloth.tipGain), cloth.tipFreq, cloth.tipDamp);
      land(state, 2, cloth.rebound);
      double side = -(cloth.strafe * input[1] + cloth.turn * input[3]) / 5.0 + cloth.idle * 0.8 * Math.sin(age * 0.071 + seed * 1.7);
      spring(state, 4, Math.min(cloth.maxSway, Math.max(-cloth.maxSway, side)), cloth.swayFreq, cloth.swayDamp);
      double wind = ratio(Math.sqrt(forward * forward + fall * fall + input[1] * input[1]), 5.0);
      state[7] += (wind - state[7]) * 0.3;
      state[6] += (1.6 + 9.5 * state[7]) * 0.05 * 2.0 * Math.PI * 0.32;
      state[8] = input[4];
      state[9] += (input[5] - state[9]) * 0.4;
   }

   static void blend(double[] out, double[] previous, double[] state, double partial) {
      for (int i = 0; i < 10; i++) {
         out[i] = previous[i] + (state[i] - previous[i]) * partial;
      }

      double t = partial;
      double t2 = partial * partial;
      double t3 = t2 * partial;

      for (int i = 0; i <= 4; i += 2) {
         out[i] = (2.0 * t3 - 3.0 * t2 + 1.0) * previous[i]
            + (t3 - 2.0 * t2 + t) * 0.05 * previous[i + 1]
            + (3.0 * t2 - 2.0 * t3) * state[i]
            + (t3 - t2) * 0.05 * state[i + 1];
      }
   }

   static void deform(double[] out, double x, double y, double z, double bx, double by, double bz, double[] pose, CloakMotion.Cloth cloth, CloakMotion.Fit fit) {
      CloakMotion.Swing swing = new CloakMotion.Swing();
      swing.set(pose, cloth);
      new CloakMotion.Point(x, y, z, fit).deform(swing, bx, by, bz);
      out[0] = swing.x;
      out[1] = swing.y;
      out[2] = swing.z;
      out[3] = swing.angle;
   }

   record Cloth(
      double freq,
      double damp,
      double tipFreq,
      double tipDamp,
      double tipGain,
      double trail,
      double v0,
      double lift,
      double vFall,
      double flare,
      double maxUp,
      double maxTip,
      double idle,
      double kick,
      double flutter,
      double bounce,
      double swayFreq,
      double swayDamp,
      double strafe,
      double turn,
      double maxSway,
      double rebound
   ) {
   }

   record Fit(String bone, CloakMotion.Cloth cloth, double pin, double hem, double hinge) {
   }

   static final class Point {
      final boolean moves;
      private final double y;
      private final double z;
      private final double pin;
      private final double hinge;
      private final double down;
      private final double back;
      private final double low;
      private final double rear;
      private final double free;
      private final double sway;
      private final double up;
      private final double tip;
      private final double flutterSin;
      private final double flutterCos;
      private final double bounceSin;
      private final double bounceCos;
      private final double side;

      Point(double x, double y, double z, CloakMotion.Fit fit) {
         this.y = y;
         this.z = z;
         this.pin = fit.pin;
         this.hinge = fit.hinge;
         this.down = this.pin - y;
         this.back = z - this.hinge;
         this.low = CloakMotion.smooth(Math.abs(x), 5.0, 6.5) * CloakMotion.smooth(11.5 - y, 0.0, 3.0);
         this.rear = CloakMotion.smooth(z, 0.2, this.hinge);
         this.free = CloakMotion.smooth(z, this.hinge - 0.5, this.hinge + 0.5);
         this.sway = Math.max(0.0, 13.0 - y) * 0.45;
         this.moves = this.down > 0.0 && (this.low > 0.0 || this.rear > 0.0);
         double s = Math.min(1.0, this.down / (this.pin - fit.hem));
         this.up = CloakMotion.smooth(s, 0.0, 0.5);
         this.tip = s * this.up;
         double phase = 0.28 * x - 5.2 * s;
         this.flutterSin = s * Math.cos(phase);
         this.flutterCos = s * Math.sin(phase);
         this.bounceSin = s * Math.cos(3.1 * s);
         this.bounceCos = -s * Math.sin(3.1 * s);
         this.side = x / 8.0 * s;
      }

      void deform(CloakMotion.Swing to, double bx, double by, double bz) {
         to.x = bx;
         to.y = by;
         to.z = bz;
         to.angle = 0.0;
         if (this.moves) {
            double held = this.low;
            double loose = this.rear;
            if (bz < this.z) {
               held *= 1.0 - CloakMotion.smooth(this.z - bz, 0.0, 0.8);
               loose = CloakMotion.smooth(bz, 0.2, this.hinge);
            }

            loose = Math.max(loose, held);
            if (!(loose <= 0.0)) {
               double angle = (
                     this.up * to.up
                        + this.tip * to.tip
                        + this.flutterSin * to.flutterSin
                        + this.flutterCos * to.flutterCos
                        + this.bounceSin * to.bounceSin
                        + this.bounceCos * to.bounceCos
                        + this.side * to.sway
                  )
                  * loose;
               to.angle = angle;
               to.turn();
               double bend = Math.max(0.0, bz - this.z);
               double share = Math.max(this.free, held);
               to.x = bx + to.sway * share * this.sway * (bend == 0.0 ? 1.0 : 1.0 - CloakMotion.smooth(bend, 0.0, 1.5));
               double swing = this.hinge + this.back * to.cos + this.down * to.sin - this.z;
               if (swing <= 0.0) {
                  to.angle = 0.0;
               } else {
                  double lift = Math.max(0.0, this.pin - this.down * to.cos + this.back * to.sin - this.y) * share;
                  if (bend == 0.0) {
                     to.y = by + lift;
                     to.z = bz + swing;
                  } else {
                     double part = swing / (swing + bend);
                     double s2 = swing * swing;
                     double b2 = bend * bend;
                     to.y = by + lift * part * part;
                     to.z = bz - bend + Math.sqrt(Math.sqrt(s2 * s2 + b2 * b2));
                  }
               }
            }
         }
      }
   }

   static final class Swing {
      private double up;
      private double tip;
      private double sway;
      private double flutterSin;
      private double flutterCos;
      private double bounceSin;
      private double bounceCos;
      double x;
      double y;
      double z;
      double angle;
      double sin;
      double cos;

      void set(double[] pose, CloakMotion.Cloth cloth) {
         this.up = pose[0];
         this.tip = pose[2] - pose[0];
         this.sway = pose[4];
         double flutter = cloth.flutter * pose[7];
         double bounce = cloth.bounce * pose[9];
         this.flutterSin = flutter * Math.sin(pose[6]);
         this.flutterCos = flutter * Math.cos(pose[6]);
         this.bounceSin = bounce * Math.sin(2.0 * pose[8]);
         this.bounceCos = bounce * Math.cos(2.0 * pose[8]);
      }

      private void turn() {
         if (Math.abs(this.angle) > 3.2) {
            this.sin = Math.sin(this.angle);
            this.cos = Math.cos(this.angle);
         } else {
            double h = this.angle * 0.5;
            double q = h * h;
            double s = h
               * (
                  1.0
                     + q
                        * (
                           -0.16666666666666666
                              + q
                                 * (
                                    0.008333333333333333
                                       + q * (-1.984126984126984E-4 + q * (2.7557319223985893E-6 + q * (-2.505210838544172E-8 + q / 6.227021E9F)))
                                 )
                        )
               );
            double c = 1.0
               + q
                  * (
                     -0.5
                        + q
                           * (
                              0.041666666666666664
                                 + q
                                    * (
                                       -0.001388888888888889
                                          + q * (2.48015873015873E-5 + q * (-2.755731922398589E-7 + q * (2.08767569878681E-9 - q / 8.71782912E10)))
                                    )
                           )
                  );
            this.sin = 2.0 * s * c;
            this.cos = 1.0 - 2.0 * s * s;
         }
      }
   }
}
