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

public record CloverLuckScore(
   Map<String, Map<String, List<CloverLuckScore.Cue>>> scores,
   Map<String, String> held,
   CloverLuckScore.EquipmentMix equipmentMix,
   Map<String, CloverLuckScore.Clip> clips
) {
   public static final CloverLuckScore BANK = load();

   private static CloverLuckScore load() {
      InputStream in = Objects.requireNonNull(CloverLuckScore.class.getResourceAsStream("/assets/blockclover/audio/luck_scores.json"));

      try {
         CloverLuckScore var2;
         try (InputStreamReader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
            var2 = (CloverLuckScore)new Gson().fromJson(reader, CloverLuckScore.class);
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

      public double seconds() {
         return (double)this.samples / this.rate;
      }
   }

   public record Cue(String sound, float gain, double offset) {
   }

   public record EquipmentMix(float gain, double attackSeconds, double switchSeconds, double releaseSeconds) {
   }
}
