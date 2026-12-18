package com.blockclover.magic;

import com.google.gson.Gson;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

public record CloverRevchiScore(Map<String, CloverRevchiScore.Score> scores, Map<String, CloverRevchiScore.Clip> clips) {
   public static final CloverRevchiScore BANK = load();

   private static CloverRevchiScore load() {
      InputStream in = Objects.requireNonNull(CloverRevchiScore.class.getResourceAsStream("/assets/blockclover/audio/revchi_scores.json"));

      try {
         CloverRevchiScore var2;
         try (InputStreamReader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
            var2 = (CloverRevchiScore)new Gson().fromJson(reader, CloverRevchiScore.class);
         }

         return var2;
      } catch (IOException var6) {
         throw new UncheckedIOException(var6);
      }
   }

   public record Clip(long samples, int rate) {
      public double ticks() {
         return 20.0 * this.samples / this.rate;
      }
   }

   public record Cue(String sound, double tick, float gain, float pitch, @Nullable Integer contactBeat) {
   }

   public record Score(double impact, double dissipate, List<CloverRevchiScore.Cue> cues) {
   }
}
