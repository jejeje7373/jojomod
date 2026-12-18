package com.blockclover.client.ui.paint;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.jspecify.annotations.Nullable;

public final class CloverUiIcons {
   private static final String[] MISSING = new String[0];
   @Nullable
   private static volatile JsonObject icons;
   private static final Map<String, String[]> CACHE = new ConcurrentHashMap<>();

   private CloverUiIcons() {
   }

   public static void preload() {
      all();
   }

   private static JsonObject all() {
      JsonObject cached = icons;
      if (cached != null) {
         return cached;
      } else {
         synchronized (CloverUiIcons.class) {
            if (icons == null) {
               icons = UiJson.load("icons.json");
            }

            return icons;
         }
      }
   }

   static Map<Character, Integer> palette(String group) {
      Map<Character, Integer> result = new HashMap<>();
      all()
         .getAsJsonObject(group)
         .getAsJsonObject("palette")
         .entrySet()
         .forEach(e -> result.put(((String)e.getKey()).charAt(0), ((JsonElement)e.getValue()).getAsInt()));
      return Map.copyOf(result);
   }

   @Nullable
   public static String[] get(String group, String id) {
      String key = group + ":" + id;
      String[] rows = CACHE.get(key);
      if (rows != null) {
         return rows == MISSING ? null : rows;
      } else {
         JsonElement g = all().get(group);
         if (g == null) {
            throw new IllegalArgumentException("No UI icon group " + group);
         } else {
            JsonElement icon = g.isJsonArray() ? g.getAsJsonArray().get(Integer.parseInt(id)) : g.getAsJsonObject().get(id);
            rows = icon == null ? MISSING : UiJson.rows(icon.getAsJsonArray());
            CACHE.putIfAbsent(key, rows);
            return rows == MISSING ? null : rows;
         }
      }
   }
}
