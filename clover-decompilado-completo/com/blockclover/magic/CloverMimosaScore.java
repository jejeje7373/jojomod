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

public record CloverMimosaScore(int flip, int hold, int impact, int dissipate, int end, Map<String, String> phases, List<CloverMimosaScore.Cue> cues) {
   public static final CloverMimosaScore.Bank BANK = read();

   private static CloverMimosaScore.Bank read() {
      InputStream stream = Objects.requireNonNull(CloverMimosaScore.class.getResourceAsStream("/assets/blockclover/audio/mimosa_scores.json"));

      try {
         CloverMimosaScore.Bank var2;
         try (InputStreamReader reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            var2 = (CloverMimosaScore.Bank)new Gson().fromJson(reader, CloverMimosaScore.Bank.class);
         }

         return var2;
      } catch (IOException var6) {
         throw new UncheckedIOException(var6);
      }
   }

   public record Bank(Map<String, CloverMimosaScore> scores, Map<String, CloverMimosaScore.Clip> clips, List<String> pageTurns) {
   }

   public record Clip(long samples, int range) {
      public double ticks() {
         return this.samples / 2400.0;
      }
   }

   public record Cue(String sound, double tick, float gain, boolean contact, @Nullable String event) {
      public Cue(String sound, double tick, float gain, boolean contact) {
         this(sound, tick, gain, contact, null);
      }

      public boolean isSkillEvent() {
         return this.event != null && this.event.startsWith("leaf_");
      }
   }
}
