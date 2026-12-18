package com.blockclover.appearance;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

public final class CloverAppearanceCompose {
   private static final Pattern HEX = Pattern.compile("^#[0-9a-fA-F]{6}$");
   private static final Pattern TOKEN = Pattern.compile("\\{([^{}]*)\\}");

   private CloverAppearanceCompose() {
   }

   public static int parseHex(@Nullable String color) {
      if (color != null && HEX.matcher(color).matches()) {
         return Integer.parseInt(color.substring(1), 16);
      } else {
         throw new CloverAppearanceCompose.ComposeException("not a #rrggbb colour: " + (color == null ? "null" : "\"" + color + "\""));
      }
   }

   public static String resolveTokens(String path, Map<String, String> record) {
      Matcher m = TOKEN.matcher(path);
      StringBuilder out = new StringBuilder();

      while (m.find()) {
         String value = record.get(m.group(1));
         if (value == null) {
            throw new CloverAppearanceCompose.ComposeException("unknown token {" + m.group(1) + "} in \"" + path + "\"");
         }

         m.appendReplacement(out, Matcher.quoteReplacement(value));
      }

      m.appendTail(out);
      return out.toString();
   }

   public static List<String> tokensOf(String path) {
      List<String> out = new ArrayList<>();
      Matcher m = TOKEN.matcher(path);

      while (m.find()) {
         out.add(m.group(1));
      }

      return out;
   }

   public static Map<String, String> chosenRamps(List<AppearanceCatalog.Field> fields, Map<String, String> record) {
      Map<String, String> out = new HashMap<>();

      for (AppearanceCatalog.Field f : fields) {
         if (f.isRamp()) {
            out.put(f.channel(), record.get(f.id()));
         }
      }

      return out;
   }

   public static int[] compose(
      List<CloverAppearanceCompose.Layer> layers, int[] keys, @Nullable Map<String, Map<String, List<String>>> channels, @Nullable Map<String, String> chosen
   ) {
      if (layers.isEmpty()) {
         throw new CloverAppearanceCompose.ComposeException("no layers to compose");
      } else {
         int w = layers.get(0).w();
         int h = layers.get(0).h();
         int[] out = new int[w * h];

         for (CloverAppearanceCompose.Layer layer : layers) {
            String id = layer.id() == null ? "?" : layer.id();
            if (layer.w() == w && layer.h() == h) {
               if (layer.argb() != null && layer.argb().length == w * h) {
                  int[] src = layer.argb();
                  if (layer.channel() == null) {
                     for (int i = 0; i < w * h; i++) {
                        if (src[i] >>> 24 != 0) {
                           out[i] = src[i];
                        }
                     }
                     continue;
                  }

                  Map<String, List<String>> channel = channels == null ? null : channels.get(layer.channel());
                  if (channel == null) {
                     throw new CloverAppearanceCompose.ComposeException("layer \"" + id + "\": unknown channel \"" + layer.channel() + "\"", id);
                  }

                  String rampId = chosen == null ? null : chosen.get(layer.channel());
                  List<String> ramp = rampId == null ? null : channel.get(rampId);
                  if (ramp == null) {
                     throw new CloverAppearanceCompose.ComposeException(
                        "layer \"" + id + "\": channel \"" + layer.channel() + "\" has no ramp \"" + rampId + "\"", id
                     );
                  }

                  if (ramp.size() != keys.length) {
                     throw new CloverAppearanceCompose.ComposeException(
                        "layer \"" + id + "\": ramp \"" + rampId + "\" has " + ramp.size() + " colours, there are " + keys.length + " keys", id
                     );
                  }

                  int[] colors = new int[ramp.size()];

                  for (int k = 0; k < colors.length; k++) {
                     colors[k] = parseHex(ramp.get(k));
                  }

                  for (int y = 0; y < h; y++) {
                     for (int x = 0; x < w; x++) {
                        int ix = y * w + x;
                        int a = src[ix] >>> 24;
                        if (a != 0) {
                           int r = src[ix] >> 16 & 0xFF;
                           int g = src[ix] >> 8 & 0xFF;
                           int b = src[ix] & 0xFF;
                           if (a != 255) {
                              throw new CloverAppearanceCompose.ComposeException(
                                 "layer \"" + id + "\": texel (" + x + ", " + y + ") has partial alpha " + a + " (key textures use alpha 0 or 255)", id, x, y
                              );
                           }

                           int k = r == g && g == b ? indexOf(keys, r) : -1;
                           if (k < 0) {
                              throw new CloverAppearanceCompose.ComposeException(
                                 "layer \""
                                    + id
                                    + "\": texel ("
                                    + x
                                    + ", "
                                    + y
                                    + ") is ("
                                    + r
                                    + ", "
                                    + g
                                    + ", "
                                    + b
                                    + "), not a key grey (keys "
                                    + join(keys)
                                    + ")",
                                 id,
                                 x,
                                 y
                              );
                           }

                           out[ix] = 0xFF000000 | colors[k];
                        }
                     }
                  }
                  continue;
               }

               throw new CloverAppearanceCompose.ComposeException("layer \"" + id + "\": pixel data is not " + w + "x" + h + " ARGB", id);
            }

            throw new CloverAppearanceCompose.ComposeException(
               "layer \"" + id + "\" is " + layer.w() + "x" + layer.h() + ", the first layer is " + w + "x" + h, id
            );
         }

         return out;
      }
   }

   public static int[] errorPattern(int w, int h) {
      int[] out = new int[w * h];

      for (int y = 0; y < h; y++) {
         for (int x = 0; x < w; x++) {
            boolean on = ((x >> 1) + (y >> 1) & 1) != 0;
            out[y * w + x] = on ? -65281 : -16777216;
         }
      }

      return out;
   }

   private static int indexOf(int[] keys, int value) {
      for (int i = 0; i < keys.length; i++) {
         if (keys[i] == value) {
            return i;
         }
      }

      return -1;
   }

   private static String join(int[] keys) {
      StringBuilder out = new StringBuilder();

      for (int i = 0; i < keys.length; i++) {
         out.append(i == 0 ? "" : ", ").append(keys[i]);
      }

      return out.toString();
   }

   public static final class ComposeException extends RuntimeException {
      @Nullable
      private final String layer;
      private final int x;
      private final int y;

      public ComposeException(String message) {
         this(message, null, -1, -1);
      }

      public ComposeException(String message, @Nullable String layer) {
         this(message, layer, -1, -1);
      }

      public ComposeException(String message, @Nullable String layer, int x, int y) {
         super(message);
         this.layer = layer;
         this.x = x;
         this.y = y;
      }

      @Nullable
      public String layer() {
         return this.layer;
      }

      public int x() {
         return this.x;
      }

      public int y() {
         return this.y;
      }
   }

   public record Layer(String id, int[] argb, int w, int h, @Nullable String channel) {
   }
}
