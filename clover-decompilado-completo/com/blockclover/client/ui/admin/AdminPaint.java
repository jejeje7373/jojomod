package com.blockclover.client.ui.admin;

import com.blockclover.admin.AdminPage;
import com.blockclover.admin.AdminSnapshot;
import com.blockclover.client.ui.paint.CloverTexelSurface;
import com.blockclover.client.ui.paint.CloverUiThemes;
import com.blockclover.client.ui.paint.StatSheetLayout;
import com.blockclover.client.ui.paint.StatSheetPaint;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Map.Entry;
import net.minecraft.client.resources.language.I18n;

final class AdminPaint {
   private static final int GOLD = 15848330;
   private static final int PAPER = 16248794;
   private static final int DIM = 12958111;
   private static final int GREEN = 9559461;
   private static final int TEAL = 7919046;
   private static final int RED = 16749697;
   private static final int BLUE = 9748469;
   private static final int INK = 1381392;
   private static final int FIELD = 1778975;
   private static final String[] TABS = new String[]{"overview", "players", "story", "difficulty", "economy"};
   private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("MM-dd HH:mm", Locale.ROOT).withZone(ZoneOffset.UTC);
   private static final StatSheetPaint.Pal P = StatSheetLayout.pal();
   private static final CloverTexelSurface BACK = backdrop();
   private final CloverTexelSurface s;
   private final AdminPage page;
   private final AdminSnapshot d;
   private final AdminPaint.Lang lang;
   private final List<AdminPaint.Region> regions = new ArrayList<>();
   private final String hover;
   private String hint = "";

   private AdminPaint(CloverTexelSurface s, AdminPage page, String hover, AdminPaint.Lang lang) {
      this.s = s;
      this.page = page;
      this.d = page.data();
      this.lang = lang;
      this.hover = hover;
   }

   static List<AdminPaint.Region> paint(
      CloverTexelSurface s, AdminPage page, String hover, String search, boolean focus, int causePage, String notice, String closeKey
   ) {
      return new AdminPaint(s, page, hover, I18n::get).draw(search, focus, causePage, notice, closeKey);
   }

   static List<AdminPaint.Region> sample(CloverTexelSurface s, AdminPage page, AdminPaint.Lang lang) {
      return new AdminPaint(s, page, "", lang).draw(page.query(), false, 0, "", "P");
   }

   private String t(String key, Object... args) {
      return this.lang.tr("blockclover.admin." + key, args);
   }

   private String quantity(String key, long n) {
      return this.t(n == 1L ? key + "_one" : key, count(n));
   }

   private static String count(long n) {
      return String.format(Locale.US, "%,d", n);
   }

   private static String pct(long n, long total) {
      return total > 0L ? Math.round(100.0 * n / total) + "%" : "--";
   }

   private String duration(long ms) {
      return ms < 60000L ? this.t("second", ms / 1000L) : (ms < 3600000L ? this.t("minute", ms / 60000L) : this.t("hour", ms / 3600000L, ms / 60000L % 60L));
   }

   private static String date(long ms) {
      return ms <= 0L ? "--" : DATE.format(Instant.ofEpochMilli(ms));
   }

   private static long sum(Map<String, Long> c, String key) {
      String prefix = key + ".";
      long n = 0L;

      for (Entry<String, Long> e : c.entrySet()) {
         if (e.getKey().startsWith(prefix)) {
            n += e.getValue();
         }
      }

      return n;
   }

   private String name(String id) {
      if (id != null && !id.isBlank()) {
         if ("chain_bandit".equals(id)) {
            return this.t("revchi");
         } else {
            String text = this.lang.tr(id);
            if (!text.equals(id)) {
               return text;
            } else {
               String raw = id.substring(Math.max(id.lastIndexOf(58), id.lastIndexOf(46)) + 1);
               StringBuilder out = new StringBuilder();

               for (String word : raw.replaceFirst("^(scroll_|hideout_)", "").split("_")) {
                  if (!word.isEmpty()) {
                     if (!out.isEmpty()) {
                        out.append(' ');
                     }

                     out.append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
                  }
               }

               return out.toString();
            }
         }
      } else {
         return "--";
      }
   }

   private String cause(String id) {
      return id.startsWith("spell.") ? this.t("spell", this.name("blockclover.hud.move." + id.substring(6))) : this.name(id);
   }

   private String chapter(String key) {
      for (AdminSnapshot.Stage a : this.d.story()) {
         if (a.key().equals(key)) {
            return this.name(a.title());
         }
      }

      return "--";
   }

   private String status(AdminSnapshot.Player p) {
      return this.t(p.online() ? (p.afk() ? "afk" : "playing") : "offline");
   }

   private static int tone(AdminSnapshot.Player p) {
      return p.online() ? (p.afk() ? 15848330 : 9559461) : 12958111;
   }

   private List<AdminPaint.Encounter> encounters(Map<String, Long> counters, String kind) {
      List<AdminPaint.Encounter> rows = new ArrayList<>();
      String start = kind + ".start.";
      counters.forEach(
         (key, tries) -> {
            if (key.startsWith(start)) {
               String id = key.substring(start.length());
               rows.add(
                  new AdminPaint.Encounter(
                     this.name(kind.equals("dungeon") ? "relic.blockclover.dungeon." + id : id),
                     tries,
                     counters.getOrDefault(kind + ".win." + id, 0L),
                     counters.getOrDefault(kind + ".loss." + id, 0L)
                  )
               );
            }
         }
      );
      rows.sort(Comparator.comparingLong(AdminPaint.Encounter::starts).reversed().thenComparing(AdminPaint.Encounter::name));
      return rows;
   }

