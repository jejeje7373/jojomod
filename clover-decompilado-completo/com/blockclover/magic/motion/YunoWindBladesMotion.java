package com.blockclover.magic.motion;

import com.blockclover.magic.CloverMoveCore;
import com.blockclover.magic.CloverMoveMotion;

public final class YunoWindBladesMotion implements CloverMoveMotion {
   public static final int KNIVES = 60;
   public static final int FORM = 5;
   public static final int FLY = 8;
   private static final int SLOTS = 24;
   private static final int PERIOD = 16;
   private static final int LAST_HIT = 39;
   private static final int FINAL = 20;
   private static final double GAP = 0.2;
   private static final double CREEP = 0.004;
   private static final int[][] WIND_FROM = new int[][]{{1, 18}, {7, 32}};
   private static final int[] KICK_FROM = new int[]{1, 6, 14, 3, 10, 22};

   public static int launchOf(int n) {
      return 2 * n / 3;
   }

   private static double[] along(double[] p, double[] d, double s) {
      return new double[]{p[0] + d[0] * s, p[1] + d[1] * s, p[2] + d[2] * s};
   }

   private static double[] right(double yaw) {
      return new double[]{Math.cos(yaw), 0.0, -Math.sin(yaw)};
   }

   private static double[] forward(double yaw) {
      return new double[]{-Math.sin(yaw), 0.0, -Math.cos(yaw)};
   }

   private static double[] unit(double[] p, double[] q) {
      double x = q[0] - p[0];
      double y = q[1] - p[1];
      double z = q[2] - p[2];
      double l = CloverMoveCore.hypot(x, y, z);
      return l == 0.0 ? new double[3] : new double[]{x / l, y / l, z / l};
   }

   private static double[] arch(int n) {
      double a = Math.toRadians(-35.0 + 250.0 * (n % 24 * 0.618034 % 1.0) + 24.0 * (CloverMoveCore.hash01(n, 1, 91) - 0.5));
      double r = (0.95 + 0.9 * CloverMoveCore.hash01(n, 2, 91)) * (n % 3 == 1 ? 0.8 : 1.0);
      return new double[]{1.35 * r * Math.cos(a), 0.75 * r * Math.sin(a)};
   }

   public static double[] origin(int n, double yaw, double distance, double[] feet) {
      double[] arch = arch(n);
      double[] r = right(yaw);
      double[] f = forward(yaw);
      double h = CloverMoveCore.hash01(n, 3, 91);
      double ahead = n % 3 == 1 ? Math.min(3.2 + 1.4 * h, 0.45 * distance) : 0.4 + h;
      return new double[]{feet[0] + r[0] * arch[0] + f[0] * ahead, feet[1] + 1.75 + arch[1], feet[2] + r[2] * arch[0] + f[2] * ahead};
   }

   public static double[] mark(int n, double yaw, double[] point) {
      double[] a = arch(n);
      double[] r = right(yaw);
      double tx = 0.07 * a[0] + 0.26 * (CloverMoveCore.hash01(n, 4, 91) - 0.5);
      double ty = 0.12 * a[1] + 1.05 * (CloverMoveCore.hash01(n, 5, 91) - 0.5);
      return new double[]{point[0] + r[0] * tx, point[1] + ty, point[2] + r[2] * tx};
   }

   public static double[] direction(int n, double[] origin, double yaw, double[] aimPoint) {
      return unit(origin, mark(n, yaw, aimPoint));
   }

   private static double cylinder(double[] p, double[] d, double[] chest, double feetY) {
      double x = p[0] - chest[0];
      double z = p[2] - chest[2];
      double a = d[0] * d[0] + d[2] * d[2];
      double h = x * d[0] + z * d[2];
      double disc = h * h - a * (x * x + z * z - 0.1024);
      if (!(a < 1.0E-9) && !(disc < 0.0)) {
         double s = (-h - Math.sqrt(disc)) / a;
         double y = p[1] + d[1] * s;
         return s > 0.0 && y > feetY && y < feetY + 1.9 ? s : Double.POSITIVE_INFINITY;
      } else {
         return Double.POSITIVE_INFINITY;
      }
   }

