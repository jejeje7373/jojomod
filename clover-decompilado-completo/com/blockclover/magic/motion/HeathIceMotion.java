package com.blockclover.magic.motion;

import com.blockclover.magic.CloverMoveCore;
import com.blockclover.magic.CloverMoveMotion;
import com.blockclover.skill.SkillCueState;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class HeathIceMotion implements CloverMoveMotion {
   public static final double DIAL_RANGE = 6.0;
   public static final double DIAL_RADIUS = 0.8;
   public static final double DIAL_HEIGHT = 2.0;
   public static final int DIAL_COMMIT = 16;
   public static final int DIAL_ARM_TICKS = 4;
   public static final int DIAL_PICKUP_TICKS = 8;
   public static final int DIAL_BREAK_TICKS = 14;
   public static final double BREAK_GRAVITY = 0.036;
   private static final double HALF_ANGLE = Math.toRadians(34.0);
   private static final double[][] FAULTS = new double[][]{
      {-0.16, 5.15, 0.18}, {0.84, 4.45, -0.3}, {1.72, 3.58, 0.22}, {2.59, 3.1, -0.18}, {-2.75, 3.32, 0.22}, {-1.91, 4.15, -0.28}, {-0.93, 4.65, 0.29}
   };
   static final double CLIMB = 0.75;
   static final double REACH = 12.0;

   static Vec3 v(double[] a) {
      return new Vec3(a[0], a[1], a[2]);
   }

   static double[] xyz(Vec3 p) {
      return p == null ? null : new double[]{p.x, p.y, p.z};
   }

   static double clamp(double x) {
      return Math.clamp(x, 0.0, 1.0);
   }

   static double fract(double x) {
      return x - Math.floor(x);
   }

   private static Vec3 forward(Vec3 feet) {
      double d = Math.hypot(feet.x, feet.z);
      return d < 1.0E-8 ? new Vec3(0.0, 0.0, -1.0) : new Vec3(feet.x / d, 0.0, feet.z / d);
   }

   private static Vec3 along(Vec3 d, double f, double right, double up) {
      return new Vec3(d.x * f - d.z * right, up, d.z * f + d.x * right);
   }

   private static Vec3 polar(Vec3 d, double r, double angle, double up) {
      return along(d, r * Math.cos(angle), r * Math.sin(angle), up);
   }

   private static int slot(String name, int prefix) {
      return Integer.parseInt(name.substring(prefix));
   }

   @Override
   public CloverMoveMotion.Span span(String fn, double t, CloverMoveMotion.Context ctx) {
      if ("dialSpan".equals(fn)) {
         Vec3 d = "heath_rime_dial".equals(ctx.def().id())
            ? (ctx.env().kitInstance() != null ? new Vec3(0.0, 0.0, -1.0) : forward(v(ctx.anchor("target_feet", ctx.beat("release")))))
            : forward(v(ctx.anchor("target_feet", ctx.start() + t)));
         double half = ctx.params().num("width", 2.25) * 0.5;
         return new CloverMoveMotion.Span(xyz(d.scale(-half)), xyz(d.scale(half)), Double.NaN);
      } else if ("footSpan".equals(fn)) {
         Vec3 d = forward(v(ctx.anchor("target_feet", ctx.start() + t)));
         double half = ctx.params().num("width", 1.5) * 0.5;
         return new CloverMoveMotion.Span(xyz(d.scale(-half)), xyz(d.scale(half)), Double.NaN);
      } else {
         Vec3 d = forward(v(ctx.anchor("target_feet", ctx.beat("impact"))));
         double half = ctx.params().num("half", ctx.params().num("width", 0.0) * 0.5);
         return new CloverMoveMotion.Span(xyz(d.scale(-half)), xyz(d.scale(half)), Double.NaN);
      }
   }

   private static int stepIndex(CloverMoveMotion.Context ctx) {
      SkillCueState cue = ctx.env().kitInstance();
      return cue == null ? 0 : (int)Math.round(cue.number("stepIndex", 0.0));
   }

   @Override
   public double scale(String fn, double t, CloverMoveMotion.Context ctx) {
      if (!"treadSize".equals(fn)) {
         throw new IllegalArgumentException("no scale function " + fn);
      } else {
         JsonElement e = ctx.params().json().get("retreat");
         boolean retreat = e != null && !e.isJsonNull() && e.getAsBoolean();
         return treadScale(stepIndex(ctx), ctx.castSeed(), retreat);
      }
   }

   @Override
   public double[] path(String fn, double t, CloverMoveMotion.Context c) {
      double now = c.start() + t;
      String id = c.def().id();
      if ("heath_rime_dial".equals(id)) {
         return xyz(rimeDial(fn, now, c));
      } else if ("heath_tree_fx".equals(id)) {
         return xyz(treeFx(fn, now, c));
      } else {
         Vec3 feet = v(c.anchor("target_feet", c.beat("impact")));
         Vec3 dir = forward(feet);

         return xyz(switch (id) {
            case "heath_ice_block" -> block(fn, now, c, feet, dir);
            case "heath_ground_freeze" -> freeze(fn, now, c, feet, dir);
            case "heath_heavenly_ice_fang" -> fang(fn, now, c, feet, dir);
            case "heath_cage_of_infinite_hail" -> HeathHailMotion.point(fn, now, c, feet);
            case "heath_ice_wall" -> wall(fn, t, c);
            default -> null;
         });
      }
   }

   private static Vec3 block(String fn, double t, CloverMoveMotion.Context c, Vec3 feet, Vec3 d) {
      if (fn.equals("aim")) {
         return d;
      } else if (fn.startsWith("trail")) {
         return chips(c, "pieces", slot(fn, 5), t - c.beat("impact"), feet.add(0.0, 4.078749999999999, 0.0), d, 0.08, feet.y + 0.1);
      } else {
         double ahead = c.params().num("fwd", 0.0);
         double up = c.params().num("up", 0.0);
         if (fn.equals("push")) {
            ahead += c.params().num("v", 0.0) * (t - c.beat("impact"));
         }

         if (!fn.equals("spot") && !fn.equals("push")) {
            if (fn.equals("block") || !(t < c.beat("travel")) && !(t > c.beat("impact"))) {
               double k = Math.pow(clamp((t - c.beat("travel")) / (c.beat("impact") - c.beat("travel"))), 1.5);
               double distance = 0.9 + (feet.horizontalDistance() - 0.9) * k + (fn.equals("crumbs") ? 1.55 : 0.0);
               return d.scale(distance).add(0.0, 4.7 + (feet.y + 2.01875 + 2.06 - 4.7) * k + 2.0 * k * (1.0 - k), 0.0);
            } else {
               return null;
            }
         } else {
            return feet.add(d.scale(ahead)).add(0.0, up, 0.0);
         }
      }
   }

   private static Vec3 chips(CloverMoveMotion.Context c, String key, int i, double since, Vec3 origin, Vec3 d, double gravity, double floor) {
      JsonArray table = c.params().json().getAsJsonArray(key);
      if (i >= table.size()) {
         return null;
      } else {
         JsonObject s = table.get(i).getAsJsonObject();
         double t = since - s.get("lag").getAsDouble();
         if (!(t < 0.0) && !(t > s.get("land").getAsDouble())) {
            double drag = s.get("drag").getAsDouble();
            double h = (1.0 - Math.exp(-drag * t)) / drag;
            Vec3 p = vec(s, "g").add(vec(s, "v0").scale(h)).add(0.0, -gravity / drag * (t - h), 0.0);
            Vec3 result = origin.add(along(d, -p.z, p.x, p.y));
            return new Vec3(result.x, Math.max(floor, result.y), result.z);
         } else {
            return null;
         }
      }
   }

   private static Vec3 vec(JsonObject obj, String key) {
      JsonArray a = obj.getAsJsonArray(key);
      return new Vec3(a.get(0).getAsDouble(), a.get(1).getAsDouble(), a.get(2).getAsDouble());
   }

   private static Vec3 freeze(String fn, double t, CloverMoveMotion.Context c, Vec3 feet, Vec3 d) {
      if ("skillGuardEye".equals(fn)) {
         return casterGuardFp(t, c);
      } else if ("opticFacing".equals(fn)) {
         return opticFacing(t, c);
      } else if ("treadFoot".equals(fn)) {
         return treadFoot(t, c, stepIndex(c));
      } else if ("treadAxis".equals(fn)) {
         return treadAxis(stepIndex(c), c.castSeed());
      } else {
         double a = c.params().num("angle", 0.0);
         double r = c.params().num("radius", 0.0);
         if (fn.equals("aim")) {
            return d;
         } else {
            double[][] k = crawlKnots(c.env().terrain(d.x, d.z), feet.horizontalDistance());
            if (fn.equals("coneCenter")) {
               double y = k == null ? 0.0 : crawlAt(k, 6.0)[1];
               return along(d, 6.0, 0.0, Double.isFinite(y) ? y : 0.0);
            } else if (fn.equals("iceCluster") || fn.equals("fogBank")) {
               return onTop(d, k, r * Math.cos(a), r * Math.sin(a));
            } else if (fn.equals("clusterAim") || fn.equals("fogAim")) {
               return polar(d, 1.0, a, 0.0);
            } else if (fn.equals("crest")) {
               return feet.add(d).add(0.0, 0.45, 0.0);
            } else if (fn.equals("holdDust")) {
               return feet.add(0.0, 2.4, 0.0);
            } else if (fn.startsWith("trail")) {
               return chips(c, "shards", slot(fn, 5), t - c.beat("dissipate"), feet, d, 0.05, feet.y + 0.1);
            } else if (fn.startsWith("breaker")) {
               double side = fn.endsWith("Left") ? -0.7 : (fn.endsWith("Right") ? 0.7 : 0.0);
               return laidPolar(d, k, 12.0 * clamp((t - c.beat("dissipate") + 6.0) / 8.0), side * HALF_ANGLE, 0.15);
            } else {
               double start = c.beat("travel") + 3.0;
               boolean frost = fn.startsWith("frost");
               double reach = 12.0 * clamp((t + (frost ? 3 : 0) - start) / ((c.beat("impact") - start) * 1.5));
               if (!fn.equals("scatter") && !fn.equals("fieldDust")) {
                  double side = switch (fn) {
                     case "frostLeft" -> -0.73;
                     case "frostRight" -> 0.73;
                     case "frontLeft" -> -0.6;
                     case "frontRight" -> 0.74;
                     case "front" -> 0.04;
                     default -> 0.0;
                  };
                  return laidPolar(d, k, reach, HALF_ANGLE * (side + 0.1 * Math.sin(0.44 * t + 4.0 * side)), 0.06);
               } else {
                  Vec3 p = laidPolar(d, k, reach * Math.sqrt(fract(t * 0.61803398875 + 0.19)), (2.0 * fract(t * 0.371 + 0.23) - 1.0) * HALF_ANGLE, 0.12);
                  return p != null && !fn.equals("scatter") ? p.add(0.0, 2.1, 0.0) : p;
               }
            }
         }
      }
   }

   @Nullable
   public static double[][] crawlKnots(@Nullable double[][] steps, double aimAt) {
      if (steps != null && steps.length != 0) {
         ArrayList<double[]> pts = new ArrayList<>();
         pts.add(new double[]{0.0, 0.0, 0.0});
         double c = 0.0;
         double F = 0.0;
         double Y = 0.0;

         for (double[] step : steps) {
            double t = Math.max(F, step[0]);
            double y = step[1];
            if (y != Y && (!Double.isNaN(y) || !Double.isNaN(Y))) {
               if (t > F) {
                  c += t - F;
                  F = t;
                  pts.add(new double[]{c, t, Y});
               }

               if (Double.isFinite(Y) && Double.isFinite(y)) {
                  c += y > Y ? (y - Y) / 0.75 : Y - y;
               }

               Y = y;
               pts.add(new double[]{c, F, y});
            }
         }

         double ft = Math.max(0.0, Math.min(12.0, aimAt));
         int k = 0;

         while (k + 1 < pts.size() && ((double[])pts.get(k + 1))[1] <= ft) {
            k++;
         }

         double ct = pts.get(k)[0] + ft - pts.get(k)[1];
         if (ft > pts.get(k)[1]) {
            pts.add(k + 1, new double[]{ct, ft, pts.get(k)[2]});
         }

         double s = ft > 1.0E-6 && ct > 1.0E-6 ? ft / ct : 1.0;
         double[][] out = new double[pts.size()][];

         for (int i = 0; i < out.length; i++) {
            double[] p = pts.get(i);
            out[i] = new double[]{p[0] <= ct ? s * p[0] : ft + p[0] - ct, p[1], p[2]};
         }

         return out;
      } else {
         return null;
      }
   }

   static int crawlPiece(double[][] k, double u) {
      int i = 0;

      while (i + 1 < k.length && k[i + 1][0] <= u) {
         i++;
      }

      return i;
   }

   public static double[] crawlAt(double[][] k, double u) {
      return crawlAt(k, u, crawlPiece(k, u));
   }

   static double[] crawlAt(double[][] k, double u, int i) {
      double[] a = k[i];
      if (i + 1 >= k.length) {
         return new double[]{a[1] + u - a[0], a[2], 0.0};
      } else {
         double[] b = k[i + 1];
         double f = (u - a[0]) / (b[0] - a[0]);
         double y = a[2] + (b[2] - a[2]) * f;
         return new double[]{a[1] + (b[1] - a[1]) * f, y, a[1] == b[1] && Double.isFinite(y) ? Math.signum(b[2] - a[2]) : 0.0};
      }
   }

   @Nullable
   static Vec3 laid(Vec3 d, @Nullable double[][] k, double forward, double side, double up) {
      if (k == null) {
         return along(d, forward, side, up);
      } else {
         double[] at = crawlAt(k, forward);
         return Double.isFinite(at[1]) ? along(d, at[0] - at[2] * up, side, at[1] + up) : null;
      }
   }

   @Nullable
   private static Vec3 onTop(Vec3 d, @Nullable double[][] k, double u, double side) {
      if (k == null) {
         return along(d, u, side, 0.0);
      } else {
         double[] at = crawlAt(k, u);
         if (at[2] == 0.0) {
            return Double.isFinite(at[1]) ? along(d, at[0], side, at[1]) : null;
         } else {
            int i = crawlPiece(k, u);
            return along(d, at[0], side, k[i + 1][2] > k[i][2] ? k[i + 1][2] : k[i][2]);
         }
      }
   }

   @Nullable
   public static HeathIceMotion.Lift lift(String fn, double t, CloverMoveMotion.Context c) {
      Vec3 feet = v(c.anchor("target_feet", c.beat("impact")));
      Vec3 d = forward(feet);
      double[][] k = crawlKnots(c.env().terrain(d.x, d.z), feet.horizontalDistance());
      if (k == null) {
         return null;
      } else {
         ArrayList<double[]> at = new ArrayList<>();
         double y = 0.0;

         for (double[] knot : k) {
            if (Double.isFinite(knot[2]) && knot[2] != y) {
               at.add(new double[]{knot[1], knot[2]});
               y = knot[2];
            }
         }

         double[][] steps = at.toArray(new double[0][]);
         if (fn.equals("crawlLift")) {
            Vec3 f = v(c.anchor("target_feet", c.start() + t));
            return new HeathIceMotion.Lift(d.x, d.z, steps, 1.0, f.x * d.x + f.z * d.z);
         } else {
            double a = c.params().num("angle", 0.0);
            double r = c.params().num("radius", 0.0);
            Vec3 p = onTop(d, k, r * Math.cos(a), r * Math.sin(a));
            return p == null ? null : new HeathIceMotion.Lift(d.x, d.z, steps, 0.0, p.x * d.x + p.z * d.z);
         }
      }
   }

   @Nullable
   private static Vec3 laidPolar(Vec3 d, @Nullable double[][] k, double radius, double angle, double up) {
      return laid(d, k, radius * Math.cos(angle), radius * Math.sin(angle), up);
   }

   private static double sign(double[][] k, int i) {
      if (i >= 0 && i + 1 < k.length) {
         double[] a = k[i];
         double[] b = k[i + 1];
         return a[1] == b[1] && Double.isFinite(a[2] + b[2]) ? Math.signum(b[2] - a[2]) : 0.0;
      } else {
         return 0.0;
      }
   }

   @Nullable
   public static List<double[]> fold(CloverMoveMotion.Context c, double[] pos, double[] span) {
      Vec3 feet = v(c.anchor("target_feet", c.beat("impact")));
      Vec3 d = forward(feet);
      return foldStrips(d, crawlKnots(c.env().terrain(d.x, d.z), feet.horizontalDistance()), pos, span);
   }

   @Nullable
   public static List<double[]> foldStrips(Vec3 d, @Nullable double[][] k, double[] pos, double[] span) {
      if (k == null) {
         return null;
      } else {
         double half = Math.hypot(span[0], span[2]) / 2.0;
         double uc = pos[0] * d.x + pos[2] * d.z;
         double side = pos[2] * d.x - pos[0] * d.z;
         double yc = crawlAt(k, uc)[1];
         double up = pos[1] - (Double.isFinite(yc) ? yc : 0.0);
         double u0 = uc - half;
         double u1 = uc + half;
         ArrayList<Double> cuts = new ArrayList<>();
         cuts.add(u0);

         for (double[] knot : k) {
            if (knot[0] > u0 && knot[0] < u1) {
               cuts.add(knot[0]);
            }
         }

         cuts.add(u1);
         ArrayList<double[]> out = new ArrayList<>();

         for (int i = 0; i + 1 < cuts.size(); i++) {
            double ua = cuts.get(i);
            double ub = cuts.get(i + 1);
            if (!(ub - ua < 1.0E-9)) {
               int p = crawlPiece(k, (ua + ub) / 2.0);
               double own = sign(k, p);
               Vec3[] ends = new Vec3[2];

               for (int e = 0; e < 2; e++) {
                  double u = e == 0 ? ua : ub;
                  int next = e == 0 ? p - 1 : p + 1;
                  int j = Math.max(p, next);
                  double[] at = crawlAt(k, u, p);
                  boolean knotx = j < k.length && Math.abs(u - k[j][0]) < 1.0E-9;
                  double rise = own != 0.0 ? own : (knotx ? sign(k, next) : 0.0);
                  ends[e] = Double.isFinite(at[1]) ? along(d, at[0] - rise * up, side, at[1] + up) : null;
               }

               if (ends[0] != null && ends[1] != null) {
                  Vec3 m = ends[0].add(ends[1]).scale(0.5);
                  Vec3 ax = ends[1].subtract(ends[0]);
                  out.add(new double[]{m.x, m.y, m.z, ax.x, ax.y, ax.z, (ua - u0) / (2.0 * half), (ub - u0) / (2.0 * half)});
               }
            }
         }

         return out;
      }
   }

   private static Vec3 fang(String fn, double t, CloverMoveMotion.Context c, Vec3 feet, Vec3 d) {
      if ("skillGuardEye".equals(fn)) {
         return casterGuardFp(t, c);
      } else if ("opticFacing".equals(fn)) {
         return opticFacing(t, c);
      } else if ("treadFoot".equals(fn)) {
         return treadFoot(t, c, stepIndex(c));
      } else if ("treadAxis".equals(fn)) {
         return treadAxis(stepIndex(c), c.castSeed());
      } else if (fn.equals("aim")) {
         return d;
      } else if (fn.equals("rime")) {
         CloverMoveCore.Frame hand = c.frame("hand", t);
         return v(hand.at()).subtract(v(hand.up()).scale(c.params().num("reach", 0.18))).add(0.0, c.params().num("hover", 0.11), 0.0);
      } else {
         double distance = feet.horizontalDistance();
         double depth = Math.max(Math.min(0.25, 0.2 * distance), Math.min(Math.clamp(feet.y, 0.0, 4.25) * 56.0 / 68.0, Math.max(0.0, distance - 1.6)));
         Vec3 foot = new Vec3(feet.x, 0.0, feet.z).add(d.scale(c.params().num("forward", 0.0) - depth)).add(0.0, c.params().num("y", 0.0), 0.0);
         if (fn.equals("foot")) {
            return foot;
         } else if (fn.equals("gatheringAir")) {
            return foot.add(0.0, 0.67 + 0.27 * Math.sin(0.89 * t) + 0.13 * Math.cos(0.48 * t), 0.0);
         } else if (fn.equals("groundFront")) {
            double[] branch = FAULTS[(int)c.params().num("fault", 0.0)];
            double age = Math.max(0.0, t - c.beat("impact"));
            double length = 2.0 * age / (2.7 + Math.sqrt(7.290000000000001 + 0.56 * age));
            if (length > branch[1]) {
               return null;
            } else {
               double off = branch[2] * Math.sin(length / branch[1] * Math.PI * 1.65);
               double ca = Math.cos(branch[0]);
               double sa = Math.sin(branch[0]);
               return new Vec3(foot.x, 0.12, foot.z).add(along(d, ca * length - sa * off, sa * length + ca * off, 0.0));
            }
         } else {
            JsonObject piece = c.params().json().getAsJsonArray("pieces").get(slot(fn, 6)).getAsJsonObject();
            double age = t - c.beat("impact") - piece.get("brk").getAsDouble();
            double land = piece.get("land").getAsDouble();
            String phase = c.params().str("phase", "");
            switch (phase) {
               case "split":
                  if (age < 0.0 || age >= 3.0) {
                     return null;
                  }
                  break;
               case "flight":
                  if (age < 0.0 || age >= land) {
                     return null;
                  }
                  break;
               case "land":
                  if (age < land || age >= land + 2.0) {
                     return null;
                  }
            }

            double air = Math.clamp(age, 0.0, land);
            double skid = Math.clamp(age - land, 0.0, 5.0);
            Vec3 rest = vec(piece, "rest");
            Vec3 v0 = vec(piece, "v0");
            Vec3 p = rest.add(v0.scale(air + 0.44 * skid * (1.0 - skid / 10.0)));
            double y = age >= land ? piece.get("floor").getAsDouble() : rest.y + v0.y * air - 0.0235 * air * air;
            return new Vec3(foot.x, 0.0, foot.z).add(along(d, -p.z, p.x, phase.equals("land") ? 0.14 : Math.max(0.12, y)));
         }
      }
   }

   private static Vec3 wall(String fn, double t, CloverMoveMotion.Context c) {
      if (!fn.startsWith("wallShedding")) {
         return null;
      } else {
         JsonArray samples = c.params().json().getAsJsonArray("samples").get(slot(fn, 12)).getAsJsonArray();
         int i = (int)Math.floor(t + 1.0E-8);
         if (i >= 0 && i < samples.size() && !samples.get(i).isJsonNull()) {
            JsonArray p = samples.get(i).getAsJsonArray();
            return new Vec3(p.get(0).getAsDouble(), p.get(1).getAsDouble(), p.get(2).getAsDouble());
         } else {
            return null;
         }
      }
   }

   public static Vec3 clampDialFeet(Vec3 feet) {
      double d = Math.hypot(feet.x, feet.z);
      if (!(d <= 6.0) && !(d <= 1.0E-8)) {
         double k = 6.0 / d;
         return new Vec3(feet.x * k, feet.y, feet.z * k);
      } else {
         return feet;
      }
   }

   @Nullable
   public static Vec3 pickupPoint(int index, double age, Vec3 base, Vec3 ally, Vec3 dir, double radius) {
      if (!(age < 0.0) && !(age > 8.0)) {
         double u = Math.clamp(age / 8.0, 0.0, 1.0);
         double ease = u * u * (3.0 - 2.0 * u);
         double rightX = -dir.z;
         double rightZ = dir.x;
         double angle0 = (index * 2 + 1) * Math.PI / 4.0;
         double angle = angle0 + 0.55 * ease;
         double r0 = radius * 0.94;
         double r1 = 0.25;
         double rad = r0 + (r1 - r0) * ease;
         double cx = base.x + (ally.x - base.x) * ease;
         double cy = base.y + (ally.y - base.y) * ease;
         double cz = base.z + (ally.z - base.z) * ease;
         double ox = Math.cos(angle) * rad;
         double oz = Math.sin(angle) * rad;
         double lift = 0.06 * (1.0 - ease) + 0.16 * ease + 0.42 * Math.sin(Math.PI * u);
         return new Vec3(cx + rightX * ox + dir.x * oz, cy + lift, cz + rightZ * ox + dir.z * oz);
      } else {
         return null;
      }
   }

   public static Vec3 bracePieceCenter(Vec3 rest, Vec3 out, double speed, double up, double age) {
      double u = Math.max(0.0, age);
      double land = Math.max(2.0, (up + Math.sqrt(up * up + 0.072 * Math.max(0.02, rest.y))) / 0.036);
      double air = Math.min(land, u);
      double skid = Math.min(5.0, Math.max(0.0, u - land));
      double run = air + 0.35 * skid * (1.0 - skid / 10.0);
      return new Vec3(rest.x + out.x * speed * run, u >= land ? 0.04 : Math.max(0.04, rest.y + up * air - 0.018 * air * air), rest.z + out.z * speed * run);
   }

   private static Vec3 socketOffset(CloverMoveCore.Frame frame, double side, double height, double forward) {
      return v(frame.at()).add(v(frame.right()).scale(side)).add(v(frame.up()).scale(height)).add(v(frame.forward()).scale(forward));
   }

   @Nullable
   private static Vec3 rimeDial(String fn, double tick, CloverMoveMotion.Context c) {
      boolean liveCue = c.env().kitInstance() != null;
      if ("aim".equals(fn)) {
         return liveCue ? new Vec3(0.0, 0.0, -1.0) : forward(v(c.anchor("target_feet", c.beat("release"))));
      } else if ("palm".equals(fn)) {
         CloverMoveCore.Frame hand = c.frame("hand", tick);
         double reach = c.params().num("reach", 0.16);
         double hover = c.params().num("hover", 0.04);
         return v(hand.at()).subtract(v(hand.up()).scale(reach)).add(0.0, hover, 0.0);
      } else if ("dialFoot".equals(fn)) {
         Vec3 feet = liveCue ? v(c.anchor("target_feet", tick)) : clampDialFeet(v(c.anchor("target_feet", c.beat("release"))));
         return new Vec3(feet.x, feet.y + c.params().num("y", 0.0), feet.z);
      } else if ("bootFoot".equals(fn)) {
         Vec3 feet = v(c.anchor("target_feet", tick));
         return new Vec3(feet.x, feet.y + c.params().num("y", 0.0), feet.z);
      } else if ("armedFoot".equals(fn)) {
         if (liveCue) {
            Vec3 feet = v(c.anchor("target_feet", tick));
            return new Vec3(feet.x, feet.y + c.params().num("y", 0.0), feet.z);
         } else if (tick >= c.beat("impact")) {
            return null;
         } else {
            Vec3 feet = clampDialFeet(v(c.anchor("target_feet", c.beat("release"))));
            return new Vec3(feet.x, feet.y + c.params().num("y", 0.0), feet.z);
         }
      } else if ("claimFoot".equals(fn)) {
         Vec3 feet = liveCue && c.env().kitInstance() != null ? c.env().kitInstance().pos() : clampDialFeet(v(c.anchor("target_feet", c.beat("release"))));
         return new Vec3(feet.x, feet.y + c.params().num("y", 0.0), feet.z);
      } else if ("carrierWrist".equals(fn)) {
         CloverMoveCore.Frame frame = c.env().recipientFrame("right_hand", tick);
         if (frame != null) {
            return socketOffset(frame, 0.06, 0.09, 0.0);
         } else if (liveCue) {
            Vec3 feet = v(c.anchor("target_feet", tick));
            CloverMoveCore.Frame eye = c.env().recipientFrame("eye", tick);
            Vec3 right;
            Vec3 fwd;
            if (eye != null) {
               Vec3 ef = v(eye.forward());
               double fl = Math.hypot(ef.x, ef.z);
               fwd = fl > 1.0E-6 ? new Vec3(ef.x / fl, 0.0, ef.z / fl) : new Vec3(0.0, 0.0, 1.0);
               right = new Vec3(-fwd.z, 0.0, fwd.x);
            } else {
               double yawRad = Math.toRadians(c.env().kitInstance().yaw());
               fwd = new Vec3(-Math.sin(yawRad), 0.0, Math.cos(yawRad));
               right = new Vec3(-fwd.z, 0.0, fwd.x);
            }

            return feet.add(right.scale(0.36)).add(0.0, 0.96, 0.0).add(fwd.scale(0.18));
         } else {
            return socketOffset(c.frame("hand", tick), 0.06, 0.09, 0.0);
         }
      } else if ("carrierFacing".equals(fn)) {
         CloverMoveCore.Frame eye = c.env().recipientFrame("eye", tick);
         if (eye != null) {
            return v(eye.forward());
         } else if (liveCue) {
            double yawRad = Math.toRadians(c.env().kitInstance().yaw());
            return new Vec3(-Math.sin(yawRad), 0.0, Math.cos(yawRad));
         } else {
            return v(c.frame("eye", tick).forward());
         }
      } else {
         if (fn.startsWith("mote") && fn.length() == 5) {
            int idx = fn.charAt(4) - '0';
            if (idx >= 0 && idx <= 3) {
               Vec3 base = liveCue && c.env().kitInstance() != null
                  ? c.env().kitInstance().pos()
                  : clampDialFeet(v(c.anchor("target_feet", c.beat("release"))));
               Vec3 ally = v(c.anchor("target_feet", tick));
               Vec3 dir = liveCue ? new Vec3(0.0, 0.0, -1.0) : forward(v(c.anchor("target_feet", c.beat("release"))));
               return pickupPoint(idx, tick - c.beat("impact"), base, ally, dir, c.params().num("radius", 0.8));
            }
         }

         return null;
      }
   }

   private static Vec3 casterGuardFp(double tick, CloverMoveMotion.Context c) {
      CloverMoveCore.Frame eye = c.frame("eye", tick);
      double fwd = c.params().num("forward", 0.72);
      double right = c.params().num("right", 0.16);
      double down = c.params().num("down", 0.24);
      return v(eye.at()).add(v(eye.forward()).scale(fwd)).add(v(eye.right()).scale(right)).subtract(v(eye.up()).scale(down));
   }

   private static Vec3 opticFacing(double tick, CloverMoveMotion.Context c) {
      return v(c.frame("eye", tick).forward());
   }

   public static double[] treadOffset(int index, long seed, double trailing) {
      int s = (int)seed;
      return new double[]{(CloverMoveCore.hash01(index, s, 2) - 0.5) * 0.36, trailing + 0.13 * CloverMoveCore.hash01(index, s, 8)};
   }

   public static double treadScale(int index, long seed, boolean retreat) {
      return (0.63 + 0.39 * CloverMoveCore.hash01(index, (int)seed, 5)) * (retreat ? 1.02 : 0.91);
   }

   public static Vec3 treadAxis(int index, long seed) {
      double yaw = (CloverMoveCore.hash01(index, (int)seed, 3) - 0.5) * 2.45;
      return new Vec3(Math.sin(yaw), 0.0, -Math.cos(yaw));
   }

   public static int treadAlternate(int index, long seed) {
      return (int)Math.floor(CloverMoveCore.hash01(index, (int)seed, 1) * 2.0);
   }

   @Nullable
   private static Vec3 treadFoot(double tick, CloverMoveMotion.Context c, int stepIndex) {
      long seed = c.castSeed();
      int variant = (int)Math.round(c.params().num("variant", 0.0));
      if (treadAlternate(stepIndex, seed) != variant) {
         return null;
      } else {
         Vec3 feet = v(c.anchor("target_feet", tick));
         double[] off = treadOffset(stepIndex, seed, c.params().num("trailing", 0.47));
         return new Vec3(feet.x + off[0], feet.y + 0.012, feet.z + off[1]);
      }
   }

   @Nullable
   private static Vec3 treeFx(String fn, double tick, CloverMoveMotion.Context c) {
      Vec3 feet = v(c.anchor("target_feet", tick));
      Vec3 dir = forward(feet);

      return switch (fn) {
         case "aim" -> dir;
         case "targetPip" -> {
            double side = c.params().num("side", 0.0);
            double fwd = c.params().num("forward", 0.0);
            double y = c.params().num("y", 2.35);
            yield new Vec3(feet.x - dir.z * side + dir.x * fwd, feet.y + y, feet.z + dir.x * side + dir.z * fwd);
         }
         case "fangCore" -> {
            double back = c.params().num("back", 1.25);
            yield new Vec3(feet.x - dir.x * back, feet.y + c.params().num("y", 0.0), feet.z - dir.z * back);
         }
         case "targetCrown" -> new Vec3(feet.x, feet.y + c.params().num("y", 2.32), feet.z);
         case "targetFeet" -> new Vec3(feet.x, feet.y + c.params().num("y", 0.0), feet.z);
         case "casterGuard" -> {
            double fwd = c.params().num("forward", 0.62);
            double y = c.params().num("y", 1.18);
            double side = c.params().num("side", 0.0);
            yield new Vec3(dir.x * fwd - dir.z * side, y, dir.z * fwd + dir.x * side);
         }
         case "casterGuardFp", "skillGuardEye" -> casterGuardFp(tick, c);
         case "opticFacing" -> opticFacing(tick, c);
         case "casterFeet" -> new Vec3(0.0, c.params().num("y", 0.04), c.params().num("trailing", 0.0));
         case "casterChest" -> {
            Vec3 chest = v(c.anchor("chest", tick));
            yield new Vec3(chest.x, chest.y + c.params().num("dy", -0.08), chest.z);
         }
         default -> null;
      };
   }

   public record Lift(double dx, double dz, double[][] at, double ramp, double ref) {
      public double shift(double x, double z) {
         return this.ground(x * this.dx + z * this.dz) - this.ground(this.ref);
      }

      private double ground(double f) {
         double y = 0.0;
         double prev = 0.0;

         for (double[] a : this.at) {
            double k = this.ramp > 0.0
               ? HeathIceMotion.clamp(a[1] > prev ? (f - a[0] + this.ramp) / this.ramp : (f - a[0]) / this.ramp)
               : ((a[1] > prev ? !(f >= a[0]) : !(f > a[0])) ? 0.0 : 1.0);
            y += (a[1] - prev) * k;
            prev = a[1];
         }

         return y;
      }
   }
}