   private static CloverTexelSurface backdrop() {
      CloverTexelSurface b = new CloverTexelSurface(840, 472);
      StatSheetPaint.panel(b, 0, 0, 840, 472, P, "cover", null, false, 3, 3, false);
      String[] brass = new String[]{"oooooooo.", "ohhllbbdo", "ohlbbbdo.", "olbbrbo..", "olbbbo...", "obbdo....", "obdo.....", "odo......", "oo......."};

      for (int side : new int[]{0, 1}) {
         for (int end : new int[]{0, 1}) {
            for (int y = 0; y < 9; y++) {
               for (int x = 0; x < 9; x++) {
                  int c = switch (brass[y].charAt(x)) {
                     case 'b' -> 9073733;
                     default -> 0;
                     case 'd' -> 5917228;
                     case 'h' -> side + end == 2 ? 5917228 : (side + end == 1 ? 9073733 : 14731918);
                     case 'l' -> side + end == 2 ? 5917228 : 12033120;
                     case 'o' -> P.ink;
                     case 'r' -> 2761238;
                  };
                  if (c != 0) {
                     b.px(side == 1 ? 839 - x : x, end == 1 ? 471 - y : y, c);
                  }
               }
            }
         }
      }

      StatSheetPaint.panel(b, 9, 9, 822, 454, P, "page", null, false, 3, 3, true);
      StatSheetPaint.field(b, 12, 12, 816, 33, new CloverUiThemes.Tones(1319451, 1847333, 2308651, null), "page", 73);
      b.hline(13, 45, 814, P.gold.b());
      b.hline(17, 71, 806, P.gold.b());
      b.hline(20, 428, 800, P.gold.d());

      for (int dir : new int[]{1, -1}) {
         int x = dir == 1 ? 18 : 822;
         StatSheetPaint.vine(b, StatSheetPaint.vinePath(x, 7, dir, 0, 165, 2.0, 44.0, 0.0), P, 42, 11, 30, new int[]{31, 102}, null);
         StatSheetPaint.vine(b, StatSheetPaint.vinePath(x, 464, dir, 0, 108, 1.0, 44.0, 0.0), P, 56, 11, 30, new int[]{49}, null);
      }

      StatSheetPaint.medallion(b, 36, 29, 12, P, 1194021);
      StatSheetPaint.cloverSprig(b, 36, 29, P, null);
      return b;
   }

   private void label(Object value, int x, int y, int w) {
      this.label(value, x, y, w, 16248794);
   }

   private void label(Object value, int x, int y, int w, int colour) {
      this.text(value.toString(), x, y, w, colour, "text", CloverTexelSurface.Align.LEFT, 1);
   }

   private void right(Object value, int x, int y, int w, int colour) {
      this.text(value.toString(), x, y, w, colour, "text", CloverTexelSurface.Align.RIGHT, 1);
   }

   private void tiny(String value, int x, int y, int w, int colour, CloverTexelSurface.Align align) {
      this.text(value.toUpperCase(Locale.ROOT), x, y, w, colour, "micro", align, 1);
   }

   private void text(String str, int x, int y, int w, int colour, String face, CloverTexelSurface.Align align, int scale) {
      CloverTexelSurface.Text o = CloverTexelSurface.Text.of(face).tracking(1).scale(scale).colour(colour).align(align).shadow(1381392);
      if (CloverTexelSurface.measure(str, o) > w) {
         int n = str.length();

         while (n > 0 && CloverTexelSurface.measure(str.substring(0, n) + "...", o) > w) {
            n--;
         }

         str = str.substring(0, n) + "...";
      }

      StatSheetPaint.type(this.s, str, x + (align == CloverTexelSurface.Align.RIGHT ? w : (align == CloverTexelSurface.Align.CENTRE ? w / 2.0 : 0.0)), y, o);
   }

   private boolean hit(String id, int x, int y, int w, int h) {
      this.regions.add(new AdminPaint.Region(id, x, y, w, h));
      return id.equals(this.hover);
   }

   private void button(String id, String label, int x, int y, int w, boolean on) {
      boolean over = this.hit(id, x, y, w, 20);
      StatSheetPaint.button(this.s, x, y, w, 20, P, on ? "on" : (over ? "hover" : "idle"), label.toUpperCase(Locale.ROOT), "text");
   }

   private void meter(int x, int y, int w, long a, long b, int c) {
      this.s.rect(x, y, w, 8, 1381392);
      int n = b > 0L ? Math.clamp(Math.round((w - 2.0) * a / b), 0, w - 2) : 0;
      this.s.rect(x + 1, y + 1, w - 2, 6, 3617836);
      if (n > 0) {
         this.s.rect(x + 1, y + 1, n, 6, CloverTexelSurface.mix(c, 1381392, 0.35));
         this.s.hline(x + 1, y + 1, n, c);
         this.s.hline(x + 1, y + 6, n, CloverTexelSurface.mix(c, 1381392, 0.55));
      }
   }

   private void box(int x, int y, int w, int h, String key, String aside) {
      StatSheetPaint.well(this.s, x, y, w, h, P, 1775894);
      StatSheetPaint.cloverBullet(this.s, x + 10, y + 12, P);
      this.label(this.t(key).toUpperCase(Locale.ROOT), x + 23, y + 10, w - 36, 15848330);
      this.tiny(aside, x + 10, y + 12, w - 20, 12958111, CloverTexelSurface.Align.RIGHT);
      this.s.hline(x + 10, y + 25, w - 20, 5588271);
   }

   private void band(int x, int y, int w, int h, int i, boolean hot) {
      if (hot || i % 2 == 0) {
         this.s.rect(x, y, w, h, hot ? 3425846 : 2565151);
      }
   }

