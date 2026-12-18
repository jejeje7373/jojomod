package com.blockclover.relic.spell;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;

final class ScrollParamLoader {
   private ScrollParamLoader() {
   }

   static <T> T load(String scrollId, Codec<T> codec) {
      String path = "/data/blockclover/relic/scrolls/" + scrollId + ".json";

      try {
         Object var6;
         try (InputStream in = ScrollParamLoader.class.getResourceAsStream(path)) {
            if (in == null) {
               throw new IllegalStateException("Missing scroll data resource: " + path);
            }

            JsonObject root = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            JsonElement spell = root.get("spell");
            if (spell == null || !spell.isJsonObject()) {
               throw new IllegalStateException(path + " is missing its \"spell\" object");
            }

            var6 = codec.parse(JsonOps.INSTANCE, spell).getOrThrow(err -> new IllegalStateException(path + " invalid \"spell\" block: " + err));
         }

         return (T)var6;
      } catch (IOException var9) {
         throw new UncheckedIOException("Could not read " + path, var9);
      }
   }
}
