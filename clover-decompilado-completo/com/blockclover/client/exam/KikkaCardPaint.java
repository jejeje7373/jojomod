package com.blockclover.client.exam;

import com.blockclover.appearance.CloverPng;
import com.blockclover.client.ui.paint.CloverTexelSurface;
import com.blockclover.client.ui.paint.CloverUiThemes;
import com.blockclover.client.ui.paint.StatSheetPaint;
import com.google.gson.Gson;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

final class KikkaCardPaint {
   static final List<KikkaCardPaint.Cue> CUES;
   private static final int[] CLOTH;
   private static final int CLOTH_WIDTH;
   private static final StatSheetPaint.Pal P = new StatSheetPaint.Pal(CloverUiThemes.grimoire());
   private static final CloverTexelSurface.Text NAME = CloverTexelSurface.Text.of("display").tracking(1).colour(P.bright).shadow(P.ink);
   private static final CloverTexelSurface.Text SQUAD = CloverTexelSurface.Text.of("text").tracking(1).colour(P.head).shadow(P.ink);

   private KikkaCardPaint() {
   }

   static CloverTexelSurface paint(KikkaCardPaint.Cue cue, String name, String squad, boolean compact, int maxWidth) {
      int flag = compact ? 16 : 32;
      int flagHeight = flag * 3 / 2;
      int textX = 4 + flag + (compact ? 4 : 7);
      int end = compact ? 14 : 17;
      List<String> names = new ArrayList<>();
      String line = "";

      for (String word : name.split(" ")) {
         String next = line.isEmpty() ? word : line + " " + word;
         if (!line.isEmpty() && width(next, "display") > maxWidth - textX - end) {
            names.add(line);
            line = word;
         } else {
            line = next;
         }
      }

      names.add(line);
      int squadWidth = width(squad, "text");
      int textWidth = squadWidth;

      for (String part : names) {
         textWidth = Math.max(textWidth, width(part, "display"));
      }

      int w = textX + textWidth + end;
      int bodyH = (compact ? 26 : 30) + (names.size() - 1) * 12;
      int h = Math.max(flagHeight + 6, bodyH + 6);
      int top = Math.max(2, (h - bodyH) / 2 - 2);
      int lastX = w - 4;
      int startX = 4 + flag / 2;
      CloverTexelSurface surface = new CloverTexelSurface(w, h);
      int sourceX = cue.standard() * 32;
      int dye = CloverTexelSurface.mix(CLOTH[2 * CLOTH_WIDTH + sourceX + 8], cue.tint(), 0.68);
      CloverUiThemes.Tones enamel = new CloverUiThemes.Tones(CloverTexelSurface.mix(dye, P.ink, 0.24), dye, CloverTexelSurface.mix(dye, P.bright, 0.045), null);
      StatSheetPaint.field(surface, startX, top, lastX - startX + 1, bodyH, enamel, "leather", 43);

      for (int y = 0; y < bodyH; y++) {
         int rimX = lastX - (int)(Math.abs(y - (bodyH - 1) / 2.0) * 0.55);

         for (int x = rimX + 1; x <= lastX; x++) {
            surface.data[(top + y) * w + x] = 0;
         }

         surface.px(rimX, top + y, P.ink);
         surface.px(rimX - 1, top + y, y < bodyH / 2 ? P.gold.l() : P.gold.d());
         if (y == 0 || y == bodyH - 1) {
            surface.hline(startX, top + y, rimX - startX + 1, P.ink);
         }

         if (y == 1 || y == bodyH - 2) {
            surface.hline(startX, top + y, rimX - startX, y == 1 ? P.gold.l() : P.gold.d());
         }

         if (y == 3 || y == bodyH - 4) {
            surface.hline(startX, top + y, rimX - startX - 2, P.goldDim.d());
         }
      }

      StatSheetPaint.diamond(surface, lastX - 1, top + bodyH / 2 - 2, P, true);
      int squadY = top + (compact ? 4 : 6);
      surface.type(squad, textX, squadY, SQUAD);
      int afterSquad = textX + squadWidth + 5;
      int ruleLength = lastX - 10 - afterSquad;
      if (ruleLength > 5) {
         surface.hline(afterSquad, squadY + 3, ruleLength, P.goldDim.b());
         surface.px(afterSquad - 1, squadY + 3, P.gold.b());
      }

      for (int i = 0; i < names.size(); i++) {
         surface.type(names.get(i), textX, squadY + 10 + i * 12, NAME);
      }

      int flagY = Math.max(3, (h - flagHeight) / 2);
      int step = 32 / flag;

      for (int y = 0; y < flagHeight; y++) {
         for (int x = 0; x < flag; x++) {
            int colour = CLOTH[y * step * CLOTH_WIDTH + sourceX + x * step];
            if (colour >>> 24 != 0) {
               surface.px(4 + x, flagY + y, colour);
            }
         }
      }

      int rodY = flagY - 1;
      surface.rect(1, rodY - 1, flag + 6, 3, P.ink);
      surface.hline(2, rodY - 1, flag + 4, P.gold.l());
      surface.hline(2, rodY, flag + 4, P.gold.b());

      for (int xx : new int[]{1, flag + 6}) {
         surface.vline(xx, rodY - 2, 4, P.gold.d());
         surface.px(xx, rodY - 2, P.gold.hOrL());
      }

      return surface;
   }

   private static int width(String text, String face) {
      return CloverTexelSurface.measure(text, face, 1, 1);
   }

   static {
      try {
         try (
            InputStreamReader reader = new InputStreamReader(
               Objects.requireNonNull(KikkaCardPaint.class.getResourceAsStream("/assets/blockclover/kikka/presentation.json")), StandardCharsets.UTF_8
            );
            InputStream stream = Objects.requireNonNull(KikkaCardPaint.class.getResourceAsStream("/assets/blockclover/textures/gui/kikka/standards.png"));
         ) {
            CUES = List.of((KikkaCardPaint.Cue[])new Gson().fromJson(reader, KikkaCardPaint.Cue[].class));
            CloverPng.Image atlas = CloverPng.decode(stream.readAllBytes());
            CLOTH_WIDTH = atlas.width();
            CLOTH = atlas.argb();
         }
      } catch (IOException var8) {
         throw new ExceptionInInitializerError(var8);
      }
   }

   record Cue(String id, double start, double end, String speaker, int standard, int tint) {
      boolean card() {
         return this.speaker == null;
      }
   }
}
