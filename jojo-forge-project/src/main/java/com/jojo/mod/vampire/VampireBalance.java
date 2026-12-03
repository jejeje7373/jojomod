package com.jojo.mod.vampire;

public final class VampireBalance {
   public static final int MAX_BASIC_PUNCH_COMBO = 5;
   public static final int COMBO_RESET_TICKS = 20;
   private static final int[] PUNCH_HITBOX_DELAY_TICKS = new int[]{0, 0, 0, 0, 0};
   private static final int[] PUNCH_COOLDOWN_TICKS = new int[]{8, 8, 8, 8, 60};
   private static final int[] PUNCH_SELF_MOVEMENT_LOCK_TICKS = new int[]{8, 8, 8, 8, 4};
   private static final int[] PUNCH_SELF_DASH_TICKS = new int[]{4, 4, 4, 4, 4};
   private static final double[] PUNCH_SELF_DASH_SPEED = new double[]{0.3, 0.3, 0.3, 0.3, 0.3};
   public static final double PUNCH_REACH = 2.85;
   public static final double PUNCH_START_OFFSET = 0.18;
   public static final double PUNCH_HALF_WIDTH = 0.72;
   public static final double PUNCH_HALF_HEIGHT = 0.86;
   public static final double PUNCH_Y_OFFSET_FROM_EYE = 0.46;
   public static final int DEBUG_HITBOX_DURATION_TICKS = 4;
   public static final int VAMPIRE_AWAKEN_ANIMATION_LOCK_TICKS = 24;
   public static final int VAMPIRE_COMBAT_TOGGLE_ANIMATION_LOCK_TICKS = 8;
   private static final int[] PUNCH_ANIMATION_LOCK_TICKS = new int[]{7, 7, 8, 8, 12};
   private static final float[] PUNCH_DAMAGE = new float[]{2.0F, 2.0F, 2.0F, 2.0F, 5.0F};
   private static final int[] PUNCH_STUN_TICKS = new int[]{16, 16, 18, 20, 28};
   private static final double[] PUNCH_KNOCKBACK = new double[]{0.1, 0.1, 0.1, 0.1, 0.4};
   private static final int[] PUNCH_KNOCKBACK_MOTION_TICKS = new int[]{6, 6, 7, 7, 10};

   private VampireBalance() {
   }

   public static int normalizeCombo(int combo) {
      if (combo < 1) {
         return 1;
      } else {
         return combo > 5 ? 5 : combo;
      }
   }

   public static boolean isFinisher(int combo) {
      return normalizeCombo(combo) >= 5;
   }

   public static float damage(int combo) {
      return PUNCH_DAMAGE[normalizeCombo(combo) - 1];
   }

   public static int stunTicks(int combo) {
      return PUNCH_STUN_TICKS[normalizeCombo(combo) - 1];
   }

   public static double knockback(int combo) {
      return PUNCH_KNOCKBACK[normalizeCombo(combo) - 1];
   }

   public static int knockbackMotionTicks(int combo) {
      return PUNCH_KNOCKBACK_MOTION_TICKS[normalizeCombo(combo) - 1];
   }

   public static int hitboxDelayTicks(int combo) {
      return PUNCH_HITBOX_DELAY_TICKS[normalizeCombo(combo) - 1];
   }

   public static int attackCooldownTicks(int combo) {
      return PUNCH_COOLDOWN_TICKS[normalizeCombo(combo) - 1];
   }

   public static int selfMovementLockTicks(int combo) {
      return PUNCH_SELF_MOVEMENT_LOCK_TICKS[normalizeCombo(combo) - 1];
   }

   public static int selfDashTicks(int combo) {
      return PUNCH_SELF_DASH_TICKS[normalizeCombo(combo) - 1];
   }

   public static double selfDashSpeed(int combo) {
      return PUNCH_SELF_DASH_SPEED[normalizeCombo(combo) - 1];
   }

   public static int punchAnimationLockTicks(int combo) {
      return PUNCH_ANIMATION_LOCK_TICKS[normalizeCombo(combo) - 1];
   }
}
