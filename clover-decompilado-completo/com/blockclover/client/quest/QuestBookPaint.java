package com.blockclover.client.quest;

import com.blockclover.client.ui.paint.CloverTexelSurface;
import com.blockclover.client.ui.paint.StatSheetLayout;
import com.blockclover.client.ui.paint.StatSheetPaint;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

final class QuestBookPaint {
   static final int W = 840;
   static final int H = 472;
   private static final int[] LEFT = new int[]{14, 14, 286, 444};
   private static final int[] RIGHT = new int[]{310, 14, 516, 444};
   private static final int FOOTER_Y = 424;
   static final String[] TABS = new String[]{"main", "side", "hidden"};
   private static final int ROWS_Y = 72;
   private static final int ROW_H = 26;
   static final int ROWS = 11;
   private static CloverTexelSurface base;
   static final int REST_W = 264;
   static final int REST_H = 66;
   static final int MONTH_W = 524;
   static final int MONTH_H = 304;

   private QuestBookPaint() {
   }

   private static boolean inPage(int x, int y, int inset) {
      for (int[] r : new int[][]{LEFT, RIGHT}) {
         if (x >= r[0] - inset && x < r[0] + r[2] + inset && y >= r[1] - inset && y < r[1] + r[3] + inset) {
            return true;
         }
      }

      return false;
   }

   private static synchronized CloverTexelSurface base() {
      if (base != null) {
         return base;
      } else {
         CloverTexelSurface s = new CloverTexelSurface(840, 472);
         StatSheetPaint.field(s, 0, 0, 840, 472, QuestPaint.P.cover, "cover", 5);
         StatSheetPaint.rim(s, 0, 0, 840, 472, QuestPaint.P, 4, QuestPaint.P.gold, false);
         StatSheetPaint.tooling(s, 6, 6, 828, 460, QuestPaint.P.cover, 3);
         StatSheetPaint.tooling(s, 9, 9, 822, 454, QuestPaint.P.cover, 2);

         for (int[] r : new int[][]{LEFT, RIGHT}) {
            boolean left = r == LEFT;
            int[] inner = StatSheetPaint.panel(s, r[0], r[1], r[2], r[3], QuestPaint.P, "page", null, true, left ? 13 : 17, 3, false);
            int deep = left ? 6 : 4;

            for (int d = 0; d < deep; d++) {
               int gx = left ? inner[0] + inner[2] - 1 - d : inner[0] + d;

               for (int j = inner[1] + 1; j < inner[1] + inner[3] - 1; j++) {
                  if (CloverTexelSurface.hash01(gx, j, 47) < 0.7 * (1.0 - (double)d / deep)) {
                     s.px(gx, j, QuestPaint.P.shadow);
                  }
               }
            }

            corners(s, r[0], r[1], r[2], r[3], 12);
            StatSheetPaint.cross(s, r[0] + (r[2] >> 1), 7, QuestPaint.P, 2, 4, 2, 0, null);
         }

         int sx = LEFT[0] + LEFT[2];
         int sw = RIGHT[0] - sx;

         for (int jx = LEFT[1] + 2; jx < LEFT[1] + LEFT[3] - 2; jx++) {
            for (int i = 0; i < sw; i++) {
               s.px(sx + i, jx, i != 0 && i != sw - 1 ? CloverTexelSurface.shade(QuestPaint.P.cover.d(), -0.3) : QuestPaint.P.ink);
            }

            if (jx % 6 < 2) {
               s.px(sx + (sw >> 1), jx, jx % 12 >= 6 ? QuestPaint.P.leaf.b() : QuestPaint.P.gold.d());
            }
         }

         StatSheetPaint.cross(s, sx + (sw >> 1), 236, QuestPaint.P, 6, 9, 4, 1, QuestPaint.P.leaf);
         StatSheetPaint.Mask mask = (x, y) -> !inPage(x, y, 4) && Math.min(x, 839 - x) + Math.min(y, 471 - y) > 26;
         StatSheetPaint.vine(s, StatSheetPaint.vinePath(16, 464, 1, 0, 236, 2.0, 52.0, 0.6), QuestPaint.P, 3, 11, 30, new int[]{96, 188}, mask);
         StatSheetPaint.vine(s, StatSheetPaint.vinePath(7, 454, 0, -1, 168, 2.0, 46.0, 2.1), QuestPaint.P, 6, 11, 30, new int[]{84}, mask);
         StatSheetPaint.vine(s, StatSheetPaint.vinePath(823, 7, -1, 0, 204, 2.0, 50.0, 3.4), QuestPaint.P, 9, 11, 30, new int[]{120}, mask);
         StatSheetPaint.vine(s, StatSheetPaint.vinePath(832, 18, 0, 1, 132, 2.0, 44.0, 1.2), QuestPaint.P, 12, 11, 30, new int[0], mask);
         StatSheetPaint.vine(s, StatSheetPaint.vinePath(16, 7, 1, 0, 118, 2.0, 48.0, 4.0), QuestPaint.P, 18, 11, 30, new int[]{64}, mask);
         StatSheetPaint.vine(s, StatSheetPaint.vinePath(823, 464, -1, 0, 128, 2.0, 50.0, 1.9), QuestPaint.P, 24, 11, 30, new int[]{72}, mask);
         corners(s, 0, 0, 840, 472, 22);
         QuestPaint.hair(s, RIGHT[0] + 8, 424, RIGHT[2] - 16, QuestPaint.P.gold.d(), 9);
         base = s;
         return s;
      }
   }