   private static YunoWindBladesMotion.Knife knifeOf(int n, CloverMoveMotion.Context c) {
      YunoWindBladesMotion.Knife[] cache = c.env().showerCache();
      if (cache != null && cache[n] != null) {
         return cache[n];
      } else {
         YunoWindBladesMotion.Knife knife = resolve(n, c);
         if (cache != null) {
            cache[n] = knife;
         }

         return knife;
      }
   }

   private static YunoWindBladesMotion.Knife resolve(int n, CloverMoveMotion.Context c) {
      int launch = (int)c.beat("travel") + launchOf(n);
      int born = launch - 5;
      int hit = launch + 8;
      double[] p = origin(n, c.env().aimYaw(born), c.env().aimDistance(born, c.def().targetDistance()), c.env().casterAt(born));
      double[] m = mark(n, c.env().aimYaw(launch), c.env().aimPoint(launch));
      double[] d = unit(p, m);
      double range = CloverMoveCore.hypot(m[0] - p[0], m[1] - p[1], m[2] - p[2]);
      if (c.env().authoritativeShower()) {
         YunoWindBladesMotion.Shot shot = c.env().showerShot(n);
         if (shot == null) {
            p = c.env().formingOrigin(n, born, p);
            d = unit(p, m);
            return new YunoWindBladesMotion.Knife(launch, p, d, m, range, range / 7.0, Double.POSITIVE_INFINITY, false, false);
         } else {
            p = shot.origin();
            m = shot.end();
            d = unit(p, m);
            range = CloverMoveCore.hypot(m[0] - p[0], m[1] - p[1], m[2] - p[2]);
            boolean stopped = shot.contact() != 0;
            return new YunoWindBladesMotion.Knife(
               launch,
               p,
               d,
               m,
               shot.flightRange(),
               stopped ? 0.004 : range / 7.0,
               stopped ? range : Double.POSITIVE_INFINITY,
               shot.contact() == 1,
               shot.contact() == 2
            );
         }
      } else {
         double feet = c.anchor("target_feet", hit)[1];
         double floor = d[1] < 0.0 ? (p[1] - Math.min(0.0, feet)) / -d[1] : Double.POSITIVE_INFINITY;
         double met = cylinder(p, d, c.anchor("target", hit), feet);
         boolean struck = met < floor;
         boolean ground = !struck && floor <= range;
         double reach = struck ? met + 0.1 : Math.min(range, floor);
         return new YunoWindBladesMotion.Knife(launch, p, d, along(p, d, reach), reach, !struck && !ground ? reach / 7.0 : 0.004, floor, struck, ground);
      }
   }

   private static int param(CloverMoveMotion.Context c, String key) {
      return (int)c.params().num(key, 0.0);
   }

   private static int suffix(String name, String prefix) {
      return Integer.parseInt(name.substring(prefix.length()));
   }

   @Override
   public double[] path(String fn, double t, CloverMoveMotion.Context c) {
      double tick = c.start() + t;
      if (fn.startsWith("spray")) {
         return spray(suffix(fn, "spray"), tick, c);
      } else if (fn.startsWith("kick")) {
         return kick(suffix(fn, "kick"), tick, c);
      } else if (fn.startsWith("ground") && Character.isDigit(fn.charAt(6))) {
         return groundBurst(suffix(fn, "ground"), tick, c);
      } else {
         return switch (fn) {
            case "knife" -> knife(tick, c);
            case "cut" -> cut(tick, c);
            case "churn", "churnDust", "flow" -> churn(fn, tick, c);
            case "groundCut", "groundCutDir" -> markPath(fn, tick, c);
            case "rush", "rushDust", "streak" -> wind(fn, tick, c);
            case "wake" -> wake(tick, c);
            default -> throw new IllegalArgumentException("unknown Wind Blades Shower path " + fn);
         };
      }
   }

