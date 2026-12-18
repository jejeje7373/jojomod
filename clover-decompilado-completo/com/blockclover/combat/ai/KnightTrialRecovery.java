package com.blockclover.combat.ai;

public final class KnightTrialRecovery {
   public static final double PHASE_MANA = 0.5;
   public static final double PHASE_HEAL = 0.35;
   public static final double PUNISH_MANA = 0.08;
   public static final float PUNISH_HEAL = 4.0F;

   private KnightTrialRecovery() {
   }

   public static boolean knight(String kit) {
      return "hage_trial_knight".equals(kit) || "hage_final_knight".equals(kit);
   }

   public static boolean opens(String move) {
      return switch (move) {
         case "knight_judgment_swords_early", "knight_judgment_swords_late", "knight_radiant_burst", "knight_piercing_ray", "knight_heaven_splitting_flash", "knight_divine_punishment" -> true;
         default -> false;
      };
   }

   public static double damage(double amount, boolean melee) {
      return amount * (melee ? 1.4 : 1.3);
   }

   public static boolean melee(boolean hand, String move) {
      return hand || "luck_melee".equals(move);
   }

   public static final class Guard {
      private double spent;
      private long lastHit;

      private double spentAt(long now, double partyScale) {
         return Math.max(0.0, this.spent - Math.max(0L, now - this.lastHit) * 0.06 * partyScale);
      }

      public float damage(float incoming, long now, double partyScale) {
         double full = Math.min((double)incoming, Math.max(0.0, 12.0 * partyScale - this.spentAt(now, partyScale)));
         return (float)(full + (incoming - full) / 3.0);
      }

      public void landed(float healthDamage, long now, double partyScale) {
         this.spent = Math.min(12.0 * partyScale, this.spentAt(now, partyScale) + healthDamage);
         this.lastHit = now;
      }
   }
}
