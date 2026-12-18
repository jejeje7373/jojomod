package com.blockclover.magic.motion;

import com.blockclover.magic.CloverMoveCore;
import com.blockclover.magic.CloverMoveMotion;

public final class MimosaPlantMotion implements CloverMoveMotion {
   private static final double[][] ROOTS = new double[][]{
      {14.0, 66.0, 1.0, 0.13, 0.57, 0.0},
      {63.0, 49.0, -1.0, 0.16, 0.62, 2.0},
      {117.0, 59.0, 1.0, 0.11, 0.52, 0.5},
      {166.0, 45.0, -1.0, 0.17, 0.6, 2.5},
      {211.0, 63.0, 1.0, 0.12, 0.55, 0.0},
      {263.0, 47.0, -1.0, 0.15, 0.63, 2.0},
      {319.0, 56.0, 1.0, 0.14, 0.5, 1.0}
   };
   private static final double[] LEAN = new double[]{0.0, 14.0, -14.0};
   private static final double DEVOTION_PIECE = 0.8;

   private static double clamp(double n) {
      return StrictMath.max(0.0, StrictMath.min(1.0, n));
   }

   private static double[] mix(double[] a, double[] b, double u) {
      return new double[]{a[0] + (b[0] - a[0]) * u, a[1] + (b[1] - a[1]) * u, a[2] + (b[2] - a[2]) * u};
   }

   private static double[] sub(double[] a, double[] b) {
      return new double[]{a[0] - b[0], a[1] - b[1], a[2] - b[2]};
   }

   private static double[] unit(double[] v) {
      double len = CloverMoveCore.hypot(v);
      return len == 0.0 ? new double[]{v[0], v[1], v[2]} : new double[]{v[0] / len, v[1] / len, v[2] / len};
   }