   private static double[] knife(double tick, CloverMoveMotion.Context c) {
      int s = param(c, "s");
      double rel = tick - c.beat("travel") - launchOf(s) + 5.0;
      int cycle = (int)Math.floor(rel / 16.0);
      int n = s + 24 * cycle;
      double age = rel - cycle * 16 - 5.0;
      if (!(rel < 0.0) && n < 60 && !(age >= 10.8)) {
         YunoWindBladesMotion.Knife k = knifeOf(n, c);
         if (age < 0.0) {
            double w = -age / 5.0;
            double at = k.launch + age;
            return along(k.origin, direction(n, k.origin, c.env().aimYaw(at), c.env().aimPoint(at)), -(0.4 * w * w + 0.05 * w));
         } else {
            double q = Math.min(1.0, age / 8.0);
            double go = (q < 0.25 ? 2.0 * q * q : q - 0.125) / 0.875;
            return along(k.origin, k.direction, Math.min(k.reach * go + k.carry * Math.max(0.0, age - 8.0), k.floor + 0.004 * age));
         }
      } else {
         return null;
      }
   }

   private static double[] cut(double tick, CloverMoveMotion.Context c) {
      int s = param(c, "c") + param(c, "k");
      double rel = tick - c.beat("impact") - launchOf(s);
      int cycle = (int)Math.floor(rel / 2.0);
      int n = s + 3 * cycle;
      double age = rel - 2 * cycle;
      if (!(rel < 0.0) && n < 60 && !(age >= 1.8)) {
         YunoWindBladesMotion.Knife k = knifeOf(n, c);
         return k.struck ? along(k.end, k.direction, 0.25 * age) : null;
      } else {
         return null;
      }
   }

   private static int hits(double tick, int window, CloverMoveMotion.Context c) {
      if (c.env().authoritativeShower()) {
         double now = c.env().showerClock(tick);
         int total = 0;

         for (int n = 0; n < 60; n++) {
            YunoWindBladesMotion.Shot shot = c.env().showerShot(n);
            if (shot != null && shot.contact() == 1 && shot.impactAge() <= now && shot.impactAge() > now - window) {
               total++;
            }
         }

         return total;
      } else {
         int last = Math.min((int)Math.floor(tick - c.beat("impact") + 1.0E-6), 39);
         int count = 0;

         for (int j = Math.max(0, last - window + 1); j <= last; j++) {
            int nx = (3 * j + 1) / 2;
            if (knifeOf(nx, c).struck) {
               count++;
            }

            if (j % 2 == 0 && nx + 1 < 60 && knifeOf(nx + 1, c).struck) {
               count++;
            }
         }

         return count;
      }
   }

   private static double[] flow(double tick, CloverMoveMotion.Context c) {
      double[] f = c.anchor("target_feet", tick);
      double l = CloverMoveCore.hypot(f[0], f[2]);
      if (l == 0.0) {
         l = 1.0;
      }

      return new double[]{f[0] / l, 0.0, f[2] / l};
   }

   private static double[] across(double[] d) {
      double l = CloverMoveCore.hypot(d[0], d[2]);
      return l > 1.0E-6 ? new double[]{-d[2] / l, 0.0, d[0] / l} : new double[]{1.0, 0.0, 0.0};
   }

