package com.jojo.mod.spin;

public final class SpinBalance {
   public static final int MAX_CHARGE_TICKS = 200;
   public static final int WEAK_CHARGE_END_TICKS = 39;
   public static final int OPTIMAL_CHARGE_START_TICKS = 40;
   public static final int OPTIMAL_CHARGE_END_TICKS = 79;
   public static final int OVERCHARGE_START_TICKS = 80;
   public static final int PREPARED_CHARGE_LIFETIME_TICKS = 100;
   public static final float WEAK_BALL_DAMAGE = 2.0F;
   public static final float OPTIMAL_BALL_DAMAGE = 6.0F;
   public static final float OVERCHARGED_BALL_DAMAGE = 4.0F;
   public static final float WEAK_BALL_SPEED = 1.65F;
   public static final float OPTIMAL_BALL_SPEED = 2.65F;
   public static final float OVERCHARGED_BALL_SPEED = 2.65F;
   public static final float WEAK_BALL_INACCURACY = 4.0F;
   public static final float OPTIMAL_BALL_INACCURACY = 0.0F;
   public static final float OVERCHARGED_BALL_INACCURACY = 7.0F;
   public static final float WEAK_BALL_CURVE_DEGREES_PER_TICK = 4.75F;
   public static final float WEAK_BALL_GRAVITY = 0.008F;
   public static final float OVERCHARGED_BALL_HORIZONTAL_JITTER = 0.105F;
   public static final float OVERCHARGED_BALL_VERTICAL_JITTER = 0.075F;
   public static final int WEAK_BALL_RETURN_AFTER_TICKS = 18;
   public static final int OPTIMAL_BALL_RETURN_AFTER_TICKS = 38;
   public static final int OVERCHARGED_BALL_RETURN_AFTER_TICKS = 38;
   public static final int BALL_MAX_LIFETIME_TICKS = 300;
   public static final int EMBEDDED_BALL_DAMAGE_INTERVAL_TICKS = 4;
   public static final float EMBEDDED_BALL_DAMAGE_MULTIPLIER = 0.15F;
   public static final float EMBEDDED_BALL_MIN_DAMAGE = 0.5F;
   public static final float PRECISION_SPEED_MULTIPLIER = 0.68F;
   public static final float PRECISION_INACCURACY = 0.0F;
   public static final int PRECISION_ATTACHMENT_BASE_TICKS = 100;
   public static final int PRECISION_ATTACHMENT_PERFECT_TICKS = 200;
   public static final int PRECISION_EFFECT_REFRESH_INTERVAL_TICKS = 4;
   public static final int PRECISION_ALLY_SPEED_TICKS = 8;
   public static final int PRECISION_ENEMY_STUN_TICKS = 8;
   public static final int SPIN_MAX = 1000;
   public static final int SPIN_GAUGE_SUBUNITS_PER_POINT = 6;
   public static final int V_SPIN_CHARGE_SUBUNITS_PER_TICK = 30;
   public static final int MOUNTED_SPRINT_SPIN_SUBUNITS_PER_TICK = 75;
   public static final int MOUNTED_SPRINT_WITH_V_SUBUNITS_PER_TICK = 100;
   public static final int SPIN_CHARGE_PER_TICK = 5;
   public static final int UNSTABLE_SPIN_MAX = 249;
   public static final int FORMING_SPIN_START = 250;
   public static final int FORMING_SPIN_MAX = 499;
   public static final int GOLDEN_RECTANGLE_START = 500;
   public static final int GOLDEN_RECTANGLE_COMPLETE = 900;
   public static final int NO_OBSERVATION_SPIN_CAP = 249;
   public static final int ONE_OBSERVATION_SPIN_CAP = 499;
   public static final int UNMOUNTED_SPIN_CAP = 900;
   public static final int FORMING_IMPACT_SPIN_TICKS = 60;
   public static final int SPIN_DECAY_DELAY_TICKS = 40;
   public static final int GOLDEN_RECTANGLE_HOLD_TICKS = 100;
   public static final int SPIN_DECAY_POINTS_PER_TICK = 10;
   public static final int COMPLETE_GOLDEN_ROTATION_DURATION_TICKS = 100;
   public static final float COMPLETE_GOLDEN_ROTATION_BALL_DAMAGE = 20.0F;
   public static final int HORSE_SPIN_MAX = 1000;

   private SpinBalance() {
   }

   public static SpinBalance.ChargeBand chargeBand(int chargeTicks) {
      int ticks = Math.max(0, Math.min(200, chargeTicks));
      if (ticks <= 39) {
         return SpinBalance.ChargeBand.WEAK;
      } else {
         return ticks <= 79 ? SpinBalance.ChargeBand.OPTIMAL : SpinBalance.ChargeBand.OVERCHARGED;
      }
   }

   public static float ballSpeed(SpinBalance.ChargeBand band) {
      return switch (band) {
         case WEAK -> 1.65F;
         case OPTIMAL -> 2.65F;
         case OVERCHARGED -> 2.65F;
      };
   }

   public static float ballInaccuracy(SpinBalance.ChargeBand band) {
      return switch (band) {
         case WEAK -> 0.0F;
         case OPTIMAL -> 0.0F;
         case OVERCHARGED -> 0.0F;
      };
   }

   public static int ballReturnAfterTicks(SpinBalance.ChargeBand band) {
      return switch (band) {
         case WEAK -> 18;
         case OPTIMAL -> 38;
         case OVERCHARGED -> 38;
      };
   }

   public static SpinBalance.SpinStage spinStage(int gauge) {
      int value = Math.max(0, Math.min(1000, gauge));
      if (value == 0) {
         return SpinBalance.SpinStage.EMPTY;
      } else if (value <= 249) {
         return SpinBalance.SpinStage.UNSTABLE;
      } else if (value <= 499) {
         return SpinBalance.SpinStage.FORMING;
      } else {
         return value < 1000 ? SpinBalance.SpinStage.GOLDEN_RECTANGLE : SpinBalance.SpinStage.COMPLETE_GOLDEN_ROTATION;
      }
   }

   public static enum ChargeBand {
      WEAK,
      OPTIMAL,
      OVERCHARGED;
   }

   public static enum SpinStage {
      EMPTY,
      UNSTABLE,
      FORMING,
      GOLDEN_RECTANGLE,
      COMPLETE_GOLDEN_ROTATION;
   }
}
