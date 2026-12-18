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

public final class CloverNoelleScore {
   public static final Map<String, List<CloverNoelleScore.Cue>> SCORES = load();

   private CloverNoelleScore() {
   }

   private static Map<String, List<CloverNoelleScore.Cue>> load() {
      InputStream file = Objects.requireNonNull(CloverNoelleScore.class.getResourceAsStream("/assets/blockclover/audio/noelle_scores.json"));

      try {
         Map var2;
         try (InputStreamReader reader = new InputStreamReader(file, StandardCharsets.UTF_8)) {
            var2 = Map.copyOf((Map)new Gson().fromJson(reader, new TypeToken<Map<String, List<CloverNoelleScore.Cue>>>() {}));
         }

         return var2;
      } catch (IOException var6) {
         throw new UncheckedIOException(var6);
      }
   }

   public record Cue(String sound, String trigger, double offset, float gain, float pitch, String sha256) {
   }
}