   private static double[] churn(String fn, double tick, CloverMoveMotion.Context c) {
      int tier = param(c, "tier");
      int twin = param(c, "k");
      if (fn.equals("flow")) {
         double[] f = flow(tick, c);
         if (twin == 0) {
            return f;
         } else {
            double a = Math.toRadians(tier == 0 ? 38.0 : -33.0);
            return new double[]{f[0] * Math.cos(a) + f[2] * Math.sin(a), 0.0, f[2] * Math.cos(a) - f[0] * Math.sin(a)};
         }
      } else {
         boolean dust = fn.equals("churnDust");
         int recent = hits(tick, dust ? 8 : 6, c);
         if (recent == 0) {
            return null;
         } else {
            int count = hits(tick, 60, c);
            if (dust || count >= WIND_FROM[tier][twin] && (twin == 0 || !(tick >= c.beat("impact") + 39.0 + 1.0))) {
               double[] feet = c.anchor("target_feet", tick);
               feet[1] += dust ? -0.55 * (1.0 - Math.min(1.0, Math.min(recent / 5.0, count / 24.0))) : (twin == 0 ? 0.0 : (tier == 0 ? 0.3 : 0.16));
               return feet;
            } else {
               return null;
            }
         }
      }
   }

   private static YunoWindBladesMotion.Burst burst(double tick, CloverMoveMotion.Context c) {
      int j = (int)CloverMoveCore.jsRound(tick - c.beat("impact"));
      int back = j & 1;
      return new YunoWindBladesMotion.Burst((j + back) / 2, back, c.beat("impact") + j + back);
   }

   private static int bladeOf(YunoWindBladesMotion.Burst b, int which) {
      return 3 * b.m + (which == 2 ? -1 : which);
   }

   private static double[] spray(int i, double tick, CloverMoveMotion.Context c) {
      int which = i % 3;
      int lobe = i / 3;
      YunoWindBladesMotion.Burst b = burst(tick, c);
      int event = c.env().showerImpactKnife();
      if (event >= 0 && event % 3 != which) {
         return null;
      } else if (event < 0 && c.env().authoritativeShower() && b.m != 20) {
         return null;
      } else if (b.m == 20 && event < 0) {
         if (hits(b.tick, 6, c) == 0) {
            return null;
         } else {
            double[] f = flow(b.tick, c);
            double[] r = across(f);
            double a = (Math.PI * 2) * (i + 0.5 * CloverMoveCore.hash01(i, 1, 97)) / 9.0;
            double v = 0.24 + 0.2 * CloverMoveCore.hash01(i, 2, 97);
            return along(
               c.anchor("target", b.tick), new double[]{f[0] * 0.3 + r[0] * v * Math.cos(a), v * Math.sin(a), f[2] * 0.3 + r[2] * v * Math.cos(a)}, -b.back
            );
         }
      } else {
         int n = event >= 0 ? event : bladeOf(b, which);
         if (b.m >= 0 && n >= 0 && n < 60) {
            YunoWindBladesMotion.Knife k = knifeOf(n, c);
            if (!k.struck) {
               return null;
            } else if (lobe == 0) {
               return along(k.end, k.direction, -b.back * 0.62);
            } else {
               double[] r = across(k.direction);
               double side = CloverMoveCore.hash01(n, 6, 91) < 0.5 ? 1.0 : -1.0;
               double h = CloverMoveCore.hash01(n, 10 + lobe, 91);
               double e = Math.toRadians(lobe == 2 ? 22.0 + 60.0 * h : -8.0 + 50.0 * h);
               double out = (lobe == 2 ? -0.27 : 0.34) - 0.1 * h;
               double fwd = lobe == 2 ? -0.03 : 0.1;
               return along(
                  k.end,
                  new double[]{
                     fwd * k.direction[0] + side * out * Math.cos(e) * r[0],
                     fwd * k.direction[1] + Math.abs(out) * Math.sin(e),
                     fwd * k.direction[2] + side * out * Math.cos(e) * r[2]
                  },
                  -b.back
               );
            }
         } else {
            return null;
         }
      }
   }

