package com.blockclover.client.ui.hud;

import com.blockclover.client.ui.paint.CloverFaces;
import com.blockclover.client.ui.paint.CloverTexelSurface;
import com.blockclover.client.ui.paint.CloverUiThemes;
import com.blockclover.client.ui.paint.StatSheetLayout;
import com.blockclover.client.ui.paint.StatSheetPaint;
import com.blockclover.stats.StatusLabelRules;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

public final class TabListPaint {
   public static final int LINE = 10;
   private static final int PLATE_Y = 8;
   private static final int COUNT_Y = 29;
   private static final int HEADER_END = 38;
   private static final int FOOT_PAD = 5;
   public static final int PAGE_LINE_H = 13;
   private static final String[] CROWN = new String[]{"l..h..l", "bl.b.lb", "bbbbbbb", "ddddddd"};
   private static final String[] CLOVER_BULLET = new String[]{".hl.lb.", ".lbbbd.", "l..b..b", "lbbdbbd", ".bd.bd."};
   private static final String[] MOUSE_ICON = new String[]{".ooo.", "okhko", "okhko", "okkko", "okkko", "okkko", ".ooo."};
   private static final String[] ARROW_UP = new String[]{"..h..", ".hhh.", "hhhhh"};
   private static final String[] ARROW_DOWN = new String[]{"hhhhh", ".hhh.", "..h.."};

   private TabListPaint() {
   }

   public static int headerHeight(List<List<TabListPaint.StyledPart>> header) {
      return 38 + (header.isEmpty() ? 0 : header.size() * 10 + 2) + 4;
   }

   public static int footerHeight(List<List<TabListPaint.StyledPart>> footer) {
      return footer.isEmpty() ? 0 : footer.size() * 10 + 5;
   }

   public static int lineWidth(List<TabListPaint.StyledPart> line, String face, TabListRules.ForeignWidth foreignWidth) {
      int tr = CloverFaces.face(face).tracking();
      int w = 0;

      for (int i = 0; i < line.size(); i++) {
         w += TabListRules.widthOf(line.get(i).text(), face, foreignWidth) + (i > 0 ? tr : 0);
      }

      return w;
   }

   public static int[] panelSize(TabListPaint.Model m, TabListRules.ForeignWidth foreignWidth) {
      TabListRules.Layout lay = m.layout();
      int pages = lay.pages().size();
      int hh = headerHeight(m.header());
      int fh = footerHeight(m.footer()) + (pages > 1 ? 13 : 0);
      boolean plain = allCovered("display", m.server());
      int nameW = plain ? CloverTexelSurface.measure(m.server(), "display", 2, 1) : TabListRules.widthOf(m.server(), "text", foreignWidth);
      int lineW = 0;

      for (List<TabListPaint.StyledPart> l : m.header()) {
         lineW = Math.max(lineW, lineWidth(l, "text", foreignWidth));
      }

      for (List<TabListPaint.StyledPart> l : m.footer()) {
         lineW = Math.max(lineW, lineWidth(l, "text", foreignWidth));
      }

      int wideLines = lineW > 0 ? lineW + 14 + 4 : 0;
      int w = Math.min(m.maxW(), Math.max(lay.w(), Math.max(nameW + 44, wideLines)));
      int h = hh + lay.bodyH() + fh + 7 + 1;
      return new int[]{Math.max(1, w), Math.max(1, h)};
   }

