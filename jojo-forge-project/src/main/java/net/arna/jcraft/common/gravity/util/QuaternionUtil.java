package net.arna.jcraft.common.gravity.util;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Math;
import org.joml.Quaternionf;
import org.joml.Vector3f;

public abstract class QuaternionUtil {
   public static float magnitude(Quaternionf quaternion) {
      return Mth.sqrt(quaternion.w() * quaternion.w() + quaternion.x() * quaternion.x() + quaternion.y() * quaternion.y() + quaternion.z() * quaternion.z());
   }

   public static float magnitudeSq(Quaternionf quaternion) {
      return quaternion.w() * quaternion.w() + quaternion.x() * quaternion.x() + quaternion.y() * quaternion.y() + quaternion.z() * quaternion.z();
   }

   public static Quaternionf quaternionf(Vector3f axis, float rotationAngle, boolean degrees) {
      if (degrees) {
         rotationAngle *= 0.017453292F;
      }

      float f = Math.sin(rotationAngle / 2.0F);
      float x = axis.x() * f;
      float y = axis.y() * f;
      float z = axis.z() * f;
      double w = java.lang.Math.cos((double)(rotationAngle / 2.0F));
      return new Quaternionf((double)x, (double)y, (double)z, w);
   }

   public static Quaternionf hamiltonProduct(Quaternionf p, Quaternionf q) {
      float nw = p.w * q.w - p.x * q.x - p.y * q.y - p.z * q.z;
      float nx = p.w * q.x + p.x * q.w + p.y * q.z - p.z * q.y;
      float ny = p.w * q.y - p.x * q.z + p.y * q.w + p.z * q.x;
      float nz = p.w * q.z + p.x * q.y - p.y * q.x + p.z * q.w;
      return new Quaternionf(nx, ny, nz, nw);
   }

   public static Quaternionf getViewRotation(float pitch, float yaw) {
      Quaternionf r1 = quaternionf(new Vector3f(1.0F, 0.0F, 0.0F), pitch, true);
      Quaternionf r2 = quaternionf(new Vector3f(0.0F, 1.0F, 0.0F), yaw + 180.0F, true);
      return hamiltonProduct(r1, r2);
   }

   public static Quaternionf getRotationBetween(Vec3 from, Vec3 to) {
      from = from.normalize();
      to = to.normalize();
      Vec3 axis = from.cross(to).normalize();
      double cos = from.dot(to);
      double angle = java.lang.Math.acos(cos);
      return quaternionf(axis.toVector3f(), (float)angle, false);
   }

   public static Quaternionf mult(Quaternionf a, Quaternionf b) {
      Quaternionf r = new Quaternionf(a);
      return hamiltonProduct(r, b);
   }

   public static Quaternionf inversed(Quaternionf a) {
      Quaternionf r = new Quaternionf(a);
      r.conjugate();
      return r;
   }
}
