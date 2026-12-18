package com.blockclover.stats;

import java.util.Collection;

public final class LevelRules {
   private LevelRules() {
   }

   public static double enemyXp(StatsTable data, int level) {
      return data.xp().enemyBase() + data.xp().enemyPerLevel() * level;
   }

   public static long xpToNext(StatsTable data, int level) {
      if (level >= data.maxLevel()) {
         return 0L;
      } else {
         double raw = (data.xp().enemiesPerLevelBase() + data.xp().enemiesPerLevelPerLevel() * level) * enemyXp(data, level);
         return Math.round(raw / data.xp().roundTo()) * (long)data.xp().roundTo();
      }
   }

   public static long xpTotal(StatsTable data, int level) {
      long total = 0L;

      for (int lv = 1; lv < Math.min(level, data.maxLevel() + 1); lv++) {
         total += xpToNext(data, lv);
      }

      return total;
   }

   public static boolean isStageGate(StatsTable data, int level) {
      return data.xp().stageGateLevels().contains(level);
   }

   public static LevelRules.XpState addXp(StatsTable data, int playerLevel, long playerXp, long amount, Collection<Integer> gatesCleared) {
      int level = playerLevel;

      for (long xp = playerXp + Math.max(0L, amount); level < data.maxLevel(); level++) {
         long need = xpToNext(data, level);
         if (isStageGate(data, level) && !gatesCleared.contains(level)) {
            if (xp >= need) {
               return new LevelRules.XpState(level, data.xp().holdXp() ? need : xp, true);
            }

            return new LevelRules.XpState(level, xp, false);
         }

         if (xp < need) {
            return new LevelRules.XpState(level, xp, false);
         }

         xp -= need;
      }

      return new LevelRules.XpState(data.maxLevel(), 0L, false);
   }

   public static int safeGap(StatsTable data, int playerLevel) {
      StatsTable.LevelGap g = data.xp().levelGap();
      return g.safeBase() + Math.floorDiv(playerLevel, g.safePerLevels());
   }

   public static double levelGapMult(StatsTable data, int playerLevel, int enemyLevel) {
      StatsTable.LevelGap g = data.xp().levelGap();
      int below = playerLevel - enemyLevel;
      if (below <= 0) {
         return 1.0 + g.aboveBonusPerLevel() * Math.min(-below, g.aboveMaxLevels());
      } else {
         int safe = safeGap(data, playerLevel);
         return below <= safe ? 1.0 : Math.max(0.0, 1.0 - (below - safe) / g.fadeLevels());
      }
   }

   public static StatsTable.Kind findKind(StatsTable data, String kindId) {
      for (StatsTable.Kind kind : data.xp().kinds()) {
         if (kind.id().equals(kindId)) {
            return kind;
         }
      }

      return data.xp().kinds().get(0);
   }

   public static long killXp(StatsTable data, int playerLevel, int enemyLevel, String kindId) {
      StatsTable.Kind kind = findKind(data, kindId);
      int counted = Math.min(enemyLevel, playerLevel + data.xp().levelGap().aboveMaxLevels());
      return Math.round(enemyXp(data, counted) * kind.mult() * levelGapMult(data, playerLevel, enemyLevel));
   }

   public static long partyShareXp(StatsTable data, int memberLevel, int enemyLevel, String kindId) {
      return Math.round(data.xp().party().share() * killXp(data, memberLevel, enemyLevel, kindId));
   }

   public static double areaMult(StatsTable data, int killsInWindow) {
      StatsTable.Area a = data.xp().antiFarm().area();
      return killsInWindow <= a.fullKills() ? 1.0 : a.afterMult();
   }

   public static double activityMult(StatsTable data, double idleSeconds, int killsInPlace, boolean isKill) {
      StatsTable.AntiFarm af = data.xp().antiFarm();
      if (idleSeconds >= af.idleSeconds()) {
         return 0.0;
      } else {
         return isKill && killsInPlace > af.inPlaceKills() ? 0.0 : 1.0;
      }
   }

   public static long surpassBonus(
      StatsTable data, int playerLevel, int enemyLevel, double maxHealth, double health, double damageFromEnemy, double fightXp, double secondsSinceLast
   ) {
      StatsTable.SurpassLimits sl = data.surpassLimits();
      if (enemyLevel - playerLevel >= sl.enemyLevelAtLeast() && !(secondsSinceLast < sl.cooldownSeconds())) {
         double missing = maxHealth - health;
         double counted = sl.lostToEnemyOnly() ? Math.min(missing, damageFromEnemy) : missing;
         return counted > maxHealth * (1.0 - sl.healthBelow()) ? Math.round(fightXp * sl.bonusXp()) : 0L;
      } else {
         return 0L;
      }
   }

   public record XpState(int level, long xp, boolean held) {
   }
}
