package com.blockclover.client.encounter;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

final class FogGateState {
   private static final double FADE_TICKS = 8.0;
   private static final double CONTACT = 0.65;
   private FogGateState.Shape shape;
   private AABB bounds;
   private double start;
   private boolean active = true;
   private boolean armed = true;
   private double contact = Double.NEGATIVE_INFINITY;
   private float hitX;
   private float hitY;

   static float mistHeight(int wallHeight) {
      return Math.max(4.75F, Math.min(16, wallHeight) + 1.0F);
   }

   FogGateState(FogGateState.Shape shape, double tick) {
      this.shape = shape;
      this.bounds = shape.bounds();
      this.start = tick;
   }

   void refit(FogGateState.Shape next) {
      if (!next.equals(this.shape)) {
         this.shape = next;
         this.bounds = next.bounds();
      }
   }

   FogGateState.Shape shape() {
      return this.shape;
   }

   AABB bounds() {
      return this.bounds;
   }

   boolean active() {
      return this.active;
   }

   private double amount(double tick) {
      double u = Math.clamp((tick - this.start) / 8.0, 0.0, 1.0);
      return this.active ? u : 1.0 - u;
   }

   void show(boolean value, double tick) {
      if (value != this.active) {
         this.start = tick - 8.0 * (1.0 - Math.clamp((tick - this.start) / 8.0, 0.0, 1.0));
         this.active = value;
      }
   }

   float opacity(double tick) {
      double u = this.amount(tick);
      return (float)(u * u * (3.0 - 2.0 * u));
   }

   boolean expired(double tick) {
      return !this.active && this.amount(tick) <= 0.0;
   }

   float hitX() {
      return this.hitX;
   }

   float hitY() {
      return this.hitY;
   }

   float age(double tick) {
      return (float)Math.clamp((tick - this.contact) / 20.0, 0.0, 9.0);
   }

   void resetTouch() {
      this.armed = true;
      this.contact = Double.NEGATIVE_INFINITY;
   }

   boolean movement(Vec3 before, Vec3 feet, double eyeHeight, double tick) {
      if (!this.active) {
         return false;
      } else {
         double a = this.shape.plane(before);
         double b = this.shape.plane(feet);
         boolean crossed = a < 0.0 != b < 0.0;
         Vec3 at = crossed ? before.lerp(feet, a / (a - b)) : feet;
         if (!this.armed && Math.abs(b) >= 1.5) {
            this.armed = true;
         }

         if (!this.shape.within(at)) {
            return false;
         } else {
            if (this.armed && (crossed || Math.abs(b) <= 0.65 && Math.abs(b) < Math.abs(a))) {
               this.armed = false;
               this.contact = tick;
               this.hitX = (float)this.shape.side(at);
               this.hitY = (float)(at.y + eyeHeight - 0.45 - this.shape.feet.y);
            }

            return crossed && b < 0.0;
         }
      }
   }

   record Shape(Vec3 feet, float yaw, float width, float leftWing, float rightWing, float height) {
      Shape(Vec3 feet, float yaw, float width, float leftWing, float rightWing) {
         this(feet, yaw, width, leftWing, rightWing, FogGateState.mistHeight(0));
      }

      double plane(Vec3 p) {
         return (p.x - this.feet.x) * Math.sin(this.yaw) + (p.z - this.feet.z) * Math.cos(this.yaw);
      }

      double side(Vec3 p) {
         return (p.x - this.feet.x) * Math.cos(this.yaw) - (p.z - this.feet.z) * Math.sin(this.yaw);
      }

      boolean within(Vec3 p) {
         double x = this.side(p);
         return x >= -this.width * 0.5 - this.leftWing && x <= this.width * 0.5 + this.rightWing && p.y >= this.feet.y - 0.35 && p.y <= this.feet.y + 4.75;
      }

      AABB bounds() {
         double c = Math.cos(this.yaw);
         double s = Math.sin(this.yaw);
         double shift = (this.rightWing - this.leftWing) * 0.5;
         double span = (this.width + this.leftWing + this.rightWing) * 0.5 + 0.5;
         double x = this.feet.x + shift * c;
         double z = this.feet.z - shift * s;
         double dx = Math.abs(c) * span + Math.abs(s) * 1.75;
         double dz = Math.abs(s) * span + Math.abs(c) * 1.75;
         return new AABB(x - dx, this.feet.y - 0.35, z - dz, x + dx, this.feet.y + this.height + 0.55, z + dz);
      }
   }
}
