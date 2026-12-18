package com.blockclover.relic;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public record RelicRuns(Map<String, RelicRun> runs) {
   public static final int SCHEMA = 1;
   public static final RelicRuns EMPTY = new RelicRuns(Map.of());
   public static final Codec<RelicRuns> CODEC = RecordCodecBuilder.create(
      i -> i.group(
            RelicCodecs.schema(1).optionalFieldOf("schema", 1).forGetter(r -> 1),
            Codec.unboundedMap(Codec.STRING, RelicRun.CODEC).optionalFieldOf("runs", Map.of()).forGetter(RelicRuns::runs)
         )
         .apply(i, (schema, runs) -> new RelicRuns(runs))
   );

   public RelicRuns(Map<String, RelicRun> runs) {
      runs = Map.copyOf(runs);
      this.runs = runs;
   }

   public Optional<RelicRun> of(UUID player) {
      return this.runs.values().stream().filter(RelicRun::running).filter(r -> r.members().contains(player) || r.dead().contains(player)).findFirst();
   }

   public Optional<RelicRun> get(String runId) {
      return Optional.ofNullable(this.runs.get(runId));
   }

   public RelicRuns put(RelicRun run) {
      HashMap<String, RelicRun> next = new HashMap<>(this.runs);
      next.put(run.runId(), run);
      return new RelicRuns(next);
   }
}
