package com.blockclover.client.ui.hud;

import com.blockclover.client.ui.paint.CloverFaces;
import com.blockclover.client.ui.paint.CloverTexelSurface;
import com.blockclover.stats.StatusLabelRules;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

public final class TabListRules {
   public static final List<String> GROUPS = List.of(
      "royal", "noble", "commoner", "peasant", "devil_highest", "devil_high", "devil_mid", "devil_low", "devil_lowest", ""
   );
   private static final Set<String> GROUP_SET = Set.copyOf(GROUPS);
   public static final String NO_STATUS = "";
   public static final int MARGIN = 6;
   public static final int HEAD = 14;
   public static final int HEAD_GAP = 3;
   public static final int COL_GAP = 7;
   public static final int PAD = 7;
   public static final int MIN_COL = 118;
   public static final int MAX_COL = 204;
   public static final int TIGHT_COL = 134;
   public static final int MIN_PANEL = 190;
   public static final TabListRules.RowDensity ROOMY = new TabListRules.RowDensity(20, 16);
   public static final TabListRules.RowDensity DENSE = new TabListRules.RowDensity(12, 8);
   private static final int MIN_FLEX = 88;
   private static final List<TabListRules.RowDensity> CROWD = List.of(DENSE, new TabListRules.RowDensity(11, 8), new TabListRules.RowDensity(10, 8));
   public static final int FACE_X = 4;
   public static final int PING_W = 9;
   public static final int RIGHT = 13;
   public static final int PARTY_W = 10;
   public static final int CALM = 22 * DENSE.row();
   public static final double CALM_SHARE = 0.6;
   public static final int ROOMY_CALM = 16 * ROOMY.row() + 14;
   public static final double ROOMY_SHARE = 0.7;
   public static final int KEEP = 2;
   public static final double[] BUST_SPAN = new double[]{13.6, 17.6};
   public static final double[] BUST_CENTRE = new double[]{28.2, 30.8};
   public static final TabListRules.ForeignWidth DEFAULT_FOREIGN_WIDTH = cp -> 6;

   private TabListRules() {
   }

   public static int textX(TabListRules.RowDensity d) {
      return 4 + d.face() + 2 + 4;
   }

   public static boolean covered(String faceName, int codePoint) {
      if (codePoint == 32) {
         return true;
      } else if (codePoint > 65535) {
         return false;
      } else {
         char ch = (char)codePoint;
         CloverFaces.Face f = CloverFaces.face(faceName);
         char key = f.upper() ? Character.toUpperCase(ch) : ch;
         return f.glyphs().containsKey(key) ? true : !f.upper() && ch >= 'a' && ch <= 'z' && f.glyphs().containsKey(Character.toUpperCase(ch));
      }
   }

   public static List<TabListRules.Run> runsOf(String text, String faceName) {
      List<TabListRules.Run> out = new ArrayList<>();
      if (text != null && !text.isEmpty()) {
         StringBuilder current = new StringBuilder();
         boolean currentOwn = false;
         boolean started = false;
         int i = 0;

         while (i < text.length()) {
            int cp = text.codePointAt(i);
            boolean own = covered(faceName, cp);
            if (!started) {
               currentOwn = own;
               started = true;
            } else if (own != currentOwn) {
               out.add(new TabListRules.Run(current.toString(), currentOwn));
               current.setLength(0);
               currentOwn = own;
            }

            current.appendCodePoint(cp);
            i += Character.charCount(cp);
         }

         if (started) {
            out.add(new TabListRules.Run(current.toString(), currentOwn));
         }

         return out;
      } else {
         return out;
      }
   }

   public static int widthOf(String text) {
      return widthOf(text, "text", DEFAULT_FOREIGN_WIDTH);
   }

   public static int widthOf(String text, String faceName, TabListRules.ForeignWidth foreignWidth) {
      if (text != null && !text.isEmpty()) {
         int tr = CloverFaces.face(faceName).tracking();
         int w = 0;

         for (TabListRules.Run r : runsOf(text, faceName)) {
            if (r.own()) {
               w += CloverTexelSurface.measure(r.text(), faceName, tr, 1) + tr;
            } else {
               int fw = 0;
               int i = 0;

               while (i < r.text().length()) {
                  int cp = r.text().codePointAt(i);
                  fw += foreignWidth.width(cp);
                  i += Character.charCount(cp);
               }

               w += fw - tr + tr;
            }
         }

         return Math.max(0, w - tr);
      } else {
         return 0;
      }
   }

