package com.blockclover.appearance;

import com.google.gson.JsonObject;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

public final class CloverLookComposer {
   private CloverLookComposer() {
   }

   public static String key(CharacterStyle style, CharacterStyle.TextureDef def, Map<String, String> record) {
      Map<String, String> chosen = CloverAppearanceCompose.chosenRamps(style.fields(), record);
      StringBuilder key = new StringBuilder(style.id()).append('|').append(def.id()).append('|').append(resolveOrMark(def.geo(), record));

      for (CharacterStyle.LayerDef layer : def.layers()) {
         key.append('|').append(resolveOrMark(layer.png(), record));
         if (layer.channel() != null) {
            key.append(':').append(layer.channel()).append('=').append(chosen.get(layer.channel()));
         }
      }

      if (maskedCrown(style, def, record)) {
         key.append("|maskedCrown");
         if (paintedNape(style, record)) {
            key.append("|nape=").append(chosen.get("hair"));
         }
      }

      return key.toString();
   }

   private static String resolveOrMark(String path, Map<String, String> record) {
      try {
         return CloverAppearanceCompose.resolveTokens(path, record);
      } catch (CloverAppearanceCompose.ComposeException var3) {
         return "!" + path;
      }
   }

   public static CloverLookComposer.Texture compose(
      CharacterStyle style, CharacterStyle.TextureDef def, Map<String, String> record, CloverLookComposer.Source source
   ) {
      List<String> errors = new ArrayList<>();
      String label = "body".equals(def.id()) ? "body texture" : "part " + def.id();
      int density = def.density();
      int w = 64 * density;
      int h = 64 * density;
      String geo = def.geo();

      try {
         geo = CloverAppearanceCompose.resolveTokens(def.geo(), record);
         int[] size = CharacterStyle.geoTextureSize(source.json(geo), density);
         w = size[0];
         h = size[1];
      } catch (RuntimeException | IOException var15) {
         errors.add(label + ": " + geo + ": " + var15.getMessage());
         return new CloverLookComposer.Texture(def.id(), geo, w, h, CloverAppearanceCompose.errorPattern(w, h), errors);
      }

      try {
         List<CloverPng.Image> mips = new ArrayList<>();
         int[] base = composeLevel(style, def, record, source, w, h, 0);
         if (maskedCrown(style, def, record)) {
            clearMaskedCrown(base, w, def.density());
            if (paintedNape(style, record)) {
               CharacterStyle.PartDef hair = style.parts().stream().filter(p -> p.id().equals("hair")).findFirst().orElseThrow();
               CharacterStyle.LayerDef paint = new CharacterStyle.LayerDef(hair.id(), hair.png(), hair.channel());
               CharacterStyle.TextureDef scalp = new CharacterStyle.TextureDef(hair.id(), hair.geo(), List.of(paint), def.density(), 0);
               paintFittedNape(base, composeLevel(style, scalp, record, source, w, h, 0), w, def.density());
            }
         }

         for (int level = 1; level <= def.mips(); level++) {
            int mw = w >> level;
            int mh = h >> level;
            mips.add(new CloverPng.Image(mw, mh, composeLevel(style, def, record, source, mw, mh, level)));
         }

         return new CloverLookComposer.Texture(def.id(), geo, w, h, base, mips, errors);
      } catch (RuntimeException | IOException var16) {
         errors.add(label + ": " + var16.getMessage());
         return new CloverLookComposer.Texture(def.id(), geo, w, h, CloverAppearanceCompose.errorPattern(w, h), errors);
      }
   }

   private static boolean maskedCrown(CharacterStyle style, CharacterStyle.TextureDef def, Map<String, String> record) {
      return "body".equals(def.id())
         && "william_mask".equals(record.get("headpiece"))
         && style.parts().stream().anyMatch(p -> "headpiece".equals(p.id()) && p.wornGeo(record) != null);
   }

   private static boolean paintedNape(CharacterStyle style, Map<String, String> record) {
      return style.parts().stream().anyMatch(p -> "hair".equals(p.id()) && p.wornGeo(record) == null);
   }

