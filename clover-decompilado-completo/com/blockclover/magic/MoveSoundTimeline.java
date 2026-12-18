package com.blockclover.magic;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

final class MoveSoundTimeline {
   private static final Map<String, List<MoveSoundTimeline.Cue>> MOVES = load();

   private MoveSoundTimeline() {
   }

   static void preload() {
   }

   static List<MoveSoundTimeline.Cue> of(String move) {
      return MOVES.getOrDefault(move, List.of());
   }

   static List<String> soundEvents(String movePrefix) {
      return MOVES.entrySet()
         .stream()
         .filter(row -> row.getKey().startsWith(movePrefix))
         .flatMap(row -> row.getValue().stream())
         .map(MoveSoundTimeline.Cue::sound)
         .distinct()
         .sorted()
         .toList();
   }

   private static Map<String, List<MoveSoundTimeline.Cue>> load() {
      try {
         JsonObject tables = CloverClipCore.CLASSPATH.read("/assets/blockclover/audio/move_cues.json").getAsJsonObject("timelines");
         Map<String, List<MoveSoundTimeline.Cue>> result = new HashMap<>();
         tables.entrySet()
            .forEach(
               entry -> {
                  List<MoveSoundTimeline.Cue> cues = new ArrayList<>();

                  for (JsonElement item : ((JsonElement)entry.getValue()).getAsJsonArray()) {
                     JsonObject j = item.getAsJsonObject();
                     cues.add(
                        new MoveSoundTimeline.Cue(
                           j.get("tick").getAsDouble(),
                           j.get("sound").getAsString(),
                           j.get("gain").getAsFloat(),
                           j.get("pitch").getAsFloat(),
                           MoveSoundTimeline.Trigger.valueOf(j.get("trigger").getAsString().toUpperCase(Locale.ROOT)),
                           j.has("right") ? j.get("right").getAsDouble() : 0.0,
                           j.has("forward") ? j.get("forward").getAsDouble() : 0.0
                        )
                     );
                  }

                  result.put((String)entry.getKey(), List.copyOf(cues));
               }
            );
         return Map.copyOf(result);
      } catch (IOException var2) {
         throw new UncheckedIOException(var2);
      }
   }

   record Cue(double tick, String sound, float gain, float pitch, MoveSoundTimeline.Trigger trigger, double right, double forward) {
      boolean crossed(long previous, long now) {
         return previous < this.tick && this.tick <= now;
      }
   }

   static enum Trigger {
      CAST,
      TICK,
      CONTACT,
      LANDING,
      FLOOR;
   }
}
