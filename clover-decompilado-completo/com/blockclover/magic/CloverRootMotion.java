package com.blockclover.magic;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.phys.Vec3;

public final class CloverRootMotion {
   private double forward;
   private double up;
   private double right;

   public void carry(Entity entity, double yawDeg, double toForward, double toUp) {
      this.carry(entity, yawDeg, toForward, toUp, 0.0);
   }

   public void carry(Entity entity, double yawDeg, double toForward, double toUp, double toRight) {
      double df = toForward - this.forward;
      double du = toUp - this.up;
      double dr = toRight - this.right;
      this.forward = toForward;
      this.up = toUp;
      this.right = toRight;
      if (df != 0.0 || du != 0.0 || dr != 0.0) {
         double yaw = Math.toRadians(yawDeg);
         Vec3 v = entity.getDeltaMovement();
         entity.move(MoverType.SELF, new Vec3(-Math.sin(yaw) * df - Math.cos(yaw) * dr, du, Math.cos(yaw) * df - Math.sin(yaw) * dr));
         entity.setDeltaMovement(0.0, du != 0.0 ? 0.0 : v.y, 0.0);
         entity.resetFallDistance();
      }
   }
}
