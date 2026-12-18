package com.blockclover.door;

import net.minecraft.core.Direction;
import net.minecraft.core.Direction.Axis;

public final class AutoDoorRules {
   public static final double OPEN_RADIUS = 1.8;
   public static final double CLOSE_RADIUS = 3.0;
   public static final double VERTICAL_SPAN = 1.0;
   public static final double WIDE_OPEN_RADIUS = 2.8;
   public static final double WIDE_CLOSE_RADIUS = 4.0;
   public static final double WIDE_HALF_SPAN = 1.0;
   public static final double WIDE_MIN_DY = -1.25;
   public static final double WIDE_MAX_DY = 1.5;
   public static final int CLOSE_DELAY_TICKS = 15;
   public static final double RESCAN_MOVE = 0.25;
   public static final int RESCAN_TICKS = 5;

   private AutoDoorRules() {
   }

   public static boolean within(double dx, double dy, double dz, double radius) {
      return Math.abs(dy) <= 1.0 && dx * dx + dz * dz <= radius * radius;
   }

   public static boolean withinWide(double dx, double dy, double dz, Direction facing, double radius) {
      if (!(dy < -1.25) && !(dy > 1.5)) {
         boolean spansZ = facing.getAxis() == Axis.X;
         double along = spansZ ? dz : dx;
         double across = spansZ ? dx : dz;
         double alongDist = Math.max(0.0, Math.abs(along) - 1.0);
         return alongDist * alongDist + across * across <= radius * radius;
      } else {
         return false;
      }
   }

   public static double scanColumnRadiusSq() {
      double r = Math.max(1.8, 2.8);
      return r * r + 0.25;
   }

   public static boolean rescan(double movedSq, int ticksSinceScan) {
      return movedSq > 0.0625 || ticksSinceScan >= 5;
   }

   public static int idle(int idle, boolean anyoneNear) {
      return anyoneNear ? 0 : idle + 1;
   }

   public static Direction partnerSide(Direction facing, boolean rightHinge) {
      return rightHinge ? facing.getCounterClockWise() : facing.getClockWise();
   }

   public static boolean pairs(Direction facing, boolean rightHinge, Direction otherFacing, boolean otherRightHinge) {
      return facing == otherFacing && rightHinge != otherRightHinge;
   }

   public static AutoDoorRules.Step step(boolean manual, boolean open, int idle, boolean doorwayClear) {
      if (manual) {
         return idle > 0 ? AutoDoorRules.Step.FORGET : AutoDoorRules.Step.KEEP;
      } else if (!open) {
         return AutoDoorRules.Step.FORGET;
      } else {
         return idle >= 15 && doorwayClear ? AutoDoorRules.Step.CLOSE : AutoDoorRules.Step.KEEP;
      }
   }

   public static enum Step {
      KEEP,
      CLOSE,
      FORGET;
   }
}