   public static TabListPaint.Painted paint(TabListPaint.Model m, TabListRules.Words words, TabListRules.ForeignWidth foreignWidth) {
      StatSheetPaint.Pal P = StatSheetLayout.pal();
      TabListRules.Layout lay = m.layout();
      int pages = lay.pages().size();
      int page = Math.clamp((long)m.page(), 0, Math.max(0, pages - 1));
      List<List<TabListRules.Item>> cols = pages > 0 ? lay.pages().get(page) : List.of();
      TabListRules.RowDensity d = lay.d();
      int hh = headerHeight(m.header());
      int[] sz = panelSize(m, foreignWidth);
      int w = sz[0];
      int h = sz[1];
      int cx = w >> 1;
      CloverTexelSurface s = new CloverTexelSurface(w, h);
      List<TabListPaint.FaceSlot> faces = new ArrayList<>();
      List<TabListPaint.ForeignRun> foreignRuns = new ArrayList<>();
      StatSheetPaint.panel(s, 0, 0, w, h, P, "page", null, false, 61, 3, false);
      clearCorners(s, 0, 0, w, h, 3);
      boolean plain = allCovered("display", m.server());
      if (plain) {
         String clipped = TabListRules.clipTo(m.server(), Math.max(20, w - 44), "display", foreignWidth);
         StatSheetPaint.plate(s, cx, 8, clipped, P, 0);
      } else {
         String clipped = TabListRules.clipTo(m.server(), Math.max(20, w - 44), "text", foreignWidth);
         StatSheetPaint.plate(s, cx, 8, "", P, TabListRules.widthOf(clipped, "text", foreignWidth) + 20);
         drawText(
            s,
            List.of(new TabListPaint.StyledPart(clipped, null)),
            cx,
            12,
            "text",
            P.parchInk,
            CloverTexelSurface.Align.CENTRE,
            null,
            foreignWidth,
            foreignRuns
         );
      }

      String countText = lay.total() == 1 ? words.one() : formatOne(words.many(), lay.total());
      int cw = CloverTexelSurface.measure(countText, "micro", 1, 1);
      int mine = 0;

      for (TabListRules.Group g : lay.groups()) {
         for (TabListRules.PlayerRow p : g.players()) {
            if (p.party()) {
               mine++;
            }
         }
      }

      String pill = (m.inParty() ? mine <= 0 : mine <= 1) ? null : formatTwo(words.party(), mine, m.partyMax());
      int pw = pill != null ? CloverTexelSurface.measure(pill, "micro", 1, 1) + 8 : 0;
      String pageLabel = formatTwo(words.page(), page + 1, pages);
      int badge = CloverTexelSurface.measure(pageLabel, "micro", 1, 1) + 8;
      int summary = cw + (pill != null ? 6 + pw : 0);
      boolean showPage = pages > 1 && summary + 6 + badge <= w - 36;
      int uw = summary + (showPage ? 6 + badge : 0);
      int ux = cx - (uw >> 1);
      CloverTexelSurface.Text mic = CloverTexelSurface.Text.of("micro").tracking(1);
      s.type(countText, ux, 29, mic.colour(P.head).shadow(P.ink));
      if (pill != null) {
         int px = ux + cw + 6;
         s.rect(px + 1, 27, pw - 2, 9, P.ink);
         s.rect(px, 28, pw, 7, P.ink);
         s.rect(px + 1, 28, pw - 2, 7, P.health.d());
         s.hline(px + 1, 28, pw - 2, P.health.b());
         s.type(pill, px + 4, 29, mic.colour(10148000));
      }

      if (showPage) {
         int px = ux + summary + 6;
         s.rect(px + 1, 27, badge - 2, 9, P.ink);
         s.rect(px, 28, badge, 7, P.ink);
         s.rect(px + 1, 28, badge - 2, 7, P.gold.l());
         s.hline(px + 1, 28, badge - 2, P.head);
         s.type(pageLabel, px + 4, 29, mic.colour(P.parchInk));
      }

      int reach = Math.min(70, (w - uw) / 2 - 22);

      for (int dir : new int[]{-1, 1}) {
         int ex = dir < 0 ? ux - 7 : ux + uw + 6;
         StatSheetPaint.diamond(s, ex - 2, 29, P, true);
         hair(s, ex + dir * 5, 31, reach, dir, P.gold.d());
      }

      for (int i = 0; i < m.header().size(); i++) {
         List<TabListPaint.StyledPart> clipped = clipLine(m.header().get(i), Math.max(20, w - 14), "text", foreignWidth);
         drawText(s, clipped, cx, 38 + i * 10, "text", P.textDim, CloverTexelSurface.Align.CENTRE, P.textShadow, foreignWidth, foreignRuns);
      }

      int bw = Math.max(0, cols.size() - 1) * 7;

      for (int i = 0; i < cols.size(); i++) {
         bw += lay.columnWidth(i);
      }

      int bx = w - bw >> 1;
      int by = hh;
      divider(s, hh - 3, w, P);
      int unlitPing = CloverTexelSurface.mix(P.pipEmpty, P.textMute, 0.4);
      Map<Character, Integer> brightCrownPal = Map.of('h', 16773304, 'l', P.gold.hOrL(), 'b', P.gold.l(), 'd', P.gold.b());
      Map<Character, Integer> brightCloverPal = Map.of('h', 10148000, 'l', P.leaf.hOrL(), 'b', P.leaf.l(), 'd', P.leaf.b());

      for (int ci = 0; ci < cols.size(); ci++) {
         int x = bx;
         int width = lay.columnWidth(ci);
         bx += width + 7;
         if (ci > 0) {
            s.vline(x - 4, by, lay.bodyH(), P.ink);
            s.vline(x - 3, by, lay.bodyH(), CloverTexelSurface.shade(P.page.b(), 0.07));
         }

         for (TabListRules.Item item : cols.get(ci)) {
            if (item.head()) {
               paintHeading(s, x, by + item.y(), width, item, words, P);
            } else if (item.player() != null) {
               paintRow(s, x, by + item.y(), width, item, lay.full(), d, P, unlitPing, brightCrownPal, brightCloverPal, foreignWidth, faces, foreignRuns);
            }
         }
      }

      int fy = by + lay.bodyH() + 5;
      if (!m.footer().isEmpty()) {
         divider(s, fy - 3, w, P);

         for (int i = 0; i < m.footer().size(); i++) {
            List<TabListPaint.StyledPart> clipped = clipLine(m.footer().get(i), Math.max(20, w - 14), "text", foreignWidth);
            drawText(s, clipped, cx, fy + i * 10, "text", P.textDim, CloverTexelSurface.Align.CENTRE, P.textShadow, foreignWidth, foreignRuns);
         }
      }

      if (pages > 1) {
         fy += footerHeight(m.footer());
         divider(s, fy - 3, w, P);
         int before = 0;

         for (int pi = 0; pi < page; pi++) {
            before += countRows(lay.pages().get(pi));
         }

         int onThisPage = countRows(cols);
         String shown = formatThree(words.shown(), before + 1, before + onThisPage, lay.total());
         int edge = 8;
         CloverTexelSurface.Text normal = CloverTexelSurface.Text.of("text");
         boolean small = CloverTexelSurface.measure(shown, normal)
               + CloverTexelSurface.measure(pageLabel, normal)
               + CloverTexelSurface.measure(words.scroll(), normal)
               + 29
            > w - 2 * edge;
         CloverTexelSurface.Text face = small ? mic : normal;
         int ty = fy + (small ? 2 : 1);
         int mx = w - edge - CloverTexelSurface.measure(words.scroll(), face) - 9;
         int tw = CloverTexelSurface.measure(pageLabel, face);
         int rangeEnd = edge + CloverTexelSurface.measure(shown, face);
         int right = mx - 14;
         boolean range = rangeEnd + 6 + tw <= right;
         int left = range ? rangeEnd + 6 : edge;
         int dots = pages <= 7 && tw + pages * 7 + 4 <= right - left ? pages * 7 + 4 : 0;
         int x = Math.max(left, Math.min(cx - (dots + tw >> 1), right - dots - tw));
         if (range) {
            s.type(shown, edge, ty, face.colour(P.text).shadow(P.ink));
         }

         if (dots > 0) {
            for (int k = 0; k < pages; k++) {
               StatSheetPaint.diamond(s, x + k * 7, fy + 2, P, k == page);
            }
         }

         s.type(pageLabel, x + dots, ty, face.colour(P.hi).shadow(P.ink));
         s.sprite(mx, fy + 1, MOUSE_ICON, Map.of('o', P.gold.l(), 'k', P.keycap, 'h', P.bright));
         s.type(words.scroll(), mx + 8, ty, face.colour(P.gold.l()).shadow(P.ink));
         Map<Character, Integer> arrowPal = Map.of('h', P.gold.l());
         if (page > 0) {
            s.sprite(mx - 8, fy + 1, ARROW_UP, arrowPal);
         }

         if (page < pages - 1) {
            s.sprite(mx - 8, fy + (page > 0 ? 5 : 3), ARROW_DOWN, arrowPal);
         }
      }

      return new TabListPaint.Painted(s, List.copyOf(faces), List.copyOf(foreignRuns), w, h);
   }