   private static void corners(CloverTexelSurface s, int x, int y, int w, int h, int arm) {
      StatSheetPaint.cornerCap(s, x, y, "tl", QuestPaint.P, arm);
      StatSheetPaint.cornerCap(s, x + w - 1, y, "tr", QuestPaint.P, arm);
      StatSheetPaint.cornerCap(s, x, y + h - 1, "bl", QuestPaint.P, arm);
      StatSheetPaint.cornerCap(s, x + w - 1, y + h - 1, "br", QuestPaint.P, arm);
   }

   static List<String> restLines(String text) {
      return text.isEmpty() ? List.of() : StatSheetPaint.wrapWords(text, "text", LEFT[2] - 24, null);
   }

   static int visibleRows(List<String> restLines) {
      return Math.max(1, 11 - Math.ceilDiv(restLines.size() * 11 + (restLines.isEmpty() ? 0 : 4), 26));
   }

   static List<StatSheetLayout.Region> journal(CloverTexelSurface s, QuestBookPaint.Journal m, StatSheetLayout.Lang L) {
      System.arraycopy(base().data, 0, s.data, 0, s.data.length);
      List<StatSheetLayout.Region> regions = new ArrayList<>();
      int lx = LEFT[0] + 8;
      int lw = LEFT[2] - 16;
      StatSheetPaint.plate(s, LEFT[0] + LEFT[2] / 2, 26, L.tr("journal.title"), QuestPaint.P, 150);
      int tw = 84;
      int tx = LEFT[0] + (LEFT[2] - 3 * tw - 8) / 2;
      s.hline(lx, 64, lw, QuestPaint.P.gold.d());
      s.hline(lx, 65, lw, QuestPaint.P.ink);

      for (int i = 0; i < TABS.length; i++) {
         String id = "tab." + TABS[i];
         int x = tx + i * (tw + 4);
         String state = TABS[i].equals(m.tab()) ? "on" : (id.equals(m.hover()) ? "hover" : "idle");
         StatSheetPaint.tab(s, x, 51, tw, 13, QuestPaint.P, state, L.tr("journal.tab." + TABS[i]));
         regions.add(new StatSheetLayout.Region(id, x, 51, tw, 14));
      }

      List<QuestBookPaint.Row> rows = m.rows();
      int visible = visibleRows(m.restLines());
      int rowsY = 72 + (11 - visible) * 26;

      for (int i = 0; i < m.restLines().size(); i++) {
         s.type(m.restLines().get(i), lx + 4, 72 + i * 11, QuestPaint.text(QuestPaint.P.head));
      }

      if (rows.isEmpty()) {
         s.type(
            L.tr(m.tab().equals("hidden") ? "journal.none_hidden" : "journal.none"),
            LEFT[0] + LEFT[2] / 2,
            rowsY + 30,
            QuestPaint.text(QuestPaint.P.textMute).align(CloverTexelSurface.Align.CENTRE)
         );
      }

      for (int k = 0; k < visible && m.scroll() + k < rows.size(); k++) {
         int index = m.scroll() + k;
         QuestBookPaint.Row row = rows.get(index);
         String id = "row." + index;
         int y = rowsY + k * 26;
         if (index == m.selected()) {
            StatSheetPaint.band(s, lx, y, lw, 24, QuestPaint.P, true);
         } else if (id.equals(m.hover())) {
            s.rect(lx, y, lw, 24, QuestPaint.P.rowHover);
         }

         boolean open = row.status().equals("active");
         StatSheetPaint.diamond(s, lx + 6, y + 9, QuestPaint.P, row.tracked());
         int sw = s.type(
            row.state(),
            lx + lw - 7,
            y + 5,
            QuestPaint.micro(open ? QuestPaint.P.head : (row.status().equals("done") ? QuestPaint.P.up : QuestPaint.P.down))
               .align(CloverTexelSurface.Align.RIGHT)
         );
         s.type(
            row.title(),
            lx + 17,
            y + 4,
            QuestPaint.text(open ? (index == m.selected() ? QuestPaint.P.hi : QuestPaint.P.text) : QuestPaint.P.textMute).maxWidth(lw - 30 - sw)
         );
         s.type(row.sub(), lx + 17, y + 15, QuestPaint.micro(QuestPaint.P.textMute).maxWidth(lw - 26));
         regions.add(new StatSheetLayout.Region(id, lx, y, lw, 24));
      }

      if (rows.size() > visible) {
         int track = visible * 26 - 4;
         int knob = Math.max(12, track * visible / rows.size());
         int at = (track - knob) * m.scroll() / Math.max(1, rows.size() - visible);
         s.vline(LEFT[0] + LEFT[2] - 6, rowsY, track, QuestPaint.P.track);
         s.vline(LEFT[0] + LEFT[2] - 6, rowsY + at, knob, QuestPaint.P.gold.b());
      }

      int cy = 366;
      StatSheetPaint.rule(s, lx, cy, lw, L.tr("journal.calendar"), QuestPaint.P, m.day(), QuestPaint.P.hi);
      s.type(m.month(), lx + 2, cy + 13, CloverTexelSurface.Text.of("display").colour(QuestPaint.P.hi).shadow(QuestPaint.P.ink));

      for (int i = 0; i < m.months(); i++) {
         int x = lx + lw - 6 - (m.months() - i) * 11;
         StatSheetPaint.diamond(s, x, cy + 15, QuestPaint.P, i <= m.monthIndex());
         if (i == m.monthIndex()) {
            s.hline(x, cy + 22, 5, QuestPaint.P.gold.l());
         }
      }

      String[] periods = new String[]{"morning", "afternoon", "evening", "night"};
      int cell = lw / 4;

      for (int ix = 0; ix < 4; ix++) {
         boolean on = ix == m.period();
         StatSheetPaint.button(s, lx + ix * cell, cy + 31, cell - 2, 13, QuestPaint.P, on ? "on" : "off", L.tr("journal.period." + periods[ix]), "micro");
      }

      s.type(L.tr("journal.story_hours"), lx + 2, cy + 49, QuestPaint.micro(QuestPaint.P.textMute).maxWidth(lw - 4));
      if (!m.items().isEmpty()) {
         s.type(L.tr("journal.items", m.items()), lx + 2, cy + 59, QuestPaint.micro(QuestPaint.P.textMute).maxWidth(lw - 4));
      }

      int rx = RIGHT[0] + 16;
      int rw = RIGHT[2] - 32;
      QuestBookPaint.Detail d = m.detail();
      if (d == null) {
         s.type(L.tr("journal.pick"), RIGHT[0] + RIGHT[2] / 2, 220, QuestPaint.text(QuestPaint.P.textMute).align(CloverTexelSurface.Align.CENTRE));
      } else {
         int scale = CloverTexelSurface.measure(d.title(), "display", null, 2) <= rw ? 2 : 1;
         int y = 32;
         s.type(d.title(), rx, y, CloverTexelSurface.Text.of("display").colour(QuestPaint.P.hi).scale(scale).shadow(QuestPaint.P.ink).maxWidth(rw));
         y += 9 * scale + 7;
         s.type(d.sub(), rx, y, QuestPaint.micro(QuestPaint.P.head).maxWidth(rw));
         y += 16;
         StatSheetPaint.rule(s, rx, y, rw, d.summaryHeading(), QuestPaint.P, null, null);
         y += 13;

         for (String line : StatSheetPaint.wrapWords(d.summary(), "text", rw - 12, null)) {
            s.type(line, rx + 10, y, QuestPaint.text(QuestPaint.P.text));
            y += 11;
         }

         y += 9;
         if (!d.steps().isEmpty()) {
            StatSheetPaint.rule(
               s, rx, y, rw, L.tr("journal.steps"), QuestPaint.P, d.stepPages() > 1 ? d.stepPage() + 1 + " / " + d.stepPages() : null, QuestPaint.P.head
            );
            if (d.stepPages() > 1) {
               for (int ix = 0; ix < 2; ix++) {
                  int x = rx + rw - 80 + ix * 19;
                  boolean enabled = ix == 0 ? d.stepPage() > 0 : d.stepPage() + 1 < d.stepPages();
                  StatSheetPaint.button(s, x, y - 3, 16, 11, QuestPaint.P, enabled ? "idle" : "off", ix == 0 ? "<" : ">", "micro");
                  if (enabled) {
                     regions.add(new StatSheetLayout.Region(ix == 0 ? "older_steps" : "newer_steps", x, y - 3, 16, 11));
                  }
               }
            }

            y += 13;
         }

         for (QuestBookPaint.Step step : d.steps()) {
            s.sprite(rx + 1, y + 1, step.state().glyph, step.state().palette);
            int cw = 0;
            if (step.of() > 1) {
               cw = s.type(step.count() + "/" + step.of(), rx + rw, y, QuestPaint.text(step.state().ink).align(CloverTexelSurface.Align.RIGHT)) + 8;
            }

            List<String> lines = step.instruction().lines(rw - 14 - cw);
            y = step.instruction().draw(s, rx + 12, y, lines, 11, step.state().ink);
            if (step.of() > 1 && step.state() == QuestBookPaint.StepState.CURRENT) {
               QuestPaint.meter(s, rx + 12, y, 160, Math.min(1.0, (double)step.count() / step.of()));
               y += 8;
            }

            y += 3;
         }

         if (!d.hint().isEmpty()) {
            y += 6;
            StatSheetPaint.rule(s, rx, y, rw, L.tr("journal.where"), QuestPaint.P, null, null);
            y += 13;

            for (String line : StatSheetPaint.wrapWords(d.hint(), "text", rw - 12, null)) {
               s.type(line, rx + 10, y, QuestPaint.text(QuestPaint.P.textDim));
               y += 11;
            }
         }

         if (!d.rewards().isEmpty()) {
            y += 6;
            StatSheetPaint.rule(s, rx, y, rw, L.tr("journal.rewards"), QuestPaint.P, null, null);
            y += 13;

            for (String line : StatSheetPaint.wrapWords(d.rewards(), "text", rw - 12, null)) {
               s.type(line, rx + 10, y, QuestPaint.text(QuestPaint.P.gold.hOrL()));
               y += 11;
            }
         }

         if (!d.button().isEmpty()) {
            boolean track = d.button().equals("track");
            boolean hover = "track".equals(m.hover());
            StatSheetPaint.button(
               s,
               rx,
               433,
               96,
               16,
               QuestPaint.P,
               track ? (hover ? "primaryHover" : "primary") : (hover ? "hover" : "idle"),
               L.tr("journal." + d.button()),
               "micro"
            );
            regions.add(new StatSheetLayout.Region("track", rx, 433, 96, 16));
         }

         if (d.abandon()) {
            StatSheetPaint.button(s, rx, 406, 96, 14, QuestPaint.P, "abandon".equals(m.hover()) ? "hover" : "idle", L.tr("journal.abandon"), "micro");
            regions.add(new StatSheetLayout.Region("abandon", rx, 406, 96, 14));
         }
      }

      int right = QuestPaint.hint(s, rx + rw, 436, m.key(), L.tr("journal.close"));
      right = QuestPaint.hint(s, right, 436, "TAB", L.tr("journal.page"));
      if (d != null && !d.button().isEmpty()) {
         QuestPaint.hint(s, right, 436, "ENTER", L.tr("journal." + d.button()));
      }

      return regions;
   }

