package com.blockclover.combat.ai;

import java.util.List;
import net.minecraft.world.phys.Vec3;

public final class FootworkRules {
   private static final double APART = Math.toRadians(75.0);

   private FootworkRules() {
   }

   public static Vec3 circle(Vec3 centre, Vec3 self, List<Vec3> others, double radius, double spin) {
      double own = angle(centre, self);
      double push = 0.0;

      for (Vec3 o : others) {
         double gap = wrap(own - angle(centre, o));
         if (Math.abs(gap) < APART) {
            push += (gap < 0.0 ? -1 : 1) * (APART - Math.abs(gap));
         }
      }

      double angle = own + Math.clamp(spin + push, -0.9, 0.9);
      return centre.add(Math.cos(angle) * radius, 0.0, Math.sin(angle) * radius);
   }

   public static Vec3 pincer(Vec3 centre, Vec3 partner, Vec3 self, double radius, double degrees) {
      double from = angle(centre, partner);
      double turn = Math.toRadians(degrees);
      Vec3 a = centre.add(Math.cos(from + turn) * radius, 0.0, Math.sin(from + turn) * radius);
      Vec3 b = centre.add(Math.cos(from - turn) * radius, 0.0, Math.sin(from - turn) * radius);
      return distance(a, self) <= distance(b, self) ? a : b;
   }

   public static Vec3 flankApproach(Vec3 target, Vec3 self, List<Vec3> allies, int side, double flankDeg) {
      double dist = distance(target, self);
      if (!allies.isEmpty() && !(dist <= 2.4)) {
         double own = angle(target, self);
         double nearestGap = Double.POSITIVE_INFINITY;
         double pushDir = 0.0;
         boolean crowded = false;

         for (Vec3 ally : allies) {
            double gap = wrap(own - angle(target, ally));
            double absGap = Math.abs(gap);
            if (absGap < Math.toRadians(68.0)) {
               crowded = true;
               if (absGap < nearestGap) {
                  nearestGap = absGap;
                  pushDir = absGap > 0.14 ? Math.signum(gap) : (side >= 0 ? 1.0 : -1.0);
               }
            }
         }

         if (!crowded) {
            return target;
         } else {
            double taper = Math.clamp((dist - 2.4) / 6.0, 0.25, 1.0);
            double turn = Math.toRadians(flankDeg) * taper * (pushDir == 0.0 ? (side >= 0 ? 1.0 : -1.0) : pushDir);
            double stepRadius = Math.max(1.9, dist * 0.62);
            double nextAngle = own + turn;
            return new Vec3(target.x + Math.cos(nextAngle) * stepRadius, target.y, target.z + Math.sin(nextAngle) * stepRadius);
         }
      } else {
         return target;
      }
   }

   public static Vec3 cover(Vec3 centre, Vec3 ally, double radius) {
      return centre.add(flat(ally.subtract(centre)).scale(Math.min(radius, distance(centre, ally) * 0.6)));
   }

   public static double offLine(Vec3 a, Vec3 b, Vec3 p) {
      double dx = b.x - a.x;
      double dz = b.z - a.z;
      double len = dx * dx + dz * dz;
      double k = len < 1.0E-9 ? 0.0 : Math.clamp(((p.x - a.x) * dx + (p.z - a.z) * dz) / len, 0.0, 1.0);
      return Math.hypot(p.x - (a.x + dx * k), p.z - (a.z + dz * k));
   }

   public static Vec3 away(Vec3 self, Vec3 threat, double blocks) {
      return self.add(flat(self.subtract(threat)).scale(blocks));
   }

   public static Vec3 across(Vec3 self, Vec3 threat, int side) {
      Vec3 d = flat(self.subtract(threat));
      return new Vec3(-d.z * side, 0.0, d.x * side);
   }

   public static Vec3 flat(Vec3 d) {
      double len = Math.hypot(d.x, d.z);
      return len < 1.0E-4 ? new Vec3(0.0, 0.0, 1.0) : new Vec3(d.x / len, 0.0, d.z / len);
   }

   public static Vec3 direction(float yaw) {
      double r = Math.toRadians(yaw);
      return new Vec3(-Math.sin(r), 0.0, Math.cos(r));
   }

   public static double distance(Vec3 a, Vec3 b) {
      return Math.hypot(a.x - b.x, a.z - b.z);
   }

   public static double rushLength(double distance, double past, double max) {
      return Math.clamp(distance + past, Math.min(4.0, max), max);
   }

   public static double speed(double blocksPerSecond, double attribute) {
      return attribute <= 0.0 ? 0.0 : Math.sqrt(blocksPerSecond / 43.2) / Math.max(0.01, attribute);
   }

   public static float yaw(Vec3 from, Vec3 to) {
      return (float)Math.toDegrees(Math.atan2(-(to.x - from.x), to.z - from.z));
   }

   private static double angle(Vec3 centre, Vec3 p) {
      return Math.atan2(p.z - centre.z, p.x - centre.x);
   }

   private static double wrap(double a) {
      return a - (Math.PI * 2) * Math.floor((a + Math.PI) / (Math.PI * 2));
   }
}
