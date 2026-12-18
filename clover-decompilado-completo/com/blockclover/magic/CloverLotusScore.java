package com.blockclover.magic;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public record CloverLotusScore(int impact, int dissipate, List<CloverLotusScore.Cue> cues) {
   public static final Map<String, CloverLotusScore> SCORES = load();
   public static final List<String> SKILL_SOUNDS = List.of("lotus_cough");
   public static final int SKILL_SOUND_RANGE = 16;

   private static Map<String, CloverLotusScore> load() {
      InputStream stream = Objects.requireNonNull(CloverLotusScore.class.getResourceAsStream("/assets/blockclover/audio/lotus_scores.json"));

      try {
         Map var2;
         try (InputStreamReader r = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            var2 = Map.copyOf((Map)new Gson().fromJson(r, new TypeToken<Map<String, CloverLotusScore>>() {}));
         }

         return var2;
      } catch (IOException var6) {
         throw new UncheckedIOException(var6);
      }
   }

   public String trigger(CloverLotusScore.Cue cue) {
      String var2 = cue.sound;

      return switch (var2) {
         case "garden_draw" -> "pulse";
         case "prison_breach" -> "breach";
         case "prison_refill" -> "refill";
         case "hermit_reappear", "hermit_wisp" -> "reveal";
         case "cross_landing" -> "landing";
         default -> cue.sound.startsWith("cross_") && cue.tick >= this.dissipate
            ? "free"
            : (
               cue.sound.startsWith("cross_") && cue.tick >= this.impact - 3
                  ? "bind"
                  : (!(cue.tick >= this.dissipate) || !cue.sound.startsWith("garden_") && !cue.sound.startsWith("prison_") ? "cast" : "endField")
            );
      };
   }

   public record Cue(String sound, double tick, float gain, float pitch) {
   }
}