   public static String clipTo(String text, int max, String faceName, TabListRules.ForeignWidth foreignWidth) {
      if (text != null && !text.isEmpty()) {
         if (max <= 0) {
            return ".";
         } else if (widthOf(text, faceName, foreignWidth) <= max) {
            return text;
         } else {
            int[] cps = text.codePoints().toArray();

            for (int len = cps.length; len > 1; len--) {
               String candidate = new String(cps, 0, len) + ".";
               if (widthOf(candidate, faceName, foreignWidth) <= max) {
                  return candidate;
               }
            }

            return new String(cps, 0, Math.min(1, cps.length)) + ".";
         }
      } else {
         return "";
      }
   }

   private static int rank(TabListRules.PlayerRow p) {
      return p.self() ? 0 : (p.party() ? 1 : (p.spectator() ? 3 : 2));
   }

   public static List<TabListRules.Group> grouped(List<TabListRules.PlayerRow> players) {
      Comparator<TabListRules.PlayerRow> order = Comparator.comparingInt(TabListRules::rank).thenComparing(px -> px.name().toLowerCase(Locale.ROOT));
      List<TabListRules.Group> out = new ArrayList<>();

      for (String status : GROUPS) {
         List<TabListRules.PlayerRow> inGroup = new ArrayList<>();

         for (TabListRules.PlayerRow p : players) {
            String normalized = p.status() != null && GROUP_SET.contains(p.status()) ? p.status() : "";
            if (normalized.equals(status)) {
               inGroup.add(p);
            }
         }

         if (!inGroup.isEmpty()) {
            inGroup.sort(order);
            out.add(new TabListRules.Group(status, List.copyOf(inGroup)));
         }
      }

      return out;
   }

   public static int badgeWidth(TabListRules.PlayerRow p, boolean full) {
      if (p.squad() != null && !p.squad().isEmpty()) {
         int w = full ? StatusLabelRules.width(p.squad()) : StatusLabelRules.emblemWidth(p.squad());
         return w > 0 ? w + 3 : 0;
      } else {
         return 0;
      }
   }

   private static int scoreWidth(TabListRules.PlayerRow p) {
      return p.score() != null ? CloverTexelSurface.measure(p.score(), "micro", 1, 1) + 4 : 0;
   }

   public static int rowWidth(TabListRules.PlayerRow p, boolean full, TabListRules.RowDensity d, TabListRules.ForeignWidth foreignWidth) {
      return textX(d) + badgeWidth(p, full) + widthOf(p.name(), "text", foreignWidth) + 3 + (p.party() ? 10 : 0) + scoreWidth(p) + 13;
   }

   public static int nameRoom(TabListRules.PlayerRow p, boolean full, int col, TabListRules.RowDensity d) {
      return Math.max(0, col - textX(d) - badgeWidth(p, full) - 3 - (p.party() ? 10 : 0) - scoreWidth(p) - 13);
   }

   public static boolean wordFits(TabListRules.PlayerRow p, boolean full, int col, TabListRules.RowDensity d, TabListRules.ForeignWidth foreignWidth) {
      return full && nameRoom(p, true, col, d) >= widthOf(p.name(), "text", foreignWidth);
   }

   private static int headWidth(TabListRules.Group g, TabListRules.Words words, boolean continued) {
      int titleW = g.status().isEmpty() ? CloverTexelSurface.measure(words.none(), "text", 1, 1) : StatusLabelRules.width(g.status());
      int countW = CloverTexelSurface.measure((continued ? words.more() + " " : "") + g.players().size(), "micro", 1, 1);
      return 4 + titleW + 8 + countW + 4;
   }

