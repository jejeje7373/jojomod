package com.blockclover.combat;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class HitShapes {
   private HitShapes() {
   }

   public static boolean swept(Vec3 a, Vec3 b, double radius, AABB box) {
      return firstSweep(a, b, radius, box) <= 1.0;
   }

   public static double firstSweep(Vec3 a, Vec3 b, double radius, AABB box) {
      int steps = Math.max(1, (int)Math.ceil(a.distanceTo(b) / Math.max(0.1, radius * 0.5)));

      for (int i = 0; i <= steps; i++) {
         if (sphere(a.lerp(b, (double)i / steps), radius, box)) {
            return (double)i / steps;
         }
      }

      return Double.POSITIVE_INFINITY;
   }

   public static double firstDisc(Vec3 from, Vec3 to, Vec3 centre, double radius) {
      double x = centre.x - from.x;
      double z = centre.z - from.z;
      double dx = to.x - from.x;
      double dz = to.z - from.z;
      double outside = x * x + z * z - radius * radius;
      if (outside <= 0.0) {
         return 0.0;
      } else {
         double length = dx * dx + dz * dz;
         double along = x * dx + z * dz;
         if (!(along <= 0.0) && length != 0.0) {
            double discriminant = along * along - length * outside;
            return discriminant < 0.0 ? Double.POSITIVE_INFINITY : (along - Math.sqrt(discriminant)) / length;
         } else {
            return Double.POSITIVE_INFINITY;
         }
      }
   }

   public static boolean sphere(Vec3 c, double radius, AABB box) {
      double x = c.x - clamp(c.x, box.minX, box.maxX);
      double y = c.y - clamp(c.y, box.minY, box.maxY);
      double z = c.z - clamp(c.z, box.minZ, box.maxZ);
      return x * x + y * y + z * z <= radius * radius;
   }

   public static boolean column(Vec3 foot, double radius, double slope, double flare, double height, double full, AABB box) {
      if (!(box.minY > foot.y + height) && !(box.maxY < foot.y - 0.5)) {
         double p = clamp((Math.min(box.maxY, foot.y + height) - foot.y) / Math.max(1.0E-6, full), 0.0, 1.0);
         return disc(foot, radius + slope * p + flare * p * p, box);
      } else {
         return false;
      }
   }

   public static boolean disc(Vec3 c, double radius, AABB box) {
      double x = c.x - clamp(c.x, box.minX, box.maxX);
      double z = c.z - clamp(c.z, box.minZ, box.maxZ);
      return x * x + z * z <= radius * radius;
   }

   private static double clamp(double v, double lo, double hi) {
      return Math.max(lo, Math.min(hi, v));
   }
}
