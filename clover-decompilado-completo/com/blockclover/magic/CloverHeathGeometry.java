package com.blockclover.magic;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class CloverHeathGeometry {
   public static final CloverHeathGeometry.Data DATA = CloverMarsKit.resource("heath_contacts", CloverHeathGeometry.Data.class);
   private static final double EPS = 1.0E-8;
   public static final double ERUPTION_REACH = eruptionReach();
   public static final double FANG_AIM_BACKOFF = 0.05;
   public static final double FANG_ON_REACH = 0.15;
   public static final int FANG_STICKY = 4;
   public static final int FANG_ON_TRAIL = 7;
   public static final double FANG_GROUND_INSET = 0.25;
   public static final double[][] FANG_FOOTPRINT = footprint(1.8);

   private CloverHeathGeometry() {
   }

   public static void preload() {
      CloverHeathKit.page("heath_ground_freeze");
   }

   public static Vec3 world(Vec3 origin, float yaw, Vec3 offset) {
      return CloverMarsGeometry.world(origin, yaw, offset);
   }

   public static Vec3 local(Vec3 origin, float yaw, Vec3 point) {
      return CloverMarsGeometry.local(origin, yaw, point);
   }

   public static Vec3 vector(double[] row) {
      return new Vec3(row[0], row[1], row[2]);
   }

   public static double freezeArrival(Vec3 local, double radius, double groundY, CloverHeathKit.Page page) {
      if (Math.abs(local.y - groundY) > 0.65) {
         return Double.POSITIVE_INFINITY;
      } else {
         double forward = -local.z;
         double side = Math.abs(local.x);
         double distance = Math.hypot(forward, side);
         double start = page.beat("travel") + DATA.lead;
         if (distance <= radius + 1.0E-8) {
            return start;
         } else {
            double first = distance - radius;
            double sin = Math.sin(DATA.angle);
            double cos = Math.cos(DATA.angle);
            if (forward * sin - side * cos < -1.0E-8) {
               double along = forward * cos + side * sin;
               double normal = side * cos - forward * sin;
               if (along < 0.0 || normal > radius + 1.0E-8) {
                  return Double.POSITIVE_INFINITY;
               }

               first = along - Math.sqrt(Math.max(0.0, radius * radius - normal * normal));
            }

            return first <= DATA.reach + 1.0E-8 ? start + (page.beat("impact") - start) * Math.clamp(first, 0.0, DATA.reach) / 8.0 : Double.POSITIVE_INFINITY;
         }
      }
   }

   public static Vec3 fangAim(Vec3 feet, Vec3 eye, Vec3 point, double range, double enemyFeet, CloverHeathGeometry.Floor floor) {
      Vec3 ray = point.subtract(eye);
      Vec3 at = ray.lengthSqr() > 1.0E-8 ? point.subtract(ray.normalize().scale(0.05)) : point;
      double dx = at.x - feet.x;
      double dz = at.z - feet.z;
      double d = Math.hypot(dx, dz);
      if (range > 0.0 && d > range) {
         at = new Vec3(feet.x + dx * range / d, at.y, feet.z + dz * range / d);
      }

      return new Vec3(at.x, Double.isFinite(enemyFeet) ? enemyFeet : floor.y(at.x, at.z, Math.max(at.y, point.y)), at.z);
   }

   public static boolean fangSteers(int age, int until) {
      return age >= 1 && age < until;
   }

   public static boolean fangOnBox(AABB box, Vec3 point) {
      double r = 0.15;
      return point.x >= box.minX - r
         && point.x <= box.maxX + r
         && point.y >= box.minY - r
         && point.y <= box.maxY + r
         && point.z >= box.minZ - r
         && point.z <= box.maxZ + r;
   }

   public static boolean fangOnBox(AABB box, Vec3 motion, Vec3 point) {
      double m = motion.length();
      Vec3 v = m > 1.0 ? motion.scale(1.0 / m) : motion;
      return fangOnBox(box.expandTowards(v.scale(-7.0)), point);
   }

   public static boolean fangKeeps(long now, long seen) {
      return now - seen <= 4L;
   }

   public static CloverHeathGeometry.FangStep steerFang(
      Vec3 feet, Vec3 eye, Vec3 crosshair, double range, double rate, Vec3 aim, double ground, double enemyFeet, CloverHeathGeometry.Floor floor
   ) {
      Vec3 want = fangAim(feet, eye, crosshair, range, enemyFeet, floor);
      double dx = want.x - aim.x;
      double dz = want.z - aim.z;
      double glide = Math.hypot(dx, dz);
      double k = glide > rate ? rate / glide : 1.0;
      double x = aim.x + dx * k;
      double z = aim.z + dz * k;
      dx = x - feet.x;
      dz = z - feet.z;
      double reach = Math.hypot(dx, dz);
      if (range > 0.0 && reach > range) {
         x = feet.x + dx * range / reach;
         z = feet.z + dz * range / reach;
      }

      boolean on = Double.isFinite(enemyFeet);
      double g = on ? floor.y(x, z, enemyFeet + 1.0E-8) : floor.y(x, z, Math.max(want.y, Math.max(aim.y, ground)) + 1.0E-8);
      double y = on ? enemyFeet : g;
      return new CloverHeathGeometry.FangStep(new Vec3(x, y, z), g);
   }

   public static Vec3 fangFoot(Vec3 aim) {
      Vec3 tip = vector(DATA.fangTip);
      double range = aim.horizontalDistance();
      if (range <= 1.0E-8) {
         return Vec3.ZERO;
      } else {
         double inset = Math.max(Math.min(0.25, range * 0.2), Math.min(Math.clamp(aim.y, 0.0, tip.y) * -tip.z / tip.y, Math.max(0.0, range - 1.6)));
         return new Vec3(aim.x * (1.0 - inset / range), 0.0, aim.z * (1.0 - inset / range));
      }
   }

   public static boolean fang(Vec3 aim, Vec3 feet, double height, double radius) {
      Vec3 tip = vector(DATA.fangTip);
      double low = Math.max(0.0, feet.y);
      double high = Math.min(tip.y, feet.y + height);
      if (high < low) {
         return false;
      } else {
         Vec3 p = feet.subtract(fangFoot(aim));
         double y = Math.clamp((p.x * tip.x + p.z * tip.z) * tip.y / (tip.x * tip.x + tip.z * tip.z), low, high);
         return Math.hypot(p.x - tip.x * y / tip.y, p.z - tip.z * y / tip.y) <= 0.8 * DATA.fangRadius * (1.0 - y / tip.y) + radius + 1.0E-8;
      }
   }

   public static boolean fangLive(int age, int impact) {
      return age >= impact && age < impact + DATA.fangActive();
   }

   public static boolean eruption(Vec3 foot, float yaw, AABB box) {
      double[][] ring = new double[4][];
      double[][] xz = new double[][]{{box.minX, box.minZ}, {box.maxX, box.minZ}, {box.maxX, box.maxZ}, {box.minX, box.maxZ}};

      for (int i = 0; i < 4; i++) {
         Vec3 p = local(foot, yaw, new Vec3(xz[i][0], foot.y, xz[i][1]));
         ring[i] = new double[]{p.x, p.z};
      }

      double low = box.minY - foot.y;
      double high = box.maxY - foot.y;

      for (double[][] slice : DATA.fangSlices()) {
         if (slice[0][1] >= low - 1.0E-8 && slice[0][0] <= high + 1.0E-8 && overlaps(slice, 1, ring, 0)) {
            return true;
         }
      }

      return false;
   }

   private static double[][] footprint(double height) {
      ArrayList<double[]> points = new ArrayList<>();

      for (double[][] slice : DATA.fangSlices()) {
         if (slice[0][0] < height - 1.0E-8) {
            points.addAll(Arrays.asList(slice).subList(1, slice.length));
         }
      }

      points.sort((a, b) -> a[0] != b[0] ? Double.compare(a[0], b[0]) : Double.compare(a[1], b[1]));
      List<double[]> lower = half(points);
      Collections.reverse(points);
      List<double[]> upper = half(points);
      lower.removeLast();
      upper.removeLast();
      lower.addAll(upper);
      return lower.toArray(double[][]::new);
   }

   private static List<double[]> half(List<double[]> points) {
      ArrayList<double[]> h = new ArrayList<>();

      for (double[] q : points) {
         while (h.size() > 1) {
            double[] o = h.get(h.size() - 2);
            double[] a = h.getLast();
            if ((a[0] - o[0]) * (q[1] - o[1]) - (a[1] - o[1]) * (q[0] - o[0]) > 1.0E-8) {
               break;
            }

            h.removeLast();
         }

         h.add(q);
      }

      return h;
   }

   private static double eruptionReach() {
      double reach = 0.0;

      for (double[][] slice : DATA.fangSlices()) {
         for (int i = 1; i < slice.length; i++) {
            reach = Math.max(reach, Math.hypot(slice[i][0], slice[i][1]));
         }
      }

      return reach;
   }

   private static boolean overlaps(double[][] a, int from, double[][] b, int start) {
      for (int pass = 0; pass < 2; pass++) {
         double[][] poly = pass == 0 ? a : b;
         int first = pass == 0 ? from : start;
         int n = poly.length - first;

         for (int i = 0; i < n; i++) {
            double[] p = poly[first + i];
            double[] q = poly[first + (i + 1) % n];
            double nx = q[1] - p[1];
            double nz = p[0] - q[0];
            double[] sa = span(a, from, nx, nz);
            double[] sb = span(b, start, nx, nz);
            if (sa[1] < sb[0] - 1.0E-8 || sb[1] < sa[0] - 1.0E-8) {
               return false;
            }
         }
      }

      return true;
   }

   private static double[] span(double[][] poly, int first, double nx, double nz) {
      double min = Double.POSITIVE_INFINITY;
      double max = Double.NEGATIVE_INFINITY;

      for (int i = first; i < poly.length; i++) {
         double d = poly[i][0] * nx + poly[i][1] * nz;
         min = Math.min(min, d);
         max = Math.max(max, d);
      }

      return new double[]{min, max};
   }

   public static double wall(Vec3 a, Vec3 b) {
      double[] hit = pane(a, b, 0);
      return hit == null ? Double.POSITIVE_INFINITY : hit[0];
   }

   public static double[] pane(Vec3 a, Vec3 b, int open) {
      Vec3 d = b.subtract(a);
      double first = Double.POSITIVE_INFINITY;
      int pane = -1;

      for (int i = 0; i < DATA.wall.length; i++) {
         if ((open >> i & 1) == 0) {
            double[] p = DATA.wall[i];
            double along = d.x * -p[3] + d.z * p[2];
            if (!(Math.abs(along) < 1.0E-8)) {
               double u = ((p[0] - a.x) * -p[3] + (p[1] - a.z) * p[2]) / along;
               if (!(u < 0.0) && !(u > 1.0) && !(u >= first)) {
                  double y = a.y + d.y * u;
                  double lateral = (a.x + d.x * u - p[0]) * p[2] + (a.z + d.z * u - p[1]) * p[3];
                  if (y >= 0.0 && y <= p[4] && Math.abs(lateral) <= 0.5) {
                     first = u;
                     pane = i;
                  }
               }
            }
         }
      }

      return pane < 0 ? null : new double[]{first, pane};
   }

   public static Vec3 funeralTip(int index, double charge, Vec3 launchFeet) {
      double[][] socket = DATA.sockets[index];
      Vec3 origin = vector(socket[0]).lerp(vector(socket[1]), charge);
      Vec3 diff = origin.subtract(launchFeet);
      Vec3 bearing = new Vec3(diff.x, 0.0, diff.z).normalize();
      double side = 0.12 * Math.sin(2.4 * index);
      return launchFeet.add(0.19 * bearing.x + side * bearing.z, 1.16 + 0.18 * Math.cos(2.4 * index), 0.19 * bearing.z - side * bearing.x);
   }

   public record Counter(int open, int release, double threshold, double step, int max, int stunTicks, double stagger, int flight) {
      public int shards(double damage) {
         return damage < this.threshold ? 0 : Math.min(this.max, 2 + (int)Math.floor((damage - this.threshold) / this.step));
      }

      public double fraction(double damage) {
         return Math.min(1.0, damage / (this.threshold + (this.max - 2) * this.step));
      }
   }

   public record Data(
      double reach,
      double angle,
      double lead,
      double blockRadius,
      double[] fangTip,
      double fangRadius,
      int fangActive,
      double[][][] fangSlices,
      double[][] lift,
      double[][] hail,
      double[][] wall,
      CloverHeathGeometry.Counter counter,
      double[][][] sockets
   ) {
   }

   public record FangStep(Vec3 aim, double ground) {
   }

   @FunctionalInterface
   public interface Floor {
      double y(double var1, double var3, double var5);
   }
}
