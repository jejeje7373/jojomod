package com.blockclover.combat;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class MeleeFooting {
   private static final double[] FIST_GAPS = new double[]{0.36, 0.42, 0.42, 0.36, 0.18};
   private static final double[] SWORD_GAPS = new double[]{0.62, 0.56, 0.5, 0.48, 0.46};
   public static final double THRUST_GAP = 0.72;
   private static final double EPSILON = 1.0E-10;

   private MeleeFooting() {
   }

   public static double windupWeight(double frame) {
      double u = Math.clamp(frame / 14.0, 0.0, 1.0);
      return u * u * (3.0 - 2.0 * u);
   }

   public static double advanceWeight(double frame, double contactFrame) {
      if (contactFrame <= 0.0) {
         return 1.0;
      } else {
         double u = Math.clamp(frame / contactFrame, 0.0, 1.0);
         return u * u * (3.0 - 2.0 * u);
      }
   }

   public static double horizontalGap(AABB a, AABB b) {
      double edgeX = Math.max(0.0, Math.max(a.minX - b.maxX, b.minX - a.maxX));
      double edgeZ = Math.max(0.0, Math.max(a.minZ - b.maxZ, b.minZ - a.maxZ));
      return Math.hypot(edgeX, edgeZ);
   }

   public static Vec3 advanceToRange(AABB player, AABB target, double gap, double budget) {
      if (!(budget <= 0.0) && !(player.maxY <= target.minY) && !(player.minY >= target.maxY)) {
         if (horizontalGap(player, target) <= gap + 1.0E-10) {
            return Vec3.ZERO;
         } else {
            double x = (target.minX - player.minX + target.maxX - player.maxX) * 0.5;
            double z = (target.minZ - player.minZ + target.maxZ - player.maxZ) * 0.5;
            double distance = Math.hypot(x, z);
            if (distance < 1.0E-6) {
               return Vec3.ZERO;
            } else {
               Vec3 inward = new Vec3(x / distance * budget, 0.0, z / distance * budget);
               return stopAtContact(player, target, inward, gap);
            }
         }
      } else {
         return Vec3.ZERO;
      }
   }

   public static Vec3 backstep(AABB player, AABB target, double gap, double budget, float heading) {
      if (!(budget <= 0.0) && !(player.maxY <= target.minY) && !(player.minY >= target.maxY)) {
         if (horizontalGap(player, target) >= gap) {
            return Vec3.ZERO;
         } else {
            double x = (player.minX - target.minX + player.maxX - target.maxX) * 0.5;
            double z = (player.minZ - target.minZ + player.maxZ - target.maxZ) * 0.5;
            double distance = Math.hypot(x, z);
            Vec3 outward;
            if (distance < 1.0E-6) {
               double yaw = Math.toRadians(heading);
               outward = new Vec3(Math.sin(yaw) * budget, 0.0, -Math.cos(yaw) * budget);
            } else {
               outward = new Vec3(x / distance * budget, 0.0, z / distance * budget);
            }

            return outward.add(stopAtContact(player.move(outward), target, outward.scale(-1.0), gap));
         }
      } else {
         return Vec3.ZERO;
      }
   }

   public static double fistGap(int step) {
      return FIST_GAPS[step];
   }

   public static double swordGap(int strike) {
      return strike == ComboOneChain.COUNT ? 0.72 : SWORD_GAPS[strike];
   }

   public static Vec3 swordTravel(AABB player, AABB target, Vec3 step, int strike, double scale) {
      double gap = swordGap(strike) * scale;
      return strike != ComboOneChain.COUNT - 1 && strike != ComboOneChain.COUNT ? limit(player, target, step, gap) : stopAtContact(player, target, step, gap);
   }

   public static Vec3 limit(AABB player, AABB target, Vec3 step, double gap) {
      return limit(player, target, step, gap, true);
   }

   public static Vec3 stopAtContact(AABB player, AABB target, Vec3 step, double gap) {
      return limit(player, target, step, gap, false);
   }

   private static Vec3 limit(AABB player, AABB target, Vec3 step, double gap, boolean slide) {
      if (!(player.maxY <= target.minY) && !(player.minY >= target.maxY) && step.horizontalDistanceSqr() != 0.0) {
         double x = (player.minX - target.minX + player.maxX - target.maxX) * 0.5;
         double z = (player.minZ - target.minZ + player.maxZ - target.maxZ) * 0.5;
         double halfX = (player.getXsize() + target.getXsize()) / 2.0;
         double halfZ = (player.getZsize() + target.getZsize()) / 2.0;
         double outerX = halfX + gap;
         double outerZ = halfZ + gap;
         if ((step.x != 0.0 || !(Math.abs(x) > outerX)) && (step.z != 0.0 || !(Math.abs(z) > outerZ))) {
            double time = Math.max(0.0, Math.max(enter(x, outerX, step.x), enter(z, outerZ, step.z)));
            if (!(time >= 1.0) && !(time > Math.min(exit(x, outerX, step.x), exit(z, outerZ, step.z)))) {
               double entryX = x + time * step.x;
               double entryZ = z + time * step.z;
               double normalX = entryX - Math.clamp(entryX, -halfX, halfX);
               double normalZ = entryZ - Math.clamp(entryZ, -halfZ, halfZ);
               double distanceSquared = normalX * normalX + normalZ * normalZ;
               double outside = distanceSquared - gap * gap;
               if (outside > 1.0E-10) {
                  double dot = normalX * step.x + normalZ * step.z;
                  double discriminant = dot * dot - step.horizontalDistanceSqr() * outside;
                  if (dot >= 0.0 || discriminant <= 0.0) {
                     return step;
                  }

                  double advance = outside / (-dot + Math.sqrt(discriminant));
                  time += advance;
                  if (time >= 1.0) {
                     return step;
                  }

                  normalX += advance * step.x;
                  normalZ += advance * step.z;
                  distanceSquared = normalX * normalX + normalZ * normalZ;
               } else if (distanceSquared == 0.0) {
                  boolean xFace = Math.abs(x) - halfX > Math.abs(z) - halfZ;
                  if (xFace) {
                     return x * step.x < 0.0 ? new Vec3(0.0, step.y, slide ? step.z : 0.0) : step;
                  }

                  return z * step.z < 0.0 ? new Vec3(slide ? step.x : 0.0, step.y, 0.0) : step;
               }

               double inward = step.x * normalX + step.z * normalZ;
               if (inward >= 0.0) {
                  return step;
               } else if (!slide) {
                  return new Vec3(step.x * time, step.y, step.z * time);
               } else {
                  double remove = (1.0 - time) * inward / distanceSquared;
                  return new Vec3(step.x - remove * normalX, step.y, step.z - remove * normalZ);
               }
            } else {
               return step;
            }
         } else {
            return step;
         }
      } else {
         return step;
      }
   }

   private static double enter(double center, double radius, double delta) {
      return delta == 0.0 ? Double.NEGATIVE_INFINITY : (-Math.copySign(radius, delta) - center) / delta;
   }

   private static double exit(double center, double radius, double delta) {
      return delta == 0.0 ? Double.POSITIVE_INFINITY : (Math.copySign(radius, delta) - center) / delta;
   }
}
