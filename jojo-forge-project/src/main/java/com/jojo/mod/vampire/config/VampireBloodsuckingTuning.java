package com.jojo.mod.vampire.config;

public final class VampireBloodsuckingTuning {
   public static final int COMMAND_TIMING_OFFSET_TICKS = -10;
   public static final int READY_GRAB_COMMAND_TICK = 8;
   public static final int READY_END_TICK = 16;
   public static final int SLAM_COMMAND_TICK = 35;
   public static final int TARGET_LIFT_START_COMMAND_TICK = 35;
   public static final int TARGET_LIFT_END_COMMAND_TICK = 50;
   public static final int ABSORB_VISUAL_START_TICK = 50;
   public static final int ABSORB_DAMAGE_START_COMMAND_TICK = 70;
   public static final int ABSORB_DAMAGE_INTERVAL_TICKS = 20;
   public static final int ABSORB_DAMAGE_PULSES = 5;
   public static final int THROW_COMMAND_TICK = 170;
   public static final int SEQUENCE_VISUAL_END_TICK = 170;
   public static final double CAMERA_FORWARD = 0.45;
   public static final double CAMERA_RIGHT = -1.55;
   public static final double CAMERA_UP = 0.25;
   public static final double CAMERA_LOOK_TARGET_BLEND = 0.48;
   public static final double CAMERA_LOOK_RIGHT = 0.08;
   public static final double CAMERA_LOOK_UP = 0.22;
   public static final double CAMERA_WALL_PADDING = 0.12;
   public static final double TARGET_HAND_FORWARD = 0.0;
   public static final double TARGET_HAND_RIGHT = 0.0;
   public static final double TARGET_HAND_UP = 0.0;
   public static final float TARGET_ROTATION_PITCH_DEGREES = 0.0F;
   public static final float TARGET_ROTATION_YAW_DEGREES = 0.0F;
   public static final float TARGET_ROTATION_ROLL_DEGREES = -90.0F;
   public static final double TARGET_GRIP_HEIGHT_RATIO = 0.7;
   public static final double TARGET_GRIP_HEIGHT_MIN = 0.38;
   public static final double TARGET_FRONT_ATTACH_DEPTH_RATIO = 0.48;
   public static final double TARGET_FRONT_ATTACH_DEPTH_MIN = 0.1;
   public static final float HAND_FOLLOW_FACTOR = 1.0F;
   public static final double SERVER_POSITION_EPSILON = 4.0E-4;
   public static final double SERVER_MOTION_EPSILON_SQR = 1.0E-8;

   private VampireBloodsuckingTuning() {
   }

   public static int commandTick(int baseTick) {
      return Math.max(0, baseTick + -10);
   }
}
