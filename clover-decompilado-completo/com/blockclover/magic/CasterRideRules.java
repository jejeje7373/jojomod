package com.blockclover.magic;

import java.util.function.DoubleFunction;
import net.minecraft.world.phys.Vec3;

public final class CasterRideRules {
   static final int SETTLE = 4;

   private CasterRideRules() {
   }

   public static Vec3 offset(DoubleFunction<Vec3> ride, double tick, double last, Vec3 origin, Vec3 server, Vec3 lerped) {
      Vec3 end = ride.apply(last);
      double length = end == null ? 0.0 : end.length();
      if (!(length < 0.05) && !(progress(ride, tick - 4.0, length) >= 1.0)) {
         double now = progress(ride, tick, length);
         boolean moved = server.distanceTo(origin) > 0.5 * length;
         if (!(now <= 0.0) || moved && progress(ride, tick + 4.0, length) > 0.0) {
            Vec3 at = ride.apply(tick);
            Vec3 path = at == null ? Vec3.ZERO : at;
            Vec3 landing = moved ? server.subtract(origin) : end;
            Vec3 drawn = origin.add(path).add(landing.subtract(end).scale(now)).subtract(lerped);
            if (!moved && !(now < 1.0)) {
               int since = 1;

               while (since < 4 && progress(ride, tick - since, length) >= 1.0) {
                  since++;
               }

               return drawn.scale(1.0 - since / 4.0);
            } else {
               return drawn;
            }
         } else {
            return Vec3.ZERO;
         }
      } else {
         return Vec3.ZERO;
      }
   }

   private static double progress(DoubleFunction<Vec3> ride, double tick, double length) {
      Vec3 at = ride.apply(tick);
      double p = at == null ? 0.0 : at.length() / length;
      return p > 0.999999 ? 1.0 : p;
   }
}
