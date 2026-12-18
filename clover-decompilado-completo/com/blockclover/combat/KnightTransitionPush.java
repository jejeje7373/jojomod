package com.blockclover.combat;

import java.util.function.Predicate;
import net.minecraft.world.phys.Vec3;

public final class KnightTransitionPush {
   private KnightTransitionPush() {
   }

   public static boolean applies(String move, Strike strike) {
      return strike.kind() == Strike.Kind.MOVE
         && strike.damage() == 0.0F
         && strike.knockback() > 0.0
         && ("knight_heaven_splitting_flash".equals(move) || "knight_awakening".equals(move));
   }

   public static Vec3 safeVelocity(Vec3 velocity, Predicate<Vec3> clearAndSupported) {
      double speed = velocity.horizontalDistance();
      if (speed < 0.001) {
         return velocity;
      } else {
         Vec3 direction = new Vec3(velocity.x / speed, 0.0, velocity.z / speed);
         double coast = 12.0;
         double distance = Math.min(32.0, speed * coast);
         double lastSafe = 0.0;

         for (int i = 0; i <= Math.ceil(distance * 4.0); i++) {
            double at = Math.min(distance, i * 0.25);
            if (!clearAndSupported.test(direction.scale(at))) {
               return direction.scale(Math.max(0.0, lastSafe - 0.25) / coast);
            }

            lastSafe = at;
         }

         return speed * coast <= distance ? velocity : direction.scale(distance / coast);
      }
   }
}
