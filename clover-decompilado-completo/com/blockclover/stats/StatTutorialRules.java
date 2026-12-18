package com.blockclover.stats;

public final class StatTutorialRules {
   public static final int NONE = 0;
   public static final int PENDING = 1;
   public static final int DONE = 2;
   public static final int CALM_TICKS = 20;
   public static final int COMBAT_QUIET_TICKS = 100;

   private StatTutorialRules() {
   }

   public static int afterLevelUp(int state, int spent, int unspent) {
      if (state != 0) {
         return state;
      } else {
         return spent > 0 ? 2 : (unspent > 0 ? 1 : 0);
      }
   }

   public static int afterSpend(int state) {
      return 2;
   }

   public static int afterSkip(int state) {
      return state == 1 ? 2 : state;
   }

   public static boolean active(int state, int unspent) {
      return state == 1 && unspent > 0;
   }

   public static boolean safe(StatTutorialRules.Moment m) {
      return !m.screenOpen()
         && m.alive()
         && m.onGround()
         && !m.inFluid()
         && !m.sleeping()
         && !m.passenger()
         && !m.battleMode()
         && !m.controlLocked()
         && m.ticksSinceFight() >= 100;
   }

   public static int calm(int calm, boolean safe) {
      return safe ? Math.min(calm + 1, 20) : 0;
   }

   public static boolean shouldOpen(boolean active, boolean dismissed, int calm) {
      return active && !dismissed && calm >= 20;
   }

   public static StatTutorialRules.Step step(String tab, int pending, boolean waiting) {
      if (waiting) {
         return StatTutorialRules.Step.WAITING;
      } else if (!tab.equals("status")) {
         return StatTutorialRules.Step.OPEN_STATUS;
      } else {
         return pending > 0 ? StatTutorialRules.Step.CONFIRM : StatTutorialRules.Step.PICK_STAT;
      }
   }

   public record Moment(
      boolean screenOpen,
      boolean alive,
      boolean onGround,
      boolean inFluid,
      boolean sleeping,
      boolean passenger,
      boolean battleMode,
      boolean controlLocked,
      int ticksSinceFight
   ) {
   }

   public static enum Step {
      OPEN_STATUS,
      PICK_STAT,
      CONFIRM,
      WAITING;
   }
}
