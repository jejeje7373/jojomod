package com.blockclover.client.ui.paint;

import com.blockclover.ceremony.GrimoirePoolRules;
import com.blockclover.client.ui.reveal.GrimoireRevealPaint;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import org.jspecify.annotations.Nullable;

public final class GrimoireChoicePaint {
   private static final String K = "blockclover.screen.stats.choice.";
   private static final int COLS = 6;
   private static final List<String> BOOKS = GrimoirePoolRules.pool().stream().map(GrimoirePoolRules.Entry::id).sorted().toList();

   private GrimoireChoicePaint() {
   }

   public static String focus(String cursor, @Nullable String hover) {
      return hover != null && hover.startsWith("choose.") ? hover.substring(7) : cursor;
   }

   public static String move(String current, int dx, int dy) {
      int i = Math.max(0, BOOKS.indexOf(current));
      if (dx != 0) {
         i = Math.floorMod(i + dx, BOOKS.size());
      } else if (dy < 0 && i >= 6) {
         i -= 6;
      } else if (dy > 0 && i < 6) {
         i = Math.min(i + 6, BOOKS.size() - 1);
      }

      return BOOKS.get(i);
   }

   public static List<StatSheetLayout.Region> paint(
      CloverTexelSurface s, StatSheetLayout.Lang lang, String cursor, @Nullable String hover, String equipped, List<String> stored
   ) {
      StatSheetPaint.Pal p = StatSheetLayout.pal();
      String focus = focus(cursor, hover);
      List<StatSheetLayout.Region> regions = new ArrayList<>();
      s.clearClip();
      Arrays.fill(s.data, -1207433724);
      int w = 756;
      int h = 410;
      int x = (s.w - w) / 2;
      int y = (s.h - h) / 2;
      StatSheetPaint.panel(s, x, y, w, h, p, "page", null, true, 67, 3, false);
      corners(s, x, y, w, h, 12);
      s.type(
         lang.tr("blockclover.screen.stats.choice.title"),
         x + 22,
         y + 17,
         CloverTexelSurface.Text.of("display").scale(2).colour(p.gold.hOrL()).tracking(2).shadow(p.ink)
      );
      s.type(lang.tr("blockclover.screen.stats.choice.hint"), x + 23, y + 43, CloverTexelSurface.Text.of("text").colour(p.textDim));
      s.type(
         lang.tr("blockclover.screen.stats.choice.world"),
         x + w - 22,
         y + 23,
         CloverTexelSurface.Text.of("micro").align(CloverTexelSurface.Align.RIGHT).tracking(1).colour(p.accent.l())
      );
      int cw = 112;
      int ch = 143;
      int gap = 8;

      for (int i = 0; i < BOOKS.size(); i++) {
         String id = BOOKS.get(i);
         int row = i / 6;
         int n = Math.min(6, BOOKS.size() - row * 6);
         int bx = x + (w - n * (cw + gap) + gap) / 2 + i % 6 * (cw + gap);
         int by = y + 65 + row * (ch + gap);
         int mx = bx + cw / 2;
         boolean worn = id.equals(equipped);
         boolean selected = id.equals(focus);
         String rarity = GrimoireBagData.rarity(id);
         CloverUiThemes.Tones tones = GrimoireBagData.tones(rarity);
         int fill = selected ? p.rowHover : (worn ? p.rowOn : p.band);
         StatSheetPaint.panel(
            s,
            bx,
            by,
            cw,
            ch,
            p,
            "page",
            StatSheetPaint.tones(p.page.d(), fill, CloverTexelSurface.shade(fill, 0.06)),
            false,
            81 + i,
            2,
            true,
            selected ? p.gold : (worn ? p.accent : tones)
         );
         if (selected) {
            corners(s, bx, by, cw, ch, 8);
         }

         String tag = worn
            ? lang.tr("blockclover.screen.stats.choice.equipped")
            : (stored.contains(id) ? lang.tr("blockclover.screen.stats.choice.stored") : "");
         s.type(tag, mx, by + 7, CloverTexelSurface.Text.of("micro").align(CloverTexelSurface.Align.CENTRE).tracking(1).colour(worn ? p.up : p.textDim));
         StatSheetPaint.dropShadow(s, mx - 24, by + 19, 48, 68, p, 2);
         GrimoireRevealPaint.bookCover(s, id, mx - 24, by + 19, 48, 68, p, tones);
         s.type(
            lang.tr("blockclover.screen.stats.choice.name." + id).toUpperCase(Locale.ROOT),
            mx,
            by + 96,
            CloverTexelSurface.Text.of("display").align(CloverTexelSurface.Align.CENTRE).tracking(1).colour(selected ? p.gold.hOrL() : p.bright).shadow(p.ink)
         );
         GrimoireRevealPaint.Book book = GrimoireRevealPaint.book(id, 0.0, List.of(), null);
         if (book != null) {
            s.type(book.magic(), mx, by + 110, CloverTexelSurface.Text.of("text").align(CloverTexelSurface.Align.CENTRE).colour(p.text));
         }

         s.type(
            lang.tr("blockclover.screen.grimoire.rarity." + rarity).toUpperCase(Locale.ROOT),
            mx,
            by + 127,
            CloverTexelSurface.Text.of("micro").tracking(1).align(CloverTexelSurface.Align.CENTRE).colour(tones.hOrL())
         );
         regions.add(new StatSheetLayout.Region("choose." + id, bx, by, cw, ch));
      }

      s.type(
         lang.tr("blockclover.screen.stats.choice." + (stored.contains(focus) ? "swap" : "keys")),
         x + 23,
         y + h - 31,
         CloverTexelSurface.Text.of("text").colour(p.textDim)
      );
      StatSheetPaint.button(
         s, x + w - 128, y + h - 40, 106, 24, p, "choice.back".equals(hover) ? "hover" : "idle", lang.tr("blockclover.screen.stats.choice.back"), "micro"
      );
      regions.add(new StatSheetLayout.Region("choice.back", x + w - 128, y + h - 40, 106, 24));
      return regions;
   }

   private static void corners(CloverTexelSurface s, int x, int y, int w, int h, int arm) {
      StatSheetPaint.Pal p = StatSheetLayout.pal();
      StatSheetPaint.cornerCap(s, x, y, "tl", p, arm);
      StatSheetPaint.cornerCap(s, x + w - 1, y, "tr", p, arm);
      StatSheetPaint.cornerCap(s, x, y + h - 1, "bl", p, arm);
      StatSheetPaint.cornerCap(s, x + w - 1, y + h - 1, "br", p, arm);
   }
}
