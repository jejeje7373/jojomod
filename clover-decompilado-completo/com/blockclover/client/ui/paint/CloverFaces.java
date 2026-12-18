package com.blockclover.client.ui.paint;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.Map.Entry;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class CloverFaces {
   private static final Logger LOGGER = LoggerFactory.getLogger(CloverFaces.class);
   public static final Set<String> MISSING = ConcurrentHashMap.newKeySet();
   private static volatile Map<String, CloverFaces.Face> faces;

   private CloverFaces() {
   }

   public static CloverFaces.Face face(String name) {
      Map<String, CloverFaces.Face> map = faces;
      if (map == null) {
         synchronized (CloverFaces.class) {
            map = faces;
            if (map == null) {
               Map<String, CloverFaces.Face> loaded = new HashMap<>();

               for (Entry<String, JsonElement> e : UiJson.load("faces.json").entrySet()) {
                  JsonObject f = e.getValue().getAsJsonObject();
                  Map<Character, String[]> glyphs = new HashMap<>();

                  for (Entry<String, JsonElement> g : f.getAsJsonObject("glyphs").entrySet()) {
                     glyphs.put(g.getKey().charAt(0), g.getValue().getAsString().split("/", -1));
                  }

                  loaded.put(
                     e.getKey(),
                     new CloverFaces.Face(
                        e.getKey(),
                        f.get("cap").getAsInt(),
                        f.get("rows").getAsInt(),
                        f.get("tracking").getAsInt(),
                        f.get("space").getAsInt(),
                        f.get("upper").getAsBoolean(),
                        f.get("fallback").getAsString().charAt(0),
                        glyphs,
                        new ConcurrentHashMap<>()
                     )
                  );
               }

               map = loaded;
               faces = loaded;
            }
         }
      }

      CloverFaces.Face face = map.get(name);
      if (face == null) {
         throw new IllegalArgumentException("No UI face " + name);
      } else {
         return face;
      }
   }

   public record Face(
      String name,
      int cap,
      int rows,
      int tracking,
      int space,
      boolean upper,
      char fallback,
      Map<Character, String[]> glyphs,
      Map<Character, CloverFaces.Glyph> cache
   ) {
      public CloverFaces.Glyph glyph(char ch) {
         CloverFaces.Glyph g = this.cache.get(ch);
         if (g == null) {
            g = this.resolve(ch);
            this.cache.put(ch, g);
         }

         return g;
      }

      private CloverFaces.Glyph resolve(char ch) {
         char c = this.upper ? Character.toUpperCase(ch) : ch;
         String[] src = this.glyphs.get(c);
         if (src == null && !this.upper && c >= 'a' && c <= 'z') {
            src = this.glyphs.get(Character.toUpperCase(c));
         }

         if (c == ' ') {
            return new CloverFaces.Glyph(this.space, new String[0]);
         } else {
            if (src == null) {
               src = this.glyphs.get(this.fallback);
               if (CloverFaces.MISSING.add(this.name + ": '" + ch + "'")) {
                  CloverFaces.LOGGER.warn("UI face {} has no glyph for '{}'; drawing '{}'", new Object[]{this.name, ch, this.fallback});
               }
            }

            return new CloverFaces.Glyph(src[0].length(), src);
         }
      }
   }

   public record Glyph(int w, String[] rows) {
   }
}