   public static List<List<TabListRules.Item>> flow(List<TabListRules.Group> groups, int height, TabListRules.RowDensity d) {
      List<List<TabListRules.Item>> cols = new ArrayList<>();
      cols.add(new ArrayList<>());
      int y = 0;

      for (TabListRules.Group g : groups) {
         int n = g.players().size();
         int at = 0;

         while (at < n) {
            int gap = y > 0 ? 3 : 0;
            int left = n - at;
            int availRows = Math.floorDiv(height - y - gap - 14, d.row());
            int take = Math.min(left, availRows);
            if (take < left && left - take < 2) {
               take = left - 2;
            }

            if (take < Math.min(2, left)) {
               if (y > 0) {
                  cols.add(new ArrayList<>());
                  y = 0;
                  continue;
               }

               take = Math.max(1, Math.min(left, Math.floorDiv(height - 14, d.row())));
            }

            List<TabListRules.Item> cur = cols.get(cols.size() - 1);
            cur.add(TabListRules.Item.heading(g, at > 0, y + gap));
            y += gap + 14;

            for (int k = 0; k < take; y += d.row()) {
               cur.add(TabListRules.Item.row(g, g.players().get(at + k), at + k, y));
               k++;
            }

            at += take;
            if (at < n) {
               cols.add(new ArrayList<>());
               y = 0;
            }
         }
      }

      return cols;
   }

   private static int used(List<TabListRules.Item> col, TabListRules.RowDensity d) {
      if (col.isEmpty()) {
         return 0;
      } else {
         TabListRules.Item last = col.get(col.size() - 1);
         return last.y() + (last.head() ? 14 : d.row());
      }
   }

   public static TabListRules.Layout layout(List<TabListRules.PlayerRow> players, int cols, int rows, int headerH, int footerH, int pageLineH) {
      return layout(players, cols, rows, headerH, footerH, pageLineH, TabListRules.Words.DEFAULT, DEFAULT_FOREIGN_WIDTH);
   }

   public static TabListRules.Layout layout(
      List<TabListRules.PlayerRow> players,
      int cols,
      int rows,
      int headerH,
      int footerH,
      int pageLineH,
      TabListRules.Words words,
      TabListRules.ForeignWidth foreignWidth
   ) {
      List<TabListRules.Group> groups = grouped(players);
      int total = players.size();
      int availW = cols - 12 - 14;
      int usable = rows - 12 - headerH - footerH - 14;
      int calm = Math.max(14 + 2 * DENSE.row(), Math.min(CALM, (int)Math.round(usable * 0.6)));
      if (groups.isEmpty()) {
         TabListRules.Fit emptyFit = fit(groups, true, ROOMY, availW, words, foreignWidth);
         return done(emptyFit, List.of(List.of(List.of())), 0, groups, total);
      } else {
         int roomy = Math.max(calm, Math.min(ROOMY_CALM, (int)Math.round(usable * 0.7)));
         TabListRules.Fit dense = fit(groups, false, DENSE, availW, words, foreignWidth);
         TabListRules.Fit[] fits = new TabListRules.Fit[]{
            fit(groups, true, ROOMY, availW, words, foreignWidth), fit(groups, true, DENSE, availW, words, foreignWidth), dense
         };

         for (TabListRules.Fit fit : fits) {
            int limit = fit.d() == ROOMY ? roomy : calm;

            for (int n = 1; n <= fit.max(); n++) {
               Integer h = shortest(groups, n, limit, fit.d());
               if (h != null) {
                  List<List<TabListRules.Item>> columns = flow(groups, h, fit.d());
                  return done(fit, List.of(columns), maxUsed(columns, fit.d()), groups, total);
               }
            }
         }

         int max = Math.max(1, (availW + 7) / 95);
         IdentityHashMap<TabListRules.PlayerRow, Integer> widthsByPlayer = new IdentityHashMap<>();

         for (TabListRules.RowDensity d : CROWD) {
            Integer first = shortest(groups, max, usable, d);
            if (first != null) {
               int h = first;

               while (h <= usable) {
                  List<List<TabListRules.Item>> columns = flow(groups, h, d);
                  int count = columns.size();
                  int room = availW - (count - 1) * 7;
                  List<Integer> widths = fitColumns(columns, room, words, foreignWidth, widthsByPlayer);
                  if (widths != null) {
                     return new TabListRules.Layout(d, false, room / count, count, maxUsed(columns, d), List.of(columns), groups, total, 0, availW + 14, widths);
                  }

                  h = nextBreak(columns, d);
               }
            }
         }

         TabListRules.Fit m = dense;
         int tall = Math.max(14 + DENSE.row(), usable - pageLineH);
         int colCount = flow(groups, tall, DENSE).size();
         int pageCount = Math.max(1, (colCount + dense.max() - 1) / dense.max());
         Integer balancedH = shortest(groups, pageCount * dense.max(), tall, DENSE);
         List<List<TabListRules.Item>> flowed = flow(groups, balancedH != null ? balancedH : tall, DENSE);
         List<List<List<TabListRules.Item>>> pages = new ArrayList<>();

         for (int i = 0; i < flowed.size(); i += m.max()) {
            pages.add(flowed.subList(i, Math.min(flowed.size(), i + m.max())));
         }

         return done(m, pages, maxUsed(flowed, DENSE), groups, total);
      }
   }

