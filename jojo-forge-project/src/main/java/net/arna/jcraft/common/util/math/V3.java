package net.arna.jcraft.common.util.math;

import net.minecraft.world.phys.Vec3;

public final class V3 {
   public double x;
   public double y;
   public double z;

   public V3() {
   }

   public V3(Vec3 src) {
      this(src.x, src.y, src.z);
   }

   public V3(Vec3 src, double scalar) {
      this(src.x * scalar, src.y * scalar, src.z * scalar);
   }

   public V3(double x, double y, double z) {
      this.x = x;
      this.y = y;
      this.z = z;
   }

   public V3 add(Vec3 rhs) {
      return this.add(rhs.x, rhs.y, rhs.z);
   }

   public V3 add(Vec3 rhs, double scalar) {
      return this.add(rhs.x * scalar, rhs.y * scalar, rhs.z * scalar);
   }

   public V3 add(double x, double y, double z) {
      this.x += x;
      this.y += y;
      this.z += z;
      return this;
   }

   public V3 scale(double scalar) {
      this.x *= scalar;
      this.y *= scalar;
      this.z *= scalar;
      return this;
   }

   public V3 set(Vec3 src, double scalar) {
      this.x = src.x * scalar;
      this.y = src.y * scalar;
      this.z = src.z * scalar;
      return this;
   }

   public double lengthSqr() {
      return this.x * this.x + this.y * this.y + this.z * this.z;
   }

   public boolean isZero() {
      return this.x == 0.0 && this.y == 0.0 && this.z == 0.0;
   }

   public Vec3 toImmutable() {
      return new Vec3(this.x, this.y, this.z);
   }
}