   @Nullable
   static String hit(List<StatSheetLayout.Region> regions, int x, int y) {
      for (StatSheetLayout.Region r : regions) {
         if (x >= r.x() && y >= r.y() && x < r.x() + r.w() && y < r.y() + r.h()) {
            return r.id();
         }
      }

      return null;
   }

   static void rest(CloverTexelSurface s, String title, String line) {
      QuestPaint.clear(s);
      int w = 260;
      int h = 62;
      int cx = w / 2;
      StatSheetPaint.dropShadow(s, 0, 0, w, h, QuestPaint.P, 4);
      StatSheetPaint.field(s, 0, 0, w, h, QuestPaint.P.cover, "cover", 91);
      StatSheetPaint.rim(s, 0, 0, w, h, QuestPaint.P, 4, QuestPaint.P.gold, false);
      StatSheetPaint.panel(s, 8, 8, w - 16, h - 16, QuestPaint.P, "page", null, true, 93, 3, false);
      s.type(
         title, cx, 17, CloverTexelSurface.Text.of("display").colour(QuestPaint.P.gold.hOrL()).shadow(QuestPaint.P.ink).align(CloverTexelSurface.Align.CENTRE)
      );
      QuestPaint.hair(s, 40, 32, w - 80, QuestPaint.P.gold.d(), 11);
      s.type(line, cx, 38, QuestPaint.text(QuestPaint.P.text).align(CloverTexelSurface.Align.CENTRE));
   }