   private void tiles(AdminPaint.Tile... data) {
      for (int i = 0; i < data.length; i++) {
         AdminPaint.Tile tile = data[i];
         int x = 20 + 201 * i;
         int c = tile.colour();
         StatSheetPaint.well(this.s, x, 79, 197, 67, P, 1778975);
         StatSheetPaint.iconAt(
            this.s,
            tile.icon(),
            x + 10,
            88,
            new CloverUiThemes.Tones(CloverTexelSurface.mix(c, 1381392, 0.51), CloverTexelSurface.mix(c, 1381392, 0.24), c, 16248794),
            P,
            true
         );
         this.tiny(this.t(tile.title()), x + 26, 91, 163, c, CloverTexelSurface.Align.LEFT);
         int scale = CloverTexelSurface.measure(tile.value(), "display", 1, 2) <= 175 ? 2 : 1;
         this.text(tile.value(), x + 11, 103, 175, 16248794, "display", CloverTexelSurface.Align.LEFT, scale);
         this.label(tile.note(), x + 11, 129, 175, 12958111);
      }
   }

   private void head(int y, int[] xs, String... keys) {
      for (int i = 0; i < keys.length; i++) {
         this.tiny(this.t(keys[i]), xs[i], y, (i + 1 < xs.length ? xs[i + 1] : 810) - xs[i] - 2, 15848330, CloverTexelSurface.Align.LEFT);
      }
   }

   private void pair(String key, Object value, int x, int y, int w, int colour) {
      int split = (int)(w * 0.56);
      this.label(this.t(key), x, y, split, 12958111);
      this.right(value, x + split, y, w - split, colour);
   }

   private List<AdminPaint.Region> draw(String search, boolean focus, int causePage, String notice, String closeKey) {
      System.arraycopy(BACK.data, 0, this.s.data, 0, this.s.data.length);
      this.text(this.t("title").toUpperCase(Locale.ROOT), 57, 24, 216, 16248794, "display", CloverTexelSurface.Align.LEFT, 1);
      this.tiny(this.t("operators"), 289, 27, 116, 15848330, CloverTexelSurface.Align.LEFT);
      this.tiny(this.t("snapshot", date(this.d.now())), 425, 27, 255, 12958111, CloverTexelSurface.Align.RIGHT);
      this.button("refresh", this.t("refresh"), 695, 19, 88, false);
      this.button("close", "X", 788, 19, 28, false);
      int tabs = this.page.economy() ? 5 : 4;
      int stride = 800 / tabs;
      int w = stride - 2;

      for (int i = 0; i < tabs; i++) {
         int x = 20 + stride * i;
         boolean on = i == (this.page.page() == 5 ? 1 : this.page.page());
         boolean over = this.hit("tab." + i, x, 48, w, 23);
         if (on || over) {
            this.s.rect(x, 48, w, 23, on ? 2704437 : 3223333);
         }

         if (on) {
            this.s.rect(x, 69, w, 2, 9559461);
         } else {
            this.s.vline(x + w, 52, 14, 5654325);
         }

         this.text(this.t(TABS[i]).toUpperCase(Locale.ROOT), x, 55, w, on ? 9559461 : 16248794, "display", CloverTexelSurface.Align.CENTRE, 1);
      }

      switch (this.page.page()) {
         case 0:
            this.overview();
            break;
         case 1:
            this.roster(search, focus);
            break;
         case 2:
            this.story();
            break;
         case 3:
            this.difficulty(causePage);
            break;
         case 4:
            if (this.page.economy()) {
               this.economy();
            }
            break;
         case 5:
            this.detail();
      }

      String help = this.page.page() == 5 ? "profile" : (this.page.page() == 2 && this.page.sort() == 4 ? "levels" : TABS[this.page.page()]);
      this.label(
         !this.hint.isEmpty() ? this.hint : (!notice.isEmpty() ? notice : this.t(help + "_help")),
         24,
         441,
         614,
         this.hint.isEmpty() && notice.isEmpty() ? 12958111 : 9559461
      );
      if (this.page.pages() > 1) {
         if (this.page.index() > 0) {
            this.button("prev", "<", 652, 435, 36, false);
         }

         if (this.page.index() + 1 < this.page.pages()) {
            this.button("next", ">", 781, 435, 36, false);
         }

         this.text(this.page.index() + 1 + " / " + this.page.pages(), 689, 441, 91, 15848330, "text", CloverTexelSurface.Align.CENTRE, 1);
      } else {
         this.tiny(this.t("close", closeKey), 650, 442, 165, 15848330, CloverTexelSurface.Align.RIGHT);
      }

      return List.copyOf(this.regions);
   }

