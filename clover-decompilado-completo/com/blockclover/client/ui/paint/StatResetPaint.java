package com.blockclover.client.ui.paint;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

public final class StatResetPaint {
   public static final String OPEN_CONTROL = "reset.open";
   public static final String CONFIRM_CONTROL = "reset.confirm";
   private static final int COLUMN = 186;
   private static final String[] MARK = new String[]{
      "...lllll...", "..lb...bl..", ".lb.....bl.", "hhhhh....bl", ".hhh.....bl", "..h......bd", ".........bd", ".b......bd.", "..bd...bd..", "...ddddd..."
   };

   private StatResetPaint() {
   }

   public static String words(String key, Object... args) {
      return sheetWords("reset." + key, args);
   }

   public static String sheetWords(String key, Object... args) {
      return Component.translatable("blockclover.screen.stats." + key, args).getString();
   }

   private static boolean lightButton(StatSheetPaint.Pal p) {
      int c = p.button.off();
      return (c >> 16 & 0xFF) * 3 + (c >> 8 & 0xFF) * 6 + (c & 0xFF) > 1280;
   }

   private static int mutedLabel(StatSheetPaint.Pal p) {
      return lightButton(p) ? CloverTexelSurface.mix(p.textDim, p.text, 0.3333333333333333) : p.textMute;
   }

   private static void disabledLabel(CloverTexelSurface s, String label, int x, int y, int width, int height, StatSheetPaint.Pal p) {
      String upper = label.toUpperCase(Locale.ROOT);
      int textWidth = CloverTexelSurface.measure(upper, "micro", 1, 1);
      int left = x + Math.round((width - textWidth) / 2.0F);
      s.type(
         upper,
         left,
         y + (height - CloverTexelSurface.capOf("micro", 1)) / 2,
         CloverTexelSurface.Text.of("micro").colour(mutedLabel(p)).tracking(1).shadow(lightButton(p) ? null : p.ink)
      );
   }

   public static StatSheetLayout.Region control(
      CloverTexelSurface s, StatSheetLayout.Region ledger, StatResetPaint.Gate gate, @Nullable String hover, StatSheetPaint.Pal p, String label
   ) {
      int x = ledger.x() + 1;
      int y = ledger.y() + ledger.h() + 5;
      int w = CloverTexelSurface.measure(label, "micro", 1, 1) + 16;
      StatSheetPaint.button(s, x, y, w, 15, p, !gate.enabled() ? "off" : ("reset.open".equals(hover) ? "hover" : "idle"), gate.enabled() ? label : "", "micro");
      if (!gate.enabled()) {
         disabledLabel(s, label, x, y, w, 15, p);
         s.sprite(
            x + w + 7,
            y + 3,
            CloverUiIcons.get("sheet", "lock"),
            Map.of(
               'o',
               p.textMute,
               'h',
               p.textDim,
               'l',
               p.textDim,
               'b',
               CloverTexelSurface.shade(p.textMute, -0.45),
               'd',
               CloverTexelSurface.shade(p.textMute, -0.6)
            )
         );
      }

      s.type(gate.reason(), x + w + (gate.enabled() ? 7 : 20), y + 4, CloverTexelSurface.Text.of("text").colour(gate.enabled() ? p.textDim : mutedLabel(p)));
      return new StatSheetLayout.Region("reset.open", x, y, w, 15);
   }

