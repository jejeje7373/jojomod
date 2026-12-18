package com.blockclover.combat;

public final class SwordInputRules {
   public static final int LUNGE_HOLD_TICKS = 7;
   public static final int HOLD_SLACK_TICKS = 4;
   public static final int RUN_CANCEL_FRAME = 36;

   private SwordInputRules() {
   }

   public static boolean lungeHold(int holdTicks) {
      return holdTicks >= 7;
   }

   public static boolean plausibleLunge(int holdTicks, long sinceLastPress) {
      return lungeHold(holdTicks) && holdTicks <= sinceLastPress + 4L;
   }

   public static long flankFollowUp(long castStart, double arrival) {
      return castStart + (long)Math.ceil(arrival - 1.0E-9);
   }

   public static int tapBlockTicks(int bracedFrame, int windowTicks) {
      return bracedFrame / 3 + windowTicks;
   }
}
