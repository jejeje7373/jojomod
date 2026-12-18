package com.blockclover.magic.motion;

import com.blockclover.magic.CloverMoveCore;
import com.blockclover.magic.CloverMoveMotion;

public final class KnightLightMotion implements CloverMoveMotion {
   private static final int[] ORDER = new int[]{2, 0, 4, 1, 3};
   private static final int[] SLOT = new int[]{1, 3, 0, 4, 2};
   private static final double[] ACROSS = new double[]{-3.4, -1.7, 0.0, 1.7, 3.4};
   private static final double[] AHEAD = new double[]{0.9, -0.5, 0.0, -0.5, 0.9};
   private static final double[][] MARKS = new double[][]{{0.0, 0.0}, {5.3, 0.2}, {5.0, 1.25}, {5.7, 2.3}, {5.1, 3.35}, {5.6, 4.4}, {5.2, 5.45}};
   private static final double[] TURN = new double[]{0.0, 0.52, 1.05};
   private static final double[] REACH = new double[]{1.0, 1.12, 0.94};

   private static double[] v(double x, double y, double z) {
      return new double[]{x, y, z};
   }

   private static double[] mix(double[] a, double[] b, double u) {
      return HedgeMagicMotion.add(a, HedgeMagicMotion.add(b, a, -1.0), u);
   }

   private static double ease(double a, double b, double x) {
      double u = Math.clamp((x - a) / (b - a), 0.0, 1.0);
      return u * u * (3.0 - 2.0 * u);
   }

   private static double[] spot(CloverMoveMotion.Context c) {
      return c.anchor("target_feet", c.beat("release"));
   }

   private static double[] post(int k, int count, double radius) {
      double a = (k + 0.5) * 2.0 * Math.PI / count;
      return v(radius * Math.sin(a), 0.0, -radius * Math.cos(a));
   }

   private static int piece(CloverMoveMotion.Context c) {
      return (int)c.params().num("k", 0.0);
   }

   @Override
   public double[] path(String fn, double local, CloverMoveMotion.Context c) {
      double t = local + c.start();
      String var7 = c.def().id();

      return switch (var7) {
         case "knight_judgment_swords_early", "knight_judgment_swords_late" -> swords(fn, t, c);
         case "knight_judgment_whip", "knight_judgment_whip_reverse" -> whip(fn, t, c);
         case "knight_piercing_ray" -> ray(fn, t, c);
         case "knight_divine_punishment" -> divine(fn, t, c);
         case "knight_radiant_burst" -> {
            if (!fn.equals("palm")) {
               throw new IllegalArgumentException(fn);
            }

            if (t > c.beat("travel") + 0.5) {
               yield null;
            } else {
               double[] p = mix(c.frame("hand", t).at(), c.frame("offhand", t).at(), 0.5);
               p[1] += 0.45;
               yield p;
            }
         }
         case "knight_flash_step" -> flash(fn, t, c);
         case "knight_heaven_splitting_flash" -> heaven(fn, t, c);
         case "knight_arrows_of_judgment" -> arrows(fn, t, c);
         case "knight_awakening" -> awakening(fn, t, c);
         case "knight_sentencing_ring" -> sentencing(fn, t, c);
         default -> throw new IllegalArgumentException(c.def().id());
      };
   }

