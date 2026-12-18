package com.blockclover.relic.spell;

import net.minecraft.world.phys.Vec3;

public final class ScrollAreaRules {
   public static final double WALL_PULLBACK = 0.3;
   public static final int REACTION_TICKS = 5;

   private ScrollAreaRules() {
   }

   public static Vec3 spot(Vec3 feet, Vec3 aim, double range) {
      return spot(feet, aim, range, 0.0F);
   }

   public static Vec3 spot(Vec3 feet, Vec3 aim, double range, float yawDeg) {
      if (!aim.isFinite()) {
         return feet;
      } else {
         double dx = aim.x - feet.x;
         double dz = aim.z - feet.z;
         double d = Math.hypot(dx, dz);
         if (aim.y - feet.y > Math.max(2.0, d)) {
            Vec3 dir = direction(feet, aim, yawDeg);
            double dist = Math.max(0.0, range - 0.3);
            return new Vec3(feet.x + dir.x * dist, feet.y + 1.0, feet.z + dir.z * dist);
         } else if (d < 1.0E-6) {
            return new Vec3(feet.x, aim.y, feet.z);
         } else {
            double k = Math.max(0.0, Math.min(d, range) - (d > 0.3 ? 0.3 : 0.0)) / d;
            return new Vec3(feet.x + dx * k, aim.y, feet.z + dz * k);
         }
      }
   }

   public static Vec3 direction(Vec3 feet, Vec3 aim, float yawDeg) {
      double dx = aim.x - feet.x;
      double dz = aim.z - feet.z;
      double d = Math.hypot(dx, dz);
      if (aim.isFinite() && d > 0.5) {
         return new Vec3(dx / d, 0.0, dz / d);
      } else {
         double yaw = Math.toRadians(Float.isFinite(yawDeg) ? yawDeg : 0.0);
         return new Vec3(-Math.sin(yaw), 0.0, Math.cos(yaw));
      }
   }

   public static boolean inCylinder(Vec3 centre, double radius, double down, double up, ScrollAreaRules.Body b) {
      if (b.ally()) {
         return false;
      } else {
         double dx = b.x() - centre.x;
         double dz = b.z() - centre.z;
         return dx * dx + dz * dz <= radius * radius + 1.0E-9 && inBand(centre.y, down, up, b);
      }
   }

   public static boolean inBand(double groundY, double down, double up, ScrollAreaRules.Body b) {
      return b.y() <= groundY + up + 1.0E-9 && b.y() + b.height() >= groundY - down - 1.0E-9;
   }

   public static boolean due(long last, long now, int every) {
      return last == Long.MIN_VALUE || now - last >= every;
   }

   public record Body(double x, double y, double z, double height, boolean ally) {
   }
}
