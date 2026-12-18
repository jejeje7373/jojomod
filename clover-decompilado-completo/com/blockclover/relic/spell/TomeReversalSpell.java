package com.blockclover.relic.spell;

import com.blockclover.relic.EndReason;
import com.blockclover.relic.RelicCast;
import com.blockclover.relic.RelicSpell;

public final class TomeReversalSpell implements RelicSpell {
   @Override
   public String moveId() {
      return "tome_reversal";
   }

   @Override
   public void start(RelicCast cast) {
      TomePowersServer.startReversal(cast);
   }

   @Override
   public void press(RelicCast cast) {
      TomePowersServer.pressReversal(cast);
   }

   @Override
   public void end(RelicCast cast, EndReason reason) {
      TomePowersServer.endReversalCast(cast, reason);
   }
}
