package com.jojo.mod.vampire.animation;

import com.jojo.mod.vampire.VampireBalance;

public final class VampireAnimationNames {
   public static final String AWAKEN = "vampire_awaken";
   public static final String COMBAT_ON = "vampire_combat_on";
   public static final String COMBAT_OFF = "vampire_combat_off";
   public static final String CHARGE = "vampire_charge";
   public static final String LASER = "vampire_laser";
   public static final String FREEZER_READY = "vampire_freezer_ready";
   public static final String FREEZER = "vampire_freezer";
   public static final String BLOODSUCKING_READY = "vampire_bloodsucking_ready";
   public static final String BLOODSUCKING = "vampire_bloodsucking";
   public static final String WEAK_READY = "vampire_weak_ready";
   public static final String WEAK = "vampire_weak";
   public static final String IDLE = "idle";
   public static final String RUN_FORWARD = "run_w";
   public static final String WALK_FORWARD = "walk_w";
   public static final String WALK_LEFT = "walk_a";
   public static final String WALK_RIGHT = "walk_d";
   public static final String WALK_BACK = "walk_s";
   private static final String[] BASIC_PUNCH = new String[]{"punch1", "punch2", "punch3", "punch4", "punch5"};

   private VampireAnimationNames() {
   }

   public static String basicPunch(int combo) {
      return BASIC_PUNCH[VampireBalance.normalizeCombo(combo) - 1];
   }

   public static boolean isBasicPunch(String animationName) {
      return comboFromBasicPunch(animationName) > 0;
   }

   public static int comboFromBasicPunch(String animationName) {
      if (animationName == null) {
         return 0;
      } else {
         for (int i = 0; i < BASIC_PUNCH.length; i++) {
            if (BASIC_PUNCH[i].equals(animationName)) {
               return i + 1;
            }
         }

         return 0;
      }
   }

   public static boolean isVampireAction(String animationName) {
      return isBasicPunch(animationName)
         || "vampire_charge".equals(animationName)
         || "vampire_laser".equals(animationName)
         || "vampire_freezer_ready".equals(animationName)
         || "vampire_freezer".equals(animationName)
         || "vampire_bloodsucking_ready".equals(animationName)
         || "vampire_bloodsucking".equals(animationName)
         || "vampire_weak_ready".equals(animationName)
         || "vampire_weak".equals(animationName)
         || "vampire_awaken".equals(animationName)
         || "vampire_combat_on".equals(animationName)
         || "vampire_combat_off".equals(animationName);
   }
}
