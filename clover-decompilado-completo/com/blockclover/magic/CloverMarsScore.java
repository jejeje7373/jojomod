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

public record CloverMarsScore(Map<String, Map<String, List<CloverMarsScore.Cue>>> scores, Map<String, String> held, Map<String, CloverMarsScore.Clip> clips) {
   public static final CloverMarsScore BANK = load();

   private static CloverMarsScore load() {
      InputStream in = Objects.requireNonNull(CloverMarsScore.class.getResourceAsStream("/assets/blockclover/audio/mars_scores.json"));

      try {
         CloverMarsScore var2;
         try (InputStreamReader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
            var2 = (CloverMarsScore)new Gson().fromJson(reader, CloverMarsScore.class);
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

   public record Cue(String sound, float gain, double offset) {
   }
}
