package com.blockclover.farming;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public final class FarmCatalog {
   public static final int SECTION_SLOTS;
   public static final int CAPACITY;
   public static final int MAX_STACK;
   public static final int MAX_PORTIONS;
   public static final int HARVEST_YIELD;
   private static final Map<String, FarmCatalog.Item> ITEMS;
   private static final Map<String, FarmCatalog.Recipe> RECIPES;
   private static final Map<String, FarmCatalog.Task> TASKS;
   private static final List<List<String>> ROTATIONS;

   private FarmCatalog() {
   }

   public static Map<String, FarmCatalog.Item> items() {
      return ITEMS;
   }

   public static Map<String, FarmCatalog.Recipe> recipes() {
      return RECIPES;
   }

   public static Map<String, FarmCatalog.Task> tasks() {
      return TASKS;
   }

   public static int rotation(int visits) {
      return Math.floorMod(visits, ROTATIONS.size());
   }

   public static String task(int rotation, int step) {
      List<String> tending = ROTATIONS.get(rotation);
      return step == tending.size() ? "harvest" : tending.get(step);
   }

   public static JsonObject load(String file) {
      String path = "/data/blockclover/farming/" + file + ".json";

      try {
         JsonObject var3;
         try (InputStreamReader reader = new InputStreamReader(
               Objects.requireNonNull(FarmCatalog.class.getResourceAsStream(path), path), StandardCharsets.UTF_8
            )) {
            var3 = JsonParser.parseReader(reader).getAsJsonObject();
         }

         return var3;
      } catch (IOException var7) {
         throw new IllegalStateException("Cannot load " + path, var7);
      }
   }

   static {
      JsonObject root = load("catalog");
      SECTION_SLOTS = root.get("capacity").getAsInt();
      CAPACITY = 2 * SECTION_SLOTS;
      MAX_STACK = root.get("maxStack").getAsInt();
      MAX_PORTIONS = CAPACITY * MAX_STACK;
      HARVEST_YIELD = root.get("harvestYield").getAsInt();
      Map<String, FarmCatalog.Item> items = new LinkedHashMap<>();
      root.getAsJsonObject("items")
         .asMap()
         .forEach(
            (id, value) -> {
               JsonObject item = value.getAsJsonObject();
               items.put(
                  id,
                  new FarmCatalog.Item(
                     item.get("kind").getAsString(),
                     item.get("hunger").getAsInt(),
                     item.get("saturation").getAsFloat(),
                     item.has("healing") ? item.get("healing").getAsFloat() : 0.0F,
                     item.has("cooldownSeconds") ? Math.round(item.get("cooldownSeconds").getAsFloat() * 20.0F) : 0
                  )
               );
            }
         );
      Map<String, FarmCatalog.Recipe> recipes = new LinkedHashMap<>();
      root.getAsJsonObject("recipes")
         .asMap()
         .forEach(
            (id, value) -> {
               JsonObject recipe = value.getAsJsonObject();
               recipes.put(
                  id,
                  new FarmCatalog.Recipe(
                     recipe.getAsJsonArray("ingredients").asList().stream().map(e -> e.getAsString()).toList(),
                     recipe.getAsJsonArray("steps").asList().stream().map(e -> e.getAsJsonObject().get("cue").getAsString()).toList()
                  )
               );
            }
         );
      Map<String, FarmCatalog.Task> tasks = new LinkedHashMap<>();
      root.getAsJsonObject("tasks").asMap().forEach((id, value) -> {
         JsonObject task = value.getAsJsonObject();
         tasks.put(id, new FarmCatalog.Task(Math.round(20.0F * task.get("seconds").getAsFloat()), task.get("targets").getAsInt()));
      });
      ROTATIONS = root.getAsJsonArray("rotations").asList().stream().map(r -> r.getAsJsonArray().asList().stream().map(e -> e.getAsString()).toList()).toList();
      ITEMS = Collections.unmodifiableMap(items);
      RECIPES = Collections.unmodifiableMap(recipes);
      TASKS = Collections.unmodifiableMap(tasks);
   }

   public record Item(String kind, int hunger, float saturation, float healing, int cooldownTicks) {
      public boolean ingredient() {
         return this.kind.equals("ingredient");
      }
   }

   public record Recipe(List<String> ingredients, List<String> cues) {
      public boolean available(List<String> basket) {
         List<String> remaining = new ArrayList<>(basket);

         for (String id : this.ingredients) {
            if (!remaining.remove(id)) {
               return false;
            }
         }

         return true;
      }

      public boolean available(FarmBasket basket) {
         return this.available(basket.portions());
      }
   }

   public record Task(int ticks, int targets) {
   }
}
