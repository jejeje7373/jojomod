package com.blockclover.stats;

public final class HealthRecoveryRules {
   public static final int TICKS_PER_SECOND = 20;
   public static final long NO_PLAYER_THREAT = 2305843009213693951L;

   private HealthRecoveryRules() {
   }

   public static double foodMultiplier(StatsTable.HealthRecovery rule, int foodLevel) {
      for (StatsTable.FoodBand band : rule.food()) {
         if (foodLevel >= band.min()) {
            return band.mult();
         }
      }

      return 0.0;
   }

   static boolean due(StatsTable.HealthRecovery rule, long quietNpc, long quietPlayer, long hurtQuiet) {
      long since;
      if (quietNpc >= rule.npcDelayTicks() && quietPlayer >= rule.playerDelayTicks()) {
         since = Math.min(quietNpc - rule.npcDelayTicks(), quietPlayer - rule.playerDelayTicks());
      } else {
         if (hurtQuiet < rule.combatQuietTicks()) {
            return false;
         }

         since = hurtQuiet - rule.combatQuietTicks();
      }

      return since >= 0L && since % rule.intervalTicks() == 0L;
   }

   public static float pulse(StatsTable.HealthRecovery rule, long quietNpc, long quietPlayer, long hurtQuiet, float health, float maxHealth, int foodLevel) {
      if (!(health <= 0.0F) && !(health >= maxHealth) && !(maxHealth <= 0.0F)) {
         double mult = foodMultiplier(rule, foodLevel);
         if (mult <= 0.0) {
            return 0.0F;
         } else {
            double perSecond;
            long since;
            if (quietNpc >= rule.npcDelayTicks() && quietPlayer >= rule.playerDelayTicks()) {
               perSecond = rule.outOfCombatPerSecond();
               since = Math.min(quietNpc - rule.npcDelayTicks(), quietPlayer - rule.playerDelayTicks());
            } else {
               if (hurtQuiet < rule.combatQuietTicks()) {
                  return 0.0F;
               }

               perSecond = rule.inCombatPerSecond();
               since = hurtQuiet - rule.combatQuietTicks();
            }

            if (since >= 0L && since % rule.intervalTicks() == 0L && !(perSecond <= 0.0)) {
               double stepFraction = perSecond * rule.intervalTicks() / 20.0 * mult;
               float amount = (float)(maxHealth * stepFraction);
               if (amount <= 0.0F) {
                  return 0.0F;
               } else {
                  float missing = maxHealth - health;
                  double rounding = 0.5 * Math.ceil(1.0 / stepFraction) * Math.ulp(maxHealth);
                  return missing <= amount + rounding ? missing : amount;
               }
            } else {
               return 0.0F;
            }
         }
      } else {
         return 0.0F;
      }
   }

   public static float exhaustion(StatsTable.HealthRecovery rule, float healed, float maxHealth) {
      return !(healed <= 0.0F) && !(maxHealth <= 0.0F) ? (float)(rule.exhaustionPerPercent() * healed / maxHealth * 100.0) : 0.0F;
   }
}