   private static double[] ray(String fn, double tick, CloverMoveMotion.Context c) {
      double travel = c.beat("travel");
      double age = tick - travel;
      if (fn.equals("heading")) {
         return HedgeMagicMotion.heading(c);
      } else if (fn.equals("charge")) {
         if (tick > travel + 0.5) {
            return null;
         } else {
            CloverMoveCore.Frame hand = c.frame("hand", tick);
            return HedgeMagicMotion.add(hand.at(), hand.up(), -0.42);
         }
      } else if (!fn.equals("sweep") || !(age < 0.0) && !(age > c.params().num("until", 6.0))) {
         CloverMoveCore.Frame hand = c.frame("hand", travel);
         double[] h = HedgeMagicMotion.heading(c);
         double[] muzzle = HedgeMagicMotion.add(HedgeMagicMotion.add(hand.at(), hand.up(), -0.42), h, 0.35);

         return switch (fn) {
            case "muzzle" -> muzzle;
            case "apex" -> v(muzzle[0], spot(c)[1], muzzle[2]);
            case "far" -> HedgeMagicMotion.add(muzzle, h, 28.0);
            case "sweep" -> {
               double u = (age * 0.5 + c.params().num("phase", 0.0)) % 1.0;
               double[] p = HedgeMagicMotion.add(muzzle, h, 1.0 + 26.5 * u);
               if (c.params().num("y", 0.0) != 0.0) {
                  p[1] = spot(c)[1] + 0.1;
               }

               yield p;
            }
            default -> throw new IllegalArgumentException(fn);
         };
      } else {
         return null;
      }
   }

   private static double[] divine(String fn, double tick, CloverMoveMotion.Context c) {
      if (fn.equals("mark")) {
         return spot(c);
      } else if (fn.equals("core")) {
         return HedgeMagicMotion.add(spot(c), v(0.0, 1.2, 0.0), 1.0);
      } else if (!fn.equals("sun")) {
         throw new IllegalArgumentException(fn);
      } else {
         double impact = c.beat("impact");
         if (!(tick < c.beat("release")) && !(tick > impact + 0.5)) {
            double fall = Math.clamp((tick - impact + 5.0) / 5.0, 0.0, 1.0);
            double lift = 0.7 * ease(impact - 13.0, impact - 5.0, tick);
            double height = 1.6 + (7.0 + lift - 1.6) * (1.0 - fall * fall * fall) + 0.15 * Math.sin(0.3 * tick) * (1.0 - fall);
            return HedgeMagicMotion.add(spot(c), v(0.0, height, 0.0), 1.0);
         } else {
            return null;
         }
      }
   }

   private static double[] swordMark(int k, CloverMoveMotion.Context c) {
      double[] h = HedgeMagicMotion.heading(c);
      double[] g = spot(c);
      return v(g[0] - h[2] * ACROSS[k] + h[0] * AHEAD[k], g[1], g[2] + h[0] * ACROSS[k] + h[2] * AHEAD[k]);
   }

   public static int strikeIndex(int k) {
      return SLOT[k];
   }

   public static double[] crownTip(int k, double t) {
      double a = (k - 2) * 0.56;
      return v(4.3 * Math.sin(a), 1.6 + 4.3 * Math.cos(a) + 0.05 * Math.sin(0.5 * t + 1.3 * k), 0.9);
   }

   public static int swordIndex(int strike) {
      return ORDER[strike];
   }

   private static double[] hover(int k, double t, CloverMoveMotion.Context c) {
      double[] h = HedgeMagicMotion.heading(c);
      double[] p = crownTip(k, t);
      return v(-h[2] * p[0] - h[0] * p[2], p[1], h[0] * p[0] - h[2] * p[2]);
   }

   private static double[] sword(int k, double t, CloverMoveMotion.Context c) {
      double hit = c.beat("impact") + 4 * SLOT[k];
      if (!(t < c.beat("release") + 1.5 * k) && !(t > hit + 6.0)) {
         double u = Math.clamp((t - hit + 3.0) / 3.0, 0.0, 1.0);
         return mix(hover(k, t, c), swordMark(k, c), u * u);
      } else {
         return null;
      }
   }