   private static void paintHeading(CloverTexelSurface s, int x, int y, int w, TabListRules.Item item, TabListRules.Words words, StatSheetPaint.Pal P) {
      TabListRules.Group g = item.group();
      int rawTone = g.status().isEmpty() ? -1 : StatusLabelRules.tone(g.status());
      int tone = rawTone >= 0 ? rawTone : P.textMute;
      s.rect(x, y, w, 12, CloverTexelSurface.mix(P.band, tone, 0.16));
      s.hline(x, y, w, P.ink);
      s.rect(x, y + 1, 2, 11, tone);
      if (!g.status().isEmpty()) {
         TabListLabelArt.stamp(s, g.status(), x + 5, y + 2, false);
      } else {
         s.type(words.none(), x + 6, y + 3, CloverTexelSurface.Text.of("text").colour(P.textDim).tracking(1).shadow(P.textShadow));
      }

      CloverTexelSurface.Text micRight = CloverTexelSurface.Text.of("micro").tracking(1).align(CloverTexelSurface.Align.RIGHT).shadow(P.ink);
      int cw = s.type(String.valueOf(g.players().size()), x + w - 4, y + 4, micRight.colour(P.head));
      if (item.more()) {
         s.type(words.more(), x + w - 4 - cw - 4, y + 4, micRight.colour(P.textMute));
      }

      s.hline(x, y + 14 - 2, w, CloverTexelSurface.mix(P.band, tone, 0.6));
   }

