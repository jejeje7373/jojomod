package com.jojo.mod.client.effect;

public final class TuskAct4VGoldenRectangleTuning {
   public static boolean FOLLOW_CAMERA_DURING_V = true;
   @Deprecated
   public static boolean SMOOTH_CAMERA_FOLLOW = false;
   @Deprecated
   public static double CAMERA_FOLLOW_RESPONSE = 30.0;
   @Deprecated
   public static double MAX_SMOOTH_FRAME_SECONDS = 0.05;
   public static double GLOBAL_X = 0.0;
   public static double GLOBAL_Y = 0.06;
   public static double GLOBAL_Z = 0.18;
   public static double GLOBAL_SCALE = 1.0;
   public static boolean USE_GLOW_RENDER = true;
   public static float OUTLINE_HALF_WIDTH = 0.024F;
   public static float CORE_HALF_WIDTH = 0.012F;
   public static float MOTION_TICKS = 28.0F;
   public static float REVEAL_TICKS = 9.0F;
   public static boolean SETTLE_REBOUND_ENABLED = true;
   public static float SETTLE_REBOUND_START = 0.7F;
   public static float SETTLE_REBOUND_AMPLITUDE = 0.16F;
   public static boolean AIM_BREATH_ENABLED = true;
   public static float AIM_BREATH_BLEND_TICKS = 8.0F;
   public static float AIM_RING_SWAY_SPEED = 0.5F;
   public static double AIM_RING_WOBBLE = 0.018;
   public static double AIM_RING_ANGLE_STRENGTH = 0.42;
   public static double AIM_RING_SCALE_STRENGTH = 0.35;
   public static double AIM_RING_POSITION_STRENGTH = 0.48;
   public static boolean AIM_CONTINUOUS_ROTATION_ENABLED = true;
   public static double AIM_CONTINUOUS_ROLL_DEG_PER_TICK = 3.45;
   public static final TuskAct4VGoldenRectangleTuning.Frame FRAME_1 = new TuskAct4VGoldenRectangleTuning.Frame(
      "FRAME_1_MAIN_REAR", -0.86, 0.5, 0.48, 10.0, 30.0, 30.0, 2.72, 4.05, -0.16, 0.12, 0.08, 0.84, 0.0F, 0.0F, 0.95F, -12.0, 8.0, -198.0, 0.0, 1.0, -1.0
   );
   public static final TuskAct4VGoldenRectangleTuning.Frame FRAME_2 = new TuskAct4VGoldenRectangleTuning.Frame(
      "FRAME_2_UPPER", -0.16, 0.07, 0.58, 30.0, 50.0, 20.0, 1.58, 1.97, 0.1, 0.1, 0.06, 0.86, 1.6F, 0.9F, 0.91F, 14.0, -10.0, 196.0, 18.0, 0.88, 0.92
   );
   public static final TuskAct4VGoldenRectangleTuning.Frame FRAME_3 = new TuskAct4VGoldenRectangleTuning.Frame(
      "FRAME_3_RIGHT_BACK", -1.0, 0.15, 0.5, -30.0, -20.0, 40.0, 1.48, 1.97, 0.1, 0.1, 0.06, 0.86, 3.0F, 2.0F, 0.89F, -16.0, 12.0, -200.0, 36.0, 0.92, -0.88
   );
   public static final TuskAct4VGoldenRectangleTuning.Frame FRAME_4 = new TuskAct4VGoldenRectangleTuning.Frame(
      "FRAME_4_LOWER_FRONT", -1.0, 1.3, 0.18, 10.0, 45.0, 30.0, 2.02, 1.7, -0.16, 0.12, 0.08, 0.84, 0.0F, 0.0F, 0.95F, 10.0, -8.0, 195.0, 54.0, 0.82, 0.8
   );
   public static final TuskAct4VGoldenRectangleTuning.Frame[] FRAMES = new TuskAct4VGoldenRectangleTuning.Frame[]{FRAME_1, FRAME_2, FRAME_3, FRAME_4};

   private TuskAct4VGoldenRectangleTuning() {
   }

   public static final class Frame {
      public final String name;
      public boolean enabled = true;
      public double centerX;
      public double centerY;
      public double centerZ;
      public double yawDeg;
      public double pitchDeg;
      public double rollDeg;
      public double width;
      public double height;
      public double spawnOffsetX;
      public double spawnOffsetY;
      public double spawnOffsetZ;
      public double spawnScale;
      public float revealDelay;
      public float motionDelay;
      public float alpha;
      public double spawnYawOffsetDeg;
      public double spawnPitchOffsetDeg;
      public double spawnRollOffsetDeg;
      public double breathPhaseDeg;
      public double breathStrength;
      public double aimSpinMultiplier;

      public Frame(
         String name,
         double centerX,
         double centerY,
         double centerZ,
         double yawDeg,
         double pitchDeg,
         double rollDeg,
         double width,
         double height,
         double spawnOffsetX,
         double spawnOffsetY,
         double spawnOffsetZ,
         double spawnScale,
         float revealDelay,
         float motionDelay,
         float alpha,
         double spawnYawOffsetDeg,
         double spawnPitchOffsetDeg,
         double spawnRollOffsetDeg,
         double breathPhaseDeg,
         double breathStrength,
         double aimSpinMultiplier
      ) {
         this.name = name;
         this.centerX = centerX;
         this.centerY = centerY;
         this.centerZ = centerZ;
         this.yawDeg = yawDeg;
         this.pitchDeg = pitchDeg;
         this.rollDeg = rollDeg;
         this.width = width;
         this.height = height;
         this.spawnOffsetX = spawnOffsetX;
         this.spawnOffsetY = spawnOffsetY;
         this.spawnOffsetZ = spawnOffsetZ;
         this.spawnScale = spawnScale;
         this.revealDelay = revealDelay;
         this.motionDelay = motionDelay;
         this.alpha = alpha;
         this.spawnYawOffsetDeg = spawnYawOffsetDeg;
         this.spawnPitchOffsetDeg = spawnPitchOffsetDeg;
         this.spawnRollOffsetDeg = spawnRollOffsetDeg;
         this.breathPhaseDeg = breathPhaseDeg;
         this.breathStrength = breathStrength;
         this.aimSpinMultiplier = aimSpinMultiplier;
      }
   }
}