   private static double[] swords(String fn, double t, CloverMoveMotion.Context c) {
      int k = piece(c);
      double impact = c.beat("impact");
      double hit = impact + 4 * SLOT[k];
      double[] h = HedgeMagicMotion.heading(c);

      return switch (fn) {
         case "heading" -> h;
         case "ground" -> spot(c);
         case "mark" -> swordMark(k, c);
         case "sword" -> sword(k, t, c);
         case "point" -> {
            double a = (k - 2) * 0.56;
            double[] up = v(-h[2] * Math.sin(a) - 0.12 * h[0], Math.cos(a), h[0] * Math.sin(a) - 0.12 * h[2]);
            yield mix(up, HedgeMagicMotion.unit(HedgeMagicMotion.add(swordMark(k, c), hover(k, hit - 3.0, c), -1.0)), ease(hit - 6.0, hit - 3.0, t));
         }
         case "flight", "commit" -> {
            boolean flight = fn.equals("flight");
            double[] p = null;

            for (int i = 0; i < 5; i++) {
               double age = t - impact - 4 * SLOT[i];
               if (flight ? age >= -3.0 && age <= 0.0 : age >= -6.0 && age < -3.0) {
                  p = sword(i, t, c);
                  break;
               }
            }

            yield p;
         }
         case "strike" -> {
            int i = (int)Math.floor((t - impact) / 4.0 + 1.0E-6);
            yield i >= 0 && i < 6 ? swordMark(ORDER[Math.min(4, i)], c) : null;
         }
         case "fanMid" -> t > impact + 13.0 ? null : v(-h[0] * 0.9, 4.2, -h[2] * 0.9);
         default -> throw new IllegalArgumentException(fn);
      };
   }

   private static double[] whip(String fn, double t, CloverMoveMotion.Context c) {
      if (fn.equals("heading")) {
         return HedgeMagicMotion.heading(c);
      } else if (fn.equals("apex")) {
         return v(0.0, spot(c)[1], 0.0);
      } else {
         double g = t - c.beat("travel") - c.params().num("g0", 0.0);
         boolean along = fn.equals("tip") || fn.equals("outer") || fn.equals("middle");
         if (!along || !(g < -6.0) && !(g > 9.0)) {
            CloverMoveCore.Frame f = c.frame(c.params().num("off", 0.0) == 0.0 ? "hand" : "offhand", t);
            double[] grip = HedgeMagicMotion.add(f.at(), f.up(), -0.3);
            if (fn.equals("grip")) {
               return grip;
            } else {
               double ground = spot(c)[1];
               if (fn.equals("root")) {
                  return v(grip[0], ground + 0.9, grip[2]);
               } else {
                  double u = switch (fn) {
                     case "tip" -> 1.0;
                     case "outer" -> 0.72;
                     case "middle" -> 0.45;
                     default -> throw new IllegalArgumentException(fn);
                  };
                  double[] h = HedgeMagicMotion.heading(c);
                  double dir = c.params().num("dir", 1.0);
                  double gl = g - 1.5 * u * u;
                  double a = dir * Math.toRadians(70.0) * (2.0 * ease(0.0, 4.0, gl) - 1.0) - dir * 0.22 * u * (1.0 - ease(-3.0, 0.0, g));
                  double len = 7.5 * ease(-7.0, -1.0, g) * (1.0 - 0.35 * ease(5.0, 9.0, g));
                  double r = u * len * (1.0 - 0.05 * Math.sin(Math.PI * u) * ease(0.0, 2.0, gl) * (1.0 - ease(4.0, 6.0, gl)));
                  double wave = 0.16 * Math.sin(7.0 * u - 1.1 * g) * u * (1.0 - u) * 4.0 * (1.0 - 0.6 * ease(0.0, 2.0, g));
                  double y = -0.48 * ease(0.02, 0.55, u) + wave + 0.5 * u * (1.0 - ease(-5.0, -1.0, g));
                  double x = r * Math.sin(a);
                  double z = -r * Math.cos(a);
                  return v(grip[0] - h[2] * x - h[0] * z, Math.max(0.06, ground + 0.9 + y), grip[2] + h[0] * x - h[2] * z);
               }
            }
         } else {
            return null;
         }
      }
   }

   private static double[] landing(CloverMoveMotion.Context c) {
      double[] locked = c.env().lockedLanding();
      if (locked != null) {
         return locked;
      } else {
         double[] g = spot(c);
         double d = Math.hypot(g[0], g[2]);
         if (d == 0.0) {
            d = 1.0;
         }

         return v(g[0] - 1.5 * g[2] / d - 0.4 * g[0] / d, g[1], g[2] + 1.5 * g[0] / d - 0.4 * g[2] / d);
      }
   }