   private static void paintRow(
      CloverTexelSurface s,
      int x,
      int y,
      int w,
      TabListRules.Item item,
      boolean wordsMode,
      TabListRules.RowDensity d,
      StatSheetPaint.Pal P,
      int unlitPing,
      Map<Character, Integer> crownPal,
      Map<Character, Integer> cloverPal,
      TabListRules.ForeignWidth foreignWidth,
      List<TabListPaint.FaceSlot> faces,
      List<TabListPaint.ForeignRun> foreignRuns
   ) {
      TabListRules.PlayerRow p = item.player();
      boolean full = TabListRules.wordFits(p, wordsMode, w, d, foreignWidth);
      int ty = y + (d.row() - 7 >> 1);
      if (p.self()) {
         s.rect(x, y, w, d.row(), P.rowOn);
         s.rect(x, y + 1, 2, d.row() - 2, P.gold.l());

         for (int[] corner : new int[][]{{y, 1}, {y + d.row() - 1, -1}}) {
            for (int k = 0; k < 4; k++) {
               s.px(x + w - 1 - k, corner[0], P.gold.b());
               s.px(x + w - 1, corner[0] + corner[1] * k, P.gold.b());
            }
         }
      } else if (p.party()) {
         s.rect(x, y, w, d.row(), P.rowHover);
         s.rect(x, y + 1, 2, d.row() - 2, P.health.hOrL());
      } else if ((item.indexInGroup() & 1) != 0) {
         s.rect(x, y, w, d.row(), CloverTexelSurface.mix(P.page.b(), P.band, 0.6));
      }

      int fx = x + 4;
      int fy = y + (d.row() - d.face() - 2 >> 1);
      s.rect(fx, fy, d.face() + 2, d.face() + 2, P.ink);
      s.rect(fx + 1, fy + 1, d.face(), d.face(), P.band);
      faces.add(new TabListPaint.FaceSlot(p.id(), p.uuid(), fx + 1, fy + 1, d.face(), p.spectator()));
      int tx = x + TabListRules.textX(d);
      if (p.squad() != null && !p.squad().isEmpty()) {
         int stamped = TabListLabelArt.stamp(s, p.squad(), tx, ty - 1, !full);
         if (stamped > 0) {
            tx += stamped + 3;
         }
      }

      int room = TabListRules.nameRoom(p, full, w, d);
      String clippedName = TabListRules.clipTo(p.name(), room, "text", foreignWidth);
      int nameColour = p.spectator() ? P.textMute : (p.self() ? P.bright : (p.party() ? P.hi : P.text));
      drawText(
         s,
         List.of(new TabListPaint.StyledPart(clippedName, null)),
         tx,
         ty,
         "text",
         nameColour,
         CloverTexelSurface.Align.LEFT,
         P.textShadow,
         foreignWidth,
         foreignRuns
      );
      int rx = x + w - 2 - 9;
      paintPing(s, rx, ty, p.ping(), P, unlitPing);
      if (p.score() != null) {
         int sw = s.type(
            p.score(), rx - 3, ty + 2, CloverTexelSurface.Text.of("micro").tracking(1).colour(P.head).align(CloverTexelSurface.Align.RIGHT).shadow(P.ink)
         );
         rx -= sw + 4;
      }

      if (p.party()) {
         if (p.leader()) {
            s.sprite(rx - 9, ty + 2, CROWN, crownPal);
         } else {
            s.sprite(rx - 9, ty + 2, CLOVER_BULLET, cloverPal);
         }
      }
   }

