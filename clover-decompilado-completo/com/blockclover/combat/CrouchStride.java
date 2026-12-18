package com.blockclover.combat;

import org.joml.Quaternionf;
import org.joml.Vector3f;

public final class CrouchStride {
   private static final int ROOT = 0;
   private static final int BODY = 1;
   private static final int RIGHT_LEG = 7;
   private static final int LEFT_LEG = 9;
   private static final double CYCLE = 10.0;
   private static final double STANCE = 5.25;

   private CrouchStride() {
   }

   static CrouchStride.Angles step(double tick, CrouchStride.Direction direction, int side, double hipX, double hipZ, double upper, double speed) {
      double phase = (tick + (side < 0 ? 5.0 : 0.0)) % 10.0;
      double u = Math.max(0.0, (phase - 5.25) / 4.75);
      double lift = Math.sin(Math.PI * u);
      double travel = speed * 16.0 / 18.75;
      double along = (2.625 - phase + 10.0 * u * u * (3.0 - 2.0 * u)) * travel;
      double dx = side * (2.7 + 2.5 * travel * Math.abs(direction.right)) + direction.right * along - hipX;
      double dz = -direction.forward * along - 0.45 - hipZ;
      double open = Math.sin(0.09 * dx);
      double face = Math.cos(0.09 * dx);
      double limit = upper + 6.0 - 0.12;
      double reach = Math.sqrt(Math.max(0.0, limit * limit - dx * dx - dz * dz));
      double height = 11.56 - 0.22 * Math.cos(phase * Math.PI / 2.5) - 0.88 * lift * lift;
      double inflate = side > 0 ? 0.24 : 0.28;
      double down = Math.min(reach, height - 1.8);
      int i = 0;

      while (true) {
         double planar = Math.sqrt(dx * dx + down * down);
         double distance = Math.sqrt(planar * planar + dz * dz);
         double calf = (36.0 + distance * distance - upper * upper) / (2.0 * distance);
         double bend = Math.sqrt(Math.max(0.0, 36.0 - calf * calf));
         double projection = (planar * calf - dz * bend * face) / distance;
         double sx = (dx * projection - down * bend * open) / planar;
         double sy = (down * projection + dx * bend * open) / planar;
         double sz = (dz * calf + planar * bend * face) / distance;
         if (i == 5) {
            return new CrouchStride.Angles(Math.atan2(dx - sx, down - sy), Math.atan2(sx, sy), Math.asin((sz - dz) / upper), Math.asin(-sz / 6.0));
         }

         double flat = Math.sqrt(sx * sx + sy * sy);
         double x = sx / flat;
         double y = sy / 6.0;
         double z = sy / flat * sz / 6.0;
         double sole = inflate * y + (2.0 + inflate) * (Math.abs(x) + Math.abs(z));
         double toe = Math.max(1.77 * side * x, -1.98 * side * x) + 0.017931 * y + 3.085317 * z;
         down = Math.min(reach, height - Math.max(sole, toe));
         i++;
      }
   }

   public static void fit(ComboOneMotion.Pose pose, double tick, CrouchStride.Direction direction, double speed) {
      if (!(direction.weight <= 0.0)) {
         Quaternionf root = pose.boneRotation(0);
         Quaternionf inverse = root.conjugate(new Quaternionf());
         Vector3f waist = new Vector3f(0.0F, -12.0F, 0.0F)
            .rotate(pose.boneRotation(1))
            .add(0.0F, 24.0F, 0.0F)
            .add(pose.boneOffset(1))
            .rotate(root)
            .add(pose.boneOffset(0));

         for (int side = 1; side >= -1; side -= 2) {
            int leg = side > 0 ? 7 : 9;
            Vector3f hip = new Vector3f(side * 2, 12.0F, 0.0F).add(pose.boneOffset(leg)).rotate(root).add(pose.boneOffset(0));
            hip.y = waist.y - 0.26F;
            Vector3f hinge = new Vector3f(0.0F, -6.0F, 0.0F).add(pose.boneOffset(leg + 1));
            CrouchStride.Angles angles = step(tick, direction, side, hip.x, hip.z, hinge.length(), speed);
            float weight = (float)direction.weight;
            pose.boneOffset(leg).lerp(hip.sub(pose.boneOffset(0)).rotate(inverse).sub(side * 2, 12.0F, 0.0F), weight);
            Quaternionf upper = new Quaternionf()
               .rotationZYX((float)angles.thighRoll, 0.0F, (float)angles.thigh)
               .rotateTo(hinge, new Vector3f(0.0F, -1.0F, 0.0F));
            pose.boneRotation(leg).slerp(inverse.mul(upper, new Quaternionf()), weight);
            Quaternionf lower = new Quaternionf().rotationZYX((float)angles.shinRoll, 0.0F, (float)angles.shin);
            pose.boneRotation(leg + 1).slerp(upper.conjugate().mul(lower), weight);
         }
      }
   }

   record Angles(double thighRoll, double shinRoll, double thigh, double shin) {
   }

   public record Direction(double right, double forward, double weight) {
      public static final CrouchStride.Direction FORWARD = new CrouchStride.Direction(0.0, 1.0, 0.0);

      public CrouchStride.Direction advance(double dx, double dz, double yaw, boolean walking) {
         double speed = Math.hypot(dx, dz);
         if (walking && !(speed <= 0.001)) {
            double sin = Math.sin(yaw);
            double cos = Math.cos(yaw);
            double x = -(dx * cos + dz * sin) / speed;
            double z = (dz * cos - dx * sin) / speed;
            double mix = Math.clamp((0.98 - z) / 0.22, 0.0, 1.0);
            return new CrouchStride.Direction(
               this.weight == 0.0 ? x : toward(this.right, x),
               this.weight == 0.0 ? z : toward(this.forward, z),
               toward(this.weight, mix * mix * (3.0 - 2.0 * mix))
            );
         } else {
            return !walking && this.weight != 0.0 ? new CrouchStride.Direction(this.right, this.forward, Math.max(0.0, this.weight - 0.5)) : this;
         }
      }

      private static double toward(double from, double to) {
         return from + Math.clamp(to - from, -0.4, 0.4);
      }

      public CrouchStride.Direction interpolate(CrouchStride.Direction next, float partial) {
         return this.equals(next)
            ? this
            : new CrouchStride.Direction(
               this.weight == 0.0 ? next.right : this.right + partial * (next.right - this.right),
               this.weight == 0.0 ? next.forward : this.forward + partial * (next.forward - this.forward),
               this.weight + partial * (next.weight - this.weight)
            );
      }
   }
}
