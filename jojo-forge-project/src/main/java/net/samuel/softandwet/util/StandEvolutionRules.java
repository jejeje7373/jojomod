package net.samuel.softandwet.util;

public final class StandEvolutionRules {
   private StandEvolutionRules() {
   }

   public static boolean useGoBeyond(boolean spinEquivalent, boolean disableGoBeyond, boolean requireSpin) {
      return !disableGoBeyond && (spinEquivalent || !requireSpin);
   }

   public static boolean fruitEvolves(String item, String stand) {
      return "jcraft_additions:locacaca_fruit".equals(item) && "jcraft_kqau:killer_queen_alternate_universe".equals(stand);
   }
}