   private static void paintPing(CloverTexelSurface s, int x, int y, int ms, StatSheetPaint.Pal P, int unlit) {
      int n = TabListRules.pingBars(ms);
      CloverUiThemes.Tones t = n >= 4 ? P.health : (n == 3 ? P.xp : P.bad);
      int topTone = t.h() != null ? t.h() : CloverTexelSurface.shade(t.l(), 0.25);

      for (int k = 0; k < 5; k++) {
         int bh = 2 + k;
         int bx = x + k * 2;
         int by = y + 7 - bh;
         if (k < n) {
            s.vline(bx, by, bh, topTone);
            s.px(bx, y + 6, t.l());
         } else {
            s.vline(bx, by, bh, unlit);
         }
      }

      if (n == 0) {
         for (int kx = 0; kx < 5; kx++) {
            s.px(x + 4 + kx, y + kx, P.bad.l());
            s.px(x + 8 - kx, y + kx, P.bad.l());
         }
      }
   }

   private static int drawText(
      CloverTexelSurface s,
      List<TabListPaint.StyledPart> parts,
      int x,
      int y,
      String face,
      int defaultColour,
      CloverTexelSurface.Align align,
      @Nullable Integer shadow,
      TabListRules.ForeignWidth foreignWidth,
      List<TabListPaint.ForeignRun> foreignRuns
   ) {
      int w = lineWidth(parts, face, foreignWidth);
      int tr = CloverFaces.face(face).tracking();

      int cx = switch (align) {
         case CENTRE -> (int)Math.round(x - w / 2.0);
         case RIGHT -> x - w;
         case LEFT -> x;
      };

      for (TabListPaint.StyledPart part : parts) {
         int col = part.colour() != null ? part.colour() : defaultColour;

         for (TabListRules.Run run : TabListRules.runsOf(part.text(), face)) {
            if (run.own()) {
               cx += s.type(run.text(), cx, y, CloverTexelSurface.Text.of(face).colour(col).shadow(shadow)) + tr;
            } else {
               foreignRuns.add(new TabListPaint.ForeignRun(run.text(), cx, y, col, shadow));
               int fw = 0;
               int i = 0;

               while (i < run.text().length()) {
                  int cp = run.text().codePointAt(i);
                  fw += foreignWidth.width(cp);
                  i += Character.charCount(cp);
               }

               cx += fw;
            }
         }
      }

      return w;
   }