   private void overview() {
      AdminPage.Summary a = this.page.summary();
      this.tiles(
         new AdminPaint.Tile("online", count(a.online()), this.quantity("recorded", a.total()), 9559461, "body"),
         new AdminPaint.Tile(
            "avg_session", a.sessions() > 0L ? this.duration(a.play() / a.sessions()) : "--", this.quantity("sessions", a.sessions()), 7919046, "cooldown"
         ),
         new AdminPaint.Tile("afk_share", pct(a.play() - a.active(), a.play()), this.t("afk_now", count(a.afk())), 15848330, "rest"),
         new AdminPaint.Tile("deaths", count(a.deaths()), this.t("active_for", this.duration(a.active())), 16749697, "health")
      );
      this.box(20, 154, 389, 123, "returns", this.t("utc_day"));

      for (int i = 0; i < Math.min(3, this.d.retention().size()); i++) {
         AdminSnapshot.Retention r = this.d.retention().get(i);
         int y = 191 + i * 27;
         this.label(this.t("day", r.day()), 33, y, 55);
         this.meter(91, y, 162, r.returned(), r.eligible(), new int[]{9559461, 7919046, 9748469}[i]);
         this.right(pct(r.returned(), r.eligible()), 254, y, 48, 9559461);
         this.right(count(r.returned()) + " / " + count(r.eligible()), 305, y, 90, 12958111);
      }

      this.box(417, 154, 403, 123, "bosses", this.t("resolved"));
      List<AdminPaint.Encounter> bosses = this.encounters(this.d.counters(), "boss");
      if (bosses.isEmpty()) {
         this.label(this.t("no_boss"), 432, 209, 352, 12958111);
      }

      for (int i = 0; i < Math.min(3, bosses.size()); i++) {
         AdminPaint.Encounter b = bosses.get(i);
         int y = 191 + i * 27;
         this.label(b.name(), 430, y, 123);
         this.meter(557, y, 94, b.wins(), b.wins() + b.losses(), 7919046);
         this.right(pct(b.wins(), b.wins() + b.losses()), 656, y, 43, 7919046);
         this.right(this.t("results", count(b.wins()), count(b.losses())), 704, y, 103, 12958111);
      }

      this.box(20, 285, 800, 136, "linger", this.t("longest"));
      this.head(319, new int[]{34, 221, 509, 576, 671, 758}, "quest", "objective", "here", "away24", "avg_time", "deaths");
      if (this.d.story().isEmpty()) {
         this.label(this.t("no_current"), 34, 350, 600, 12958111);
      }

      for (int i = 0; i < this.d.story().size(); i++) {
         AdminSnapshot.Stage st = this.d.story().get(i);
         int y = 333 + i * 21;
         boolean hot = this.hit("jump." + st.order(), 27, y, 786, 20);
         if (hot) {
            this.hint = this.name(st.objective());
         }

         this.band(27, y, 786, 20, i, hot);
         this.label(this.name(st.title()), 34, y + 6, 181);
         this.label(this.name(st.objective()), 221, y + 6, 279, 12958111);
         this.label(count(st.here()), 509, y + 6, 60, 7919046);
         this.label(count(st.away()), 576, y + 6, 82, 16749697);
         this.label(this.duration(st.hereActive() / Math.max(1, st.here())), 671, y + 6, 72, 15848330);
         this.label(count(st.deaths()), 758, y + 6, 50);
      }
   }

   private void roster(String search, boolean focus) {
      boolean over = this.hit("find", 20, 81, 271, 24);
      StatSheetPaint.well(this.s, 20, 81, 271, 24, P, !over && !focus ? 1381392 : 1778975);
      this.label(focus ? search + "_" : (search.isEmpty() ? this.t("search") : search), 31, 89, 248, focus ? 9559461 : 12958111);
      this.tiny(this.t("filter_key"), 302, 91, 68, 12958111, CloverTexelSurface.Align.LEFT);
      this.right(this.quantity("matches", this.page.matches()), 371, 89, 323, 7919046);
      this.button("export", this.t("export"), 705, 83, 115, false);
      this.box(20, 113, 800, 308, "register", this.t("sort"));
      int[] xs = new int[]{33, 177, 223, 329, 429, 506, 591, 693, 815};
      int[] ids = new int[]{0, 1, 2, 3, 4, 5, 7, 6};
      String[] columns = new String[]{"name", "lvl", "book", "active", "afk", "deaths", "state", "last_seen"};

      for (int i = 0; i < ids.length; i++) {
         int w = xs[i + 1] - xs[i];
         boolean hot = this.hit("sort." + ids[i], xs[i] - 3, 139, w, 21);
         boolean sorted = ids[i] == this.page.sort();
         this.tiny(
            this.t(columns[i]) + (sorted ? (this.page.descending() ? " -" : " +") : ""),
            xs[i],
            146,
            w - 2,
            hot ? 16248794 : (sorted ? 9559461 : 15848330),
            CloverTexelSurface.Align.LEFT
         );
      }

      if (this.d.players().isEmpty()) {
         this.label(this.t("no_players"), 33, 177, 480, 12958111);
      }

      for (int i = 0; i < this.d.players().size(); i++) {
         AdminSnapshot.Player p = this.d.players().get(i);
         int y = 160 + i * 25;
         boolean hot = this.hit("row." + i, 27, y, 786, 24);
         if (hot) {
            this.hint = this.chapter(p.step());
         }

         this.band(27, y, 786, 24, i, hot);
         Object[] fields = new Object[]{
            p.name(),
            p.level(),
            this.name(p.book()),
            this.duration(p.active()),
            this.duration(p.total() - p.active()),
            p.deaths(),
            this.status(p),
            p.online() ? this.t("now") : date(p.lastSeen())
         };
         int[] colours = new int[]{16248794, 15848330, 7919046, 16248794, 12958111, 16749697, tone(p), 12958111};

         for (int j = 0; j < fields.length; j++) {
            this.label(fields[j], xs[j], y + 8, xs[j + 1] - xs[j] - 6, colours[j]);
         }
      }
   }