   public static List<StatSheetLayout.Region> modal(CloverTexelSurface s, StatResetPaint.Panel m, @Nullable String hover, StatSheetPaint.Pal p) {
      Arrays.fill(s.data, -1207433724);
      s.clearClip();
      ArrayList<StatSheetLayout.Region> regions = new ArrayList<>();
      StatResetPaint.Snapshot snap = m.snapshot();
      int noteHeight = 18 + (snap.repaired() ? 11 : 0) + (m.nextReset().isEmpty() ? 0 : 11);
      int w = 428;
      int h = 172 + noteHeight;
      int x = (840 - w) / 2;
      int y = (472 - h) / 2;
      int ix = x + 16;
      int iw = w - 32;
      boolean done = m.phase() == StatResetPaint.Phase.DONE;
      boolean waiting = m.phase() == StatResetPaint.Phase.WAITING;
      StatSheetPaint.dropShadow(s, x, y, w, h, p, 4);
      StatSheetPaint.panel(s, x, y, w, h, p, "page", null, false, 71, 3, false);
      StatSheetPaint.cornerCap(s, x, y, "tl", p, 12);
      StatSheetPaint.cornerCap(s, x + w - 1, y, "tr", p, 12);
      StatSheetPaint.cornerCap(s, x, y + h - 1, "bl", p, 12);
      StatSheetPaint.cornerCap(s, x + w - 1, y + h - 1, "br", p, 12);
      StatSheetPaint.medallion(s, ix + 15, y + 28, 13, p, p.medal);
      if (done && m.glow() < 6) {
         StatSheetPaint.glowRing(s, ix + 15, y + 28, 13, p, m.glow() / 6.0, p.gold);
      }

      s.sprite(ix + 10, y + 23, MARK, Map.of('h', p.gold.hOrL(), 'l', done ? p.gold.hOrL() : p.gold.l(), 'b', done ? p.gold.l() : p.gold.b(), 'd', p.gold.d()));
      s.type(words(done ? "done_title" : "title"), ix + 38, y + 16, CloverTexelSurface.Text.of("display").colour(p.hi).tracking(2).shadow(p.textShadow));
      s.type(
         words(done ? "done_sub" : "sub", done ? m.unspent() : snap.earned()),
         ix + 38,
         y + 30,
         CloverTexelSurface.Text.of("micro").colour(done ? p.up : p.textMute).tracking(1)
      );
      int x2 = ix + 186 + 24;
      column(s, ix, y, words("head.trained"), snap.trained(), done, p);
      column(s, x2, y, words(done ? "head.changed" : "head.changes"), snap.resources(), done, p);
      int ny = y + 112;
      StatSheetPaint.band(s, ix - 2, ny, iw + 4, noteHeight, p, true);
      int tagWidth = CloverTexelSurface.measure(words("kept_tag"), "micro", 1, 1);
      if (snap.repaired()) {
         tagWidth = Math.max(tagWidth, CloverTexelSurface.measure(words("fixed_tag"), "micro", 1, 1));
      }

      if (!m.nextReset().isEmpty()) {
         tagWidth = Math.max(tagWidth, CloverTexelSurface.measure(words("next_tag"), "micro", 1, 1));
      }

      note(s, ix, ny, iw, tagWidth, words("kept_tag"), words("kept", sheetWords(snap.ranked() ? "common.rank_word" : "common.class_word")), p.up, p);
      if (snap.repaired()) {
         String repair = snap.excess() > 0L ? words("fixed", snap.excess()) : words("repair_invalid");
         note(s, ix, ny + 11, iw, tagWidth, words("fixed_tag"), repair, p.down, p);
      }

      if (!m.nextReset().isEmpty()) {
         note(s, ix, ny + (snap.repaired() ? 22 : 11), iw, tagWidth, words("next_tag"), m.nextReset(), p.up, p);
      }

      int by = ny + noteHeight + 8;
      int bh = 24;
      int cw = Math.round((iw - 8) * 2.0F / 3.0F);
      if (done) {
         StatSheetPaint.button(s, ix, by, iw, bh, p, "reset.done".equals(hover) ? "primaryHover" : "primary", words("done"), "micro");
         regions.add(new StatSheetLayout.Region("reset.done", ix, by, iw, bh));
      } else {
         boolean off = waiting || !m.blocked().isEmpty();
         StatSheetPaint.button(s, ix, by, cw, bh, p, off ? "off" : ("reset.confirm".equals(hover) ? "hover" : "on"), "", "micro");
         if (off) {
            disabledLabel(s, waiting ? words("waiting") : m.blocked(), ix, by, cw, bh, p);
         } else {
            s.hline(ix + 2, by, cw - 4, p.gold.l());
            s.hline(ix + 2, by + bh - 1, cw - 4, p.gold.d());
            s.vline(ix, by + 2, bh - 4, p.gold.l());
            s.vline(ix + cw - 1, by + 2, bh - 4, p.gold.d());
            if (m.fill() > 0) {
               int fill = Math.round((cw - 4) * m.fill() / 64.0F);
               s.rect(ix + 2, by + 2, fill, bh - 4, p.gold.d());
               s.rect(ix + 2, by + bh - 5, fill, 3, p.gold.b());
            }

            s.type(
               words("hold"),
               ix + cw / 2,
               by + (bh - CloverTexelSurface.capOf("micro", 1)) / 2,
               CloverTexelSurface.Text.of("micro")
                  .tracking(1)
                  .align(CloverTexelSurface.Align.CENTRE)
                  .colour(p.button.ink() == null ? p.hi : p.button.ink())
                  .shadow(p.ink)
            );
            regions.add(new StatSheetLayout.Region("reset.confirm", ix, by, cw, bh));
         }

         int kx = ix + cw + 8;
         int kw = iw - cw - 8;
         StatSheetPaint.button(
            s, kx, by, kw, bh, p, waiting ? "off" : ("reset.cancel".equals(hover) ? "hover" : "idle"), waiting ? "" : words("cancel"), "micro"
         );
         if (waiting) {
            disabledLabel(s, words("cancel"), kx, by, kw, bh, p);
         } else {
            regions.add(new StatSheetLayout.Region("reset.cancel", kx, by, kw, bh));
         }
      }

      int fy = by + bh + 10;
      int hx = ix;
      if (done || !waiting && m.blocked().isEmpty()) {
         hx = key(s, ix, fy, words("enter"), words(done ? "done" : "hold"), p);
      }

      if (!waiting && !done) {
         key(s, hx, fy, words("escape"), words("cancel"), p);
      }

      s.type(
         words("earned", snap.level(), snap.earned()),
         ix + iw,
         fy,
         CloverTexelSurface.Text.of("micro").colour(p.head).tracking(1).align(CloverTexelSurface.Align.RIGHT)
      );
      return List.copyOf(regions);
   }