   private static double[] kick(int i, double tick, CloverMoveMotion.Context c) {
      YunoWindBladesMotion.Burst b = burst(tick, c);
      if (c.env().showerImpactKnife() >= 0) {
         return null;
      } else if (b.m >= 1 && b.m <= 20 && hits(b.tick, 4, c) != 0 && hits(b.tick, 60, c) >= KICK_FROM[i]) {
         int n = 3 * b.m + i;
         int seed = i < 3 ? 98 : 99;
         double[] f = flow(b.tick, c);
         double[] r = across(f);
         double[] feet = c.anchor("target_feet", b.tick);
         boolean last = b.m == 20;
         double dx;
         double dz;
         double dy;
         double side;
         double fwd;
         double vy;
         if (i >= 3) {
            double sign = (b.m + i) % 2 != 0 ? 1.0 : -1.0;
            double d = sign * (0.3 + 0.3 * CloverMoveCore.hash01(n, 1, seed));
            double z = 0.5 * (CloverMoveCore.hash01(n, 2, seed) - 0.5);
            dx = r[0] * d + f[0] * z;
            dz = r[2] * d + f[2] * z;
            dy = 0.15;
            side = sign * ((last ? 0.16 : 0.1) + 0.1 * CloverMoveCore.hash01(n, 3, seed));
            fwd = -0.05 + 0.25 * CloverMoveCore.hash01(n, 4, seed);
            vy = 0.28 + 0.09 * CloverMoveCore.hash01(n, 5, seed);
         } else {
            double a = (Math.PI * 2) * CloverMoveCore.hash01(n, 1, seed);
            double d = 0.2 + 0.5 * CloverMoveCore.hash01(n, 2, seed);
            dx = d * Math.cos(a);
            dz = d * Math.sin(a);
            dy = 0.1;
            side = 0.2 * (CloverMoveCore.hash01(n, 3, seed) - 0.5);
            fwd = (last ? 0.3 : 0.22) + 0.2 * CloverMoveCore.hash01(n, 4, seed);
            vy = 0.2 + 0.1 * CloverMoveCore.hash01(n, 5, seed);
         }

         double y = YunoGroundMotion.surface(c, feet[0] + dx, feet[2] + dz, feet[1]);
         return along(new double[]{feet[0] + dx, y + dy, feet[2] + dz}, new double[]{f[0] * fwd + r[0] * side, vy, f[2] * fwd + r[2] * side}, -b.back);
      } else {
         return null;
      }
   }

   private static double[] groundBurst(int i, double tick, CloverMoveMotion.Context c) {
      YunoWindBladesMotion.Burst b = burst(tick, c);
      int event = c.env().showerImpactKnife();
      if (!c.env().authoritativeShower() || event >= 0 && event % 3 == i) {
         int n = event >= 0 ? event : bladeOf(b, i);
         if (b.m >= 0 && n >= 0 && n < 60) {
            YunoWindBladesMotion.Knife k = knifeOf(n, c);
            if (!k.ground) {
               return null;
            } else {
               double[] r = across(k.direction);
               double side = 0.16 * (CloverMoveCore.hash01(n, 7, 91) - 0.5);
               double fwd = 0.1 + 0.12 * CloverMoveCore.hash01(n, 8, 91);
               return along(
                  new double[]{k.end[0], k.end[1] + 0.08, k.end[2]},
                  new double[]{r[2] * fwd + r[0] * side, 0.22 + 0.1 * CloverMoveCore.hash01(n, 9, 91), -r[0] * fwd + r[2] * side},
                  -b.back
               );
            }
         } else {
            return null;
         }
      } else {
         return null;
      }
   }

   private static double[] markPath(String fn, double tick, CloverMoveMotion.Context c) {
      int s = param(c, "k");
      double rel = tick - c.beat("impact") - launchOf(s);
      int cycle = (int)Math.floor(rel / 8.0);
      int n = s + 12 * cycle;
      double age = rel - 8 * cycle;
      if (!(rel < 0.0) && n < 60 && !(age >= 7.8)) {
         YunoWindBladesMotion.Knife k = knifeOf(n, c);
         if (!k.ground) {
            return null;
         } else {
            return fn.equals("groundCutDir")
               ? new double[]{k.direction[0], 0.0, k.direction[2]}
               : new double[]{k.end[0], k.end[1] + 0.006 - 0.012 * Math.max(0.0, Math.floor(age + 1.0E-6) - 3.0), k.end[2]};
         }
      } else {
         return null;
      }
   }

