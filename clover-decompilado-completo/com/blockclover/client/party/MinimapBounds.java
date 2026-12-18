package com.blockclover.client.party;

import com.blockclover.client.ui.CloverTexelFrame;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.NeoForge;
import org.jspecify.annotations.Nullable;

public final class MinimapBounds {
   private static boolean loaded;
   private static boolean xaeroPresent;
   @Nullable
   private static List<String> cachedLines;

   private MinimapBounds() {
   }

   public static void register() {
      NeoForge.EVENT_BUS.addListener(e -> {
         if (xaeroPresent) {
            invalidate();
         }
      });
   }

   public static void invalidate() {
      loaded = false;
      cachedLines = null;
   }

   @Nullable
   public static PartyFramesLayout.Rect topRight(CloverTexelFrame frame) {
      if (!loaded) {
         loaded = true;
         xaeroPresent = ModList.get().isLoaded("xaerominimap") || ModList.get().isLoaded("xaerominimapfair");
         if (xaeroPresent) {
            Path cfg = FMLPaths.CONFIGDIR.get().resolve("xaerominimap.txt");
            if (Files.isRegularFile(cfg)) {
               try {
                  cachedLines = Files.readAllLines(cfg, StandardCharsets.UTF_8);
               } catch (IOException var3) {
                  cachedLines = List.of();
               }
            } else {
               cachedLines = List.of();
            }
         }
      }

      return xaeroPresent && cachedLines != null && !cachedLines.isEmpty()
         ? parseXaeroConfig(cachedLines, frame.width(), frame.height(), frame.guiScale(), frame.t())
         : null;
   }

   @Nullable
   public static PartyFramesLayout.Rect parseXaeroConfig(List<String> lines, int windowW, int windowH, int guiScale, int texel) {
      if (!lines.isEmpty() && windowW > 0 && windowH > 0 && texel > 0) {
         boolean enabled = true;
         boolean foundPos = false;
         boolean fromRight = false;
         boolean fromBottom = false;
         int rawX = 0;
         int rawY = 0;
         int sizePx = 128;
         int infoBarPx = 22;

         for (String line : lines) {
            String s = line.trim();
            if (!s.isEmpty() && !s.startsWith("#")) {
               if (s.startsWith("minimap:")) {
                  if (s.equalsIgnoreCase("minimap:false")) {
                     enabled = false;
                  }
               } else if (s.startsWith("minimapSize:")) {
                  int parsed = parseInt(s.substring("minimapSize:".length()), -1);
                  if (parsed > 0) {
                     sizePx = parsed;
                  }
               } else if (s.startsWith("interface:gui.xaero_minimap:")) {
                  String[] parts = s.split(":");
                  if (parts.length >= 6) {
                     rawX = parseInt(parts[2], 0);
                     rawY = parseInt(parts[3], 0);
                     fromRight = Boolean.parseBoolean(parts[4]);
                     fromBottom = Boolean.parseBoolean(parts[5]);
                     foundPos = true;
                  }
               }
            }
         }

         if (enabled && foundPos && fromRight && !fromBottom) {
            int scale = Math.max(1, guiScale);
            int maxBox = Math.min(windowW / 2, windowH / 2);
            if (maxBox < 64) {
               return null;
            } else {
               int boxPx = Math.clamp((long)sizePx, 64, maxBox);
               int totalH = boxPx + infoBarPx * Math.min(scale, 2);
               int pxRight = windowW - Math.max(0, rawX);
               int pxLeft = Math.max(0, pxRight - boxPx);
               int pxTop = Math.max(0, rawY);
               return pxTop > windowH / 2
                  ? null
                  : new PartyFramesLayout.Rect(pxLeft / texel, pxTop / texel, Math.ceilDiv(boxPx, texel), Math.ceilDiv(totalH, texel));
            }
         } else {
            return null;
         }
      } else {
         return null;
      }
   }

   private static int parseInt(String raw, int fallback) {
      try {
         return Integer.parseInt(raw.trim());
      } catch (NumberFormatException var3) {
         return fallback;
      }
   }
}
