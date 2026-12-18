package com.blockclover.magic;

public record CloverMoveSpace(double originX, double groundY, double originZ, double yawDeg) {
   public double[] toWorld(double[] lab) {
      double yaw = Math.toRadians(this.yawDeg);
      double s = Math.sin(yaw);
      double c = Math.cos(yaw);
      return new double[]{this.originX - c * lab[0] + s * lab[2], this.groundY + lab[1], this.originZ - s * lab[0] - c * lab[2]};
   }

   public double[] toLab(double[] world) {
      double yaw = Math.toRadians(this.yawDeg);
      double s = Math.sin(yaw);
      double c = Math.cos(yaw);
      double dx = world[0] - this.originX;
      double dz = world[2] - this.originZ;
      return new double[]{-c * dx - s * dz, world[1] - this.groundY, s * dx - c * dz};
   }

   public double[] dirToLab(double[] world) {
      double yaw = Math.toRadians(this.yawDeg);
      double s = Math.sin(yaw);
      double c = Math.cos(yaw);
      return new double[]{-c * world[0] - s * world[2], world[1], s * world[0] - c * world[2]};
   }
}
