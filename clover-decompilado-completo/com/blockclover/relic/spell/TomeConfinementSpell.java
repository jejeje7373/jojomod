package com.blockclover.relic.spell;

import com.blockclover.relic.EndReason;
import com.blockclover.relic.RelicCast;
import com.blockclover.relic.RelicSpell;

public final class TomeConfinementSpell implements RelicSpell {
   @Override
   public String moveId() {
      return "tome_confinement";
   }

   @Override
   public void start(RelicCast cast) {
      TomePowersServer.startConfinement(cast);
   }

   @Override
   public void tick(RelicCast cast, int age) {
      TomePowersServer.tickConfinementCast(cast, age);
   }

   @Override
   public void lock(RelicCast cast) {
      TomePowersServer.lockConfinement(cast);
   }

   @Override
   public void end(RelicCast cast, EndReason reason) {
      TomePowersServer.endConfinementCast(cast, reason);
   }
}