   private static double[] flash(String fn, double t, CloverMoveMotion.Context c) {
      double[] l = landing(c);
      double d = Math.hypot(l[0], l[2]);
      double travel = c.beat("travel");
      double impact = c.beat("impact");

      return switch (fn) {
         case "land" -> l;
         case "dir" -> d == 0.0 ? v(0.0, 0.0, 0.0) : v(l[0] / d, 0.0, l[2] / d);
         case "mark" -> {
            double k = piece(c);
            double s = (k + 0.5) * 1.5;
            yield !(k * 1.5 > (t - c.beat("release")) * 6.0) && !(t > impact + 1.0) && !(s > d - 0.2) ? mix(v(0.0, 0.0, 0.0), l, s / d) : null;
         }
         case "ride", "cross" -> {
            if (!fn.equals("cross") || !(t < travel - 0.5) && !(t > impact + 1.0)) {
               double[] p = mix(v(0.0, 0.0, 0.0), l, ease(travel, impact, t));
               if (fn.equals("cross")) {
                  p[1]++;
               }

               yield p;
            } else {
               yield null;
            }
         }
         default -> throw new IllegalArgumentException(fn);
      };
   }

   @Override
   public double scale(String fn, double t, CloverMoveMotion.Context c) {
      if (!fn.equals("streakScale")) {
         throw new IllegalArgumentException(fn);
      } else {
         double[] l = landing(c);
         return Math.hypot(l[0], l[2]) / 12.0;
      }
   }

   private static double[] heaven(String fn, double t, CloverMoveMotion.Context c) {
      double impact = c.beat("impact");
      double travel = c.beat("travel");
      double release = c.beat("release");
      double floor = spot(c)[1];
      if (fn.equals("centre")) {
         return v(0.0, floor, 0.0);
      } else {
         int k = piece(c);
         if (fn.startsWith("orb")) {
            if (fn.length() > 3) {
               k = Integer.parseInt(fn.substring(3));
            }

            if (!(t < c.beat("glow")) && !(t > impact + 5.0)) {
               double at = Math.min(t, release);
               double a = (k + 0.5) * Math.PI / 3.0 + 0.25 * at;
               double[] start = HedgeMagicMotion.add(c.anchor("book", at), v(0.3 * Math.cos(a), 0.45 + 0.3 * Math.sin(a), 0.0), 1.0);
               if (t <= release) {
                  return start;
               } else {
                  double[] end = post(k, 6, 9.0);
                  end[1] = floor + 1.5;
                  double u = 1.0 - Math.pow(1.0 - ease(release, travel, t), 1.6);
                  double[] p = mix(start, end, u);
                  p[1] += 2.6 * Math.sin(Math.PI * u) + 0.08 * Math.sin(0.5 * t + k) * u;
                  return p;
               }
            } else {
               return null;
            }
         } else {
            if (fn.startsWith("sweep")) {
               k = Integer.parseInt(fn.substring(5));
            }

            double[] a = post(k, 6, 9.0);
            double[] b = post((k + 2) % 6, 6, 9.0);
            if (fn.equals("beamDir")) {
               return HedgeMagicMotion.unit(HedgeMagicMotion.add(b, a, -1.0));
            } else {
               double u = 0.5;
               if (fn.startsWith("sweep")) {
                  u = (t - impact) / 3.0;
                  if (u < 0.0 || u > 1.0) {
                     return null;
                  }
               } else {
                  if (!fn.equals("beam")) {
                     throw new IllegalArgumentException(fn);
                  }

                  if (t < travel || t > impact + 12.0) {
                     return null;
                  }
               }

               double[] p = mix(a, b, u);
               p[1] = floor + 1.0;
               return p;
            }
         }
      }
   }

   private static double[] sphere(double t, CloverMoveMotion.Context c) {
      double release = c.beat("release");
      double travel = c.beat("travel");
      if (!(t < release) && !(t > travel + 40.0)) {
         double[] p = c.anchor("book", release);
         p[1] += 0.4;
         p = mix(p, v(0.0, 6.0, -0.6), ease(release, travel, t));
         p[1] += 0.12 * Math.sin(0.45 * t);
         return p;
      } else {
         return null;
      }
   }