   private void story() {
      String[] views = new String[]{"order", "most_away", "longest_here", "most_deaths", "levels"};

      for (int i = 0; i < views.length; i++) {
         this.button("order." + i, this.t(views[i]), 20 + i * 116, 82, 111, this.page.sort() == i);
      }

      this.button("export", this.t("export"), 705, 82, 115, false);
      if (this.page.sort() == 4) {
         this.box(20, 110, 800, 311, "pacing", this.t("including"));
         this.head(144, new int[]{34, 116, 389, 482, 738}, "level", "current", "reached", "mean", "time");
         if (this.page.levels().isEmpty()) {
            this.label(this.t("no_levels"), 34, 175, 360, 12958111);
         }

         for (int i = 0; i < this.page.levels().size(); i++) {
            AdminPage.Level l = this.page.levels().get(i);
            int y = 158 + i * 25;
            this.band(27, y, 786, 24, i, false);
            this.label(l.level(), 34, y + 8, 71, 15848330);
            this.meter(116, y + 8, 186, l.current(), this.page.peak(), 9559461);
            this.right(count(l.current()), 306, y + 8, 51, 9559461);
            this.label(count(l.reached()), 389, y + 8, 83);
            this.meter(482, y + 8, 228, l.average(), this.page.slow(), 7919046);
            this.right(l.reached() > 0 ? this.duration(l.average()) : "--", 715, y + 8, 88, 7919046);
         }
      } else {
         this.box(20, 110, 800, 311, "progress", this.t("distinct"));
         this.head(144, new int[]{34, 311, 378, 527, 581, 637, 690, 765}, "quest_step", "reached", "cleared", "here", "away", "drop", "time_here", "deaths");
         if (this.d.story().isEmpty()) {
            this.label(this.t("no_story"), 34, 179, 640, 12958111);
         }

         for (int i = 0; i < this.d.story().size(); i++) {
            AdminSnapshot.Stage st = this.d.story().get(i);
            int y = 157 + i * 32;
            boolean hot = this.hit("step." + st.order(), 27, y, 786, 31);
            if (hot) {
               this.hint = this.name(st.objective());
            }

            this.band(27, y, 786, 31, i, hot);
            this.label(this.name(st.title()), 34, y + 4, 268);
            this.tiny(this.name(st.objective()), 34, y + 18, 268, 12958111, CloverTexelSurface.Align.LEFT);
            this.label(count(st.reached()), 311, y + 11, 61);
            this.meter(378, y + 11, 92, st.completed(), st.reached(), 9559461);
            this.right(pct(st.completed(), st.reached()), 471, y + 11, 43, 9559461);
            this.label(st.here(), 527, y + 11, 46, 7919046);
            this.label(st.away(), 581, y + 11, 45, 16749697);
            this.label(pct(st.away(), st.reached()), 637, y + 11, 49, 16749697);
            this.label(st.here() > 0 ? this.duration(st.hereActive() / st.here()) : "--", 690, y + 11, 70, 15848330);
            this.label(st.deaths(), 765, y + 11, 45);
         }
      }
   }

   private void heat() {
      boolean wide = this.page.descending();
      this.box(20, 154, 389, 267, "map", this.t("blocks", wide ? 1536 : 128));
      this.button("zoom", this.t(wide ? "local" : "hage"), 198, 157, 90, false);
      List<AdminSnapshot.Cell> legend = this.d.cells().stream().filter(cx -> !cx.dimension().isEmpty()).toList();
      if (legend.isEmpty()) {
         this.label(this.t(wide ? "no_hage" : "no_deaths"), 34, 202, 350, 12958111);
      } else {
         AdminSnapshot.Cell first = legend.getFirst();
         int cols = wide ? 12 : 7;
         int rows = wide ? 15 : 5;
         int size = wide ? 1536 : 128;
         int west = wide ? -10240 : first.x() - 384;
         int north = wide ? -9472 : first.z() - 256;
         int cw = wide ? 15 : 26;
         int ch = wide ? 8 : 23;
         Map<Integer, AdminSnapshot.Cell> bins = new HashMap<>();
         long peak = 1L;

         for (AdminSnapshot.Cell c : this.d.cells()) {
            if (c.dimension().isEmpty()) {
               bins.put(c.z() * cols + c.x(), c);
               peak = Math.max(peak, c.deaths());
            }
         }

         for (int i = 0; i < cols; i++) {
            for (int j = 0; j < rows; j++) {
               AdminSnapshot.Cell cell = bins.get(j * cols + i);
               int bx = 33 + cw * i;
               int by = 186 + ch * j;
               long n = cell == null ? 0L : cell.deaths();
               boolean hot = this.hit("cell." + i + "." + j, bx, by, cw, ch);
               if (hot) {
                  this.hint = this.t(
                     n == 1L ? "cell_one" : "cell", this.name(cell == null ? first.dimension() : cell.area()), west + i * size, north + j * size, n
                  );
               }

               this.s
                  .rect(bx, by, cw - 1, ch - 1, hot ? 13013331 : (n > 0L ? CloverTexelSurface.mix(4663847, 12931126, Math.sqrt((double)n / peak)) : 2959651));
               if (n > 0L && !wide) {
                  this.text(Long.toString(n), bx, by + 8, 25, 16248794, "micro", CloverTexelSurface.Align.CENTRE, 1);
               }
            }
         }

         this.tiny(this.t("north"), 34, 311, 152, 12958111, CloverTexelSurface.Align.LEFT);
         this.tiny(this.name(first.dimension()), 220, 311, 174, 15848330, CloverTexelSurface.Align.RIGHT);

         for (int i = 0; i < legend.size(); i++) {
            AdminSnapshot.Cell cx = legend.get(i);
            this.label(this.name(cx.area()), 225, 191 + i * 23, 121);
            this.right(count(cx.deaths()), 349, 191 + i * 23, 44, 16749697);
         }

         this.label(this.t("hotspot"), 34, 340, 162, 12958111);
         this.text(this.name(first.area()), 34, 355, 350, 15848330, "display", CloverTexelSurface.Align.LEFT, 1);
         this.label(this.name(first.dimension()) + "   X " + first.x() + "   Z " + first.z(), 34, 376, 359, 12958111);
         this.tiny(this.t(wide ? "wider" : "centered"), 34, 398, 355, 12958111, CloverTexelSurface.Align.LEFT);
      }
   }

