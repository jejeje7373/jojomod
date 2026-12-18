package com.blockclover.combat.clash;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;

public record ClashTraits(
   ClashTraits.Tuning tuning,
   ClashTraits.Cut cut,
   Map<String, List<String>> advantage,
   Map<String, ClashTraits.Piece> pieces,
   Map<String, ClashTraits.Barrier> barriers
) {
   public static final String RESOURCE = "/blockclover/clash_traits.json";
   private static ClashTraits loaded;

   public static synchronized ClashTraits get() {
      if (loaded == null) {
         try (InputStream in = ClashTraits.class.getResourceAsStream("/blockclover/clash_traits.json")) {
            if (in == null) {
               throw new IllegalStateException("Missing /blockclover/clash_traits.json: run node tools/lab-common/clash/export.mjs");
            }

            loaded = parse(JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject());
         } catch (IOException var5) {
            throw new IllegalStateException("Cannot read /blockclover/clash_traits.json", var5);
         }
      }

      return loaded;
   }

   public static ClashTraits parse(JsonObject root) {
      JsonObject t = root.getAsJsonObject("tuning");
      ClashTraits.Tuning tuning = new ClashTraits.Tuning(
         num(t, "rankPerLevel"),
         num(t, "matchup"),
         num(t, "tieRatio"),
         num(t, "controlFloor"),
         num(t, "areaFloor"),
         num(t, "barrierPerMana"),
         num(t, "repeatWindow"),
         num(t, "repeatScale"),
         num(t, "unionBonus"),
         num(t, "unionRadius"),
         num(t, "unionLockout"),
         num(t, "unionReach"),
         num(t, "powerMax"),
         num(t, "breachWidth"),
         num(t, "breachTicks"),
         num(t, "skimHeight")
      );
      JsonObject c = root.getAsJsonObject("cut");
      ClashTraits.Cut cut = new ClashTraits.Cut(
         num(c, "reach"), num(c, "angle"), num(c, "base"), num(c, "top"), num(c, "before"), num(c, "after"), num(c, "bearer")
      );
      Map<String, List<String>> advantage = new LinkedHashMap<>();

      for (Entry<String, JsonElement> e : root.getAsJsonObject("advantage").entrySet()) {
         List<String> beats = new ArrayList<>();
         e.getValue().getAsJsonArray().forEach(x -> beats.add(x.getAsString()));
         advantage.put(e.getKey(), List.copyOf(beats));
      }

      Map<String, ClashTraits.Piece> pieces = new LinkedHashMap<>();

      for (Entry<String, JsonElement> e : root.getAsJsonObject("pieces").entrySet()) {
         JsonObject p = e.getValue().getAsJsonObject();
         pieces.put(
            e.getKey(),
            new ClashTraits.Piece(
               p.get("element").getAsString(),
               (int)num(p, "pieces"),
               num(p, "mana"),
               num(p, "radius"),
               num(p, "damage"),
               num(p, "burst"),
               str(p, "control"),
               str(p, "status"),
               str(p, "union"),
               flag(p, "wave"),
               flag(p, "zone"),
               flag(p, "inherits")
            )
         );
      }

      Map<String, ClashTraits.Barrier> barriers = new LinkedHashMap<>();

      for (Entry<String, JsonElement> e : root.getAsJsonObject("barriers").entrySet()) {
         JsonObject b = e.getValue().getAsJsonObject();
         barriers.put(
            e.getKey(),
            new ClashTraits.Barrier(
               b.get("element").getAsString(),
               num(b, "mana"),
               numOr(b, "radius"),
               numOr(b, "lands"),
               numOr(b, "ticks"),
               numOr(b, "panes"),
               numOr(b, "from"),
               numOr(b, "to")
            )
         );
      }

      return new ClashTraits(tuning, cut, Map.copyOf(advantage), Map.copyOf(pieces), Map.copyOf(barriers));
   }

   private static double num(JsonObject o, String key) {
      JsonElement value = o.get(key);
      if (value == null) {
         throw new IllegalStateException("Clash traits: missing number '" + key + "' in " + o);
      } else {
         return value.getAsDouble();
      }
   }

   private static double numOr(JsonObject o, String key) {
      JsonElement value = o.get(key);
      return value == null ? 0.0 : value.getAsDouble();
   }

   private static String str(JsonObject o, String key) {
      JsonElement value = o.get(key);
      return value != null && !value.isJsonNull() ? value.getAsString() : null;
   }

   private static boolean flag(JsonObject o, String key) {
      JsonElement value = o.get(key);
      return value != null && value.getAsBoolean();
   }

   public record Barrier(String element, double mana, double radius, double lands, double ticks, double panes, double from, double to) {
   }

   public record Cut(double reach, double angle, double base, double top, double before, double after, double bearer) {
   }

   public record Piece(
      String element,
      int pieces,
      double mana,
      double radius,
      double damage,
      double burst,
      String control,
      String status,
      String union,
      boolean wave,
      boolean zone,
      boolean inherits
   ) {
   }

   public record Tuning(
      double rankPerLevel,
      double matchup,
      double tieRatio,
      double controlFloor,
      double areaFloor,
      double barrierPerMana,
      double repeatWindow,
      double repeatScale,
      double unionBonus,
      double unionRadius,
      double unionLockout,
      double unionReach,
      double powerMax,
      double breachWidth,
      double breachTicks,
      double skimHeight
   ) {
   }
}