   private static double[] arrows(String fn, double t, CloverMoveMotion.Context c) {
      if (fn.equals("sphere")) {
         return sphere(t, c);
      } else {
         int w = (int)c.params().num("w", 0.0);
         int k = piece(c);
         boolean mark = fn.equals("mark");
         if (fn.startsWith("w")) {
            w = fn.charAt(1) - '0';
            k = fn.charAt(3) - '0';
            mark = fn.charAt(2) == 'm';
         } else if (!mark && !fn.equals("sword")) {
            throw new IllegalArgumentException(fn);
         }

         double tell = c.beat("travel") + 10 * w;
         double hit = tell + 24.0;
         double[] p = c.env().waveFoot((int)tell);
         if (p == null) {
            return null;
         } else {
            double r = REACH[w] * MARKS[k][0];
            double a = TURN[w] + MARKS[k][1];
            p[0] += r * Math.sin(a);
            p[2] -= r * Math.cos(a);
            if (mark) {
               return p;
            } else if (!(t < hit - 6.0) && !(t > hit + 9.0)) {
               p[1] -= 0.25;
               return mix(sphere(hit - 6.0, c), p, Math.min(1.0, (t - hit + 6.0) / 6.0));
            } else {
               return null;
            }
         }
      }
   }

   private static double[] awakening(String fn, double t, CloverMoveMotion.Context c) {
      double ground = spot(c)[1];
      if (fn.equals("centre")) {
         return v(0.0, ground, 0.0);
      } else {
         int k = fn.startsWith("foot") && fn.length() > 4 ? Integer.parseInt(fn.substring(4)) : piece(c);
         double[] p = post(k, 12, 18.0);
         double hit = 34.0 + 1.5 * k;
         ground = c.env().plantedGroundY(p[0], p[2], ground);
         if (!Double.isFinite(ground)) {
            return null;
         } else {
            if (fn.startsWith("foot")) {
               if (t < hit) {
                  return null;
               }

               p[1] = ground;
            } else {
               if (!fn.equals("sword")) {
                  throw new IllegalArgumentException(fn);
               }

               if (t < hit - 4.0) {
                  return null;
               }

               p[1] = ground - 0.6 + 26.6 * (1.0 - Math.min(1.0, (t - hit + 4.0) / 4.0));
            }

            return p;
         }
      }
   }

   private static double[] sentencing(String fn, double t, CloverMoveMotion.Context c) {
      double[] c0 = spot(c);
      double release = c.beat("release");
      double impact = c.beat("impact");
      if (fn.equals("spot")) {
         return c0;
      } else if (fn.equals("heading")) {
         return HedgeMagicMotion.heading(c);
      } else if (fn.equals("apex")) {
         return v(0.0, c0[1], 0.0);
      } else if (fn.equals("lance")) {
         double g = t - impact - 28.0;
         if (!(g < 0.0) && !(g > 3.0)) {
            double[] h = HedgeMagicMotion.heading(c);
            double r = 1.5 + 9.0 * Math.min(1.0, g / 2.0);
            return v(h[0] * r, c0[1] + 1.1, h[2] * r);
         } else {
            return null;
         }
      } else if (!fn.startsWith("sword")) {
         throw new IllegalArgumentException(fn);
      } else if (!(t < release + 6.0) && !(t > impact + 26.0)) {
         int k = fn.length() == 5 ? piece(c) : Integer.parseInt(fn.substring(5));
         double hang = 5.2 - 0.5 * Math.min(1.0, (t - release - 6.0) / (impact - release - 8.0));
         double drop = Math.clamp((t - impact + 2.0) / 2.0, 0.0, 1.0);
         double[] p = post(k, 8, 1.7);
         p[1] = -0.2 + (hang + 0.2) * (1.0 - drop) * (1.0 - drop);
         return HedgeMagicMotion.add(c0, p, 1.0);
      } else {
         return null;
      }
   }
}
