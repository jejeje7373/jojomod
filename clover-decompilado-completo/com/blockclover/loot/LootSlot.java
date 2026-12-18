package com.blockclover.loot;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

public record LootSlot(
   String source,
   String chapter,
   String kind,
   @Nullable String quest,
   @Nullable String flag,
   String tier,
   String slot,
   double runeChance,
   @Nullable String firstClear,
   double repeatChance,
   boolean baseline,
   int itemLevel
) {
   private static final List<LootSlot> SLOTS;

   static List<LootSlot> parse(JsonObject json) {
      return json.getAsJsonObject("loot")
         .getAsJsonArray("slots")
         .asList()
         .stream()
         .<JsonObject>map(JsonElement::getAsJsonObject)
         .map(
            o -> new LootSlot(
               o.get("source").getAsString(),
               o.get("chapter").getAsString(),
               o.get("kind").getAsString(),
               text(o, "quest"),
               text(o, "flag"),
               o.get("tier").getAsString(),
               o.get("slot").getAsString(),
               o.get("runeChance").getAsDouble(),
               text(o, "firstClear"),
               o.get("repeatChance").getAsDouble(),
               o.get("baseline").getAsBoolean(),
               o.get("itemLevel").getAsInt()
            )
         )
         .toList();
   }

   @Nullable
   private static String text(JsonObject o, String key) {
      return o.has(key) && !o.get(key).isJsonNull() ? o.get(key).getAsString() : null;
   }

   public static List<LootSlot> all() {
      return SLOTS;
   }

   @Nullable
   public static LootSlot ofQuest(@Nullable String quest) {
      return quest == null ? null : SLOTS.stream().filter(s -> quest.equals(s.quest())).findFirst().orElse(null);
   }

   static {
      try {
         try (InputStreamReader in = new InputStreamReader(
               Objects.requireNonNull(LootSlot.class.getResourceAsStream("/blockclover/level_pace.json"), "/blockclover/level_pace.json"),
               StandardCharsets.UTF_8
            )) {
            SLOTS = parse(JsonParser.parseReader(in).getAsJsonObject());
         }
      } catch (IOException var5) {
         throw new UncheckedIOException(var5);
      }
   }
}