   static void month(CloverTexelSurface s, QuestBookPaint.Month m, StatSheetLayout.Lang L) {
      QuestPaint.clear(s);
      int w = 520;
      int h = 300;
      int cx = w / 2;
      StatSheetPaint.dropShadow(s, 0, 0, w, h, QuestPaint.P, 4);
      StatSheetPaint.field(s, 0, 0, w, h, QuestPaint.P.cover, "cover", 91);
      StatSheetPaint.rim(s, 0, 0, w, h, QuestPaint.P, 4, QuestPaint.P.gold, false);
      StatSheetPaint.tooling(s, 6, 6, w - 12, h - 12, QuestPaint.P.cover, 3);
      StatSheetPaint.tooling(s, 9, 9, w - 18, h - 18, QuestPaint.P.cover, 2);
      StatSheetPaint.panel(s, 14, 14, w - 28, h - 28, QuestPaint.P, "page", null, true, 93, 3, false);
      corners(s, 14, 14, w - 28, h - 28, 12);
      StatSheetPaint.Mask mask = (x, yx) -> (x < 10 || yx < 10 || x >= w - 10 || yx >= h - 10) && Math.min(x, w - 1 - x) + Math.min(yx, h - 1 - yx) > 26;
      StatSheetPaint.vine(s, StatSheetPaint.vinePath(16, h - 8, 1, 0, 200, 2.0, 52.0, 0.6), QuestPaint.P, 3, 11, 30, new int[]{96}, mask);
      StatSheetPaint.vine(s, StatSheetPaint.vinePath(w - 17, 7, -1, 0, 180, 2.0, 50.0, 3.4), QuestPaint.P, 9, 11, 30, new int[]{120}, mask);
      StatSheetPaint.vine(s, StatSheetPaint.vinePath(7, 18, 0, 1, 90, 2.0, 42.0, 0.3), QuestPaint.P, 21, 11, 30, new int[0], mask);
      StatSheetPaint.vine(s, StatSheetPaint.vinePath(w - 8, h - 18, 0, -1, 96, 2.0, 46.0, 5.1), QuestPaint.P, 27, 11, 30, new int[0], mask);
      corners(s, 0, 0, w, h, 22);
      StatSheetPaint.cross(s, cx, 7, QuestPaint.P, 2, 4, 2, 0, null);
      String label = L.tr(m.last() ? "month.chapter_end" : "month.ends");
      int lw = s.type(label, cx, 32, QuestPaint.micro(QuestPaint.P.head).tracking(3).align(CloverTexelSurface.Align.CENTRE));
      QuestPaint.hair(s, cx - lw / 2 - 86, 34, 76, QuestPaint.P.gold.d(), 3);
      QuestPaint.hair(s, cx + lw / 2 + 10, 34, 76, QuestPaint.P.gold.d(), 5);
      int scale = CloverTexelSurface.measure(m.name(), "display", 2, 4) <= w - 80
         ? 4
         : (CloverTexelSurface.measure(m.name(), "display", 2, 3) <= w - 80 ? 3 : 2);
      int ny = 46 + (4 - scale) * 5;
      int marker = 16711935;
      s.type(
         m.name(),
         cx + scale / 2,
         ny + scale / 2,
         CloverTexelSurface.Text.of("display").colour(QuestPaint.P.ink).scale(scale).tracking(2).align(CloverTexelSurface.Align.CENTRE)
      );
      s.type(m.name(), cx, ny, CloverTexelSurface.Text.of("display").colour(marker).scale(scale).tracking(2).align(CloverTexelSurface.Align.CENTRE));
      int rows = 9 * scale;

      for (int j = 0; j < 11 * scale; j++) {
         double v = (double)j / rows;
         int c = v < 0.16 ? QuestPaint.P.gold.hOrL() : (v < 0.5 ? QuestPaint.P.gold.l() : (v < 0.82 ? QuestPaint.P.gold.b() : QuestPaint.P.gold.d()));

         for (int i = 20; i < w - 20; i++) {
            if (s.get(i, ny + j) == marker) {
               s.px(i, ny + j, CloverTexelSurface.hash01(i / scale, (ny + j) / scale, 7) < 0.08 ? CloverTexelSurface.shade(c, 0.18) : c);
            }
         }
      }

      int dy = 94;
      QuestPaint.hair(s, 60, dy, cx - 60 - 9, QuestPaint.P.gold.b(), 11);
      QuestPaint.hair(s, cx + 9, dy, cx - 60 - 9, QuestPaint.P.gold.b(), 13);
      StatSheetPaint.cross(s, cx, dy, QuestPaint.P, 3, 5, 3, 0, QuestPaint.P.leaf);
      int y = 110;
      List<String> card = StatSheetPaint.wrapWords(m.card(), "text", w - 110, null);

      for (String line : card.subList(0, Math.min(3, card.size()))) {
         s.type(line, cx, y, QuestPaint.text(QuestPaint.P.text).align(CloverTexelSurface.Align.CENTRE));
         y += 11;
      }

      String[] labels = new String[]{"month.xp", "month.levels", "month.points", "month.days"};
      long[] values = new long[]{m.xp(), m.levels(), m.points(), m.days()};
      int cw = 104;
      int gap = 10;
      int gx = cx - (4 * cw + 3 * gap) / 2;
      int gy = 164;
      StatSheetPaint.rule(s, gx, gy - 14, 4 * cw + 3 * gap, L.tr("month.gains"), QuestPaint.P, null, null);

      for (int ix = 0; ix < 4; ix++) {
         int x = gx + ix * (cw + gap);
         StatSheetPaint.panel(s, x, gy, cw, 60, QuestPaint.P, "page", QuestPaint.P.tip, true, 101 + ix, 2, true);
         String value = (ix < 3 ? "+" : "") + values[ix];
         int vs = CloverTexelSurface.measure(value, "display", null, 2) <= cw - 12 ? 2 : 1;
         s.type(
            value,
            x + cw / 2,
            gy + 13 + (2 - vs) * 4,
            CloverTexelSurface.Text.of("display")
               .colour(ix < 3 ? QuestPaint.P.gold.hOrL() : QuestPaint.P.hi)
               .scale(vs)
               .shadow(QuestPaint.P.ink)
               .align(CloverTexelSurface.Align.CENTRE)
         );
         QuestPaint.hair(s, x + 12, gy + 39, cw - 24, QuestPaint.P.gold.d(), 17 + ix);
         s.type(L.tr(labels[ix]), x + cw / 2, gy + 45, QuestPaint.micro(QuestPaint.P.textDim).align(CloverTexelSurface.Align.CENTRE));
      }

      if (!m.pages().isEmpty()) {
         s.type(m.pages(), cx, m.last() ? 226 : 234, QuestPaint.text(QuestPaint.P.gold.hOrL()).align(CloverTexelSurface.Align.CENTRE).maxWidth(w - 80));
      }

      if (m.last()) {
         StatSheetPaint.plate(s, cx, 236, L.tr("month.chapter_done"), QuestPaint.P, 200);
      }

      int kw = Math.max(9, CloverTexelSurface.measure(m.key(), "micro", null, 1) + 6);
      String go = L.tr("month.continue");
      int total = kw + 5 + CloverTexelSurface.measure(go, "micro", 1, 1);
      StatSheetPaint.keycap(s, cx - total / 2, h - 44, m.key(), QuestPaint.P);
      s.type(go, cx - total / 2 + kw + 5, h - 42, QuestPaint.micro(QuestPaint.P.hi));
   }

