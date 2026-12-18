package com.blockclover.combat;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

public final class MeleeContactShape {
   private static final Vec3[] WORLD = new Vec3[]{new Vec3(1.0, 0.0, 0.0), new Vec3(0.0, 1.0, 0.0), new Vec3(0.0, 0.0, 1.0)};

   private MeleeContactShape() {
   }

   public static MeleeContactShape.Box at(int step, double seconds, Vec3 feet, float yaw, float scale) {
      return at(ComboOneMotion.sampleLocomotion(MeleeComboChain.clip(step), seconds), step, feet, yaw, scale);
   }

   public static MeleeContactShape.Box at(ComboOneMotion.Pose pose, int step, Vec3 feet, float yaw, float scale) {
      return at(pose, MeleeComboChain.mainLimb(step), feet, yaw, scale);
   }

   public static MeleeContactShape.Box at(int step, MeleeContactShape.Limb limb, double seconds, Vec3 feet, float yaw, float scale) {
      return at(ComboOneMotion.sampleLocomotion(MeleeComboChain.clip(step), seconds), limb, feet, yaw, scale);
   }

   public static MeleeContactShape.Box at(ComboOneMotion.Pose pose, MeleeContactShape.Limb limb, Vec3 feet, float yaw, float scale) {
      Vec3 center = Vec3.ZERO;
      Vec3[] axis = new Vec3[3];
      float angle = (float)Math.toRadians(180.0F - yaw);
      float pixels = 0.9375F * scale / 16.0F;

      for (int i = 0; i < 3; i++) {
         Vector3f point = new Vector3f(limb.rest);
         Vector3f normal = new Vector3f(i == 0 ? 1.0F : 0.0F, i == 1 ? 1.0F : 0.0F, i == 2 ? 1.0F : 0.0F);
         pose.transform(limb.bone, point, normal);
         if (i == 0) {
            center = feet.add(new Vec3(point.rotateY(angle).mul(pixels)));
         }

         axis[i] = new Vec3(normal.rotateY(angle).normalize().mul(pixels * limb.extent[i]));
      }

      return new MeleeContactShape.Box(center, axis[0], axis[1], axis[2]);
   }

   public record Box(Vec3 center, Vec3 x, Vec3 y, Vec3 z) {
      private double radius(Vec3 axis) {
         return Math.abs(this.x.dot(axis)) + Math.abs(this.y.dot(axis)) + Math.abs(this.z.dot(axis));
      }

      public AABB bounds() {
         return new AABB(this.center, this.center)
            .inflate(this.radius(MeleeContactShape.WORLD[0]), this.radius(MeleeContactShape.WORLD[1]), this.radius(MeleeContactShape.WORLD[2]));
      }

      private boolean separates(Vec3 n, Vec3 delta, Vec3 half) {
         return Math.abs(delta.dot(n)) > this.radius(n) + half.x * Math.abs(n.x) + half.y * Math.abs(n.y) + half.z * Math.abs(n.z) + 1.0E-9;
      }

      public boolean touches(AABB target) {
         if (!this.bounds().intersects(target)) {
            return false;
         } else {
            Vec3 delta = target.getCenter().subtract(this.center);
            Vec3 half = new Vec3(target.getXsize() / 2.0, target.getYsize() / 2.0, target.getZsize() / 2.0);

            for (Vec3 side : new Vec3[]{this.x, this.y, this.z}) {
               if (this.separates(side, delta, half)) {
                  return false;
               }

               for (Vec3 world : MeleeContactShape.WORLD) {
                  if (this.separates(side.cross(world), delta, half)) {
                     return false;
                  }
               }
            }

            return true;
         }
      }
   }

   public static enum Limb {
      RIGHT_FIST("bipedRightForearm", 6.0F, 14.0F, 0.0F, 2.0F, 2.0F, 2.0F),
      LEFT_FIST("bipedLeftForearm", -6.0F, 14.0F, 0.0F, 2.0F, 2.0F, 2.0F),
      RIGHT_FOOT("bipedRightShin", 2.0F, 1.82F, -0.34F, 2.28F, 2.1F, 2.74F),
      LEFT_FOOT("bipedLeftShin", -2.0F, 1.82F, -0.34F, 2.28F, 2.1F, 2.74F),
      RIGHT_KNEE("bipedRightShin", 2.0F, 6.0F, 0.0F, 2.0F, 2.0F, 2.0F),
      LEFT_KNEE("bipedLeftShin", -2.0F, 6.0F, 0.0F, 2.0F, 2.0F, 2.0F);

      final String bone;
      final Vector3f rest;
      final float[] extent;

      private Limb(String bone, float x, float y, float z, float ex, float ey, float ez) {
         this.bone = bone;
         this.rest = new Vector3f(x, y, z);
         this.extent = new float[]{ex, ey, ez};
      }
   }
}
