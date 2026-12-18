package com.blockclover.client.ui.hud;

import com.blockclover.BlockClover;
import com.blockclover.appearance.CloverPng;
import com.blockclover.client.ui.paint.CloverTexelSurface;
import com.blockclover.stats.StatusLabelRules;
import java.io.IOException;
import java.io.InputStream;
import org.jspecify.annotations.Nullable;

final class TabListLabelArt {
   private static final String LABELS_PATH = "/assets/blockclover/textures/font/status_labels.png";
   private static final String EMBLEMS_PATH = "/assets/blockclover/textures/font/status_emblems.png";
   private static volatile boolean loaded;
   @Nullable
   private static volatile CloverPng.Image labelsAtlas;
   @Nullable
   private static volatile CloverPng.Image emblemsAtlas;

   private TabListLabelArt() {
   }

   private static void ensureLoaded() {
      if (!loaded) {
         synchronized (TabListLabelArt.class) {
            if (!loaded) {
               labelsAtlas = decode("/assets/blockclover/textures/font/status_labels.png");
               emblemsAtlas = decode("/assets/blockclover/textures/font/status_emblems.png");
               loaded = true;
            }
         }
      }
   }

   @Nullable
   private static CloverPng.Image decode(String resource) {
      try (InputStream in = TabListLabelArt.class.getResourceAsStream(resource)) {
         return in != null ? CloverPng.decode(in.readAllBytes()) : null;
      } catch (RuntimeException | IOException var6) {
         BlockClover.LOGGER.warn("Tab list art: cannot decode {}", resource, var6);
         return null;
      }
   }

   static int stamp(CloverTexelSurface s, String id, int x, int y, boolean emblemOnly) {
      ensureLoaded();
      if (emblemOnly) {
         int w = StatusLabelRules.emblemWidth(id);
         int row = StatusLabelRules.emblemRow(id);
         if (w > 0 && row >= 0) {
            blitRow(s, emblemsAtlas, row, w, x, y);
            return w;
         } else {
            return 0;
         }
      } else {
         int w = StatusLabelRules.width(id);
         int row = StatusLabelRules.atlasRow(id);
         if (w > 0 && row >= 0) {
            blitRow(s, labelsAtlas, row, w, x, y);
            return w;
         } else {
            return 0;
         }
      }
   }

   private static void blitRow(CloverTexelSurface s, @Nullable CloverPng.Image atlas, int row, int w, int x, int y) {
      if (atlas != null) {
         int h = 9;
         int y0 = row * h;
         int maxW = Math.min(w, atlas.width());
         int maxH = Math.min(h, atlas.height() - y0);

         for (int j = 0; j < maxH; j++) {
            int rowOff = (y0 + j) * atlas.width();

            for (int i = 0; i < maxW; i++) {
               int argb = atlas.argb()[rowOff + i];
               if (argb >>> 24 >= 128) {
                  s.px(x + i, y + j, argb & 16777215);
               }
            }
         }
      }
   }
}
