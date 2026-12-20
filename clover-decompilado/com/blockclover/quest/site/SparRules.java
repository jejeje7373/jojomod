package com.blockclover.quest.site;

public final class SparRules {
   private SparRules() {
   }

   public static SparRules.End end(boolean playerWon, boolean beaten, int boutsLeft) {
      if (beaten) {
         return SparRules.End.DIED;
      } else if (!playerWon) {
         return SparRules.End.ABORTED;
      } else {
         return boutsLeft > 0 ? SparRules.End.BREATHER : SparRules.End.SETTLED;
      }
   }

   public static boolean stashOnDeath(boolean sparDeath, boolean keepInventory) {
      return sparDeath && !keepInventory;
   }

   public static double captureBeforeSpar(double recorded, double current) {
      double safeCurrent = Double.isFinite(current) ? Math.max(0.0, current) : 0.0;
      return Double.isFinite(recorded) && !(recorded < 0.0) ? Math.min(recorded, safeCurrent) : safeCurrent;
   }

   public static float healthOnEnd(float recorded, float current, float max, boolean settled) {
      return (float)resourceOnEnd(recorded, current, max, settled);
   }

   public static double manaOnEnd(double recorded, double current, double max, boolean settled) {
      return resourceOnEnd(recorded, current, max, settled);
   }

   private static double resourceOnEnd(double recorded, double current, double max, boolean settled) {
      double cap = Double.isFinite(max) ? Math.max(0.0, max) : 0.0;
      double safeCurrent = Double.isFinite(current) ? Math.max(0.0, Math.min(cap, current)) : 0.0;
      if (Double.isFinite(recorded) && !(recorded < 0.0)) {
         double baseline = Math.min(cap, Math.max(0.0, recorded));
         return settled ? baseline : Math.min(baseline, safeCurrent);
      } else {
         return safeCurrent;
      }
   }

   public static enum End {
      BREATHER,
      SETTLED,
      DIED,
      ABORTED;
   }
}
