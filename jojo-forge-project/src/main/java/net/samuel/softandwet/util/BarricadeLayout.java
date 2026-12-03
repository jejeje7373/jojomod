package net.samuel.softandwet.util;

import net.minecraft.world.phys.Vec3;

public final class BarricadeLayout {
   public static final double DISTANCE = 2.0;
   private static final double[] OFFSETS = new double[]{-1.15, -0.4, 0.35, 1.1, -0.75, 0.75};

   private BarricadeLayout() {
   }

   public static BarricadeLayout.Facing facing(float pitch, float yaw) {
      Vec3 forward = Vec3.directionFromRotation(pitch, yaw).normalize();
      Vec3 right = forward.cross(new Vec3(0.0, 1.0, 0.0));
      right = right.lengthSqr() < 1.0E-12 ? Vec3.directionFromRotation(0.0F, yaw + 90.0F).normalize() : right.normalize();
      Vec3 up = right.cross(forward).normalize();
      return new BarricadeLayout.Facing(forward, right, up);
   }

   public static record Facing(Vec3 forward, Vec3 right, Vec3 up) {
      public Vec3 bubblePosition(Vec3 origin, int index) {
         return origin.add(this.forward.scale(2.0))
            .add(this.right.scale(BarricadeLayout.OFFSETS[index]))
            .add(this.up.scale(index >= 4 ? 0.65 : 0.0));
      }
   }
}
