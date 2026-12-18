package com.blockclover.magic;

import java.util.List;
import java.util.function.Function;

public final class CloverModeSyncRules {
   public static final double ARRIVAL_GRACE_TICKS = 4.0;
   public static final double OFF_PACKET_GRACE_TICKS = 2.0;
   public static final int MAX_CAST_HISTORY = 24;

   private CloverModeSyncRules() {
   }

   public static CloverModeSyncRules.ReconcileAction reconcile(
      boolean entityPresent,
      boolean entityAlive,
      boolean statusActive,
      boolean hasActiveRun,
      boolean runEnding,
      boolean runSynthetic,
      boolean sawStatusActive,
      double runAgeTicks,
      double statusOffTicks
   ) {
      if (!entityPresent) {
         return hasActiveRun ? CloverModeSyncRules.ReconcileAction.DROP : CloverModeSyncRules.ReconcileAction.KEEP;
      } else if (!entityAlive) {
         return hasActiveRun ? CloverModeSyncRules.ReconcileAction.DROP : CloverModeSyncRules.ReconcileAction.KEEP;
      } else if (statusActive) {
         return hasActiveRun && !runEnding ? CloverModeSyncRules.ReconcileAction.KEEP : CloverModeSyncRules.ReconcileAction.SYNTHESIZE;
      } else if (!hasActiveRun) {
         return CloverModeSyncRules.ReconcileAction.KEEP;
      } else if (runEnding) {
         return CloverModeSyncRules.ReconcileAction.KEEP;
      } else if (runSynthetic) {
         return CloverModeSyncRules.ReconcileAction.DROP;
      } else if (sawStatusActive) {
         return statusOffTicks >= 2.0 ? CloverModeSyncRules.ReconcileAction.DROP : CloverModeSyncRules.ReconcileAction.KEEP;
      } else {
         return runAgeTicks >= 4.0 ? CloverModeSyncRules.ReconcileAction.DROP : CloverModeSyncRules.ReconcileAction.KEEP;
      }
   }

   public static boolean shouldReplayToTracker(boolean ended, long offTick) {
      return !ended && offTick < 0L;
   }

   public static long syntheticHoldTicks(String moveId) {
      if ("luck_thunder_god_boots".equals(moveId)) {
         return 34L;
      } else if ("luck_thunder_god_gloves".equals(moveId)) {
         return 32L;
      } else if ("mars_nemean_armor".equals(moveId)) {
         return 28L;
      } else {
         return "mars_heavy_armored_titan".equals(moveId) ? 39L : 0L;
      }
   }

   public static long syntheticStartTick(long nowTick, String moveId) {
      return nowTick - syntheticHoldTicks(moveId);
   }

   public static <T> void trimHistoryPreservingFounders(List<T> history, int cap, Function<T, String> eventKind) {
      int limit = Math.max(4, cap);

      while (history.size() > limit) {
         int dropIdx = -1;

         for (int i = 0; i < history.size(); i++) {
            String k = eventKind.apply(history.get(i));
            if (!"cast".equals(k) && !"release".equals(k) && !"lock".equals(k) && !"order".equals(k)) {
               dropIdx = i;
               break;
            }
         }

         if (dropIdx >= 0) {
            history.remove(dropIdx);
         } else {
            history.remove(history.size() > 1 ? 1 : 0);
         }
      }
   }

   public static enum ReconcileAction {
      KEEP,
      DROP,
      SYNTHESIZE;
   }
}
