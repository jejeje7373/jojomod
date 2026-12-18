package com.blockclover.client.ui.paint;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.HashMap;
import java.util.Map;
import java.util.Map.Entry;
import org.jspecify.annotations.Nullable;

public final class CloverUiThemes {
   @Nullable
   private static volatile JsonObject grimoireJson;
   @Nullable
   private static volatile JsonObject hudJson;
   private static volatile Map<String, JsonElement> grimoireFlat = Map.of();
   private static volatile Map<String, JsonElement> hudFlat = Map.of();
   @Nullable
   private static volatile CloverUiThemes.Palette grimoirePalette;
   @Nullable
   private static volatile CloverUiThemes.Palette hudPalette;

   private CloverUiThemes() {
   }

   @Nullable
   private static JsonElement lookup(JsonObject root, String path) {
      JsonElement e = root;
      int start = 0;
      int len = path.length();

      while (start <= len) {
         if (e == null || e.isJsonNull()) {
            return null;
         }

         int dot = path.indexOf(46, start);
         String part = dot < 0 ? path.substring(start) : path.substring(start, dot);
         e = e.isJsonArray() ? e.getAsJsonArray().get(Integer.parseInt(part)) : e.getAsJsonObject().get(part);
         if (dot < 0) {
            break;
         }

         start = dot + 1;
      }

      return e != null && !e.isJsonNull() ? e : null;
   }

   private static void flatten(String prefix, JsonElement element, Map<String, JsonElement> out) {
      if (element != null && !element.isJsonNull()) {
         if (!prefix.isEmpty()) {
            out.put(prefix, element);
         }

         if (element.isJsonObject()) {
            for (Entry<String, JsonElement> entry : element.getAsJsonObject().entrySet()) {
               String next = prefix.isEmpty() ? entry.getKey() : prefix + "." + entry.getKey();
               flatten(next, entry.getValue(), out);
            }
         } else if (element.isJsonArray()) {
            JsonArray arr = element.getAsJsonArray();

            for (int i = 0; i < arr.size(); i++) {
               String next = prefix.isEmpty() ? Integer.toString(i) : prefix + "." + i;
               flatten(next, arr.get(i), out);
            }
         }
      }
   }

   private static synchronized void init() {
      if (grimoirePalette == null) {
         JsonObject all = UiJson.load("themes.json");
         JsonObject g = all.getAsJsonObject("grimoire");
         JsonObject h = all.getAsJsonObject("hud");
         Map<String, JsonElement> gMap = new HashMap<>();
         Map<String, JsonElement> hMap = new HashMap<>();
         flatten("", g, gMap);
         flatten("", h, hMap);
         grimoireFlat = gMap;
         hudFlat = hMap;
         grimoireJson = g;
         hudJson = h;
         hudPalette = new CloverUiThemes.Palette(h);
         grimoirePalette = new CloverUiThemes.Palette(g);
      }
   }

   public static CloverUiThemes.Palette grimoire() {
      CloverUiThemes.Palette p = grimoirePalette;
      if (p == null) {
         init();
         p = grimoirePalette;
      }

      return p;
   }

   public static CloverUiThemes.Palette hud() {
      CloverUiThemes.Palette p = hudPalette;
      if (p == null) {
         init();
         p = hudPalette;
      }

      return p;
   }

   public record Palette(JsonObject json) {
      @Nullable
      public JsonElement at(String path) {
         if (this.json == CloverUiThemes.grimoireJson) {
            return CloverUiThemes.grimoireFlat.get(path);
         } else {
            return this.json == CloverUiThemes.hudJson ? CloverUiThemes.hudFlat.get(path) : CloverUiThemes.lookup(this.json, path);
         }
      }

      public boolean has(String path) {
         return this.at(path) != null;
      }

      public int c(String path) {
         JsonElement e = this.at(path);
         if (e == null) {
            throw new IllegalArgumentException("No palette value " + path);
         } else {
            return e.getAsInt();
         }
      }

      @Nullable
      public Integer orNull(String path) {
         JsonElement e = this.at(path);
         return e == null ? null : e.getAsInt();
      }

      public double num(String path) {
         return this.at(path).getAsDouble();
      }

      public boolean flag(String path) {
         JsonElement e = this.at(path);
         return e != null && e.getAsBoolean();
      }

      public String str(String path) {
         return this.at(path).getAsString();
      }

      public CloverUiThemes.Tones tones(String path) {
         return new CloverUiThemes.Tones(this.c(path + ".d"), this.c(path + ".b"), this.c(path + ".l"), this.orNull(path + ".h"));
      }

      public int[] ints(String path) {
         JsonArray a = this.at(path).getAsJsonArray();
         int[] out = new int[a.size()];

         for (int i = 0; i < out.length; i++) {
            out[i] = a.get(i).getAsInt();
         }

         return out;
      }
   }

   public record Tones(int d, int b, int l, @Nullable Integer h) {
      public int hOrL() {
         return this.h != null ? this.h : this.l;
      }

      public Map<Character, Integer> palette(@Nullable Integer outline) {
         Map<Character, Integer> p = new HashMap<>();
         p.put('d', this.d);
         p.put('b', this.b);
         p.put('l', this.l);
         if (this.h != null) {
            p.put('h', this.h);
         }

         if (outline != null) {
            p.put('o', outline);
         }

         return p;
      }
   }
}
