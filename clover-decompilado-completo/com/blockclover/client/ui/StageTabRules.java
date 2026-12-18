package com.blockclover.client.ui;

import com.blockclover.stats.PlayerStats;
import com.blockclover.stats.StatsTable;

public final class StageTabRules {
   private static final int FIRST_GATE = StatsTable.get().xp().stageGateLevels().getFirst();

   private StageTabRules() {
   }

   public static boolean unlocked(int level) {
      return level >= FIRST_GATE;
   }

   public static boolean justUnlocked(PlayerStats previous, PlayerStats current) {
      return previous.rolled() && current.rolled() && !unlocked(previous.level()) && unlocked(current.level());
   }
}
