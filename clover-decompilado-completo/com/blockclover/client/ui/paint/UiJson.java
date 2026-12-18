package com.blockclover.client.ui.paint;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;

public final class UiJson {
   private UiJson() {
   }

   public static JsonObject load(String name) {
      String path = "/assets/blockclover/ui/" + name;

      try {
         JsonObject var3;
         try (InputStream in = UiJson.class.getResourceAsStream(path)) {
            if (in == null) {
               throw new IllegalStateException("Missing " + path + ": run node tools/gui-lab/export_ui.mjs");
            }

            var3 = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
         }

         return var3;
      } catch (IOException var7) {
         throw new UncheckedIOException(var7);
      }
   }

   public static String[] rows(JsonArray array) {
      String[] rows = new String[array.size()];

      for (int i = 0; i < rows.length; i++) {
         rows[i] = array.get(i).getAsString();
      }

      return rows;
   }
}