   private static void clearMaskedCrown(int[] argb, int width, int density) {
      double[][] rects = new double[][]{
         {8.0, 0.0, 8.0, 8.0},
         {8.0, 8.0, 8.0, 1.0},
         {8.0, 9.0, 0.25, 0.5},
         {8.25, 9.0, 0.25, 0.25},
         {15.5, 9.0, 0.25, 0.25},
         {15.75, 9.0, 0.25, 0.5},
         {0.0, 8.0, 8.0, 1.5},
         {16.0, 8.0, 16.0, 1.5}
      };
      int height = argb.length / width;

      for (double[] r : rects) {
         int x0 = Math.max(0, (int)Math.round(r[0] * density));
         int x1 = Math.min(width, (int)Math.round((r[0] + r[2]) * density));
         int y0 = Math.max(0, (int)Math.round(r[1] * density));
         int y1 = Math.min(height, (int)Math.round((r[1] + r[3]) * density));

         for (int y = y0; y < y1; y++) {
            Arrays.fill(argb, y * width + x0, y * width + x1, 0);
         }
      }
   }

   private static void paintFittedNape(int[] body, int[] scalp, int width, int density) {
      for (int y = (int)Math.round(9.5 * density); y < 16 * density; y++) {
         double depth = (y + 0.5) / density - 8.0;
         int side = (int)Math.round(Math.max(0.0, (7.6 - depth) * 0.64) * density);

         for (int x = 0; x < 32 * density; x++) {
            if (x < side || x >= 24 * density - side) {
               int i = y * width + x;
               if (scalp[i] >>> 24 != 0) {
                  body[i] = scalp[i];
               }
            }
         }
      }
   }

   private static int[] composeLevel(
      CharacterStyle style, CharacterStyle.TextureDef def, Map<String, String> record, CloverLookComposer.Source source, int width, int height, int level
   ) throws IOException {
      List<CloverAppearanceCompose.Layer> layers = new ArrayList<>();

      for (CharacterStyle.LayerDef layer : def.layers()) {
         String path = CloverAppearanceCompose.resolveTokens(layer.png(), record);
         if (level > 0) {
            path = path.substring(0, path.length() - ".png".length()) + "_mip" + level + ".png";
         }

         CloverPng.Image image = source.png(path);
         if (image.width() != width || image.height() != height) {
            throw new IOException(path + " is " + image.width() + "x" + image.height() + ", expected " + width + "x" + height);
         }

         layers.add(new CloverAppearanceCompose.Layer(layer.id(), image.argb(), width, height, layer.channel()));
      }

      return CloverAppearanceCompose.compose(layers, style.keys(), style.channels(), CloverAppearanceCompose.chosenRamps(style.fields(), record));
   }

   public static List<CloverLookComposer.Texture> composeAll(CharacterStyle style, Map<String, String> record, CloverLookComposer.Source source) {
      List<CloverLookComposer.Texture> out = new ArrayList<>();

      for (CharacterStyle.TextureDef def : style.textures(record)) {
         out.add(compose(style, def, record, source));
      }

      return out;
   }

   public interface Source {
      CloverPng.Image png(String var1) throws IOException;

      JsonObject json(String var1) throws IOException;
   }

   public record Texture(String id, String geo, int width, int height, int[] argb, List<CloverPng.Image> mips, List<String> errors) {
      public Texture(String id, String geo, int width, int height, int[] argb, List<CloverPng.Image> mips, List<String> errors) {
         mips = List.copyOf(mips);
         errors = List.copyOf(errors);
         this.id = id;
         this.geo = geo;
         this.width = width;
         this.height = height;
         this.argb = argb;
         this.mips = mips;
         this.errors = errors;
      }

      public Texture(String id, String geo, int width, int height, int[] argb, List<String> errors) {
         this(id, geo, width, height, argb, List.of(), errors);
      }

      public boolean failed() {
         return !this.errors.isEmpty();
      }

      public int opaque() {
         int n = 0;

         for (int texel : this.argb) {
            if (texel >>> 24 != 0) {
               n++;
            }
         }

         return n;
      }

      public long bytes() {
         long bytes = 4L * this.argb.length;

         for (CloverPng.Image level : this.mips) {
            bytes += 4L * level.argb().length;
         }

         return bytes;
      }
   }
}
