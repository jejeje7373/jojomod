package com.blockclover.magic;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;

public record CloverCastTable(
   int tps,
   int clipBlendTicks,
   List<CloverCastTable.Book> books,
   Map<String, CloverCastTable.CastRow> casts,
   Map<String, JsonObject> placements,
   CloverCastTable.Follow follow,
   Map<String, CloverCastTable.Anchor> anchors,
   JsonObject json
) {
   public static final String PATH = "/assets/blockclover/grimoire/casts.json";
   public static final String RELIC_HIDEOUT_CASTS = "/blockclover/relic/casts_hideouts.json";
   private static volatile CloverCastTable instance;

   public static boolean bookless(String moveId) {
      CloverCastTable.CastRow row = get().cast(moveId);
      return row != null && row.bookless();
   }

   public static CloverCastTable get() {
      CloverCastTable t = instance;
      if (t == null) {
         try (InputStream in = CloverCastTable.class.getResourceAsStream("/assets/blockclover/grimoire/casts.json")) {
            if (in == null) {
               throw new IOException("missing /assets/blockclover/grimoire/casts.json");
            }

            try (Reader r = new InputStreamReader(in, StandardCharsets.UTF_8)) {
               JsonObject root = JsonParser.parseReader(r).getAsJsonObject();
               mergeCasts(root, "/blockclover/relic/casts_hideouts.json");
               instance = t = parse(root);
            }
         } catch (IOException var9) {
            throw new UncheckedIOException(var9);
         }
      }

      return t;
   }

   public static CloverCastTable parse(JsonObject j) {
      List<CloverCastTable.Book> books = new ArrayList<>();

      for (JsonElement e : j.getAsJsonArray("books")) {
         JsonObject b = e.getAsJsonObject();
         books.add(
            new CloverCastTable.Book(
               b.get("id").getAsString(),
               b.get("item").getAsString(),
               b.get("label").getAsString(),
               rgb(b, "glowTint"),
               rgb(b, "glowRim"),
               b.has("cast") && !b.get("cast").isJsonNull() ? b.get("cast").getAsString() : null
            )
         );
      }

      Map<String, CloverCastTable.CastRow> casts = new LinkedHashMap<>();

      for (Entry<String, JsonElement> e : j.getAsJsonObject("casts").entrySet()) {
         JsonObject c = e.getValue().getAsJsonObject();
         Map<String, Double> beats = new LinkedHashMap<>();

         for (Entry<String, JsonElement> b : c.getAsJsonObject("beats").entrySet()) {
            beats.put(b.getKey(), b.getValue().getAsDouble());
         }

         JsonObject book = c.has("book") ? c.getAsJsonObject("book") : new JsonObject();
         casts.put(
            e.getKey(),
            new CloverCastTable.CastRow(
               c.get("id").getAsString(),
               c.has("label") ? c.get("label").getAsString() : "",
               c.has("look") ? c.get("look").getAsString() : null,
               c.has("grimoire") ? c.get("grimoire").getAsString() : null,
               c.has("targetDistance") ? c.get("targetDistance").getAsDouble() : 0.0,
               Collections.unmodifiableMap(beats),
               c.has("lingerTicks") ? c.get("lingerTicks").getAsDouble() : 0.0,
               book.has("placement") ? book.get("placement").getAsString() : null,
               book.has("from") ? book.get("from").getAsString() : null,
               c.has("targetReacts") && (c.get("targetReacts").isJsonObject() || c.get("targetReacts").getAsBoolean())
            )
         );
      }

      Map<String, JsonObject> placements = new LinkedHashMap<>();

      for (Entry<String, JsonElement> e : j.getAsJsonObject("placements").entrySet()) {
         placements.put(e.getKey(), e.getValue().getAsJsonObject());
      }

      Map<String, CloverCastTable.Anchor> anchors = new LinkedHashMap<>();

      for (Entry<String, JsonElement> e : j.getAsJsonObject("anchors").entrySet()) {
         JsonObject a = e.getValue().getAsJsonObject();
         anchors.put(
            e.getKey(),
            new CloverCastTable.Anchor(
               a.has("bone") && !a.get("bone").isJsonNull() ? a.get("bone").getAsString() : null, CloverMoveDef.numbers(a.getAsJsonArray("at"))
            )
         );
      }

      return new CloverCastTable(
         j.get("tps").getAsInt(),
         j.get("clipBlendTicks").getAsInt(),
         List.copyOf(books),
         Collections.unmodifiableMap(casts),
         Collections.unmodifiableMap(placements),
         CloverCastTable.Follow.parse(j.getAsJsonObject("follow")),
         Collections.unmodifiableMap(anchors),
         j
      );
   }

   public CloverCastTable.CastRow cast(String id) {
      return id == null ? null : this.casts.get(id);
   }

   private static void mergeCasts(JsonObject root, String resource) {
      try {
         try (InputStream in = CloverCastTable.class.getResourceAsStream(resource)) {
            if (in != null && root.has("casts")) {
               JsonObject side = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
               if (!side.has("casts")) {
                  return;
               }

               JsonObject casts = root.getAsJsonObject("casts");

               for (Entry<String, JsonElement> e : side.getAsJsonObject("casts").entrySet()) {
                  if (!casts.has(e.getKey())) {
                     casts.add(e.getKey(), e.getValue());
                  }
               }

               return;
            }
         }
      } catch (IOException var9) {
         throw new UncheckedIOException(var9);
      }
   }

   private static int rgb(JsonObject o, String key) {
      return o.has(key) && !o.get(key).isJsonNull() ? Integer.parseInt(o.get(key).getAsString().substring(1), 16) : 16777215;
   }

   public record Anchor(String bone, double[] at) {
   }

   public record Book(String id, String item, String label, int glowTint, int glowRim, String castId) {
   }

   public record CastRow(
      String id,
      String label,
      String look,
      String grimoire,
      double targetDistance,
      Map<String, Double> beats,
      double lingerTicks,
      String placement,
      String bookFrom,
      boolean targetReacts
   ) {
      public double beat(String name) {
         Double v = this.beats.get(name);
         return v == null ? Double.NaN : v;
      }

      public boolean bookless() {
         return "none".equals(this.bookFrom);
      }
   }

   public record Follow(
      double[] restAt,
      double[] restRot,
      double[] firstPersonAt,
      double[] firstPersonRot,
      double yawOmega,
      double posOmega,
      double maxLag,
      double pitchFollow,
      double step,
      int maxSteps
   ) {
      public static CloverCastTable.Follow parse(JsonObject f) {
         JsonObject rest = f.getAsJsonObject("rest");
         JsonObject fp = f.has("firstPerson") && f.get("firstPerson").isJsonObject() ? f.getAsJsonObject("firstPerson") : null;
         return new CloverCastTable.Follow(
            CloverMoveDef.numbers(rest.getAsJsonArray("at")),
            CloverMoveDef.numbers(rest.getAsJsonArray("rot")),
            fp == null ? null : CloverMoveDef.numbers(fp.getAsJsonArray("at")),
            fp == null ? null : CloverMoveDef.numbers(fp.getAsJsonArray("rot")),
            f.get("yawOmega").getAsDouble(),
            f.get("posOmega").getAsDouble(),
            f.get("maxLag").getAsDouble(),
            f.get("pitchFollow").getAsDouble(),
            f.get("step").getAsDouble(),
            f.get("maxSteps").getAsInt()
         );
      }
   }
}
