package com.blockclover.combat;

public final class CastMeleeHandoff {
   private CastMeleeHandoff() {
   }

   public static boolean meleeOwnsBody(MeleeComboChain.State melee, long castStartTick) {
      return melee.step() >= 0 && melee.startTick() >= castStartTick;
   }
}