   private AdminPaint.Tile outcome(String kind, String key, int colour, String icon) {
      long wins = sum(this.d.counters(), kind + ".win");
      long losses = sum(this.d.counters(), kind + ".loss");
      return new AdminPaint.Tile(key, pct(wins, wins + losses), this.t("won_lost", count(wins), count(losses)), colour, icon);
   }

   private void difficulty(int causePage) {
      AdminPage.Summary a = this.page.summary();
      this.tiles(
         new AdminPaint.Tile("deaths", count(a.deaths()), this.t("all_causes"), 16749697, "health"),
         new AdminPaint.Tile(
            "per_hour",
            a.active() > 0L ? String.format(Locale.ROOT, "%.2f", a.deaths() * 3600000.0 / a.active()) : "--",
            this.t("per_active"),
            15848330,
            "cooldown"
         ),
         this.outcome("boss", "boss_wins", 7919046, "melee"),
         this.outcome("dungeon", "clears", 9559461, "grimoire")
      );
      this.heat();
      this.box(417, 154, 403, 111, "causes", this.t("deaths"));
      List<Entry<String, Long>> causes = this.d.causes().entrySet().stream().sorted(Entry.<String, Long>comparingByValue().reversed()).toList();
      if (causes.size() > 3) {
         this.button("cause", this.t("more"), 689, 157, 66, false);
      }

      for (int i = 0; i < 3 && causePage * 3 + i < causes.size(); i++) {
         Entry<String, Long> e = causes.get(causePage * 3 + i);
         int y = 190 + 24 * i;
         this.label(this.cause(e.getKey()), 430, y, 145);
         this.meter(580, y, 159, e.getValue(), causes.getFirst().getValue(), 16749697);
         this.right(count(e.getValue()), 742, y, 62, 16248794);
         if (this.hit("cause." + i, 426, y - 6, 385, 22)) {
            this.hint = this.cause(e.getKey());
         }
      }

      boolean runs = this.page.sort() == 1;
      this.box(417, 273, 403, 148, runs ? "runs" : "bosses", "");
      this.button("kind", this.t(runs ? "boss" : "dungeons"), 715, 276, 93, false);
      this.head(306, new int[]{430, 578, 635, 689, 762}, "encounter", "tries", "wins", "losses", "won");
      List<AdminPaint.Encounter> list = this.encounters(this.d.counters(), runs ? "dungeon" : "boss");
      if (list.isEmpty()) {
         this.label(this.t("no_attempts"), 430, 335, 370, 12958111);
      }

      for (int ix = 0; ix < 5 && this.page.index() * 5 + ix < list.size(); ix++) {
         AdminPaint.Encounter row = list.get(this.page.index() * 5 + ix);
         int y = 319 + 19 * ix;
         this.band(424, y, 389, 18, ix, false);
         this.label(row.name(), 430, y + 5, 138);
         this.label(row.starts(), 578, y + 5, 52, 12958111);
         this.label(row.wins(), 635, y + 5, 47, 9559461);
         this.label(row.losses(), 689, y + 5, 64, 16749697);
         this.label(pct(row.wins(), row.wins() + row.losses()), 762, y + 5, 47, 7919046);
         if (this.hit("fight." + ix, 425, y, 387, 18)) {
            this.hint = row.name();
         }
      }
   }

   private void rerolls(Map<String, Long> c, int y) {
      this.box(20, y, 425, 149, "rerolls", this.t("source"));
      int[] xs = new int[]{33, 130, 191, 249, 310, 372, 437};
      this.head(y + 35, xs, "type", "drops", "shop", "packs", "given", "revoked");
      String[] kinds = new String[]{"grimoire", "race", "status"};
      String[] sources = new String[]{"drop", "bought", "pack", "admin", "refund"};
      int[] colours = new int[]{9559461, 15848330, 9748469, 12958111, 16749697};

      for (int i = 0; i < 3; i++) {
         int top = y + 49 + i * 30;
         this.band(27, top, 411, 28, i, false);
         this.label(this.t(i == 0 ? "book" : kinds[i]), 33, top + 10, 93);

         for (int j = 0; j < sources.length; j++) {
            this.label(count(c.getOrDefault("reroll." + sources[j] + "." + kinds[i], 0L)), xs[j + 1], top + 10, 54, colours[j]);
         }
      }
   }

