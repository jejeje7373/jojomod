package com.blockclover.combat.ai;

import net.minecraft.world.phys.Vec3;

public final class AimRules {
   private AimRules() {
   }

   public static double maxLead(int level) {
      return Math.min(12.0, 3.0 + 0.6 * level);
   }

   public static double error(int level) {
      return Math.max(1.5, 6.0 - 0.35 * level);
   }

   public static double humanoidError(int level, double difficultyScale) {
      double base = Math.max(1.0, 2.35 - 0.12 * level);
      return Math.max(0.75, base * Math.max(0.4, difficultyScale));
   }

   public static Vec3 lead(Vec3 from, Vec3 target, Vec3 velocity, double speed, double maxLead) {
      double t = Math.min(maxLead, from.distanceTo(target) / Math.max(0.05, speed));
      return target.add(velocity.x * t, 0.0, velocity.z * t);
   }

   public static Vec3 lead(Vec3 from, Vec3 target, Vec3 velocity, double speed, double extraTicks, double maxLead) {
      double spd = Math.max(0.05, speed);
      double extra = Math.max(0.0, extraTicks);
      double t1 = Math.min(maxLead, extra + (speed > 0.0 ? from.distanceTo(target) / spd : 0.0));
      Vec3 p1 = target.add(velocity.x * t1, 0.0, velocity.z * t1);
      double t2 = Math.min(maxLead, extra + (speed > 0.0 ? from.distanceTo(p1) / spd : 0.0));
      return target.add(velocity.x * t2, 0.0, velocity.z * t2);
   }

   public static Vec3 off(Vec3 from, Vec3 point, double yaw, double pitch) {
      Vec3 d = point.subtract(from);
      double r = Math.toRadians(yaw);
      double x = d.x * Math.cos(r) - d.z * Math.sin(r);
      double z = d.x * Math.sin(r) + d.z * Math.cos(r);
      return from.add(x, d.y + d.length() * Math.tan(Math.toRadians(pitch)), z);
   }
}
