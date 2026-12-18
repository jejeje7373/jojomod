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

public final class CloverSekkeScore {
   public static final Map<String, List<CloverSekkeScore.Cue>> SCORES = load();

   private CloverSekkeScore() {
   }

   private static Map<String, List<CloverSekkeScore.Cue>> load() {
      InputStream stream = Objects.requireNonNull(CloverSekkeScore.class.getResourceAsStream("/assets/blockclover/audio/sekke_scores.json"));

      try {
         Map var2;
         try (InputStreamReader reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            var2 = Map.copyOf((Map)new Gson().fromJson(reader, new TypeToken<Map<String, List<CloverSekkeScore.Cue>>>() {}));
         }

         return var2;
      } catch (IOException var6) {
         throw new UncheckedIOException(var6);
      }
   }

   public record Cue(String sound, String trigger, int index, double offset, float gain, float pitch) {
   }
}