   private static List<TabListPaint.StyledPart> clipLine(List<TabListPaint.StyledPart> line, int max, String face, TabListRules.ForeignWidth foreignWidth) {
      if (lineWidth(line, face, foreignWidth) <= max) {
         return line;
      } else {
         List<TabListPaint.StyledPart> out = new ArrayList<>();
         int room = max;

         for (TabListPaint.StyledPart p : line) {
            if (room <= 0) {
               break;
            }

            String clipped = TabListRules.clipTo(p.text(), room, face, foreignWidth);
            out.add(new TabListPaint.StyledPart(clipped, p.colour()));
            room -= TabListRules.widthOf(clipped, face, foreignWidth) + 1;
            if (!clipped.equals(p.text())) {
               break;
            }
         }

         return out;
      }
   }

   private static void hair(CloverTexelSurface s, int x, int y, int len, int dir, int c) {
      for (int i = 0; i < len; i++) {
         if (CloverTexelSurface.hash01(x + i * dir, y, 17) < Math.min(1.0, (len - i) / 20.0)) {
            s.px(x + i * dir, y, c);
         }
      }
   }

   private static void divider(CloverTexelSurface s, int y, int w, StatSheetPaint.Pal P) {
      s.hline(5, y, w - 14 + 4, P.ink);
      s.hline(5, y + 1, w - 14 + 4, CloverTexelSurface.shade(P.page.b(), 0.07));
   }

   private static void clearCorners(CloverTexelSurface s, int x, int y, int w, int h, int cut) {
      for (int d = 0; d < cut; d++) {
         for (int k = 0; k < cut - d; k++) {
            clearPx(s, x + k, y + d);
            clearPx(s, x + w - 1 - k, y + d);
            clearPx(s, x + k, y + h - 1 - d);
            clearPx(s, x + w - 1 - k, y + h - 1 - d);
         }
      }
   }

   private static void clearPx(CloverTexelSurface s, int x, int y) {
      if (x >= 0 && y >= 0 && x < s.w && y < s.h) {
         s.data[y * s.w + x] = 0;
      }
   }

   private static boolean allCovered(String face, String text) {
      int i = 0;

      while (i < text.length()) {
         int cp = text.codePointAt(i);
         if (!TabListRules.covered(face, cp)) {
            return false;
         }

         i += Character.charCount(cp);
      }

      return true;
   }

   private static int countRows(List<List<TabListRules.Item>> cols) {
      int n = 0;

      for (List<TabListRules.Item> col : cols) {
         for (TabListRules.Item it : col) {
            if (!it.head()) {
               n++;
            }
         }
      }

      return n;
   }

   private static String formatOne(String template, int a) {
      return template.replaceFirst("%s", String.valueOf(a));
   }

   private static String formatTwo(String template, int a, int b) {
      return template.replaceFirst("%s", String.valueOf(a)).replaceFirst("%s", String.valueOf(b));
   }

   private static String formatThree(String template, int a, int b, int c) {
      return template.replaceFirst("%s", String.valueOf(a)).replaceFirst("%s", String.valueOf(b)).replaceFirst("%s", String.valueOf(c));
   }

   public record FaceSlot(String id, @Nullable UUID uuid, int x, int y, int size, boolean spectator) {
   }

   public record ForeignRun(String text, int x, int y, int colour, @Nullable Integer shadow) {
   }

   public record Model(
      TabListRules.Layout layout,
      int page,
      String server,
      List<List<TabListPaint.StyledPart>> header,
      List<List<TabListPaint.StyledPart>> footer,
      int maxW,
      boolean inParty,
      int partyMax
   ) {
   }

   public record Painted(CloverTexelSurface surface, List<TabListPaint.FaceSlot> faces, List<TabListPaint.ForeignRun> foreignRuns, int width, int height) {
   }

   public record StyledPart(String text, @Nullable Integer colour) {
   }
}
