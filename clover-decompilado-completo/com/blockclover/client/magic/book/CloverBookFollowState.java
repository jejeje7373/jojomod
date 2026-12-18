package com.blockclover.client.magic.book;

import com.blockclover.magic.CloverBookFollow;
import com.blockclover.magic.CloverCastTable;

final class CloverBookFollowState {
   static final int MAX_STEPS = 60;
   private static final double TELEPORT_BLOCKS = 8.0;
   private static final double EPSILON = 1.0E-9;
   private final CloverCastTable.Follow follow;
   private CloverBookFollow.State committed;
   private CloverBookFollow.State renderSample;
   private boolean firstPerson;
   private double origin;
   private double previousTime;
   private double previousYaw;
   private long stepIndex;
   private final double[] previousFeet = new double[3];
   private CloverBookFollow.Result lastFrame;

   CloverBookFollowState(CloverCastTable.Follow follow) {
      this.follow = follow;
   }

   static double labYaw(double minecraftYawDegrees) {
      return Math.PI - Math.toRadians(minecraftYawDegrees);
   }

   CloverBookFollow.Result update(double seconds, double[] pos, double yaw, boolean firstPerson) {
      CloverBookFollow.Caster current = new CloverBookFollow.Caster(pos, yaw);
      double step = this.follow.step();
      long nextIndex = (long)Math.floor((seconds - this.origin + 1.0E-9) / step);
      if (this.committed == null || seconds < this.previousTime || nextIndex - this.stepIndex > 60L || firstPerson != this.firstPerson || this.teleported(pos)) {
         this.firstPerson = firstPerson;
         this.committed = new CloverBookFollow.State(this.follow, current, 1, firstPerson);
         this.renderSample = new CloverBookFollow.State(this.follow, current, 1, firstPerson);
         this.origin = seconds;
         this.stepIndex = 0L;
         this.lastFrame = this.committed.result(current);
      } else if (seconds > this.previousTime) {
         double span = seconds - this.previousTime;
         double turn = wrap(yaw - this.previousYaw);

         while (this.stepIndex < nextIndex) {
            double stepTime = this.origin + ++this.stepIndex * step;
            double fraction = Math.clamp((stepTime - this.previousTime) / span, 0.0, 1.0);
            double[] feet = new double[3];

            for (int axis = 0; axis < 3; axis++) {
               feet[axis] = this.previousFeet[axis] + (pos[axis] - this.previousFeet[axis]) * fraction;
            }

            this.committed.advance(new CloverBookFollow.Caster(feet, this.previousYaw + turn * fraction), step);
         }

         double remainder = seconds - (this.origin + this.stepIndex * step);
         if (remainder > 1.0E-9) {
            this.renderSample.copyMotionFrom(this.committed);
            this.renderSample.advance(current, remainder);
            this.lastFrame = this.renderSample.result(current);
         } else {
            this.lastFrame = this.committed.result(current);
         }
      }

      this.previousTime = seconds;
      this.previousYaw = yaw;
      System.arraycopy(pos, 0, this.previousFeet, 0, 3);
      return this.lastFrame;
   }

   private boolean teleported(double[] feet) {
      double dx = feet[0] - this.previousFeet[0];
      double dy = feet[1] - this.previousFeet[1];
      double dz = feet[2] - this.previousFeet[2];
      return dx * dx + dy * dy + dz * dz > 64.0;
   }

   private static double wrap(double a) {
      return a - (Math.PI * 2) * Math.floor(a / (Math.PI * 2) + 0.5);
   }

   double[] restRot() {
      return CloverBookFollow.restOf(this.follow, 1, this.firstPerson).rot();
   }
}
