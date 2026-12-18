package com.blockclover.relic.spell;

import com.blockclover.relic.EndReason;
import com.blockclover.relic.RelicCast;
import com.blockclover.relic.RelicSpell;

public final class TomeBindingSpell implements RelicSpell {
   @Override
   public String moveId() {
      return "tome_binding";
   }

   @Override
   public void start(RelicCast cast) {
      TomePowersServer.startBinding(cast);
   }

   @Override
   public void tick(RelicCast cast, int age) {
      TomePowersServer.tickBindingCast(cast, age);
   }

   @Override
   public void lock(RelicCast cast) {
      TomePowersServer.lockBinding(cast);
   }

   @Override
   public void end(RelicCast cast, EndReason reason) {
      TomePowersServer.endBindingCast(cast, reason);
   }
}
