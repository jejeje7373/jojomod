package com.blockclover.stats;

public final class HungerRules {
   private HungerRules() {
   }

   public static float exhaustion(float amount, double rate) {
      return (float)(amount * rate);
   }
}
