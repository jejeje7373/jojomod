package com.blockclover.encounter;

import java.util.List;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class SoftWallRules {
   public static final double HEIGHT = 4.75;
   private static final double EPS = 1.0E-7;

   private SoftWallRules() {
   }

   static Vec3 sweep(
      List<SoftWallRules.Wall> doors,
      @Nullable Vec3 center,
      double radius,
      boolean admitted,
      Vec3 from,
      Vec3 delta,
      double half,
      double height,
      double extraHeight
   ) {
      if (delta.x == 0.0 && delta.z == 0.0) {
         return delta;
      } else {
         for (int pass = 0; pass < 3; pass++) {
            if (center != null) {
               delta = clipArena(center, radius, from, delta, half, admitted, pass == 0);
            }

            Vec3 beforeDoors = delta;

            for (int i = 0; i < doors.size(); i++) {
               delta = clip(doors.get(i), from, delta, half, height, extraHeight);
            }

            if (beforeDoors == delta) {
               return delta;
            }
         }

         return new Vec3(0.0, delta.y, 0.0);
      }
   }

   private static double normal(double n) {
      return Math.abs(n) < 1.0E-6 ? 0.0 : (Math.abs(n) > 0.999999999999 ? Math.signum(n) : n);
   }

   public static Vec3 clip(SoftWallRules.Wall wall, Vec3 from, Vec3 motion, double half, double height, double extraHeight) {
      double dx = from.x - wall.feet.x;
      double dz = from.z - wall.feet.z;
      double span = wall.width * 0.5 + half * 2.0;
      if (!(Math.abs(dx) > span + Math.abs(motion.x)) && !(Math.abs(dz) > span + Math.abs(motion.z))) {
         double nx = normal(Math.sin(wall.yaw));
         double nz = normal(Math.cos(wall.yaw));
         double speed = motion.x * nx + motion.z * nz;
         if (speed != 0.0 && (speed < 0.0 ? !wall.mayIn : !wall.mayOut)) {
            double plane = dx * nx + dz * nz;
            if (!(plane * speed > 0.0) && (plane != 0.0 || wall.mayIn || wall.mayOut)) {
               double support = half * (Math.abs(nx) + Math.abs(nz));
               double available = Math.max(0.0, Math.abs(plane) - support);
               if (Math.abs(speed) <= available) {
                  return motion;
               } else {
                  double t0 = available / Math.abs(speed);
                  double t1 = Math.min(1.0, (Math.abs(plane) + support) / Math.abs(speed));
                  double u = dx * nz - dz * nx;
                  double du = motion.x * nz - motion.z * nx;
                  double width = wall.width * 0.5 + support;
                  if (du == 0.0) {
                     if (Math.abs(u) >= width) {
                        return motion;
                     }
                  } else {
                     double a = (-width - u) / du;
                     double b = (width - u) / du;
                     t0 = Math.max(t0, Math.min(a, b));
                     t1 = Math.min(t1, Math.max(a, b));
                  }

                  if (t0 > t1) {
                     return motion;
                  } else {
                     double y0 = from.y + motion.y * t0;
                     double y1 = from.y + motion.y * t1;
                     if (!(Math.min(y0, y1) >= wall.feet.y + wall.height + extraHeight) && !(Math.max(y0, y1) + height <= wall.feet.y - 0.35)) {
                        double blocked = speed - Math.copySign(available, speed);
                        return new Vec3(motion.x - nx * blocked, motion.y, motion.z - nz * blocked);
                     } else {
                        return motion;
                     }
                  }
               }
            } else {
               return motion;
            }
         } else {
            return motion;
         }
      } else {
         return motion;
      }
   }

   public static Vec3 clipArena(Vec3 center, double radius, Vec3 from, Vec3 motion, double half, boolean admitted) {
      return clipArena(center, radius, from, motion, half, admitted, true);
   }

   private static Vec3 clipArena(Vec3 center, double radius, Vec3 from, Vec3 motion, double half, boolean admitted, boolean slide) {
      double x = from.x - center.x;
      double z = from.z - center.z;
      double tx = x + motion.x;
      double tz = z + motion.z;
      double end2 = tx * tx + tz * tz;
      double limit = radius - half;
      if (!(limit <= 0.0) && !(end2 <= limit * limit + 1.0E-7)) {
         double start2 = x * x + z * z;
         double len2 = motion.horizontalDistanceSqr();
         if (len2 == 0.0) {
            return motion;
         } else {
            double dot = x * motion.x + z * motion.z;
            if (start2 > limit * limit) {
               if (start2 <= radius * radius && admitted) {
                  if (end2 <= start2) {
                     return motion;
                  }

                  limit = Math.sqrt(start2);
               } else {
                  double t = Math.clamp(-dot / len2, 0.0, 1.0);
                  double nearX = x + motion.x * t;
                  double nearZ = z + motion.z * t;
                  if (nearX * nearX + nearZ * nearZ >= limit * limit) {
                     return motion;
                  }
               }
            }

            double t = Math.clamp((Math.sqrt(Math.max(0.0, dot * dot + len2 * (limit * limit - start2))) - dot) / len2, 0.0, 1.0);
            if (!admitted && Math.abs(from.y + motion.y * t - center.y) > 20.0) {
               return motion;
            } else if (!slide) {
               return new Vec3(motion.x * t, motion.y, motion.z * t);
            } else {
               double scale = limit / Math.sqrt(end2);
               return new Vec3(tx * scale - x, motion.y, tz * scale - z);
            }
         }
      } else {
         return motion;
      }
   }

   public static boolean blocksStep(SoftWallRules.Wall wall, Vec3 from, Vec3 to, double pad, double extraHeight) {
      Vec3 movement = to.subtract(from);
      return clip(wall, from, movement, pad, 0.0, extraHeight) != movement;
   }

   @Nullable
   public static Vec3 correction(SoftWallRules.Wall wall, Vec3 before, Vec3 now) {
      Vec3 motion = now.subtract(before);
      Vec3 clipped = clip(wall, before, motion, 0.0, 0.0, 0.0);
      return clipped == motion ? null : before.add(clipped);
   }

   public record Wall(Vec3 feet, float yaw, float width, boolean mayIn, boolean mayOut, float height, boolean visible) {
      public Wall(Vec3 feet, float yaw, float width, boolean mayIn, boolean mayOut, float height) {
         this(feet, yaw, width, mayIn, mayOut, height, true);
      }

      public Wall(Vec3 feet, float yaw, float width, boolean mayIn, boolean mayOut) {
         this(feet, yaw, width, mayIn, mayOut, 4.75F, true);
      }
   }
}