   private void economy() {
      Map<String, Long> c = this.d.counters();
      long earned = sum(c, "essence.in");
      long spent = sum(c, "essence.out");
      this.tiles(
         new AdminPaint.Tile("essence_in", count(earned), this.t("all_credits"), 7919046, "mana"),
         new AdminPaint.Tile("essence_out", count(spent), this.t("spend"), 15848330, "cost"),
         new AdminPaint.Tile("drop_rolls", count(sum(c, "reroll.drop")), this.t("claimed"), 9559461, "regen"),
         new AdminPaint.Tile("paid", count(sum(c, "reroll.bought") + sum(c, "reroll.pack")), this.t("shop_packs"), 9748469, "gem")
      );
      this.rerolls(c, 154);
      this.box(20, 311, 425, 110, "scrolls", this.t("casts", count(sum(c, "scroll.used"))));
      List<String> scrolls = c.keySet()
         .stream()
         .filter(k -> k.startsWith("scroll.used."))
         .sorted(Comparator.comparingLong(c::get).reversed().thenComparing(k -> (String)k))
         .toList();
      if (scrolls.isEmpty()) {
         this.label(this.t("no_scrolls"), 34, 351, 385, 12958111);
      }

      for (int i = 0; i < 4 && this.page.index() * 4 + i < scrolls.size(); i++) {
         String k = scrolls.get(this.page.index() * 4 + i);
         int y = 344 + i * 18;
         this.label(this.name("relic.blockclover." + k.substring(12)), 33, y, 197);
         this.meter(237, y, 132, c.get(k), c.get(scrolls.getFirst()), 9748469);
         this.right(count(c.get(k)), 370, y, 61, 16248794);
      }

      this.box(453, 154, 367, 267, "essence", this.t("change"));
      List<String> lines = c.keySet()
         .stream()
         .filter(k -> k.startsWith("essence."))
         .sorted(
            Comparator.<String, Boolean>comparing(k -> !k.startsWith("essence.in."))
               .thenComparing(Comparator.comparingLong(c::get).reversed())
               .thenComparing(k -> (String)k)
         )
         .toList();
      if (lines.isEmpty()) {
         this.label(this.t("no_changes"), 466, 195, 325, 12958111);
      }

      int pitch = lines.size() > 10 ? 17 : 20;

      for (int i = 0; i < Math.min(lines.size(), 12); i++) {
         String key = lines.get(i);
         String id = key.substring(key.lastIndexOf(46) + 1);
         boolean incoming = key.startsWith("essence.in.");
         int y = 185 + pitch * i;
         int colour = incoming ? 7919046 : 15848330;
         this.label(this.t(!id.equals("race") && !id.equals("status") ? id : "buy_" + id), 466, y, 141);
         this.meter(607, y, 106, c.get(key), Math.max(earned, spent), colour);
         this.right((incoming ? "+" : "-") + count(c.get(key)), 717, y, 88, colour);
      }

      this.s.hline(465, 389, 341, P.gold.d());
      this.pair("net", (earned >= spent ? "+" : "") + count(earned - spent), 466, 399, 339, earned >= spent ? 9559461 : 16749697);
   }

   private void detail() {
      AdminSnapshot.Player p = this.d.players().getFirst();
      this.button("back", this.t("back"), 20, 82, 102, false);
      this.text(p.name(), 135, 87, 198, 16248794, "display", CloverTexelSurface.Align.LEFT, 1);
      this.label(this.status(p), 340, 87, 84, tone(p));
      String[] types = new String[]{"profile", "activity", "player_progress", "rewards"};

      for (int i = 0; i < types.length; i++) {
         this.button("view." + i, this.t(types[i]), 428 + i * 99, 82, 95, this.page.sort() == i);
      }

      switch (this.page.sort()) {
         case 1:
            this.activity(p);
            break;
         case 2:
            this.progression(p);
            break;
         case 3:
            this.rewards(p.counters());
            break;
         default:
            this.profile(p);
      }
   }

   private void profile(AdminSnapshot.Player p) {
      Map<String, Long> c = p.counters();
      this.box(20, 112, 388, 150, "character", this.t("level_n", p.level()));
      this.pair("book", this.name(p.book()), 34, 148, 360, 7919046);
      this.pair("race", this.name("blockclover.race." + p.race()), 34, 170, 360, 16248794);
      this.pair("social", this.name("blockclover.class." + p.status()), 34, 192, 360, 16248794);
      this.pair("area", this.name(p.area()), 34, 214, 360, 16248794);
      this.pair("first_seen", date(p.firstSeen()), 34, 236, 360, 16248794);
      this.box(417, 112, 403, 150, "time_game", this.quantity("sessions", p.sessions()));
      this.pair("connected", this.duration(p.total()), 431, 148, 374, 16248794);
      this.pair("active", this.duration(p.active()), 431, 170, 374, 9559461);
      this.pair("afk", this.duration(p.total() - p.active()), 431, 192, 374, 15848330);
      this.pair("last_seen", p.online() ? this.t("now") : date(p.lastSeen()), 431, 214, 374, 12958111);
      this.pair("deaths", p.deaths(), 431, 236, 374, 16749697);
      this.box(20, 270, 388, 151, "story", this.t("quit_below"));
      this.text(this.chapter(p.step()), 34, 307, 360, 15848330, "display", CloverTexelSurface.Align.LEFT, 1);
      AdminSnapshot.Stage st = this.d.story().stream().filter(ax -> ax.key().equals(p.step())).findFirst().orElse(null);
      String objective = st == null ? "--" : this.name(st.objective());
      this.label(objective, 34, 327, 360);
      if (this.hit("objective", 32, 319, 362, 23)) {
         this.hint = objective;
      }

      this.label(this.t("step_time", this.duration(p.steps().getOrDefault(p.step(), 0L))), 34, 351, 360, 7919046);
      this.s.hline(34, 371, 360, P.gold.d());
      this.label(this.t("last_quit"), 34, 385, 98, 12958111);
      this.label(this.chapter(p.quitStep()), 134, 385, 260);
      if (this.hit("quit", 32, 377, 362, 22)) {
         for (AdminSnapshot.Stage a : this.d.story()) {
            if (a.key().equals(p.quitStep())) {
               this.hint = this.name(a.objective());
            }
         }
      }

      if (!this.page.economy()) {
         this.drops(c, 417, 270, 403);
      } else {
         this.box(417, 270, 403, 151, "rewards", this.t("lifetime"));
         this.pair("from_drops", this.quantity("n_rolls", sum(c, "reroll.drop")), 431, 306, 374, 9559461);
         this.pair("bought", this.quantity("n_rolls", sum(c, "reroll.bought")), 431, 328, 374, 15848330);
         this.pair("website_packs", this.quantity("n_rolls", sum(c, "reroll.pack")), 431, 350, 374, 9748469);
         this.pair("essence_in", count(sum(c, "essence.in")), 431, 372, 374, 7919046);
         this.pair("essence_out", count(sum(c, "essence.out")), 431, 394, 374, 12958111);
      }
   }