   private static int nextBreak(List<List<TabListRules.Item>> columns, TabListRules.RowDensity d) {
      int next = Integer.MAX_VALUE;

      for (int i = 1; i < columns.size(); i++) {
         List<TabListRules.Item> column = columns.get(i);
         TabListRules.Item heading = column.getFirst();
         int left = heading.group().players().size() - column.get(1).indexInGroup();
         int want = heading.more() ? 1 : 2;
         int rows = left - want < 2 ? left : want;
         int extra = heading.more() ? 0 : 17;
         next = Math.min(next, used(columns.get(i - 1), d) + extra + rows * d.row());
      }

      return next;
   }

   @Nullable
   private static List<Integer> fitColumns(
      List<List<TabListRules.Item>> columns,
      int room,
      TabListRules.Words words,
      TabListRules.ForeignWidth foreignWidth,
      IdentityHashMap<TabListRules.PlayerRow, Integer> widthsByPlayer
   ) {
      List<Integer> widths = new ArrayList<>(columns.size());
      int spare = room;

      for (List<TabListRules.Item> column : columns) {
         int widest = 88;

         for (TabListRules.Item item : column) {
            int need = item.player() == null
               ? headWidth(item.group(), words, item.more())
               : widthsByPlayer.computeIfAbsent(item.player(), p -> rowWidth(p, false, DENSE, foreignWidth));
            widest = Math.max(widest, need);
         }

         spare -= widest;
         if (spare < 0) {
            return null;
         }

         widths.add(widest);
      }

      for (int width = 88; spare > 0; width++) {
         for (int i = 0; i < widths.size() && spare > 0; i++) {
            if (widths.get(i) <= width) {
               widths.set(i, widths.get(i) + 1);
               spare--;
            }
         }
      }

      return List.copyOf(widths);
   }

   private static TabListRules.Fit fit(
      List<TabListRules.Group> groups, boolean full, TabListRules.RowDensity d, int availW, TabListRules.Words words, TabListRules.ForeignWidth foreignWidth
   ) {
      int widest = 0;

      for (TabListRules.Group g : groups) {
         widest = Math.max(widest, headWidth(g, words, true));

         for (TabListRules.PlayerRow p : g.players()) {
            widest = Math.max(widest, rowWidth(p, full, d, foreignWidth));
         }
      }

      int col = Math.max(118, Math.min(full ? 204 : 134, widest));
      int max = Math.max(1, Math.floorDiv(availW + 7, col + 7));
      return new TabListRules.Fit(full, d, col, max);
   }

   @Nullable
   private static Integer shortest(List<TabListRules.Group> groups, int n, int limit, TabListRules.RowDensity d) {
      int all = 0;

      for (int i = 0; i < groups.size(); i++) {
         all += 14 + (i > 0 ? 3 : 0) + groups.get(i).players().size() * d.row();
      }

      int start = Math.max(14 + d.row(), (all + n - 1) / n);

      for (int h = start; h <= limit; h++) {
         if (flow(groups, h, d).size() <= n) {
            return h;
         }
      }

      return null;
   }

   private static int maxUsed(List<List<TabListRules.Item>> columns, TabListRules.RowDensity d) {
      int max = 0;

      for (List<TabListRules.Item> col : columns) {
         max = Math.max(max, used(col, d));
      }

      return max;
   }

