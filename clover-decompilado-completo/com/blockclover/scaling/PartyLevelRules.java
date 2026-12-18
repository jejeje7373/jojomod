package com.blockclover.scaling;

import com.blockclover.stats.StatPoints;
import java.util.Optional;
import java.util.UUID;

public final class PartyLevelRules {
   public static final PartyLevelRules.Terms TERMS = GroupScalingRules.TABLE.party();

   private PartyLevelRules() {
   }

   public static int effective(int actual, int content, int weakest, int present) {
      return present >= 2 && content >= 1 ? Math.min(actual, Math.min(content, weakest) + TERMS.levelAllowance()) : actual;
   }

   public static double damageFactor(int actual, int effective) {
      double rate = TERMS.damagePerLevel();
      return Math.clamp((1.0 + rate * (effective - 1)) / (1.0 + rate * (actual - 1)), TERMS.minDamageMultiplier(), 1.0);
   }

   public static double equipmentStrength(int actual, int effective) {
      return Math.clamp((double)effective / Math.max(1, actual), 0.0, 1.0);
   }

   public static StatPoints trained(StatPoints saved, int actual, int effective) {
      if (effective >= actual) {
         return saved;
      } else {
         double fraction = (effective - 1.0) / Math.max(1, actual - 1);
         return new StatPoints((int)Math.floor(saved.body() * fraction), (int)Math.floor(saved.power() * fraction), (int)Math.floor(saved.control() * fraction));
      }
   }

   public static double projectBonus(double base, double enhanced, double strength) {
      return base + (enhanced - base) * strength;
   }

   public static boolean canSupport(boolean publicFight, boolean sameParty, boolean permitted, boolean inArea, boolean mentorForOpponent) {
      return permitted && inArea && (sameParty || publicFight && !mentorForOpponent);
   }

   public static boolean canDamageOutOfRange(boolean grouped, boolean privateHelper, boolean anyNearbyPeer, boolean peerWithinDoubleRange) {
      return !grouped || !privateHelper && !anyNearbyPeer && !peerWithinDoubleRange;
   }

   public static UUID affiliation(UUID player, Optional<UUID> partyId, boolean partyPresent, boolean wasMentor) {
      return !partyId.isPresent() || !partyPresent && !wasMentor ? player : partyId.get();
   }

   public static final class Budget {
      private double remaining;
      private long tick = Long.MIN_VALUE;

      public Budget() {
      }

      public Budget(double remaining, long tick) {
         this.remaining = remaining;
         this.tick = tick;
      }

      public double remaining() {
         return this.remaining;
      }

      public long lastTick() {
         return this.tick;
      }

      public float spend(long now, int effective, double damage) {
         double rate = PartyLevelRules.TERMS.baseDamagePerSecond() + (effective - 1) * PartyLevelRules.TERMS.damagePerSecondPerLevel();
         double burst = rate * PartyLevelRules.TERMS.burstSeconds();
         this.remaining = this.tick == Long.MIN_VALUE ? burst : Math.min(burst, this.remaining + Math.max(0L, now - this.tick) * rate / 20.0);
         this.tick = now;
         double allowed = Math.clamp(damage, 0.0, this.remaining);
         this.remaining -= allowed;
         return (float)allowed;
      }
   }

   public record Terms(
      int levelAllowance,
      double damagePerLevel,
      double minDamageMultiplier,
      double baseDamagePerSecond,
      double damagePerSecondPerLevel,
      double burstSeconds,
      double minimumContribution,
      double helperShare
   ) {
   }
}
