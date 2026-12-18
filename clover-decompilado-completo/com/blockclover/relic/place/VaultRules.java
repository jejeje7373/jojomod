package com.blockclover.relic.place;

import java.util.Optional;
import java.util.UUID;

public final class VaultRules {
   private VaultRules() {
   }

   public static PlaceRun onWin(PlaceRun run) {
      return run.withWon();
   }

   public static boolean wallAwake(PlaceDef def, PlaceRun run) {
      return run.won() && def.vowWall().isPresent();
   }

   public static boolean shortcutOpen(PlaceRun run) {
      return run.won();
   }

   public static boolean mayPassShortcut(PlaceRun run, boolean inward) {
      return !inward && run.won();
   }

   public static VaultRules.Pick onPick(PlaceDef def, PlaceRulesData rules, PlaceRun run, UUID player, String tomeId, double distance) {
      Optional<PlaceDef.Box> relief = def.vowWall().map(w -> w.reliefs().get(tomeId));
      if (run.won() && !relief.isEmpty()) {
         int stream = distance <= rules.vault().vowStreamRange() ? rules.vault().vowStreamTicks() : 0;
         return new VaultRules.Pick(run.withChosen(player, tomeId), relief, stream);
      } else {
         return new VaultRules.Pick(run, Optional.empty(), 0);
      }
   }

   public record Pick(PlaceRun run, Optional<PlaceDef.Box> relief, int streamTicks) {
   }
}
