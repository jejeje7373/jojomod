package net.samuel.softandwet.util;

import net.minecraft.world.phys.Vec3;

public final class ProjectileAim {
   private ProjectileAim() {
   }

   public static Vec3 velocity(Vec3 from, Vec3 to, double speed, double gravity) {
      Vec3 distance = to.subtract(from);
      if (!(distance.lengthSqr() < 1.0E-6) && Double.isFinite(distance.lengthSqr()) && Double.isFinite(speed) && !(speed <= 0.0)) {
         for (double launchSpeed = speed; launchSpeed <= speed * 4.0; launchSpeed *= 1.25) {
            Vec3 solution = solve(distance, launchSpeed, gravity);
            if (solution != null) {
               return solution;
            }
         }

         return distance.normalize().scale(speed);
      } else {
         return Vec3.ZERO;
      }
   }

   private static Vec3 solve(Vec3 distance, double speed, double gravity) {
      double low = 0.0;

      for (double high = 0.25; high <= 120.0; high += 0.25) {
         if (requiredVelocity(distance, high, gravity).lengthSqr() <= speed * speed) {
            for (int i = 0; i < 40; i++) {
               double middle = (low + high) * 0.5;
               if (requiredVelocity(distance, middle, gravity).lengthSqr() > speed * speed) {
                  low = middle;
               } else {
                  high = middle;
               }
            }

            return requiredVelocity(distance, high, gravity);
         }

         low = high;
      }

      return null;
   }

   private static Vec3 requiredVelocity(Vec3 distance, double ticks, double gravity) {
      int whole = (int)ticks;
      double drag = Math.pow(0.99, (double)whole);
      double travel = (1.0 - drag) / 0.01 + (ticks - (double)whole) * drag;
      double fall = gravity * (ticks - travel) / 0.01;
      return distance.add(0.0, fall, 0.0).scale(1.0 / travel);
   }

   public static Vec3 utilityRecoil(Vec3 momentum, Vec3 aim, boolean ultimate) {
      return momentum.add(aim.normalize().scale(-PlunderRules.launchSpeed(ultimate)));
   }
}