   record Detail(
      String title,
      String sub,
      String summaryHeading,
      String summary,
      List<QuestBookPaint.Step> steps,
      String hint,
      String rewards,
      String button,
      boolean abandon,
      int stepPage,
      int stepPages
   ) {
   }

   record Journal(
      String tab,
      List<String> restLines,
      List<QuestBookPaint.Row> rows,
      int selected,
      int scroll,
      @Nullable String hover,
      @Nullable QuestBookPaint.Detail detail,
      String month,
      int monthIndex,
      int months,
      String day,
      int period,
      String items,
      String key
   ) {
   }

   record Month(String name, String card, long xp, int levels, int points, int days, String pages, boolean last, String key) {
   }

   record Row(String title, String sub, String status, String state, boolean tracked) {
   }

   record Step(QuestInstruction instruction, int count, int of, QuestBookPaint.StepState state) {
      Step(String template, int count, int of, QuestBookPaint.StepState state) {
         this(QuestInstruction.resolve(template), count, of, state);
      }

      String text() {
         return this.instruction.text();
      }
   }

   static enum StepState {
      COMPLETED(QuestPaint.P.up, QuestPaint.P.textDim, "....x", "...x.", "x.x..", ".x..."),
      CURRENT(QuestPaint.P.gold.l(), QuestPaint.P.gold.hOrL(), "x....", "xxx..", "xxxxx", "xxx..", "x...."),
      UPCOMING(QuestPaint.P.textMute, QuestPaint.P.textMute, "xxxxx", "x...x", "x...x", "x...x", "xxxxx");

      final int ink;
      final String[] glyph;
      final Map<Character, Integer> palette;

      private StepState(int marker, int ink, String... glyph) {
         this.ink = ink;
         this.glyph = glyph;
         this.palette = Map.of('x', marker);
      }
   }
}
