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

public record CloverYunoScore(Map<String, String> phases, List<CloverYunoScore.Cue> cues) {
   public static final CloverYunoScore.Bank BANK = read();

   private static CloverYunoScore.Bank read() {
      InputStream stream = Objects.requireNonNull(CloverYunoScore.class.getResourceAsStream("/assets/blockclover/audio/yuno_scores.json"));

      try {
         CloverYunoScore.Bank var2;
         try (InputStreamReader reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            var2 = (CloverYunoScore.Bank)new Gson().fromJson(reader, CloverYunoScore.Bank.class);
         }

         return var2;
      } catch (IOException var6) {
         throw new UncheckedIOException(var6);
      }
   }

   public record Bank(Map<String, CloverYunoScore> scores, Map<String, CloverYunoScore.Clip> clips) {
   }

   public record Clip(long samples, int rate, String sourceSha256, String sha256) {
      public double seconds() {
         return (double)this.samples / this.rate;
      }
   }

   public record Cue(String sound, double tick, float gain, float pitch, @Nullable Double contactBeat, @Nullable int[] contact) {
   }
}