   private void activity(AdminSnapshot.Player p) {
      this.box(20, 112, 368, 309, "recent_sessions", "UTC");
      this.head(146, new int[]{34, 150, 230, 307}, "started", "time", "active", "afk");

      for (int i = 0; i < p.recentSessions().size(); i++) {
         AdminSnapshot.Session r = p.recentSessions().get(i);
         int y = 166 + 20 * i;
         this.label(date(r.start()), 34, y, 116);
         this.label(this.duration(r.end() - r.start()), 150, y, 76);
         this.label(this.duration(r.active()), 230, y, 73, 9559461);
         this.label(this.duration(r.end() - r.start() - r.active()), 307, y, 70, 15848330);
      }

      this.box(396, 112, 424, 309, "recent_deaths", this.t("death_where"));
      if (p.recentDeaths().isEmpty()) {
         this.label(this.t("no_recent_death"), 410, 151, 360, 12958111);
      }

      for (int i = 0; i < p.recentDeaths().size(); i++) {
         AdminSnapshot.Death r = p.recentDeaths().get(i);
         int y = 151 + 22 * i;
         this.label(this.cause(r.cause()), 410, y, 99, 16749697);
         this.label(this.name(r.area().isEmpty() ? r.dimension() : r.area()), 512, y, 142);
         this.right(r.x() + " " + r.y() + " " + r.z(), 655, y, 150, 12958111);
         if (this.hit("death." + i, 405, y - 5, 405, 20)) {
            this.hint = date(r.at()) + " UTC   " + this.cause(r.cause()) + "   " + this.name(r.dimension());
         }
      }
   }

   private void progression(AdminSnapshot.Player p) {
      this.box(20, 112, 388, 309, "per_level", this.t("active"));
      this.box(417, 112, 403, 309, "steps", this.t("active"));
      long peak = this.page.peak();
      int y = 149;

      for (Entry<Integer, Long> e : p.levels().entrySet()) {
         this.label(this.t("level_n", e.getKey()), 34, y, 90);
         this.meter(125, y, 176, e.getValue(), peak, 9559461);
         this.right(this.duration(e.getValue()), 307, y, 86, 16248794);
         y += 26;
      }

      y = 149;

      for (Entry<String, Long> e : p.steps().entrySet()) {
         String line = this.d.story().stream().filter(a -> a.key().equals(e.getKey())).findFirst().map(a -> this.name(a.objective())).orElse(e.getKey());
         this.label(line, 431, y, 282);
         this.right(this.duration(e.getValue()), 718, y, 87, 7919046);
         if (this.hit("progress." + y, 430, y - 7, 380, 23)) {
            this.hint = line;
         }

         y += 26;
      }
   }

   private void drops(Map<String, Long> c, int x, int y, int w) {
      this.box(x, y, w, 151, "earned_rerolls", this.t("lifetime"));
      this.pair("book", count(c.getOrDefault("reroll.drop.grimoire", 0L)), x + 14, y + 37, w - 28, 9559461);
      this.pair("race", count(c.getOrDefault("reroll.drop.race", 0L)), x + 14, y + 60, w - 28, 9559461);
      this.pair("status", count(c.getOrDefault("reroll.drop.status", 0L)), x + 14, y + 83, w - 28, 9559461);
      this.s.hline(x + 14, y + 105, w - 28, P.gold.d());
      this.pair("total", count(sum(c, "reroll.drop")), x + 14, y + 120, w - 28, 9559461);
   }

   private void rewards(Map<String, Long> c) {
      if (this.page.economy()) {
         this.rerolls(c, 112);
         this.box(20, 269, 425, 152, "essence", this.t("lifetime"));
         this.pair("credit", count(sum(c, "essence.in")), 34, 317, 395, 7919046);
         this.pair("debit", count(sum(c, "essence.out")), 34, 348, 395, 15848330);
         this.pair("scrolls", count(sum(c, "scroll.used")), 34, 379, 395, 9748469);
      } else {
         this.drops(c, 20, 112, 425);
         this.box(20, 269, 425, 152, "scrolls", this.t("lifetime"));
         this.pair("total", count(sum(c, "scroll.used")), 34, 307, 395, 9748469);
         List<String> mostUsed = c.keySet()
            .stream()
            .filter(k -> k.startsWith("scroll.used."))
            .sorted(Comparator.comparingLong(c::get).reversed().thenComparing(k -> (String)k))
            .limit(3L)
            .toList();

         for (int i = 0; i < mostUsed.size(); i++) {
            String k = mostUsed.get(i);
            this.label(this.name("relic.blockclover." + k.substring(12)), 34, 333 + i * 26, 221, 12958111);
            this.right(count(c.get(k)), 255, 333 + i * 26, 174, 12958111);
         }
      }

      this.box(453, 112, 367, 309, "encounters", this.t("win_loss"));
      List<AdminPaint.Encounter> rows = this.encounters(c, "boss");
      rows.addAll(this.encounters(c, "dungeon"));
      if (rows.isEmpty()) {
         this.label(this.t("no_attempt"), 466, 153, 335, 12958111);
      }

      for (int i = 0; i < 10 && this.page.index() * 10 + i < rows.size(); i++) {
         AdminPaint.Encounter a = rows.get(this.page.index() * 10 + i);
         this.label(a.name(), 466, 153 + i * 26, 184, 12958111);
         this.right(this.t(a.starts() == 1L ? "attempts_one" : "attempts", a.wins(), a.losses(), a.starts()), 656, 153 + i * 26, 150, 16248794);
      }
   }

   record Encounter(String name, long starts, long wins, long losses) {
   }

   @FunctionalInterface
   interface Lang {
      String tr(String var1, Object... var2);
   }

   record Region(String id, int x, int y, int w, int h) {
   }

   record Tile(String title, String value, String note, int colour, String icon) {
   }
}