   private static double[] cross(double[] a, double[] b) {
      return new double[]{a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]};
   }

   private static double smooth(double x) {
      double c = clamp(x);
      return c * c * (3.0 - 2.0 * c);
   }

   private static double ramp(double a, double b, double x) {
      return smooth((x - a) / (b - a));
   }

   private static double bump(double u, double c, double w) {
      return StrictMath.exp(-StrictMath.pow((u - c) / w, 2.0));
   }

   private static double fract(double n) {
      return n - StrictMath.floor(n);
   }

   static double[] atRecipientEye(CloverMoveMotion.Context c, double tick, double right, double up, double forward) {
      CloverMoveCore.Frame eye = c.recipientFrame("eye", tick);
      if (eye == null) {
         return null;
      } else {
         double[] at = eye.at();
         double[] r = eye.right();
         double[] u = eye.up();
         double[] f = eye.forward();
         return new double[]{
            at[0] + right * r[0] + up * u[0] + forward * f[0],
            at[1] + right * r[1] + up * u[1] + forward * f[1],
            at[2] + right * r[2] + up * u[2] + forward * f[2]
         };
      }
   }

   private static double[] briarSurge(double t, CloverMoveMotion.Context c) {
      double k = c.params().num("k", 0.0);
      double u = (t - k * 0.66) / 11.5;
      if (!(u < 0.0) && !(u > 1.0)) {
         double[] hand = c.anchor("right_hand", c.start());
         double[] foot = c.anchor("target_feet", c.start());
         double tx = foot[0];
         double ty = foot[1] + 1.78;
         double tz = foot[2] + 0.18;
         double dx = tx - hand[0];
         double dz = tz - hand[2];
         double distance = CloverMoveCore.hypot(dx, dz);
         if (distance == 0.0) {
            distance = 1.0;
         }

         double bow = StrictMath.sin(Math.PI * u);
         double phase = (Math.PI * 2) * u + 0.32 * k;
         double lateral = bow * (0.75 + 0.32 * StrictMath.cos(phase));
         return new double[]{
            hand[0] + dx * u - dz * lateral / distance,
            hand[1] + (ty - hand[1]) * u + bow * (1.05 + 0.37 * StrictMath.sin(phase)),
            hand[2] + dz * u + dx * lateral / distance
         };
      } else {
         return null;
      }
   }

   private static double[] briarGuard(double t, CloverMoveMotion.Context c) {
      double k = c.params().num("k", 0.0);
      double[] foot = c.anchor("target_feet", c.start());
      double opening = ramp(3.0 + k, 15.0 + k, t);
      double shed = ramp(22.0, 30.0, t);
      double a = (Math.PI * 2) * k / 3.0 + 0.27 + opening * 0.88 - shed * 0.33;
      double radius = 0.37 + opening * 1.07 + shed * 0.24;
      return new double[]{
         foot[0] + StrictMath.cos(a) * radius, foot[1] + 0.68 + opening * (1.78 + k * 0.1) - shed * 0.82, foot[2] + StrictMath.sin(a) * radius
      };
   }

   private static double[] briarRose(double t, CloverMoveMotion.Context c) {
      double[] foot = c.anchor("target_feet", c.start());
      double opening = ramp(2.0, 17.0, t);
      double shed = ramp(22.0, 30.0, t);
      return new double[]{foot[0] + 0.16 * StrictMath.sin(opening * Math.PI) + shed * 0.15, foot[1] + 1.22 + 1.94 * opening - 0.35 * shed, foot[2] + 0.18};
   }

   private static double[] devotionCorolla(double t, CloverMoveMotion.Context c) {
      double[] anchor = c.anchor("target_feet", c.start() + t);
      double phase = (Math.PI * 2) * c.params().num("k", 0.0) / c.params().num("of", 1.0);
      double rise = clamp((t - 2.0 * StrictMath.sin(phase)) / 15.0);
      double open = rise * rise * (3.0 - 2.0 * rise);
      double fold = clamp((t - 21.0) / 8.0);
      double radius = 0.67 + 0.87 * open - 0.23 * fold;
      double angle = phase + 0.95 * open + 0.32 * fold;
      double height = 0.22 + open * (2.02 + 0.56 * StrictMath.sin(phase)) + 0.21 * fold;
      return new double[]{anchor[0] + radius * StrictMath.cos(angle), anchor[1] + height, anchor[2] + radius * StrictMath.sin(angle)};
   }

   private static double[] devotionSample(double[] start, double[] end, double[] lateral, double bow, double side, double u) {
      double bend = StrictMath.sin(Math.PI * u);
      double flare = side * bow * bend;
      double lift = bend * (side < 0.0 ? 1.31 : 0.83);
      double[] point = mix(start, end, u);
      return new double[]{point[0] + lateral[0] * flare, point[1] + lift, point[2] + lateral[2] * flare};
   }

   private static double[] devotionRunner(double t, CloverMoveMotion.Context c, boolean tangent) {
      double tick = c.start() + t;
      double k = c.params().num("k", 0.0);
      double side = c.params().num("side", 1.0);
      double[] start = c.anchor(side < 0.0 ? "hand" : "offhand", tick);
      double[] end = c.anchor("target", tick);
      double[] direction = sub(end, start);
      double length = CloverMoveCore.hypot(direction);
      if (length < 0.15) {
         return null;
      } else {
         double[] lateral = unit(new double[]{-direction[2], 0.0, direction[0]});
         double bow = StrictMath.min(2.45, length * 0.54);
         double[] lengths = new double[11];
         double[] previous = start;

         for (int i = 1; i <= 10; i++) {
            double[] next = devotionSample(start, end, lateral, bow, side, i / 10.0);
            lengths[i] = lengths[i - 1] + CloverMoveCore.hypot(sub(next, previous));
            previous = next;
         }

         double total = lengths[10];
         double pieces = StrictMath.min(16.0, StrictMath.ceil(total / 0.8));
         double flowers = c.params().num("flowers", 0.0);
         double fraction = flowers != 0.0 ? (k + 0.48) / flowers : (k + 0.5) / pieces;
         double leading = clamp(t / 10.0);
         double trailing = clamp((t - 20.0) / 9.0);
         if (!(fraction > leading) && !(fraction < trailing) && !(fraction >= 1.0)) {
            double distance = fraction * total;
            int interval = 1;

            while (interval < 10 && lengths[interval] < distance) {
               interval++;
            }

            double u = (interval - 1 + (distance - lengths[interval - 1]) / (lengths[interval] - lengths[interval - 1])) / 10.0;
            if (tangent) {
               return unit(
                  sub(
                     devotionSample(start, end, lateral, bow, side, StrictMath.min(1.0, u + 0.01)),
                     devotionSample(start, end, lateral, bow, side, StrictMath.max(0.0, u - 0.01))
                  )
               );
            } else {
               double[] point = devotionSample(start, end, lateral, bow, side, u);
               if (flowers != 0.0) {
                  point[1] += 0.14 + 0.16 * StrictMath.sin(k * 2.4 + t * 0.09);
               }

               return point;
            }
         } else {
            return null;
         }
      }
   }

   private static double[] pollenStream(double t, CloverMoveMotion.Context c) {
      double[] point = c.anchor("target", c.start() + t);
      double u = (c.params().num("k", 0.0) + 1.0) / 3.0;
      double swell = clamp(t / 6.0);
      double wave = StrictMath.sin(t * 0.23 - 2.8 * u);
      return new double[]{point[0] - 0.86 - u * 1.1 * swell, point[1] + 0.27 + u * (0.65 + 0.3 * wave) * swell, point[2] + 0.14 * u * wave};
   }

   private static double[] root(String fn, double t, CloverMoveMotion.Context ctx) {
      int i = fn.charAt(fn.length() - 1) - '0';
      double[] f = ctx.anchor("target_feet", ctx.start() + t);
      if (fn.startsWith("climb")) {
         double u = fract(t / 16.0 + i * 0.5);
         double a = (Math.PI * 2) * (1.75 * u + i * 0.5);
         double k = 1.0 - 0.3 * u;
         return new double[]{f[0] + 0.78 * k * StrictMath.cos(a), f[1] + 0.95 + 0.9 * u, f[2] + 0.58 * k * StrictMath.sin(a)};
      } else {
         double[] r = ROOTS[i];
         boolean head = fn.startsWith("head");
         double u = head ? (t - r[5]) / ((r[1] - 10.5) / 8.0) : fract(t / 14.0 + i * 0.37);
         if (!(u < 0.0) && !(u > 1.0)) {
            double a = r[0] * Math.PI / 180.0;
            double far = r[1] + (10.5 - r[1]) * u;
            double lat = r[2] * 5.5 * StrictMath.sin((Math.PI * 12.0 / 5.0) * (0.12 + 0.88 * u)) * StrictMath.pow(1.0 - u, 0.6);
            double y = -0.9 + 4.4 * bump(u, r[3], 0.075) + 3.0 * bump(u, r[4], 0.09) + 2.4 * smooth((u - 0.86) / 0.14) - 2.6 * (1.0 - smooth(u / 0.05));
            return new double[]{
               f[0] + (far * StrictMath.sin(a) + lat * StrictMath.cos(a)) / 16.0,
               f[1] + StrictMath.max(y, 0.0) / 16.0 + (head ? 0.06 : 0.15),
               f[2] + (far * StrictMath.cos(a) - lat * StrictMath.sin(a)) / 16.0
            };
         } else {
            return null;
         }
      }
   }

   private static MimosaPlantMotion.Braid braid(CloverMoveMotion.Context c, double tick) {
      double[] palms = mix(c.anchor("hand", tick), c.anchor("offhand", tick), 0.5);
      double[] target = c.anchor("target", tick);
      double[] chest = c.anchor("chest", tick);
      if (CloverMoveCore.hypot(target[0] - chest[0], target[2] - chest[2]) < 0.4) {
         return null;
      } else {
         double[] d = unit(sub(target, palms));
         double[] a = new double[]{palms[0] + d[0] * 0.16, palms[1] + d[1] * 0.16 + 0.05, palms[2] + d[2] * 0.16};
         d = unit(sub(target, a));
         double length = CloverMoveCore.hypot(sub(target, a));
         double[] side = cross(d, new double[]{0.0, 1.0, 0.0});
         side = CloverMoveCore.hypot(side) < 1.0E-6 ? new double[]{1.0, 0.0, 0.0} : unit(side);
         return new MimosaPlantMotion.Braid(a, target, side, cross(side, d), length, StrictMath.max(1.0, StrictMath.ceil(length / 0.5 - 0.02)));
      }
   }

   private static boolean snapped(CloverMoveMotion.Context c) {
      return c.params().num("snap", 0.0) != 0.0;
   }

   private static double[] point(MimosaPlantMotion.Braid s, double q, double tick, CloverMoveMotion.Context c) {
      double u = q / s.pieces;
      double v = clamp(u);
      double env = StrictMath.pow(StrictMath.sin(Math.PI * v), 0.8);
      double phase = (Math.PI * 2) * (u * s.length / 3.2 - (tick + c.params().num("lag", 0.0) - c.beat("travel")) / 30.0);
      double amp = 0.04 + 0.006 * s.length;
      double curve = StrictMath.sin(Math.PI * StrictMath.pow(v, 0.7));
      double x = 0.2 * s.length * curve + env * amp * StrictMath.sin(phase);
      double y = 0.07 * s.length * curve + env * 0.6 * amp * StrictMath.cos(phase + 1.3);
      double[] p = mix(s.a, s.b, u);

      for (int i = 0; i < 3; i++) {
         p[i] += s.side[i] * x + s.up[i] * y;
      }

      if (snapped(c)) {
         double e = StrictMath.pow(clamp((tick - c.start()) / 14.0), 2.0);
         double far = 2.0 * StrictMath.min(v, 1.0 - v);
         p = mix(p, v < 0.5 ? s.a : s.b, 0.3 * far * e);
         p[1] = StrictMath.max(c.env().vineFloor(p[0], p[1], p[2]) + 0.06, p[1] - StrictMath.pow(far, 1.5) * e * StrictMath.min(1.3, 0.5 * s.length));
      }

      return p;
   }

   @Override
   public double[] path(String fn, double t, CloverMoveMotion.Context c) {
      if (!fn.startsWith("head") && !fn.startsWith("feed") && !fn.startsWith("climb")) {
         double tick = c.start() + t;
         switch (fn) {
            case "briarSurge":
               return briarSurge(t, c);
            case "briarGuard":
               return briarGuard(t, c);
            case "briarRose":
               return briarRose(t, c);
            case "patientPulsePetal": {
               double life = clamp(t / 21.0);
               double across = c.params().num("side", 1.0) * (0.54 + 0.15 * life);
               double lift = -0.31 + 0.12 * StrictMath.sin(Math.PI * life);
               return atRecipientEye(c, tick, across, lift, 1.31);
            }
            case "patientClosingFlower": {
               double life = clamp(t / c.params().num("duration", 25.0));
               double open = StrictMath.sin(Math.PI * life);
               boolean high = c.params().num("high", 0.0) != 0.0;
               double across = c.params().num("side", 1.0) * (high ? 0.78 - 0.15 * open : 0.43 + 0.15 * life);
               double lift = (high ? 0.08 : -0.36) + 0.19 * open + 0.08 * life;
               return atRecipientEye(c, tick, across, lift, 1.64);
            }
            case "devotionCorolla":
               return devotionCorolla(t, c);
            case "devotionStem":
               return devotionRunner(t, c, false);
            case "devotionHeading":
               double[] dir = devotionRunner(t, c, true);
               return dir == null ? new double[]{0.0, 0.0, -1.0} : dir;
            case "patientShoulderBloom":
               return atRecipientEye(c, tick, -0.62, -0.43, 1.25);
            case "pollenStream":
               return pollenStream(t, c);
            default:
               if (fn.equals("reach")) {
                  double[] p = c.anchor("target", tick);
                  double at = StrictMath.max(0.0, StrictMath.floor(c.env().guideDistance(p) / c.env().reachScale() - 1.0));
                  return t >= at && t < at + c.params().num("ticks", 1.0) ? p : null;
               } else {
                  MimosaPlantMotion.Braid s = braid(c, tick);
                  if (s == null) {
                     return fn.endsWith("Dir") ? new double[]{0.0, 0.0, -1.0} : null;
                  } else if (fn.equals("embrace")) {
                     double u = clamp(t / 15.0);
                     double ease = u * u * (3.0 - 2.0 * u);
                     double[] point = point(s, s.pieces * (0.17 + 0.73 * ease), tick, c);
                     double spread = c.params().num("side", 1.0) * (0.3 + 0.45 * StrictMath.sin(u * Math.PI));
                     double liftx = 0.12 + 0.18 * ease;
                     return new double[]{
                        point[0] + s.side[0] * spread + s.up[0] * liftx,
                        point[1] + s.side[1] * spread + s.up[1] * liftx,
                        point[2] + s.side[2] * spread + s.up[2] * liftx
                     };
                  } else if (fn.equals("stretched")) {
                     double phase = c.params().num("phase", 0.0);
                     double u = ((t + phase) % 24.0 + 24.0) % 24.0 / 24.0;
                     return point(s, s.pieces * (0.2 + 0.74 * u), tick, c);
                  } else if (fn.equals("sapReturn")) {
                     return !(t < 0.0) && !(t > 13.0) ? point(s, s.pieces * (1.0 - clamp(t / 10.0)), tick, c) : null;
                  } else if (fn.equals("pulse")) {
                     double u = t % 24.0 / 11.0;
                     if (u > 1.0) {
                        return null;
                     } else {
                        double[] palms = mix(c.anchor("hand", tick), c.anchor("offhand", tick), 0.5);
                        double[] p = mix(palms, s.b, smooth(u));
                        p[1] += (0.3 + 0.06 * CloverMoveCore.hypot(sub(s.b, palms))) * StrictMath.sin(Math.PI * u);
                        return p;
                     }
                  } else if (fn.equals("shed")) {
                     return point(s, s.pieces * (t / 3.0 % 1.0), tick, c);
                  } else {
                     double since = tick - c.beat("travel");
                     double k = c.params().num("k", 0.0);
                     double off = c.params().num("off", 0.0);
                     double piece = 2.0 * k + c.params().num("odd", 0.0);
                     double rider = (k * 6.0 + off + 0.1 * since) % 18.0;
                     double q = fn.startsWith("piece") ? piece + 0.5 : rider;
                     if (fn.endsWith("Dir")) {
                        return unit(sub(point(s, q + 0.1, tick, c), point(s, q - 0.1, tick, c)));
                     } else {
                        double f = clamp(since / (c.beat("impact") - c.beat("travel")));
                        double g = snapped(c) ? 0.0 : clamp((tick - c.beat("dissipate")) / 8.0);
                        if (!(since < 0.0) && !(g >= 1.0)) {
                           double tail = s.pieces * g * g;
                           double front = s.pieces * (1.0 - (1.0 - f) * (1.0 - f));
                           if (fn.equals("front")) {
                              return point(s, front, tick, c);
                           } else if (fn.equals("piece")) {
                              return !(piece >= s.pieces) && !(piece + 1.0 > front + 0.25) && !(piece < tail - 0.25) ? point(s, q, tick, c) : null;
                           } else if (fn.equals("mote")) {
                              q = (k * 18.0 / c.params().num("of", 1.0) + 0.3 * since) % 18.0;
                              if (!(q < StrictMath.max(0.2, tail)) && !(q > StrictMath.min(s.pieces, front) - 0.2)) {
                                 double[] p = point(s, q, tick, c);
                                 double th = (137.0 * k + 24.0 * since) * Math.PI / 180.0;
                                 double r = 0.3 + 0.06 * StrictMath.sin(th * 0.5);

                                 for (int i = 0; i < 3; i++) {
                                    p[i] += r * (s.side[i] * StrictMath.cos(th) + s.up[i] * StrictMath.sin(th));
                                 }

                                 return p;
                              } else {
                                 return null;
                              }
                           } else if (!fn.equals("rider")) {
                              throw new IllegalArgumentException("Unknown plant path " + fn);
                           } else if (!(q < StrictMath.max(0.35, tail)) && !(q > StrictMath.min(s.pieces, front) - 0.35)) {
                              double[] p = point(s, q, tick, c);
                              double[] d = unit(sub(point(s, q + 0.1, tick, c), point(s, q - 0.1, tick, c)));
                              double yaw = StrictMath.atan2(-d[0], -d[2]);
                              double pitch = StrictMath.asin(StrictMath.max(-1.0, StrictMath.min(1.0, d[1])));
                              double th = (120.0 * c.params().num("strand", 0.0) + 60.0 * off + 12.0 * since + LEAN[(int)k % 3]) * Math.PI / 180.0;
                              double r = 0.15625 + c.params().num("out", 0.0);
                              double x = -StrictMath.sin(th);
                              double y = StrictMath.cos(th) * StrictMath.cos(pitch);
                              double z = StrictMath.cos(th) * StrictMath.sin(pitch);
                              return new double[]{
                                 p[0] + r * (x * StrictMath.cos(yaw) + z * StrictMath.sin(yaw)),
                                 p[1] + r * y,
                                 p[2] + r * (-x * StrictMath.sin(yaw) + z * StrictMath.cos(yaw))
                              };
                           } else {
                              return null;
                           }
                        } else {
                           return null;
                        }
                     }
                  }
               }
         }
      } else {
         return root(fn, t, c);
      }
   }

   private record Braid(double[] a, double[] b, double[] side, double[] up, double length, double pieces) {
   }
}