   private static int key(CloverTexelSurface s, int x, int y, String key, String label, StatSheetPaint.Pal p) {
      x += StatSheetPaint.keycap(s, x, y - 2, key, p) + 4;
      return x + s.type(label, x, y, CloverTexelSurface.Text.of("micro").colour(p.textMute).tracking(1)) + 10;
   }

   private static void note(CloverTexelSurface s, int x, int y, int w, int tw, String tag, String label, int colour, StatSheetPaint.Pal p) {
      s.type(tag, x + 6, y + 6, CloverTexelSurface.Text.of("micro").tracking(1).colour(colour));
      s.type(label, x + 6 + tw + 8, y + 5, CloverTexelSurface.Text.of("text").colour(p.text).maxWidth(w - tw - 20));
   }

   private static void column(CloverTexelSurface s, int x, int y, String title, List<StatResetPaint.Value> rows, boolean done, StatSheetPaint.Pal p) {
      s.type(title, x, y + 50, CloverTexelSurface.Text.of("text").colour(p.bright).tracking(2).shadow(p.ink));
      s.type(
         done ? words("head.before_now") : sheetWords("status.now_after"),
         x + 186 - 4,
         y + 52,
         CloverTexelSurface.Text.of("micro").colour(p.textMute).tracking(1).align(CloverTexelSurface.Align.RIGHT)
      );

      for (int i = 0; i < rows.size(); i++) {
         StatResetPaint.Value r = rows.get(i);
         int yy = y + 65 + i * 15;
         int rx = x + 186 - 4;
         if (i % 2 == 0) {
            StatSheetPaint.band(s, x - 3, yy - 3, 192, 13, p, false);
         }

         if (r.icon() != null) {
            StatSheetPaint.iconAt(s, r.icon(), x, yy - 1, p.gold, p, false);
         } else {
            StatSheetPaint.diamond(s, x + 2, yy + 1, p, true);
         }

         s.type(r.label(), x + 13, yy, CloverTexelSurface.Text.of("text").colour(p.textDim));
         int colour = r.after() > r.before() ? p.up : (r.after() < r.before() ? p.down : p.text);
         rx -= s.type(
               StatSheetLayout.fmtInt(r.after()),
               rx,
               yy,
               CloverTexelSurface.Text.of("text").colour(colour).align(CloverTexelSurface.Align.RIGHT).shadow(p.textShadow)
            )
            + 3;
         if (r.before() != r.after()) {
            s.type(">", rx, yy, CloverTexelSurface.Text.of("text").colour(colour).align(CloverTexelSurface.Align.RIGHT));
            s.type(StatSheetLayout.fmtInt(r.before()), rx - 7, yy, CloverTexelSurface.Text.of("text").colour(p.textMute).align(CloverTexelSurface.Align.RIGHT));
         }
      }
   }

   public record Gate(boolean enabled, String reason) {
   }

   public record Panel(StatResetPaint.Phase phase, StatResetPaint.Snapshot snapshot, int fill, int glow, String blocked, int unspent, String nextReset) {
   }

   public static enum Phase {
      ASK,
      WAITING,
      DONE;
   }

   public record Snapshot(
      List<StatResetPaint.Value> trained, List<StatResetPaint.Value> resources, int level, int earned, long excess, boolean repaired, boolean ranked
   ) {
   }

   public record Value(String label, long before, long after, @Nullable String icon) {
   }
}
