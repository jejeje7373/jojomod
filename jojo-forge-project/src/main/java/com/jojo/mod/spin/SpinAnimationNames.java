package com.jojo.mod.spin;

public final class SpinAnimationNames {
   public static final String STEEL_BALL_CHARGE_RIGHT = "spin_steel_ball_charge_right";
   public static final String STEEL_BALL_THROW_RIGHT = "spin_steel_ball_throw_right";
   public static final String STEEL_BALL_THROW_RIGHT_MOUNTED = "spin_steel_ball_throw_right_mounted";
   public static final String TUSK_SPIN_Z_IDLE = "tusk_spin_z_idle";
   public static final String TUSK_SPIN_Z_MOVE = "tusk_spin_z_move";
   public static final String TUSK_SPIN_X_IDLE = "tusk_spin_x_idle";
   public static final String TUSK_SPIN_X_MOVE = "tusk_spin_x_move";
   public static final String TUSK_ARMS_STEEL_BALL_CHARGE_RIGHT = "__jojo_tusk_arms_spin_steel_ball_charge_right__";
   public static final String TUSK_ARMS_STEEL_BALL_THROW_RIGHT = "__jojo_tusk_arms_spin_steel_ball_throw_right__";
   public static final int STEEL_BALL_THROW_ANIMATION_TICKS = 10;
   public static final String STOP = "__jojo_stop_player_animation__";

   public static boolean isSteelBallThrow(String animationName) {
      return "spin_steel_ball_throw_right".equals(animationName)
         || "spin_steel_ball_throw_right_mounted".equals(animationName)
         || "__jojo_tusk_arms_spin_steel_ball_throw_right__".equals(animationName);
   }

   public static String forTuskArms(String sourceAnimation) {
      return switch (sourceAnimation) {
         case "spin_steel_ball_charge_right" -> "__jojo_tusk_arms_spin_steel_ball_charge_right__";
         case "spin_steel_ball_throw_right" -> "__jojo_tusk_arms_spin_steel_ball_throw_right__";
         default -> sourceAnimation;
      };
   }

   public static boolean isTuskArmsToken(String animationName) {
      return "__jojo_tusk_arms_spin_steel_ball_charge_right__".equals(animationName) || "__jojo_tusk_arms_spin_steel_ball_throw_right__".equals(animationName);
   }

   public static String sourceForTuskArms(String animationName) {
      return switch (animationName) {
         case "__jojo_tusk_arms_spin_steel_ball_charge_right__" -> "spin_steel_ball_charge_right";
         case "__jojo_tusk_arms_spin_steel_ball_throw_right__" -> "spin_steel_ball_throw_right";
         default -> animationName;
      };
   }

   public static boolean isTuskArmSource(String animationName) {
      return "spin_steel_ball_charge_right".equals(animationName) || "spin_steel_ball_throw_right".equals(animationName);
   }

   public static String tuskArmVariant(String sourceAnimation, boolean moving) {
      return switch (sourceAnimation) {
         case "spin_steel_ball_charge_right" -> moving ? "tusk_spin_z_move" : "tusk_spin_z_idle";
         case "spin_steel_ball_throw_right" -> moving ? "tusk_spin_x_move" : "tusk_spin_x_idle";
         default -> sourceAnimation;
      };
   }

   private SpinAnimationNames() {
   }
}