   private static YunoWindBladesMotion.Turn turn(double tick, CloverMoveMotion.Context c, int slot, int slots, int every, int count, int life) {
      double rel = tick - c.beat("travel") + 2.0 - every * slot;
      int cycle = (int)Math.floor(rel / (every * slots));
      int j = slot + slots * cycle;
      double age = rel - cycle * every * slots;
      return !(rel < 0.0) && j < count && !(age >= life - 0.2) ? new YunoWindBladesMotion.Turn(j, age, c.beat("travel") - 2.0 + every * j) : null;
   }

   private static double[] wind(String fn, double tick, CloverMoveMotion.Context c) {
      boolean streak = fn.equals("streak");
      boolean dust = fn.equals("rushDust");
      YunoWindBladesMotion.Turn o;
      if (dust) {
         double rel = tick - c.beat("travel") + 2.0;
         int j = (int)Math.floor(rel / 5.0);
         double age = rel - 5 * j;
         if (rel < 0.0 || j >= 9 || age >= 4.0) {
            return null;
         }

         o = new YunoWindBladesMotion.Turn(j, age, c.beat("travel") - 2.0 + 5 * j);
      } else {
         o = turn(tick, c, param(c, "g"), streak ? 6 : 3, streak ? 3 : 5, streak ? 14 : 9, streak ? 16 : 14);
      }

      if (o == null) {
         return null;
      } else {
         double yaw = c.env().aimYaw(o.born);
         double[] r = right(yaw);
         double[] f = forward(yaw);
         double[] base = c.env().casterAt(o.born);
         if (streak) {
            double ox = (o.index % 2 != 0 ? 1 : -1) * (1.5 + CloverMoveCore.hash01(o.index, 1, 92));
            double oy = 2.1 * CloverMoveCore.hash01(o.index, 2, 92) - 1.1;
            double back = -(1.6 + 1.2 * CloverMoveCore.hash01(o.index, 3, 92));
            double[] p = along(along(base, r, ox), f, back);
            p[1] += 1.6 + oy;
            double[] m = along(c.env().aimPoint(o.born), r, 0.3 * ox);
            m[1] += 0.3 * oy;
            return along(p, unit(p, m), 0.45 * o.age);
         } else {
            double[] p = along(along(base, r, 0.3 * (CloverMoveCore.hash01(o.index, 1, 95) - 0.5)), f, 0.3 + (dust ? 0.4 + 0.9 * o.age : 0.3 * o.age));
            p[1] = YunoGroundMotion.surface(c, p[0], p[2], 0.0) + 0.05;
            return p;
         }
      }
   }

   private static double[] wake(double tick, CloverMoveMotion.Context c) {
      double[] p = (double[])c.env().casterAt(tick).clone();
      if (c.env().authoritativeShower()) {
         return p;
      } else {
         for (int k = (int)Math.floor(c.start()); k <= Math.floor(tick); k++) {
            double t = Math.max(c.beat("travel") - 5.0, Math.min(c.beat("travel") + 40.0, (double)k));
            p = along(p, forward(c.env().aimYaw(t)), 4.0E-4 * (k < Math.floor(tick) ? 1.0 : tick - Math.floor(tick)));
         }

         return p;
      }
   }

   private record Burst(int m, int back, double tick) {
   }

   public record Knife(int launch, double[] origin, double[] direction, double[] end, double reach, double carry, double floor, boolean struck, boolean ground) {
   }

   public record Shot(double[] origin, double[] end, double flightRange, int contact, int impactAge) {
   }

   private record Turn(int index, double age, double born) {
   }
}
