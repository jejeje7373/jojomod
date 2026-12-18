package com.blockclover.client.ui.paint;

import com.blockclover.BlockClover;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public final class MoveEffectLines {
   private static final String KEY = "blockclover.screen.stats.effect.";
   private static final JsonObject TABLE = read("/blockclover/move_effects.json");
   private static final Map<String, JsonObject> FILES = new HashMap<>();

   private MoveEffectLines() {
   }

   public static List<GrimoirePagesPaint.Effect> of(String move, StatSheetLayout.Lang lang) {
      JsonArray list = TABLE.getAsJsonObject("moves").getAsJsonArray(move);
      if (list == null) {
         return List.of();
      } else {
         List<GrimoirePagesPaint.Effect> out = new ArrayList<>(list.size());

         for (JsonElement el : list) {
            try {
               out.add(effect(el.getAsJsonObject(), lang));
            } catch (RuntimeException var7) {
               BlockClover.LOGGER.error("move_effects.json: skipping an effect of {}: {}", move, var7.getMessage());
            }
         }

         return List.copyOf(out);
      }
   }

   private static GrimoirePagesPaint.Effect effect(JsonObject e, StatSheetLayout.Lang lang) {
      String markId = e.get("mark").getAsString();
      JsonObject mark = TABLE.getAsJsonObject("marks").getAsJsonObject(markId);
      JsonArray args = e.getAsJsonArray("args");
      Object[] values = new Object[args.size()];

      for (int i = 0; i < values.length; i++) {
         JsonArray a = args.get(i).getAsJsonArray();
         double v = at(a.get(0).getAsString(), a.get(1).getAsString());
         String var10 = a.get(2).getAsString();

         values[i] = switch (var10) {
            case "s" -> number(v / 20.0);
            case "pct" -> number(v * 100.0);
            default -> number(v);
         };
      }

      return new GrimoirePagesPaint.Effect(
         markId,
         mark.get("atlas").getAsString(),
         mark.get("row").getAsInt(),
         lang.tr("blockclover.screen.stats.effect.name." + markId),
         lang.tr("blockclover.screen.stats.effect.line." + e.get("line").getAsString(), values)
      );
   }

   public static String number(double v) {
      double r = Math.round(v * 100.0) / 100.0;
      return r == Math.rint(r) ? Long.toString((long)r) : BigDecimal.valueOf(r).stripTrailingZeros().toPlainString();
   }

   private static synchronized double at(String file, String path) {
      JsonElement o = (JsonElement)FILES.computeIfAbsent(file, f -> read("/data/blockclover/combat/" + f + ".json"));

      for (String k : path.split("\\.")) {
         o = o != null && o.isJsonObject() ? o.getAsJsonObject().get(k) : null;
      }

      if (o != null && o.isJsonPrimitive() && o.getAsJsonPrimitive().isNumber()) {
         return o.getAsDouble();
      } else {
         throw new IllegalStateException("move_effects.json: " + file + " " + path + " is not a number");
      }
   }

   private static JsonObject read(String path) {
      try {
         JsonObject var2;
         try (InputStreamReader reader = new InputStreamReader(
               Objects.requireNonNull(MoveEffectLines.class.getResourceAsStream(path), path), StandardCharsets.UTF_8
            )) {
            var2 = JsonParser.parseReader(reader).getAsJsonObject();
         }

         return var2;
      } catch (IOException var6) {
         throw new UncheckedIOException(var6);
      }
   }
}
