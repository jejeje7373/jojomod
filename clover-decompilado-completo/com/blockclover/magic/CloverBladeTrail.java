package com.blockclover.magic;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import org.jspecify.annotations.Nullable;

public record CloverBladeTrail(JsonObject json, double from, double end) {
   private static final int VERSION = 1;
   private static final int ROW = 9;

   @Nullable
   public static CloverBladeTrail load(CloverMoveDef def) throws IOException {
      if (def.bladeTrail() == null) {
         return null;
      } else {
         String path = "/assets/blockclover/vfx_models/moves/" + def.id() + "/" + def.bladeTrail();

         CloverBladeTrail var3;
         try (InputStream in = CloverBladeTrail.class.getResourceAsStream(path)) {
            if (in == null) {
               throw new IOException("missing " + path);
            }

            var3 = parse(JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject());
         }

         return var3;
      }
   }

   static CloverBladeTrail parse(JsonObject json) {
      double fps = json.get("fps").getAsDouble();
      double from = json.get("from").getAsDouble();
      double end = 0.0;
      double last = Double.NEGATIVE_INFINITY;
      JsonArray path = json.getAsJsonArray("path");
      JsonArray cuts = json.getAsJsonArray("cuts");
      if (json.get("version").getAsInt() == 1
         && "caster".equals(json.get("space").getAsString())
         && !(fps <= 0.0)
         && !(json.get("hz").getAsDouble() <= 0.0)
         && !cuts.isEmpty()
         && path.size() >= 2
         && json.getAsJsonArray("bladeZ").size() == 2) {
         for (JsonElement e : path) {
            JsonArray row = e.getAsJsonArray();
            double t = row.get(0).getAsDouble();
            if (row.size() != 9 || t <= last) {
               throw new IllegalArgumentException("bad blade trail row at " + t + " s");
            }

            last = t;
         }

         if (Math.abs(path.get(0).getAsJsonArray().get(0).getAsDouble() - from) > 1.0E-6) {
            throw new IllegalArgumentException("the blade trail does not start at its from");
         } else {
            for (JsonElement e : cuts) {
               end = Math.max(end, e.getAsJsonObject().get("end").getAsDouble() / fps);
            }

            if (json.has("births")) {
               for (JsonElement e : json.getAsJsonArray("births")) {
                  end = Math.max(end, e.getAsJsonObject().get("born").getAsDouble() + e.getAsJsonObject().get("life").getAsDouble());
               }
            }

            return new CloverBladeTrail(json, from, end);
         }
      } else {
         throw new IllegalArgumentException("not a blade trail this game reads");
      }
   }
}
