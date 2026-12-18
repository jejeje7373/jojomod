package com.blockclover.combat;

public final class FighterPoseRules {
   public static final double HANDOVER_TICKS = 4.0;
   public static final int OPTION_CLEAR_GRACE_TICKS = 1;
   public static final int SHIELD_STANCE_DWELL_TICKS = 5;
   public static final int SHIELD_STANCE_MIN_HOLD_TICKS = 4;
   public static final double OPTION_TAIL_HOLD_SECONDS = 0.075;
   public static final double CLOCK_SYNC_BACK_TOLERANCE_TICKS = 2.0;

   private FighterPoseRules() {
   }

   public static double punishPoseSeconds(double now, long from, long until) {
      double age = Math.max(0.0, now - from);
      double extra = Math.max(0L, until - from - 20L);
      return Math.min(1.0, (age <= 6.0 ? age : Math.max(6.0, age - extra)) / 20.0);
   }

   public static double castBodyEndTick(String moveId, int launchTick, int impactTick, int endTick, double rigEndTick) {
      if (CombatTable.get().groundTells().contains(moveId)) {
         double serverRelease = CombatTable.get().groundRelease(moveId, launchTick, impactTick, endTick);
         return Math.min(rigEndTick, serverRelease);
      } else {
         return "hage_three_leaf_mana_bolt".equals(moveId) ? Math.min(rigEndTick, (double)(impactTick + 3)) : rigEndTick;
      }
   }

   public static boolean hitSuperseded(long hitTick, long lastAbilityTick) {
      return hitTick == Long.MIN_VALUE || lastAbilityTick >= hitTick;
   }

   public static boolean castSuperseded(String castKey, String supersededCastKey) {
      return !castKey.isEmpty() && castKey.equals(supersededCastKey);
   }

   public static boolean shouldHoldClearedOption(int emptyTicks, boolean interrupted) {
      return !interrupted && emptyTicks <= 1;
   }

   public static boolean shouldEnterShieldStance(int heldTicks) {
      return heldTicks >= 5;
   }

   public static boolean shouldExitShieldStance(long heldAgeTicks, boolean interruptedOrActing) {
      return interruptedOrActing || heldAgeTicks >= 4L;
   }

   public static boolean shouldHoldOptionTail(double overshootSeconds) {
      return overshootSeconds > 0.0 && overshootSeconds <= 0.075;
   }

   public static boolean canHandoverFrom(double lastShownTick, double now, double maxGapTicks) {
      return now >= lastShownTick - 2.0 && now - lastShownTick <= maxGapTicks;
   }
}