   private static TabListRules.Layout done(TabListRules.Fit m, List<List<List<TabListRules.Item>>> pages, int bodyH, List<TabListRules.Group> groups, int total) {
      int count = 0;
      int selfPage = 0;

      for (int pi = 0; pi < pages.size(); pi++) {
         List<List<TabListRules.Item>> pg = pages.get(pi);
         count = Math.max(count, pg.size());

         for (List<TabListRules.Item> col : pg) {
            for (TabListRules.Item it : col) {
               if (!it.head() && it.player() != null && it.player().self()) {
                  selfPage = pi;
               }
            }
         }
      }

      int w = Math.max(190, count * m.col() + Math.max(0, count - 1) * 7 + 14);
      return new TabListRules.Layout(m.d(), m.full(), m.col(), count, bodyH, pages, groups, total, selfPage, w, List.of());
   }

   public static int pingBars(int ms) {
      if (ms < 0) {
         return 0;
      } else if (ms < 150) {
         return 5;
      } else if (ms < 300) {
         return 4;
      } else if (ms < 600) {
         return 3;
      } else {
         return ms < 1000 ? 2 : 1;
      }
   }

   public static int turn(int page, int dir, int pages) {
      return pages <= 1 ? 0 : Math.clamp((long)(page + dir), 0, pages - 1);
   }

   public static int[] headCrop(boolean tall) {
      int idx = tall ? 1 : 0;
      double span = BUST_SPAN[idx];
      double centre = BUST_CENTRE[idx];
      double k = 32.0 / span;
      int size = (int)Math.round(9.0 * k);
      int x = (int)Math.round(16.0 - size / 2.0);
      int y = (int)Math.round((0.5 - (32.5 - centre) / span) * 32.0);
      return new int[]{x, Math.max(0, y), size};
   }

   public static TabListOverlapRules.RectPx boundsPx(int cols, int panelW, int panelH, int texel) {
      if (cols > 0 && panelW > 0 && panelH > 0 && texel > 0) {
         int left = (cols - panelW >> 1) * texel;
         int top = 6 * texel;
         return new TabListOverlapRules.RectPx(left, top, left + panelW * texel, top + panelH * texel);
      } else {
         return new TabListOverlapRules.RectPx(0, 0, 0, 0);
      }
   }

   private record Fit(boolean full, TabListRules.RowDensity d, int col, int max) {
   }

   @FunctionalInterface
   public interface ForeignWidth {
      int width(int var1);
   }

   public record Group(String status, List<TabListRules.PlayerRow> players) {
   }

   public record Item(boolean head, TabListRules.Group group, boolean more, @Nullable TabListRules.PlayerRow player, int indexInGroup, int y) {
      static TabListRules.Item heading(TabListRules.Group group, boolean more, int y) {
         return new TabListRules.Item(true, group, more, null, -1, y);
      }

      static TabListRules.Item row(TabListRules.Group group, TabListRules.PlayerRow player, int n, int y) {
         return new TabListRules.Item(false, group, false, player, n, y);
      }
   }

   public record Layout(
      TabListRules.RowDensity d,
      boolean full,
      int col,
      int count,
      int bodyH,
      List<List<List<TabListRules.Item>>> pages,
      List<TabListRules.Group> groups,
      int total,
      int selfPage,
      int w,
      List<Integer> widths
   ) {
      public int columnWidth(int index) {
         return this.widths.isEmpty() ? this.col : this.widths.get(index);
      }
   }

   public record PlayerRow(
      String id,
      @Nullable UUID uuid,
      String name,
      String status,
      String squad,
      int ping,
      boolean party,
      boolean leader,
      boolean self,
      boolean spectator,
      @Nullable String score
   ) {
   }

   public record RowDensity(int row, int face) {
   }

   public record Run(String text, boolean own) {
   }

   public record Words(String one, String many, String party, String none, String more, String page, String scroll, String shown) {
      public static final TabListRules.Words DEFAULT = new TabListRules.Words(
         "1 PLAYER ONLINE", "%s PLAYERS ONLINE", "PARTY %s/%s", "NO STATUS", "CONT.", "PAGE %s / %s", "SCROLL", "%s - %s OF %s"
      );
   }
}
