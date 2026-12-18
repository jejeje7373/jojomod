package com.blockclover.stats;

public final class TrainingRules {
   private TrainingRules() {
   }

   public static TrainingRules.Result check(StatsTable table, PlayerStats stats, Stat stat, int points) {
      if (!stats.rolled()) {
         return TrainingRules.Result.NOT_ROLLED;
      } else if (points <= 0) {
         return TrainingRules.Result.BAD_AMOUNT;
      } else if (points > stats.unspent(table)) {
         return TrainingRules.Result.NOT_ENOUGH_POINTS;
      } else {
         int cap = StatRules.capOf(table, StatRules.findRace(table, stats.race()), stat);
         return (long)stats.trained().get(stat) + points > cap ? TrainingRules.Result.OVER_CAP : TrainingRules.Result.OK;
      }
   }

   public static PlayerStats apply(PlayerStats stats, Stat stat, int points) {
      return stats.withTrained(stats.trained().with(stat, stats.trained().get(stat) + points));
   }

   public static PlayerStats fit(StatsTable table, PlayerStats stats) {
      StatsTable.Race race = StatRules.findRace(table, stats.race());
      boolean overCap = false;

      for (Stat stat : Stat.values()) {
         overCap |= stats.trained().get(stat) < 0 || stats.trained().get(stat) > StatRules.capOf(table, race, stat);
      }

      return !overCap && stats.unspent(table) >= 0 ? stats : stats.withTrained(StatPoints.ZERO);
   }

   public static enum Result {
      OK,
      NOT_ROLLED,
      BAD_AMOUNT,
      NOT_ENOUGH_POINTS,
      OVER_CAP,
      UNAVAILABLE;
   }
}
