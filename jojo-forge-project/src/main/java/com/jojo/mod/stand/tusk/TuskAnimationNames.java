package com.jojo.mod.stand.tusk;

import java.util.Set;

public final class TuskAnimationNames {
   public static final String IDLE = "tusk_idle";
   public static final String WALK_FORWARD = "tusk_walk_w";
   public static final String WALK_LEFT = "tusk_walk_a";
   public static final String WALK_BACK = "tusk_walk_s";
   public static final String WALK_RIGHT = "tusk_walk_d";
   public static final String ACT4_FRONT_ROLL = "tusk_act4_front_roll";
   public static final String ACT4_V_INTRO = "tusk_act_4";
   public static final String ACT4_V_SHOOT_READY = "tusk_act4_shoot_ready";
   public static final String ACT4_V_SHOOT = "tusk_act4_shoot";
   public static final String ACT4_V_LAST = "tusk_act_4_last";
   public static final String ACT4_V_SEQUENCE_STOP = "tusk_act_4_sequence_stop";
   public static final String ACT1_AIM_RIGHT = "tusk_act1_aim_right";
   public static final String ACT1_AIM_LEFT = "tusk_act1_aim_left";
   public static final String ACT1_FIRE_RIGHT = "tusk_act1_fire_right";
   public static final String ACT1_FIRE_LEFT = "tusk_act1_fire_left";
   public static final String ACT1_X_RIGHT = "tusk_act1_x_right";
   public static final String ACT1_X_LEFT = "tusk_act1_x_left";
   public static final String ARM_STOP = "tusk_arm_stop";
   public static final String ACT1_GLIDE = "tusk_act1_glide";
   public static final String ACT1_GLIDE_STOP = "tusk_act1_glide_stop";
   public static final String ACT3_X_READY_RIGHT = "tusk_act3_x_ready_right";
   public static final String ACT3_X_READY_LEFT = "tusk_act3_x_ready_left";
   public static final String ACT3_X_DOING = "tusk_act3_x_doing";
   public static final String ACT3_X_DONE = "tusk_act3_x_done";
   public static final String ACT3_X_SHOOT_RIGHT = "tusk_act3_x_shoot_right";
   public static final String ACT3_X_SHOOT_LEFT = "tusk_act3_x_shoot_left";
   public static final String ACT3_EVO_RIGHT = "tusk_act3_evo_right";
   public static final String ACT3_EVO_LEFT = "tusk_act3_evo_left";
   private static final Set<String> MOVEMENT = Set.of("tusk_idle", "tusk_walk_w", "tusk_walk_a", "tusk_walk_s", "tusk_walk_d");

   private TuskAnimationNames() {
   }

   public static boolean isMovement(String animationName) {
      return MOVEMENT.contains(animationName);
   }

   public static boolean isAct4VAnimation(String animationName) {
      return "tusk_act_4".equals(animationName)
         || "tusk_act4_shoot_ready".equals(animationName)
         || "tusk_act4_shoot".equals(animationName)
         || "tusk_act_4_last".equals(animationName);
   }

   public static String act1Aim(boolean rightArm) {
      return rightArm ? "tusk_act1_aim_right" : "tusk_act1_aim_left";
   }

   public static String act1Fire(boolean rightArm) {
      return rightArm ? "tusk_act1_fire_right" : "tusk_act1_fire_left";
   }

   public static String act1X(boolean rightArm) {
      return rightArm ? "tusk_act1_x_right" : "tusk_act1_x_left";
   }

   public static boolean isArmAim(String animationName) {
      return "tusk_act1_aim_right".equals(animationName) || "tusk_act1_aim_left".equals(animationName);
   }

   public static boolean isArmFire(String animationName) {
      return "tusk_act1_fire_right".equals(animationName) || "tusk_act1_fire_left".equals(animationName);
   }

   public static boolean isArmVolley(String animationName) {
      return "tusk_act1_x_right".equals(animationName) || "tusk_act1_x_left".equals(animationName);
   }

   public static boolean isZArmAnimation(String animationName) {
      return isArmAim(animationName) || isArmFire(animationName);
   }

   public static boolean isArmAnimation(String animationName) {
      return isArmAim(animationName) || isArmFire(animationName) || isArmVolley(animationName) || "tusk_arm_stop".equals(animationName);
   }

   public static boolean isAct3WormholeBodyAnimation(String animationName) {
      return "tusk_act3_x_ready_right".equals(animationName)
         || "tusk_act3_x_ready_left".equals(animationName)
         || "tusk_act3_x_doing".equals(animationName)
         || "tusk_act3_x_done".equals(animationName)
         || "tusk_act3_x_shoot_right".equals(animationName)
         || "tusk_act3_x_shoot_left".equals(animationName)
         || ACT3_EVO_RIGHT.equals(animationName)
         || ACT3_EVO_LEFT.equals(animationName);
   }

   public static String act3Evo(boolean rightArm) {
      return rightArm ? ACT3_EVO_RIGHT : ACT3_EVO_LEFT;
   }

   public static String act3Ready(boolean rightArm) {
      return rightArm ? "tusk_act3_x_ready_right" : "tusk_act3_x_ready_left";
   }

   public static String act3ShootExit(boolean rightArm) {
      return rightArm ? "tusk_act3_x_shoot_right" : "tusk_act3_x_shoot_left";
   }

   public static boolean usesRightArm(String animationName) {
      return "tusk_act1_aim_right".equals(animationName) || "tusk_act1_fire_right".equals(animationName) || "tusk_act1_x_right".equals(animationName);
   }

   public static boolean usesLeftArm(String animationName) {
      return "tusk_act1_aim_left".equals(animationName) || "tusk_act1_fire_left".equals(animationName) || "tusk_act1_x_left".equals(animationName);
   }
}
