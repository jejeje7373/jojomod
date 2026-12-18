package com.blockclover.relic.place;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

public record PlaceRuns(Map<String, PlaceRun> runs) {
   public static final PlaceRuns EMPTY = new PlaceRuns(Map.of());

   public PlaceRuns(Map<String, PlaceRun> runs) {
      runs = Map.copyOf(runs);
      this.runs = runs;
   }

   public PlaceRuns start(String runId, PlaceDef def, long seed) {
      return this.put(PlaceRun.fresh(runId, def, seed));
   }

   public PlaceRuns drop(String runId) {
      if (!this.runs.containsKey(runId)) {
         return this;
      } else {
         HashMap<String, PlaceRun> next = new HashMap<>(this.runs);
         next.remove(runId);
         return new PlaceRuns(next);
      }
   }

   public Optional<PlaceRun> get(String runId) {
      return Optional.ofNullable(this.runs.get(runId));
   }

   public PlaceRuns put(PlaceRun run) {
      HashMap<String, PlaceRun> next = new HashMap<>(this.runs);
      next.put(run.runId(), run);
      return new PlaceRuns(next);
   }
}
