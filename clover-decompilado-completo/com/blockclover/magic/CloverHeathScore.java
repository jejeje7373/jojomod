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

public record CloverHeathScore(Map<String, List<CloverHeathScore.Cue>> scores, Map<String, CloverHeathScore.Clip> clips) {
   public static final CloverHeathScore BANK = load();

   private static CloverHeathScore load() {
      InputStream input = Objects.requireNonNull(CloverHeathScore.class.getResourceAsStream("/assets/blockclover/audio/heath_scores.json"));

      try {
         CloverHeathScore var2;
         try (InputStreamReader reader = new InputStreamReader(input, StandardCharsets.UTF_8)) {
            var2 = (CloverHeathScore)new Gson().fromJson(reader, CloverHeathScore.class);
         }

         return var2;
      } catch (IOException var6) {
         throw new UncheckedIOException(var6);
      }
   }

   public record Clip(long samples, int rate, String sha256) {
      public double ticks() {
         return 20.0 * this.samples / this.rate;
      }
   }

   public record Cue(String sound, String trigger, double offset, String anchor, float gain) {
   }
}
