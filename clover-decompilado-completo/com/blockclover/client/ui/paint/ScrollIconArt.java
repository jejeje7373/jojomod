package com.blockclover.client.ui.paint;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

public final class ScrollIconArt {
   static final String PATH = "/assets/blockclover/relic/scroll_signs.json";
   private static final Map<Character, Integer> NO_ELEMENT = Map.of('d', 2760724, 'b', 5784362, 'l', 9861700, 'h', 13481854);
   @Nullable
   private static JsonObject signs;

   private ScrollIconArt() {
   }

   public static Map<Character, Integer> tones(String element) {
      return tones(signs(), element);
   }

   @Nullable
   public static String[] signBox(String id) {
      JsonObject data = signs();
      JsonObject sign = data.getAsJsonObject("scrolls").getAsJsonObject(id);
      if (sign == null) {
         return null;
      } else {
         JsonArray box = data.getAsJsonArray("signBox");
         int bx = box.get(0).getAsInt();
         int by = box.get(1).getAsInt();
         int bw = box.get(2).getAsInt();
         int bh = box.get(3).getAsInt();
         String[] rows = rows(sign);
         String[] out = new String[bh];

         for (int j = 0; j < bh; j++) {
            out[j] = rows[by + j].substring(bx, bx + bw);
         }

         return out;
      }
   }

   private static Map<Character, Integer> tones(JsonObject data, String element) {
      JsonObject e = data.getAsJsonObject("elements").getAsJsonObject(element);
      if (e == null) {
         return NO_ELEMENT;
      } else {
         Map<Character, Integer> out = new HashMap<>();

         for (char k : new char[]{'d', 'b', 'l', 'h'}) {
            out.put(k, Integer.parseInt(e.get(String.valueOf(k)).getAsString().substring(1), 16));
         }

         return out;
      }
   }

   private static String[] rows(JsonObject o) {
      JsonArray a = o.getAsJsonArray("pixels");
      String[] out = new String[a.size()];

      for (int i = 0; i < out.length; i++) {
         out[i] = a.get(i).getAsString();
      }

      return out;
   }

   private static JsonObject signs() {
      if (signs == null) {
         try (InputStreamReader in = new InputStreamReader(
               Objects.requireNonNull(
                  ScrollIconArt.class.getResourceAsStream("/assets/blockclover/relic/scroll_signs.json"), "/assets/blockclover/relic/scroll_signs.json"
               ),
               StandardCharsets.UTF_8
            )) {
            signs = JsonParser.parseReader(in).getAsJsonObject();
         } catch (IOException var5) {
            throw new UncheckedIOException(var5);
         }
      }

      return signs;
   }
}
