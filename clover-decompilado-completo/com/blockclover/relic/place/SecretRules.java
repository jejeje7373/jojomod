package com.blockclover.relic.place;

import com.blockclover.relic.RelicState;
import java.util.Optional;

public final class SecretRules {
   private SecretRules() {
   }

   public static String key(PlaceDef def) {
      return def.id() + "/secret";
   }

   public static boolean slides(PlaceDef def, PlaceRun run) {
      return def.shelf().isPresent() && !run.shelfOpen();
   }

   public static PlaceRun useShelf(PlaceDef def, PlaceRun run) {
      return slides(def, run) ? run.withShelfOpen() : run;
   }

   public static SecretRules.Claim claim(PlaceDef def, PlaceRulesData rules, PlaceRun run, RelicState state, long nowMs) {
      if (run.shelfOpen() && !def.chest().isEmpty()) {
         Optional<RelicState.Lockout> locked = state.lockedOut(key(def), nowMs);
         return locked.isPresent()
            ? new SecretRules.Claim(state, false, locked.get().untilEpochMs() - nowMs)
            : new SecretRules.Claim(state.lockout(key(def), nowMs + rules.vault().secretLockoutMs(), RelicState.Reason.WIN), true, 0L);
      } else {
         return new SecretRules.Claim(state, false, 0L);
      }
   }

   public record Claim(RelicState state, boolean granted, long remainingMs) {
   }
}
