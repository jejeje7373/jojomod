package com.blockclover.client.ui.raceroll;

import com.blockclover.client.ui.CloverTexelFrame;
import com.blockclover.client.ui.paint.CloverTexelSurface;
import com.blockclover.client.ui.paint.CloverUiThemes;
import com.blockclover.client.ui.paint.StatSheetLayout;
import com.blockclover.client.ui.paint.StatSheetPaint;
import com.blockclover.client.ui.roll.GrimoireRollPaint;
import com.blockclover.client.ui.roll.GrimoireRollRules;
import com.blockclover.stats.StatRules;
import com.blockclover.stats.StatsTable;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;
import org.jspecify.annotations.Nullable;

public final class RaceRollView {
   private static final String K = "blockclover.screen.race_roll.";
   private static final double TAU = Math.PI * 2;
   private static final double LOGO_IN = 0.06;
   private static final int[] MIN = new int[]{840, 472};
   private static final int ROW = 16;
   private static final int BURST_STEP = 14;
   private static final Set<String> TRAITS_IN_GAME = Set.of();
   private static final Map<String, Double> SPECIAL = Map.of("common", 0.35, "uncommon", 0.5, "rare", 0.8, "legendary", 0.8, "mythical", 1.0);
   private final StatsTable D;
   private final StatSheetLayout.Lang Lg;
   private final StatSheetPaint.Pal P;
   private final RaceRollArt A;
   private final List<RaceRollView.Item> RACES;
   private final Map<String, CloverUiThemes.Tones> RACE_TONES;
   private final Map<String, CloverUiThemes.Tones> CLASS_TONES;
   private final CloverUiThemes.Tones goldTones;
   private final CloverUiThemes.Tones dimTones;
   private final Map<Character, Integer> cloverPal;
   private final Map<String, RaceRollView.Wheel> wheels = new HashMap<>();
   private final int LBL;
   private final int VAL;
   public double t;
   public String phase = "intro";
   public String tab = "overview";
   @Nullable
   public String hover;
   @Nullable
   public RaceRollView.Roll roll;
   @Nullable
   public RaceRollView.Result result;
   public double rest;
   @Nullable
   public String notice;
   private boolean dirtyLeft = true;
   private int W = MIN[0];
   private int H = MIN[1];
   private int texel = 1;
   private int ww;
   private int wh;
   private int extra;
   private int[] left;
   private int[] right;
   private int bannerCx;
   private int bannerY;
   private int cloverCx;
   private int cloverCy;
   private int cloverMedal;
   private int lgX;
   private int lgY;
   private int lgW;
   private int lgRow;
   private int actCx;
   private int actY;
   private int actW;
   private int actH;
   private int tabsX;
   private int tabsY;
   private int tabsH;
   private int contentX;
   private int contentW;
   private int heroCx;
   private int heroCy;
   private int heroR;
   private int footerY;
   private int[] PG;
   private int[] LEFT_IN;
   private int rgCx;
   private int rgCy;
   private int r0;
   private int r1;
   private int orbit;
   private int labelR;
   private int medal;
   private int my;
   private int ry;
   @Nullable
   private CloverTexelSurface base;
   @Nullable
   private CloverTexelSurface cLeft;
   private List<StatSheetLayout.Region> regionsLeft = List.of();
   private final Map<String, RaceRollView.PageOut> pages = new HashMap<>();
   private final Map<String, RaceRollView.LayerDef> defs = new HashMap<>();
   private final Map<String, CloverTexelSurface> layers = new HashMap<>();
   private final Deque<String> warm = new ArrayDeque<>();

   public RaceRollView(StatsTable table, StatSheetLayout.Lang lang) {
      this.D = table;
      this.Lg = lang;
      this.P = StatSheetLayout.pal();
      this.A = RaceRollArt.get();
      this.RACE_TONES = this.A.raceTones();
      this.CLASS_TONES = this.A.classTones();
      this.RACES = RaceRollScreenRules.ordered(table).stream().map(this::raceItem).toList();
      this.goldTones = new CloverUiThemes.Tones(this.P.gold.d(), this.P.gold.b(), this.P.gold.l(), this.P.gold.hOrL());
      this.dimTones = new CloverUiThemes.Tones(this.P.goldDim.d(), this.P.goldDim.b(), this.P.goldDim.l(), this.P.goldDim.l());
      CloverUiThemes.Tones leaf = this.P.leaf;
      this.cloverPal = Map.of(
         'o',
         this.P.ink,
         '1',
         leaf.d(),
         '2',
         leaf.b(),
         '3',
         leaf.l(),
         '4',
         leaf.hOrL(),
         '5',
         CloverTexelSurface.shade(leaf.hOrL(), 0.35),
         '6',
         CloverTexelSurface.shade(leaf.hOrL(), 0.6)
      );
      int lbl = 0;

      for (RaceRollScreenRules.Metric m : RaceRollScreenRules.METRICS) {
         lbl = Math.max(lbl, CloverTexelSurface.measure(this.metricName(m.id()), "display", null, 1));
      }

      this.LBL = lbl;
      this.VAL = CloverTexelSurface.measure("+00%", "display", null, 1);
   }

   private String tr(String key, Object... args) {
      return this.Lg.tr("blockclover.screen.race_roll." + key, args);
   }

   private RaceRollView.Item raceItem(StatsTable.Race r) {
      return new RaceRollView.Item(r.id(), r.odds(), r.rarity(), this.Lg.tr("blockclover.race." + r.id()), r, null);
   }

   private RaceRollView.Item classItem(StatsTable.RaceClass c) {
      return new RaceRollView.Item(c.id(), c.odds(), null, this.Lg.tr("blockclover.class." + c.id()), null, c);
   }

   private StatsTable.Race race(String id) {
      return StatRules.findRace(this.D, id);
   }

   private RaceRollView.Item raceItem(String id) {
      for (RaceRollView.Item r : this.RACES) {
         if (r.id().equals(id)) {
            return r;
         }
      }

      return this.RACES.get(0);
   }

   private static String up(String s) {
      return s.toUpperCase(Locale.ROOT);
   }

   private CloverUiThemes.Tones toneOf(RaceRollView.Item r) {
      CloverUiThemes.Tones t = this.RACE_TONES.get(r.id());
      if (t == null) {
         t = this.CLASS_TONES.get(r.id());
      }

      return t != null ? t : this.P.rarity.get(r.rarity());
   }

   private Map<Character, Integer> six(CloverUiThemes.Tones T) {
      Map<Character, Integer> p = new HashMap<>();
      p.put('o', this.P.ink);
      p.put('1', CloverTexelSurface.shade(T.d(), -0.4));
      p.put('2', T.d());
      p.put('3', T.b());
      p.put('4', T.l());
      p.put('5', T.hOrL());
      p.put('6', CloverTexelSurface.shade(T.hOrL(), 0.5));
      return p;
   }

   private Map<Character, Integer> logoPal(RaceRollView.Item r) {
      Map<Character, Integer> p = this.six(this.toneOf(r));
      p.putAll(this.A.logoAccents().getOrDefault(r.id(), Map.of()));
      return p;
   }

   private Map<Character, Integer> markPal(RaceRollView.Item c) {
      Map<Character, Integer> p = this.six(this.toneOf(c));
      p.putAll(this.A.classAccents().getOrDefault(c.id(), Map.of()));
      return p;
   }

   private int faceOf(RaceRollView.Item r) {
      return CloverTexelSurface.shade(this.toneOf(r).d(), -0.6);
   }

   private int glowOf(String id) {
      return !id.equals("spin") && !this.raceItem(id).rarity().equals("common") ? this.toneOf(this.raceItem(id)).l() : this.P.gold.hOrL();
   }

   private RaceRollView.Wheel wheelOf(@Nullable StatsTable.Race r) {
      return this.wheels.computeIfAbsent(r != null ? r.id() : "race", k -> new RaceRollView.Wheel(r));
   }

   private String[] markOf(RaceRollView.Wheel w, int k) {
      return w.race != null ? this.A.classMarks().get(w.items.get(k).id()) : this.A.raceLogos().get(w.items.get(k).id());
   }

   private Map<Character, Integer> markPalOf(RaceRollView.Wheel w, int k) {
      return w.race != null ? this.markPal(w.items.get(k)) : this.logoPal(w.items.get(k));
   }

   private int markFaceOf(RaceRollView.Wheel w, int k) {
      return w.race != null ? this.faceOf(this.raceItem(w.race.id())) : this.faceOf(w.items.get(k));
   }

   static String pct(double p) {
      return GrimoireRollRules.pctLabel(p);
   }

   private static String fmtMult(double n) {
      return "x" + StatSheetLayout.fixed(n, 2);
   }

   private String chanceWords(double p) {
      if (p < 0.5) {
         return this.tr("n_in", "1", String.format(Locale.US, "%,d", RaceRollScreenRules.oneIn(p)));
      } else {
         long[] best = new long[]{1L, 1L};

         for (int d = 2; d <= 10; d++) {
            long n = Math.round(p * d);
            if (Math.abs((double)n / d - p) < Math.abs((double)best[0] / best[1] - p) - 1.0E-9) {
               best = new long[]{n, d};
            }
         }

         return this.tr("n_in", String.valueOf(best[0]), String.valueOf(best[1]));
      }
   }

   private double breath() {
      return 0.5 + 0.5 * StrictMath.sin(this.t * (Math.PI * 2) / 3.2);
   }

   double rollT() {
      return this.roll != null ? this.t - this.roll.at : 0.0;
   }

   @Nullable
   private String shownRace() {
      return this.result != null ? this.result.race() : (this.phase.equals("intro") && !this.tab.equals("overview") ? this.tab : null);
   }

   @Nullable
   String pickOf(RaceRollView.Roll ro) {
      return ro.wheel.race != null ? ro.cls : ro.race;
   }

   public int stepNow() {
      return this.result == null ? 1 : (this.result.cls() != null ? 3 : 2);
   }

   private boolean ranked() {
      return this.result != null && this.race(this.result.race()).ranked();
   }

   public List<String> tabList() {
      List<String> ids = new ArrayList<>();
      ids.add(this.result != null ? "result" : "overview");

      for (RaceRollView.Item r : this.RACES) {
         ids.add(r.id());
      }

      return ids;
   }

   private String metricName(String id) {
      int dot = id.indexOf(46);
      if (dot < 0) {
         return this.tr("m_" + id);
      } else {
         String name = this.Lg.tr("blockclover.stat." + id.substring(dot + 1));
         return this.tr(id.startsWith("pts") ? "m_pts" : "m_cap", name.substring(name.lastIndexOf(32) + 1));
      }
   }

   private static String fmtDelta(RaceRollScreenRules.Row row) {
      return row.kind().equals("cap")
         ? StatSheetLayout.num(row.value())
         : (row.delta() > 0.0 ? "+" : "-")
            + (row.kind().equals("pts") ? StatSheetLayout.num(Math.abs(row.delta())) : Math.round(Math.abs(row.delta()) * 100.0) + "%");
   }

   private RaceRollView.Trait traitOf(RaceRollView.Item r) {
      String trait = this.Lg.tr("blockclover.screen.stats.trait." + r.id());
      String[] parts = trait.split(":", -1);
      String body = strip(String.join(":", Arrays.copyOfRange(parts, 1, parts.length)));
      return new RaceRollView.Trait(
         strip(parts[0]),
         body.isEmpty() ? "" : Character.toUpperCase(body.charAt(0)) + body.substring(1),
         !trait.toLowerCase(Locale.ROOT).startsWith("no trait")
      );
   }

   private static String strip(String x) {
      return x.replaceAll("\\s*\\(.*?\\)", "").trim();
   }

   private String rarityWord(RaceRollView.Item r) {
      return up(this.Lg.tr("blockclover.screen.stats.rarity." + r.rarity()));
   }

   public boolean resize(int windowW, int windowH) {
      int t = CloverTexelFrame.menu(windowW, windowH, 1).t();
      int w = 840;
      int h = 472;
      int rw = (int)Math.ceil((double)windowW / t / 2.0) * 2;
      int rh = (int)Math.ceil((double)windowH / t / 2.0) * 2;
      if (this.base != null && w == this.W && h == this.H && rw == this.ww && rh == this.wh && t == this.texel) {
         return false;
      } else {
         this.texel = t;
         this.W = w;
         this.H = h;
         this.ww = rw;
         this.wh = rh;
         this.layout();
         this.base = this.paintBase();
         this.pages.clear();
         this.defs.clear();
         this.layers.clear();
         this.warm.clear();
         this.dirtyLeft = true;
         this.warm.add(this.pointerLayer());
         this.warm.add(this.discHalo("spin", this.r1, 34).key());
         this.warmWheel(this.wheelOf(null));
         return true;
      }
   }

   public static int fit(int px, int k, int t) {
      return MIN[k];
   }

   private void layout() {
      int dh = this.H - MIN[1];
      int lw = 286 + (int)Math.round((this.W - MIN[0]) * 0.3);
      this.left = new int[]{14, 14, lw, this.H - 28};
      this.right = new int[]{lw + 24, 14, this.W - lw - 38, this.H - 28};
      int cx = this.left[0] + (lw >> 1);
      int ay = this.H - 92;
      int ly = ay - 14 - 140;
      int room = ly - 16 - 74;
      this.extra = dh;
      this.bannerCx = cx;
      this.bannerY = 38;
      this.cloverCx = cx;
      this.cloverCy = 74 + (room >> 1);
      this.cloverMedal = Math.min(64, room - 26 >> 1);
      this.lgX = 24;
      this.lgY = ly;
      this.lgW = lw - 20;
      this.lgRow = 28;
      this.actCx = cx;
      this.actY = ay;
      this.actW = 190;
      this.actH = 30;
      this.tabsX = this.right[0] + 12;
      this.tabsY = 22;
      this.tabsH = 17;
      this.contentX = this.right[0] + 10;
      this.contentW = this.right[2] - 20;
      this.heroCx = this.right[0] + (this.right[2] >> 1);
      this.heroCy = 70;
      this.heroR = 18;
      this.footerY = this.H - 48;
      this.PG = new int[]{this.right[0] + 4, 18, this.right[2] - 8, this.H - 36};
      this.LEFT_IN = new int[]{18, 18, lw - 8, this.H - 36};
      this.r1 = Math.min(180, (int)Math.floor(Math.min(this.ww, this.wh) * 0.36));
      this.r0 = this.r1 - (int)Math.round(this.r1 * 0.15);
      this.rgCx = this.ww >> 1;
      this.rgCy = (this.wh >> 1) + 4;
      this.orbit = this.r1 + 9;
      this.labelR = this.r1 + 26;
      this.medal = (int)Math.round(this.r0 * 0.5);
      this.my = (this.wh >> 1) + 4 - (int)Math.round(this.r0 * 0.16);
      this.ry = (this.wh >> 1) + 4 + (int)Math.round(this.r0 * 0.42);
   }

   public int sheetW() {
      return this.W;
   }

   public int sheetH() {
      return this.H;
   }

   public int texel() {
      return this.texel;
   }

   public int rollerW() {
      return this.ww;
   }

   public int rollerH() {
      return this.wh;
   }

   public int[] pageRect() {
      return (int[])this.PG.clone();
   }

   private static int type(CloverTexelSurface s, String text, double x, int y, CloverTexelSurface.Text o) {
      return StatSheetPaint.type(s, text, x, y, o);
   }

   private CloverTexelSurface.Text txt() {
      return CloverTexelSurface.Text.of("text").colour(this.P.text).shadow(this.P.textShadow);
   }

   private CloverTexelSurface.Text note() {
      return this.txt().colour(this.P.textMute).shadow(null);
   }

   private CloverTexelSurface.Text disp() {
      return CloverTexelSurface.Text.of("display").colour(this.P.text).shadow(this.P.textShadow).tracking(1);
   }

   private static int measure(String text, String face, @Nullable Integer tracking) {
      return CloverTexelSurface.measure(text, face, tracking, 1);
   }

   private void rule(CloverTexelSurface s, int x, int y, int w, String label, @Nullable String right) {
      StatSheetPaint.rule(s, x, y, w - (right != null ? measure(right, "text", null) + 6 : 0), label, this.P, null, null, "display");
      if (right != null) {
         type(s, right, x + w, y - 1, this.note().align(CloverTexelSurface.Align.RIGHT).colour(this.P.textDim));
      }
   }

   private void keycap(CloverTexelSurface s, int x, int y, int w, String key) {
      RaceRollPaint.keycap(s, x, y, w, key, this.P);
   }

   private static int pillWidth(String text, String face) {
      return measure(text, face, 1) + 10;
   }

   private int pill(CloverTexelSurface s, String text, int x, int y, CloverUiThemes.Tones T, String face) {
      int w = pillWidth(text, face);
      int c = CloverTexelSurface.capOf(face, 1);
      int m = c >> 1;
      s.rect(x + 1, y - 3, w - 2, c + 6, this.P.ink);
      s.rect(x, y - 2, w, c + 4, this.P.ink);
      s.rect(x + 1, y - 2, w - 2, c + 4, T.b());
      s.hline(x + 1, y - 2, w - 2, T.l());
      s.dither(x + 1, y + m, w - 2, 2, T.d(), 0.5, 41);
      s.rect(x + 1, y + m + 2, w - 2, c - m, T.d());
      type(s, text, x + 5, y, CloverTexelSurface.Text.of(face).colour(T.hOrL()).tracking(1).shadow(CloverTexelSurface.shade(T.d(), -0.5)));
      return w;
   }

   private void logoMedal(CloverTexelSurface s, int cx, int cy, int r, RaceRollView.Item rc) {
      StatSheetPaint.medallion(s, cx, cy, r, this.P, this.faceOf(rc));
      RaceRollPaint.sprite(s, cx, cy, this.A.raceLogos().get(rc.id()), this.logoPal(rc));
   }

   private void paintCue(CloverTexelSurface s, int cx, int y, int at, boolean rank) {
      String[] parts = new String[]{this.tr("step_race"), rank ? this.tr("step_rank") : this.tr("step_class")};
      int link = 14;
      int[] w = new int[]{12 + measure(parts[0], "text", 1), 12 + measure(parts[1], "text", 1)};
      int x = (int)Math.round(cx - (w[0] + w[1] + link + 8) / 2.0);

      for (int i = 0; i < 2; i++) {
         boolean done = i + 1 < at;
         boolean on = i + 1 == at;
         RaceRollPaint.gem(s, x + 4, y + 4, 4, done ? this.P.leaf : (on ? this.goldTones : this.dimTones), this.P.ink);
         type(
            s,
            parts[i],
            x + 12,
            y,
            CloverTexelSurface.Text.of("text").tracking(1).colour(done ? this.P.up : (on ? this.P.gold.hOrL() : this.P.textMute)).shadow(this.P.ink)
         );
         x += w[i] + 4;
         if (i == 0) {
            for (int d = 0; d < link; d += 2) {
               s.px(x + d, y + 3, at > 1 ? this.P.gold.b() : this.P.goldDim.b());
            }

            x += link + 4;
         }
      }
   }

   private CloverTexelSurface paintBase() {
      return RaceRollPaint.book(this.W, this.H, this.left, this.right, this.footerY, this.P);
   }

   private void paintLeft() {
      CloverTexelSurface s = new CloverTexelSurface(this.W, this.H);
      System.arraycopy(this.base.data, 0, s.data, 0, s.data.length);
      List<StatSheetLayout.Region> regs = new ArrayList<>();
      RaceRollPaint.banner(s, this.bannerCx, this.bannerY, this.tr("title"), this.P);
      StatSheetPaint.medallion(s, this.bannerCx, this.bannerY - 4, 11, this.P, this.P.medal);
      RaceRollPaint.sprite(s, this.bannerCx, this.bannerY - 4, this.A.cloverSmall(), this.cloverPal);
      StatSheetPaint.medallion(s, this.cloverCx, this.cloverCy, this.cloverMedal, this.P, this.P.medal);
      String lit = this.shownRace();
      this.rule(s, this.lgX, this.lgY - 14, this.lgW, this.tr("chances"), this.tr("chances_note"));

      for (int i = 0; i < this.RACES.size(); i++) {
         RaceRollView.Item r = this.RACES.get(i);
         int y = this.lgY + i * this.lgRow;
         CloverUiThemes.Tones T = this.toneOf(r);
         boolean sel = r.id().equals(lit);
         boolean hov = ("legend." + r.id()).equals(this.hover);
         if (sel || i % 2 == 0) {
            StatSheetPaint.band(s, this.lgX - 4, y, this.lgW + 8, this.lgRow - 2, this.P, sel);
         }

         RaceRollPaint.sprite(s, this.lgX + 9, y + 13, this.A.raceLogos().get(r.id()), this.logoPal(r));
         type(s, up(r.name()), this.lgX + 24, y + 4, this.disp().scale(2).colour(!sel && !hov ? T.l() : T.hOrL()));
         String word = this.rarityWord(r);
         this.pill(s, word, this.lgX + this.lgW - 58 - pillWidth(word, "text"), y + 10, T, "text");
         type(
            s,
            pct(r.odds()),
            this.lgX + this.lgW,
            y + 4,
            this.disp().scale(2).align(CloverTexelSurface.Align.RIGHT).colour(sel ? this.P.gold.hOrL() : this.P.gold.l())
         );
         regs.add(new StatSheetLayout.Region("legend." + r.id(), this.lgX - 4, y, this.lgW + 8, this.lgRow - 2));
      }

      int ax = this.actCx - this.actW / 2;
      int step = this.stepNow();
      boolean rolling = this.phase.equals("rolling");
      String id = step == 3 ? "enter" : "roll";
      String label = step == 3 ? this.tr("enter") : (step == 2 ? (this.ranked() ? this.tr("roll_rank") : this.tr("roll_class")) : this.tr("roll"));
      StatSheetPaint.button(
         s, ax, this.actY, this.actW, this.actH, this.P, rolling ? "off" : (id.equals(this.hover) ? "primaryHover" : "primary"), label, "display"
      );
      if (!rolling) {
         regs.add(new StatSheetLayout.Region(id, ax, this.actY, this.actW, this.actH));
      }

      int cy = this.actY + this.actH + 10;
      this.paintCue(s, this.actCx, cy, step, this.ranked());
      if (this.notice != null) {
         type(s, this.notice, this.actCx, cy + 16, this.note().align(CloverTexelSurface.Align.CENTRE).colour(this.P.down));
      }

      this.cLeft = s;
      this.regionsLeft = regs;
   }

   private void paintTabs(CloverTexelSurface s, List<StatSheetLayout.Region> regs, String tab, String hover, boolean withResult) {
      int railY = this.tabsY + this.tabsH;
      int y = this.tabsY;
      int h = this.tabsH;
      RaceRollPaint.hair(s, this.right[0] + 6, railY, this.right[2] - 12, this.P.gold.b(), 5);
      RaceRollPaint.hair(s, this.right[0] + 6, railY + 1, this.right[2] - 12, this.P.ink, 6);
      int x = this.tabsX;
      List<String> ids = new ArrayList<>();
      ids.add(withResult ? "result" : "overview");
      this.RACES.forEach(rx -> ids.add(rx.id()));

      for (String id : ids) {
         RaceRollView.Item r = !id.equals("result") && !id.equals("overview") ? this.raceItem(id) : null;
         boolean on = tab.equals(id);
         boolean hov = hover.equals("tab." + id);
         String label = up(r != null ? r.name() : (id.equals("result") ? this.tr("tab_result") : this.tr("tab_all")));
         int w = measure(label, "text", null) + 20;
         CloverUiThemes.Tones T = r != null ? this.toneOf(r) : null;
         int top = on ? y : y + 2;
         StatSheetPaint.tab(s, x, y, w, h, this.P, on ? "on" : (hov ? "hover" : "idle"), "");
         int colour = T != null
            ? (on ? T.hOrL() : (hov ? T.l() : CloverTexelSurface.shade(T.l(), -0.22)))
            : (
               on
                  ? this.P.hi
                  : (
                     hov
                        ? (this.P.button.ink() != null ? this.P.button.ink() : this.P.text)
                        : (this.P.button.inkDim() != null ? this.P.button.inkDim() : this.P.textDim)
                  )
            );
         type(
            s,
            label,
            x + w / 2.0,
            top + Math.floorDiv(y + h - top - 7, 2) + (on ? 1 : 0),
            CloverTexelSurface.Text.of("text").align(CloverTexelSurface.Align.CENTRE).shadow(on ? null : this.P.ink).colour(colour)
         );
         regs.add(new StatSheetLayout.Region("tab." + id, x, y, w, h));
         x += w + 2;
      }
   }

   private void paintFooter(CloverTexelSurface s, @Nullable String help, String enterWords) {
      int y = this.footerY + 6;
      int x = this.right[0] + this.right[2] - 14;
      String[][] keys = new String[][]{{"ENTER", enterWords}, {"TAB", this.tr("key_page")}};

      for (String[] k : keys) {
         x -= type(s, k[1], x, y + 4, this.note().align(CloverTexelSurface.Align.RIGHT)) + 5;
         int kw = measure(k[0], "text", null) + 8;
         this.keycap(s, x - kw, y + 2, kw, k[0]);
         x -= kw + 12;
      }

      if (help != null) {
         List<String> lines = StatSheetPaint.wrapWords(help, "text", x - this.contentX - 6, null);

         for (int i = 0; i < Math.min(2, lines.size()); i++) {
            type(s, lines.get(i), this.contentX + 2, y + i * 10, this.note().colour(this.P.textDim));
         }
      }
   }

   private void paintList(CloverTexelSurface s, int x, int y, int w, List<RaceRollScreenRules.Row> rows, boolean plus, String none, int pitch) {
      CloverUiThemes.Tones T = plus ? this.P.health : this.P.bad;
      if (!rows.isEmpty()) {
         int bx = x + 14 + this.LBL + 5;
         int bw = x + w - 2 - this.VAL - 5 - bx;

         for (int i = 0; i < rows.size(); i++) {
            RaceRollScreenRules.Row row = rows.get(i);
            int ry = y + i * pitch + (pitch - 16 >> 1);
            if (i % 2 == 0) {
               StatSheetPaint.band(s, x - 2, y + i * pitch - 3, w + 4, pitch - 1, this.P, false);
            }

            RaceRollPaint.mark(s, x + 1, ry, plus, T, this.P.ink, 9);
            type(s, this.metricName(row.id()), x + 14, ry, this.disp().shadow(null));
            StatSheetPaint.bar(s, bx, ry, bw, 9, row.mag(), T, this.P, 0, 1, false, 0.0, null);
            type(s, fmtDelta(row), x + w - 2, ry, this.disp().align(CloverTexelSurface.Align.RIGHT).colour(plus ? this.P.up : this.P.down));
         }
      } else {
         List<String> lines = StatSheetPaint.wrapWords(none, "display", w - 8, null);
         StatSheetPaint.band(s, x - 2, y - 3, w + 4, lines.size() * 16 - 1, this.P, false);

         for (int i = 0; i < lines.size(); i++) {
            type(s, lines.get(i), x + 4, y + i * 16, this.disp().colour(this.P.textDim).shadow(null));
         }
      }
   }

   private void paintTrait(CloverTexelSurface s, int x, int y, int w, int h, RaceRollView.Item r) {
      StatSheetPaint.band(s, x, y, w, h, this.P, true);
      RaceRollView.Trait t = this.traitOf(r);
      int iy = y + (h - 76 >> 1);
      int tx = x + 46;
      StatSheetPaint.medallion(s, x + 24, iy + 38, 11, this.P, this.P.medal);
      StatSheetPaint.iconAt(s, t.has() ? "spell" : "lock", x + 20, iy + 34, t.has() ? this.goldTones : this.dimTones, this.P, false);
      type(s, this.tr("trait"), tx, iy, this.note().tracking(2));
      type(s, t.name(), tx, iy + 10, CloverTexelSurface.Text.of("display").shadow(this.P.textShadow).scale(2).colour(t.has() ? this.P.hi : this.P.textDim));
      List<String> lines = StatSheetPaint.wrapWords(t.body(), "text", x + w - 12 - tx >> 1, null);

      for (int i = 0; i < Math.min(2, lines.size()); i++) {
         type(s, lines.get(i), tx, iy + 38 + i * 20, this.note().scale(2).colour(this.P.textDim));
      }

      if (t.has() && !TRAITS_IN_GAME.contains(r.id())) {
         int tw = measure(this.tr("planned"), "text", null) + 10;
         StatSheetPaint.button(s, x + w - tw - 10, iy - 1, tw, 13, this.P, "off", this.tr("planned"), "text");
      }
   }

   private int paintWorth(CloverTexelSurface s, int y, RaceRollView.Item r) {
      int x = this.contentX;
      int w = this.contentW;
      RaceRollScreenRules.Comparison cmp = RaceRollScreenRules.compare(this.D, r.id());
      int cw = w - 16 >> 1;
      this.rule(
         s,
         x,
         y,
         cw,
         this.tr("strengths"),
         this.tr("versus", up(this.Lg.tr("blockclover.race." + this.D.races().get(0).id())), String.valueOf(this.D.maxLevel()))
      );
      this.rule(s, x + w - cw, y, cw, this.tr("weaknesses"), null);
      int pitch = Math.min(22, (int)Math.floor(112.0 / Math.max(1, Math.max(cmp.strengths().size(), cmp.weaknesses().size()))));
      this.paintList(s, x + 2, y + 14, cw - 2, cmp.strengths(), true, this.tr("none_strong"), pitch);
      this.paintList(s, x + w - cw + 2, y + 14, cw - 2, cmp.weaknesses(), false, this.tr("none_weak"), pitch);
      return y + 14 + 112;
   }

   private List<RaceRollView.Line> classLines(StatsTable.RaceClass c) {
      int n = c.bonusPointLevels().size();
      return List.of(
         new RaceRollView.Line(
            this.tr("c_health", fmtMult(c.healthMult())), c.healthMult() > 1.0 ? this.P.up : (c.healthMult() < 1.0 ? this.P.down : this.P.textMute)
         ),
         new RaceRollView.Line(this.tr("c_mana", fmtMult(c.manaMult())), c.manaMult() > 1.0 ? this.P.up : (c.manaMult() < 1.0 ? this.P.down : this.P.textMute)),
         new RaceRollView.Line(n > 0 ? this.tr("c_points", String.valueOf(n)) : this.tr("c_no_points"), n > 0 ? this.P.up : this.P.textMute)
      );
   }

   private void paintRacePage(CloverTexelSurface s, RaceRollView.Item ri) {
      StatsTable.Race r = ri.race();
      int x = this.contentX;
      int w = this.contentW;
      CloverUiThemes.Tones T = this.toneOf(ri);
      this.logoMedal(s, x + 17, 62, 16, ri);
      int nw = type(s, up(ri.name()), x + 42, 52, this.disp().scale(2).tracking(2));
      this.pill(s, this.rarityWord(ri), x + 42 + nw + 10, 58, T, "text");
      type(s, this.tr("chance"), x + w, 46, this.note().align(CloverTexelSurface.Align.RIGHT).colour(this.P.head).tracking(2));
      int ow = type(s, pct(r.odds()), x + w, 57, this.disp().scale(2).align(CloverTexelSurface.Align.RIGHT).colour(this.P.gold.hOrL()).tracking(2));
      type(s, this.chanceWords(r.odds()), x + w - ow - 8, 68, this.note().align(CloverTexelSurface.Align.RIGHT));
      int y = this.paintWorth(s, 84, ri);
      StatSheetPaint.band(s, x, y + 3, w, 15, this.P, false);
      Object[][] base = new Object[][]{
         {"health", this.tr("base_health"), r.healthBase(), r.healthPerLevel(), this.P.health, 8},
         {"mana", this.tr("base_mana"), r.manaBase(), r.manaPerLevel(), this.P.mana, w >> 1}
      };

      for (Object[] b : base) {
         int dx = (Integer)b[5];
         StatSheetPaint.iconAt(s, (String)b[0], x + dx, y + 6, (CloverUiThemes.Tones)b[4], this.P, false);
         int lw = type(s, (String)b[1], x + dx + 13, y + 6, this.disp().colour(this.P.textDim).shadow(null));
         type(s, this.tr("per_level", StatSheetLayout.num((Double)b[2]), StatSheetLayout.num((Double)b[3])), x + dx + 13 + lw + 8, y + 6, this.disp());
      }

      int ty = y + 23;
      int th = 82 + (this.extra >> 1);
      this.paintTrait(s, x, ty, w, th, ri);
      int cy = ty + th + 8;
      int ky = cy + 13;
      List<StatsTable.RaceClass> classes = r.classes();
      int n = classes.size();
      int p = Math.min(30, (int)Math.floor((double)(this.footerY - 8 - ky) / n));
      List<List<RaceRollView.Line>> lines = classes.stream().map(this::classLines).toList();
      int[] col = new int[5];

      for (StatsTable.RaceClass c : classes) {
         col[0] = Math.max(col[0], measure(this.Lg.tr("blockclover.class." + c.id()), "display", null));
         col[1] = Math.max(col[1], measure(pct(c.odds()), "display", null));
      }

      for (int j = 0; j < 3; j++) {
         int widest = Integer.MIN_VALUE;

         for (List<RaceRollView.Line> l : lines) {
            widest = Math.max(widest, measure(l.get(j).text(), "display", null));
         }

         col[j + 2] = widest;
      }

      int sum = 0;

      for (int c : col) {
         sum += c;
      }

      int gap = Math.min(28, (int)Math.floor((w - 14 - sum) / 4.0));
      this.rule(s, x, cy, w, r.ranked() ? this.tr("ranks") : this.tr("classes"), this.tr("with_race"));

      for (int i = 0; i < n; i++) {
         StatsTable.RaceClass c = classes.get(i);
         RaceRollView.Item ci = this.classItem(c);
         int top = ky + i * p;
         int y1 = top + (p - 10 >> 1);
         int cx = x + 7 + col[0] + gap + col[1];
         StatSheetPaint.well(s, x, top, w, p - 1, this.P, this.P.well);
         type(s, up(ci.name()), x + 7, y1, this.disp().colour(this.toneOf(ci).l()));
         type(s, pct(c.odds()), cx, y1, this.disp().align(CloverTexelSurface.Align.RIGHT).colour(this.P.gold.l()));

         for (int j = 0; j < 3; j++) {
            cx += gap + (j > 0 ? col[j + 1] : 0);
            type(s, lines.get(i).get(j).text(), cx, y1, this.disp().colour(lines.get(i).get(j).colour()));
         }
      }
   }

   private String paintResultPage(CloverTexelSurface s, RaceRollView.Item ri, @Nullable StatsTable.RaceClass c) {
      StatsTable.Race r = ri.race();
      int x = this.contentX;
      int w = this.contentW;
      CloverUiThemes.Tones T = this.toneOf(ri);
      this.logoMedal(s, this.heroCx, this.heroCy, this.heroR, ri);
      type(
         s,
         up(ri.name()),
         this.heroCx,
         94,
         this.disp()
            .scale(3)
            .align(CloverTexelSurface.Align.CENTRE)
            .tracking(2)
            .colour(r.rarity().equals("common") ? this.P.bright : (r.rarity().equals("mythical") ? T.l() : T.hOrL()))
      );
      String word = this.rarityWord(ri);
      String odds = this.tr("rolled", this.chanceWords(c != null ? StatRules.rollOdds(this.D, r.id(), c.id()) : r.odds()));
      int pw = pillWidth(word, "text");
      int tw = pw + 8 + measure(odds, "text", null);
      int px = (int)Math.round(this.heroCx - tw / 2.0);
      this.pill(s, word, px, 128, T, "text");
      type(s, odds, px + pw + 8, 128, this.note().colour(this.P.textDim));
      StatSheetPaint.band(s, x, 143, w, 23, this.P, true);
      RaceRollView.Item ci = c != null ? this.classItem(c) : null;
      if (ci != null) {
         RaceRollPaint.sprite(s, x + 16, 155, this.A.classMarks().get(c.id()), this.markPal(ci));
      }

      int kx = x + (c != null ? 32 : 9);
      int kw = type(s, r.ranked() ? this.tr("rank") : this.tr("cls"), kx, 150, this.disp().colour(this.P.head).tracking(2).shadow(this.P.ink));
      if (ci != null) {
         int vw = type(s, up(ci.name()), kx + 10 + kw, 150, this.disp().colour(this.toneOf(ci).l()));
         int lx = kx + 10 + kw + vw + 12;

         for (RaceRollView.Line line : this.classLines(c)) {
            lx += type(s, line.text(), lx, 151, this.note().colour(line.colour())) + 8;
         }

         type(s, this.tr("of_race", pct(c.odds()), up(ri.name())), x + w - 9, 151, this.note().align(CloverTexelSurface.Align.RIGHT));
      } else {
         type(s, this.tr("not_rolled"), kx + 10 + kw, 150, this.disp().colour(this.P.textMute).shadow(null));
      }

      int y = this.paintWorth(s, 178, ri);
      this.paintTrait(s, x, y + 6, w, this.footerY - 14 - y, ri);
      return c != null ? this.tr("help_result") : (r.ranked() ? this.tr("help_rank") : this.tr("help_class"));
   }

   private String paintOverview(CloverTexelSurface s, List<StatSheetLayout.Region> regs, String hover) {
      int x = this.contentX;
      int w = this.contentW;
      int step = 72 + Math.floorDiv(this.extra, 5);
      int lx = x + 42 + measure(up(this.tr("weaknesses")), "text", 2) + 10;
      this.rule(s, x, 50, w, this.tr("races"), this.tr("races_note"));

      for (int i = 0; i < this.RACES.size(); i++) {
         RaceRollView.Item r = this.RACES.get(i);
         int top0 = 62 + i * step;
         int y = top0 + (step - 72 >> 1);
         CloverUiThemes.Tones T = this.toneOf(r);
         boolean hov = hover.equals("row." + r.id());
         RaceRollScreenRules.Comparison cmp = RaceRollScreenRules.compare(this.D, r.id());
         RaceRollView.Trait t = this.traitOf(r);
         if (i % 2 == 0) {
            StatSheetPaint.band(s, x, top0, w, step - 4, this.P, true);
         }

         this.logoMedal(s, x + 21, y + 33, 16, r);
         int nw = type(s, up(r.name()), x + 42, y + 5, this.disp().scale(2).tracking(2).colour(hov ? T.hOrL() : T.l()));
         this.pill(s, this.rarityWord(r), x + 42 + nw + 10, y + 11, T, "text");
         type(s, pct(r.odds()), x + w - 9, y + 16, this.disp().scale(2).align(CloverTexelSurface.Align.RIGHT).colour(this.P.gold.hOrL()).tracking(2));
         type(s, this.chanceWords(r.odds()), x + w - 9, y + 40, this.note().align(CloverTexelSurface.Align.RIGHT));

         for (int j = 0; j < 2; j++) {
            boolean plus = j == 0;
            List<RaceRollScreenRules.Row> rows = new ArrayList<>(plus ? cmp.strengths() : cmp.weaknesses());
            rows.sort((a, b) -> Double.compare(b.mag(), a.mag()));
            rows = rows.subList(0, Math.min(3, rows.size()));
            String label = plus ? this.tr("strengths") : this.tr("weaknesses");
            String none = plus ? this.tr("baseline") : up(this.tr("none_weak"));
            int ly = y + 29 + j * 13;
            type(s, up(label), x + 42, ly, this.note().colour(this.P.head).tracking(2));
            int cx2 = lx;
            if (rows.isEmpty()) {
               type(s, none, lx, ly, this.note());
            }

            for (RaceRollScreenRules.Row row : rows) {
               RaceRollPaint.mark(s, cx2, ly, plus, plus ? this.P.health : this.P.bad, this.P.ink, 7);
               cx2 += 10 + type(s, up(this.metricName(row.id())), cx2 + 10, ly, this.note().colour(plus ? this.P.up : this.P.down)) + 10;
            }
         }

         type(s, this.tr("trait"), x + 42, y + 55, this.note().colour(this.P.head).tracking(2));
         int tn = type(s, up(t.name()), lx, y + 55, this.note().colour(t.has() ? this.P.text : this.P.textMute));
         if (t.has() && !TRAITS_IN_GAME.contains(r.id())) {
            type(s, this.tr("planned"), lx + tn + 10, y + 55, this.note());
         }

         regs.add(new StatSheetLayout.Region("row." + r.id(), x, top0, w, step - 4));
      }

      return this.tr("help_all");
   }

   private RaceRollView.PageOut page(String tab, String hover, @Nullable RaceRollView.Result res) {
      String key = tab + "|" + hover + "|" + (res != null ? res.race() + ":" + res.cls() : "");
      RaceRollView.PageOut cached = this.pages.get(key);
      if (cached != null) {
         return cached;
      } else {
         CloverTexelSurface s = new CloverTexelSurface(this.W, this.H);
         System.arraycopy(this.base.data, 0, s.data, 0, s.data.length);
         List<StatSheetLayout.Region> regs = new ArrayList<>();
         this.paintTabs(s, regs, tab, hover, res != null);
         String help;
         if (tab.equals("overview")) {
            help = this.paintOverview(s, regs, hover);
         } else if (tab.equals("result")) {
            StatsTable.Race r = this.race(res.race());
            help = this.paintResultPage(s, this.raceItem(res.race()), res.cls() != null ? StatRules.findClass(r, res.cls()) : null);
         } else {
            this.paintRacePage(s, this.raceItem(tab));
            help = null;
         }

         this.paintFooter(
            s,
            help,
            res == null
               ? this.tr("key_roll")
               : (res.cls() != null ? this.tr("key_enter") : (this.race(res.race()).ranked() ? this.tr("key_roll_rank") : this.tr("key_roll_class")))
         );
         RaceRollView.PageOut out = new RaceRollView.PageOut(s, List.copyOf(regs));
         this.pages.put(key, out);
         return out;
      }
   }

   private String pageHover() {
      return this.hover == null || !this.hover.startsWith("tab.") && !this.hover.startsWith("row.") ? "" : this.hover;
   }

   private RaceRollView.Layer layer(String key, int w, int h, Consumer<CloverTexelSurface> paint) {
      this.defs.putIfAbsent(key, new RaceRollView.LayerDef(w, h, paint));
      return new RaceRollView.Layer(key, w, h);
   }

   public CloverTexelSurface surface(String key) {
      if (key.equals("left")) {
         return this.cLeft;
      } else if (key.equals("page")) {
         return this.page(this.tab, this.pageHover(), this.result).surface();
      } else {
         CloverTexelSurface s = this.layers.get(key);
         if (s == null) {
            RaceRollView.LayerDef d = this.defs.get(key);
            s = new CloverTexelSurface(d.w(), d.h());
            d.paint().accept(s);
            this.layers.put(key, s);
         }

         return s;
      }
   }

   public void warmOne() {
      String key = this.warm.poll();
      if (key != null) {
         this.surface(key);
      }
   }

   private RaceRollView.Layer emblem(String key, int m, String[] rows, Map<Character, Integer> pal, @Nullable Integer face) {
      return this.layer("emblem." + key + "." + m, 2 * m, 2 * m, s -> {
         if (face != null) {
            for (int j = -m; j < m; j++) {
               for (int i = -m; i < m; i++) {
                  if (StatSheetPaint.hypot(i + 0.5, j + 0.5) <= m - 3) {
                     s.px(m + i, m + j, face);
                  }
               }
            }
         }

         RaceRollPaint.sprite(s, m, m, rows, pal, Math.max(1, Math.floorDiv(2 * m - 14, 24)));
      });
   }

   private RaceRollView.Layer wheelEmblem(RaceRollView.Wheel w, int k, int m) {
      return this.emblem(w.key + "." + k, m, this.markOf(w, k), this.markPalOf(w, k), this.markFaceOf(w, k));
   }

   private RaceRollView.Layer discHalo(String id, int r, int reach) {
      return this.layer(
         "halo." + id + "." + r, 2 * (r + reach), 2 * (r + reach), s -> RaceRollPaint.halo(s, r + reach, r + reach, r + 1, r + reach, this.glowOf(id))
      );
   }

   private RaceRollView.Layer rimGlow(String id) {
      return this.layer("rim." + id, this.W, this.H, s -> {
         RaceRollView.Item r = this.raceItem(id);
         CloverUiThemes.Tones T = this.toneOf(r);
         CloverUiThemes.Tones gold = r.rarity().equals("mythical") ? T : new CloverUiThemes.Tones(T.b(), T.l(), T.hOrL(), null);
         StatSheetPaint.rim(s, 0, 0, this.W, this.H, this.P, 4, gold, false);

         for (int[] p : new int[][]{this.left, this.right}) {
            StatSheetPaint.rim(s, p[0], p[1], p[2], p[3], this.P, 3, gold, false);
         }
      });
   }

   private RaceRollView.Layer dreadLayer() {
      return this.layer("dread", this.W, this.H, s -> {
         for (int[] r : new int[][]{this.LEFT_IN, this.PG}) {
            RaceRollPaint.dread(s, r[0], r[1], r[2], r[3], 2753800, 18);
         }
      });
   }

   private List<Integer> bursts() {
      int n = (int)Math.ceil((this.r1 + 110 - this.medal) / 14.0);
      List<Integer> out = new ArrayList<>();

      for (int i = 0; i < n; i++) {
         out.add(this.medal + i * 14);
      }

      return out;
   }

   private RaceRollView.Layer burstRing(String id, int r) {
      return this.layer("burst." + id + "." + r, 2 * r + 12, 2 * r + 12, s -> RaceRollPaint.burstRing(s, r + 6, r + 6, r, this.P.bright, this.glowOf(id)));
   }

   private RaceRollView.Layer hotArc(RaceRollView.Wheel w, int k) {
      return this.layer("hot." + w.key + "." + k, 2 * this.r1 + 4, 2 * this.r1 + 4, s -> {
         CloverUiThemes.Tones T = w.tones.get(k);
         CloverUiThemes.Tones lit = new CloverUiThemes.Tones(T.b(), T.l(), T.hOrL(), CloverTexelSurface.shade(T.hOrL(), 0.5));
         RaceRollPaint.ring(s, this.r1 + 2, this.r1 + 2, this.r0, this.r1, w.arcs, i -> lit, this.P.ink, k);
      });
   }

   private RaceRollView.Layer pointerLayer0() {
      return this.layer("pointer", 18, 18, s -> RaceRollPaint.gem(s, 9, 9, 8, this.goldTones, this.P.ink));
   }

   private String pointerLayer() {
      return this.pointerLayer0().key();
   }

   private RaceRollView.Layer rollerDread() {
      return this.layer("rdread", this.ww, this.wh, s -> RaceRollPaint.dread(s, 0, 0, this.ww, this.wh, 2753800, 56));
   }

   private RaceRollView.Layer wheel(RaceRollView.Wheel w) {
      return this.layer(
         "wheel." + w.key,
         this.ww,
         this.wh,
         s -> {
            for (int k = 0; k < 72; k++) {
               int[] p = RaceRollPaint.onCircle(this.rgCx, this.rgCy, this.orbit, (k + 0.5) / 72.0);
               s.px(p[0], p[1], this.P.goldDim.b());
            }

            for (RaceRollSoundRules.Mark m : RaceRollSoundRules.marks(w.arcs)) {
               int[] p = RaceRollPaint.onCircle(this.rgCx, this.rgCy, this.orbit, m.turn());
               s.px(p[0], p[1], this.P.gold.b());
            }

            RaceRollPaint.ring(s, this.rgCx, this.rgCy, this.r0, this.r1, w.arcs, w.tones::get, this.P.ink, -1);
            StatSheetPaint.medallion(s, this.rgCx, this.my, this.medal, this.P, this.P.medal);
            int n = w.arcs.size();
            double[] mids = new double[n];
            int[] widths = new int[n];

            for (int k = 0; k < n; k++) {
               RaceRollView.Item r = w.items.get(k);
               mids[k] = (w.arcs.get(k).from() + w.arcs.get(k).to()) / 2.0;
               widths[k] = 16 + measure(up(r.name()), "display", 1) + 7 + measure(pct(r.odds()), "display", 1);
            }

            RingLabelRules.Label[] spots = RingLabelRules.ringLabels(
               mids, widths, new RingLabelRules.Ring(this.rgCx, this.rgCy, this.labelR, 11, 4, 2, 22, this.ww - 2, this.wh - 2)
            );

            for (int k = 0; k < n; k++) {
               RaceRollView.Item r = w.items.get(k);
               CloverUiThemes.Tones T = w.tones.get(k);
               int x = spots[k].x();
               int y = spots[k].y();
               if (spots[k].moved()) {
                  int[] p = RaceRollPaint.onCircle(this.rgCx, this.rgCy, this.r1 + 3, mids[k]);
                  GrimoireRollPaint.pxLine(s, p[0], p[1], spots[k].side() > 0 ? x - 3 : x + widths[k] + 1, y, T.b(), 1.0);
               }

               RaceRollPaint.gem(s, x + 5, y, 5, T, this.P.ink);
               int nw = type(s, up(r.name()), x + 16, y - 5, this.disp().colour(T.l()));
               type(s, pct(r.odds()), x + 16 + nw + 7, y - 5, this.disp().colour(this.P.gold.l()));
            }
         }
      );
   }

   private RaceRollView.Layer readout(RaceRollView.Wheel w, int k) {
      return this.layer(
         "readout." + w.key + "." + k,
         260,
         w.race != null ? 56 : 44,
         s -> {
            RaceRollView.Item x = w.items.get(k);
            CloverUiThemes.Tones T = this.toneOf(x);
            String word = w.race != null ? (w.race.ranked() ? this.tr("rank") : this.tr("cls")) : this.rarityWord(x);
            List<RaceRollView.Line> lines = w.race != null ? this.classLines(x.cls()) : List.of();
            String pts = w.race != null && !x.cls().bonusPointLevels().isEmpty() ? up(lines.get(2).text()) : null;
            type(
               s,
               up(x.name()),
               130.0,
               2,
               this.disp().scale(2).align(CloverTexelSurface.Align.CENTRE).tracking(2).colour("common".equals(x.rarity()) ? this.P.bright : T.l())
            );
            int pw = pillWidth(word, "micro");
            int width = pw + 8 + measure(pct(x.odds()), "display", 1) + (pts != null ? 8 + measure(pts, "display", 1) : 0);
            int x0 = 130 - (width >> 1);
            this.pill(s, word, x0, 32, T, "micro");
            type(s, pct(x.odds()), x0 + pw + 8, 30, this.disp().colour(this.P.gold.hOrL()));
            if (pts != null) {
               type(s, pts, x0 + width, 30, this.disp().align(CloverTexelSurface.Align.RIGHT).colour(this.P.up));
            }

            if (w.race != null) {
               int hw = measure(lines.get(0).text(), "text", null);
               int mw = measure(lines.get(1).text(), "text", null);
               int lx = 130 - (hw + 12 + mw >> 1);
               type(s, lines.get(0).text(), lx, 46, CloverTexelSurface.Text.of("text").colour(lines.get(0).colour()).shadow(this.P.ink));
               type(s, lines.get(1).text(), lx + hw + 12, 46, CloverTexelSurface.Text.of("text").colour(lines.get(1).colour()).shadow(this.P.ink));
            }
         }
      );
   }

   private RaceRollView.Layer cueLayer(int at, boolean rank) {
      return this.layer("cue." + at + "." + rank, 180, 10, s -> this.paintCue(s, 90, 1, at, rank));
   }

   private void stamp(List<RaceRollView.Op> to, String target, RaceRollView.Layer l, int x, int y, double alpha) {
      if (alpha > 0.01) {
         to.add(new RaceRollView.Op(target, l.key(), x, y, l.w(), l.h(), 0, Math.min(1.0, alpha)));
      }
   }

   private void fill(List<RaceRollView.Op> to, String target, int x, int y, int w, int h, int colour, double alpha, @Nullable int[] clip) {
      if (clip != null) {
         int x0 = Math.max(x, clip[0]);
         int y0 = Math.max(y, clip[1]);
         int x1 = Math.min(x + w, clip[0] + clip[2]);
         int y1 = Math.min(y + h, clip[1] + clip[3]);
         if (x1 <= x0 || y1 <= y0) {
            return;
         }

         x = x0;
         y = y0;
         w = x1 - x0;
         h = y1 - y0;
      }

      to.add(new RaceRollView.Op(target, "fill", x, y, w, h, colour, alpha));
   }

   public void refresh() {
      if (this.dirtyLeft) {
         this.paintLeft();
         this.dirtyLeft = false;
      }
   }

   public void markDirty() {
      this.dirtyLeft = true;
   }

   public List<RaceRollView.Op> frame() {
      List<RaceRollView.Op> ops = new ArrayList<>();
      this.draw(ops);
      if (this.rollerAlpha() > 0.004) {
         this.drawRoller(ops);
      }

      return ops;
   }

   public double rollerAlpha() {
      if (this.roll == null) {
         return 0.0;
      } else {
         double a = RaceRollScreenRules.rollerAlpha(this.roll.plan, this.rollT());
         return Double.isNaN(this.roll.cancelAt) ? a : Math.min(a, 1.0 - RaceRollScreenRules.ease((this.t - this.roll.cancelAt) / 0.5));
      }
   }

   private void at(List<RaceRollView.Op> ops, String target, RaceRollView.Layer l, int cx, int cy, double alpha) {
      this.stamp(ops, target, l, cx - l.w() / 2, cy - l.h() / 2, alpha);
   }

   private void draw(List<RaceRollView.Op> ops) {
      ops.add(new RaceRollView.Op("sheet", "left", 0, 0, this.W, this.H, 0, 1.0));
      ops.add(new RaceRollView.Op("sheet", "page", this.PG[0], this.PG[1], this.PG[2], this.PG[3], 0, 1.0));
      RaceRollView.Item res = this.result != null ? this.raceItem(this.result.race()) : null;
      double B = this.breath();
      double k0 = res != null ? SPECIAL.get(res.rarity()) : 0.0;
      if (res != null) {
         if (res.rarity().equals("mythical")) {
            this.stamp(ops, "sheet", this.dreadLayer(), 0, 0, 0.6 + 0.25 * B);
         }

         if (k0 > 0.7) {
            this.stamp(ops, "sheet", this.rimGlow(res.id()), 0, 0, k0 * (0.3 + 0.35 * B));
         }

         this.at(ops, "sheet", this.discHalo(res.id(), this.cloverMedal, 22), this.cloverCx, this.cloverCy, k0 * (0.45 + 0.4 * B));
         if (this.tab.equals("result")) {
            this.at(ops, "sheet", this.discHalo(res.id(), this.heroR, 28), this.heroCx, this.heroCy, k0 * (0.5 + 0.5 * B));
         }
      }

      this.at(
         ops,
         "sheet",
         res != null
            ? this.wheelEmblem(this.wheelOf(null), this.RACES.indexOf(res), this.cloverMedal)
            : this.emblem("clover", this.cloverMedal, this.A.clover(), this.cloverPal, null),
         this.cloverCx,
         this.cloverCy,
         1.0
      );
      if (k0 > 0.7) {
         CloverUiThemes.Tones T = this.toneOf(res);
         int n = res.rarity().equals("mythical") ? 26 : 14;

         for (int i = 0; i < n; i++) {
            double life = 2.2 + CloverTexelSurface.hash01(i, 1, 5) * 1.6;
            double ph = (this.t + CloverTexelSurface.hash01(i, 2, 5) * life) % life / life;
            int x = (int)Math.round(this.cloverCx + (CloverTexelSurface.hash01(i, 3, 5) - 0.5) * 190.0 + StrictMath.sin(ph * 5.0 + i) * 4.0);
            int y = (int)Math.round(this.cloverCy + 62 - ph * (90.0 + CloverTexelSurface.hash01(i, 4, 5) * 80.0));
            double a = StrictMath.sin(Math.PI * ph);
            this.fill(ops, "sheet", x, y, 1, 1, T.hOrL(), a, this.LEFT_IN);
            if (i % 3 == 0) {
               this.fill(ops, "sheet", x - 1, y, 3, 1, T.l(), a * 0.6, this.LEFT_IN);
               this.fill(ops, "sheet", x, y - 1, 1, 3, T.l(), a * 0.6, this.LEFT_IN);
            }
         }
      }
   }

   double turnAt(RaceRollView.Roll ro, double t) {
      return ro.plan != null ? RaceRollScreenRules.spinAngle(ro.plan, t) : RaceRollScreenRules.cruiseAngle(ro.from, t);
   }

   private int indexOf(RaceRollView.Wheel w, @Nullable String id) {
      for (int k = 0; k < w.items.size(); k++) {
         if (w.items.get(k).id().equals(id)) {
            return k;
         }
      }

      return -1;
   }

   private void drawRoller(List<RaceRollView.Op> ops) {
      RaceRollView.Roll ro = this.roll;
      RaceRollView.Wheel w = ro.wheel;
      RaceRollScreenRules.Plan plan = ro.plan;
      double rt = this.rollT();
      double B = this.breath();
      double turn = this.turnAt(ro, rt);
      double since = plan != null ? rt - plan.settle() : -1.0;
      int kr = plan != null ? this.indexOf(w, this.pickOf(ro)) : -1;
      double k0 = kr < 0 ? 0.0 : w.special(kr);
      String glow = kr < 0 ? null : w.glow(kr);
      RaceRollView.Item devilOf = w.race != null ? this.raceItem(w.race.id()) : (kr >= 0 ? w.items.get(kr) : null);
      boolean devil = devilOf != null && "mythical".equals(devilOf.rarity());
      double kick = since >= 0.0 ? StrictMath.exp(-since / 0.45) : 0.0;
      double speed = since < 0.0 ? Math.min(1.0, (turn - this.turnAt(ro, rt - 0.02)) / 0.02 / 2.4) : 0.0;
      String R = "roller";
      this.fill(ops, R, 0, 0, this.ww, this.wh, 591621, 0.62, null);
      if (kick > 0.01) {
         this.fill(ops, R, 0, 0, this.ww, this.wh, this.glowOf(glow), 0.2 * k0 * kick, null);
      }

      if (devil) {
         this.stamp(
            ops,
            R,
            this.rollerDread(),
            0,
            0,
            w.race != null ? 0.6 + 0.25 * B : RaceRollScreenRules.ease((since + 1.3) / 1.3) * (since < 0.0 ? 0.85 : 0.6 + 0.25 * B)
         );
      }

      if (speed > 0.0) {
         this.at(ops, R, this.discHalo("spin", this.r1, 34), this.rgCx, this.rgCy, 0.2 + 0.6 * speed);
      }

      if (since >= 0.0) {
         this.at(ops, R, this.discHalo(glow, this.r1, 34), this.rgCx, this.rgCy, k0 * (0.45 + 0.4 * B) + kick);
      }

      double[] delays = since >= 0.0 ? (devil && w.race == null ? new double[]{0.0, 0.28} : new double[]{0.0}) : new double[0];

      for (double delay : delays) {
         double u = (since - delay) / 1.0;
         if (!(u < 0.0) && !(u > 1.0)) {
            double front = this.medal + (this.r1 + 110 - this.medal) * RaceRollScreenRules.easeOut(u);

            for (int r : this.bursts()) {
               this.at(
                  ops,
                  R,
                  this.burstRing(glow, r),
                  this.rgCx,
                  this.rgCy,
                  Math.max(0.0, 1.0 - Math.abs(front - r) / 16.0) * (1.0 - RaceRollScreenRules.ease(u)) * (0.5 + 0.5 * k0)
               );
            }
         }
      }

      this.stamp(ops, R, this.wheel(w), 0, 0, 1.0);

      for (int k = 0; k < w.items.size(); k++) {
         double a = 0.0;
         if (since >= 0.0) {
            a = k == kr ? 0.6 + 0.4 * B + kick : 0.0;
         } else {
            for (int i = 0; i < 10; i++) {
               if (RaceRollScreenRules.arcIndex(w.arcs, this.turnAt(ro, rt - i * 0.03)) == k) {
                  a = 1.0 - i / 10.0;
                  break;
               }
            }
         }

         this.at(ops, R, this.hotArc(w, k), this.rgCx, this.rgCy, a);
      }

      int k = RaceRollScreenRules.arcIndex(w.arcs, turn);
      double age = 0.0;
      if (speed > 0.15) {
         age = 0.06;
      }

      while (age < 0.06 && RaceRollScreenRules.arcIndex(w.arcs, this.turnAt(ro, rt - age - 0.01)) == k) {
         age += 0.01;
      }

      if (age < 0.06) {
         this.at(ops, R, this.wheelEmblem(w, (k != 0 ? k : w.items.size()) - 1, this.medal), this.rgCx, this.my, 1.0);
      }

      this.at(ops, R, this.wheelEmblem(w, k, this.medal), this.rgCx, this.my, RaceRollScreenRules.ease(age / 0.06));
      RaceRollView.Layer rd = this.readout(w, since >= 0.0 ? kr : k);
      this.at(ops, R, rd, this.rgCx, this.ry + rd.h() / 2, 1.0);
      this.at(ops, R, this.cueLayer(w.race != null ? 2 : 1, w.race != null && w.race.ranked()), this.rgCx, 15, 1.0);
      RaceRollView.Layer pointer = this.pointerLayer0();

      for (int ix = speed > 0.15 ? 4 : 0; ix >= 0; ix--) {
         int[] p = RaceRollPaint.onCircle(this.rgCx, this.rgCy, this.orbit, this.turnAt(ro, rt - ix * 0.016));
         this.stamp(ops, R, pointer, p[0] - 9, p[1] - 9, ix > 0 ? 0.4 * (1.0 - ix / 5.0) : 1.0);
      }
   }

   private void warmWheel(RaceRollView.Wheel w) {
      this.warm.add(this.wheel(w).key());

      for (int k = 0; k < w.items.size(); k++) {
         this.warm.add(this.hotArc(w, k).key());
         this.warm.add(this.readout(w, k).key());
         this.warm.add(this.wheelEmblem(w, k, this.medal).key());
      }
   }

   private void planFor(RaceRollView.Roll ro, double answerAt, double land) {
      int k = this.indexOf(ro.wheel, this.pickOf(ro));
      RaceRollScreenRules.Arc arc = ro.wheel.arcs.get(k);
      String glow = ro.wheel.glow(k);
      ro.plan = Double.isNaN(land)
         ? RaceRollSoundRules.planRoll(ro.wheel.arcs, k, ro.from, answerAt, Math::random)
         : RaceRollScreenRules.planSpin(ro.from, arc.from() + (0.2 + 0.6 * land) * (arc.to() - arc.from()), answerAt);
      this.warm.add(this.discHalo(glow, this.r1, 34).key());

      for (int r : this.bursts()) {
         this.warm.add(this.burstRing(glow, r).key());
      }
   }

   @Nullable
   public String startRoll() {
      if (!this.phase.equals("rolling") && !this.phase.equals("entered") && (this.result == null || this.result.cls() == null)) {
         StatsTable.Race r = this.result != null ? this.race(this.result.race()) : null;
         this.roll = new RaceRollView.Roll(this.t, r != null ? 0.0 : this.rest, this.wheelOf(r), r != null ? r.id() : null);
         this.phase = "rolling";
         this.result = r != null ? new RaceRollView.Result(r.id(), null) : null;
         this.hover = null;
         this.notice = null;
         if (r == null && this.tab.equals("result")) {
            this.tab = "overview";
         }

         this.dirtyLeft = true;
         return r != null ? r.id() : null;
      } else {
         return "";
      }
   }

   public boolean waiting() {
      return this.roll != null && this.roll.plan == null && Double.isNaN(this.roll.cancelAt);
   }

   public void answer(String raceId, @Nullable String cls) {
      RaceRollView.Roll ro = this.roll;
      if (this.waiting()) {
         if (ro.wheel.race != null) {
            ro.cls = cls;
         } else {
            ro.race = raceId;
         }

         this.planFor(ro, this.t - ro.at, Double.NaN);
      }
   }

   public void cancelRoll(String why) {
      if (this.waiting()) {
         this.roll.cancelAt = this.t;
         this.phase = this.result != null ? "result" : "intro";
         this.notice = why;
         this.dirtyLeft = true;
      }
   }

   public void advance() {
      RaceRollView.Roll ro = this.roll;
      if (ro != null && !Double.isNaN(ro.cancelAt) && this.rollerAlpha() <= 0.0) {
         this.roll = null;
      } else if (this.phase.equals("rolling") && ro != null && ro.plan != null && !(this.rollT() < ro.plan.settle() + 1.3)) {
         this.phase = "result";
         this.result = new RaceRollView.Result(ro.race, ro.cls);
         this.tab = "result";
         if (ro.wheel.race == null) {
            this.rest = (ro.plan.aC() + ro.plan.D()) % 1.0;
            this.warmWheel(this.wheelOf(this.race(ro.race)));
         }

         this.dirtyLeft = true;
      }
   }

   public void sync(@Nullable String raceId, @Nullable String cls) {
      if (!this.phase.equals("rolling")) {
         this.result = raceId != null ? new RaceRollView.Result(raceId, cls) : null;
         this.phase = this.result != null ? "result" : "intro";
         if (this.result != null && this.tab.equals("overview")) {
            this.tab = "result";
         } else if (this.result == null && this.tab.equals("result")) {
            this.tab = "overview";
         }

         this.dirtyLeft = true;
      }
   }

   void jump(String raceId, double since, @Nullable String cls, String step) {
      StatsTable.Race r = step.equals("class") ? this.race(raceId) : null;
      RaceRollView.Wheel w = this.wheelOf(r);
      RaceRollView.Roll ro = new RaceRollView.Roll(this.t - since, 0.0, w, raceId);
      if (r != null) {
         ro.cls = cls != null ? cls : w.items.get(0).id();
      }

      this.planFor(ro, 0.25, 0.5);
      this.roll = ro;
      this.phase = "rolling";
      this.result = r != null ? new RaceRollView.Result(raceId, null) : null;
      this.tab = r != null ? "result" : "overview";
      this.hover = null;
      this.advance();
   }

   public boolean setTab(String id) {
      if (!this.phase.equals("rolling") && this.tabList().contains(id) && !id.equals(this.tab)) {
         this.tab = id;
         this.dirtyLeft = true;
         return true;
      } else {
         return false;
      }
   }

   public boolean cycleTab(int dir) {
      List<String> ids = this.tabList();
      return this.setTab(ids.get(Math.floorMod(ids.indexOf(this.tab) + dir, ids.size())));
   }

   @Nullable
   public String hit(int x, int y) {
      if (!this.phase.equals("rolling") && !this.phase.equals("entered")) {
         List<StatSheetLayout.Region> all = new ArrayList<>(this.regionsLeft);
         all.addAll(this.page(this.tab, this.pageHover(), this.result).regions());
         return StatSheetLayout.hit(all, x, y);
      } else {
         return null;
      }
   }

   public void setHover(@Nullable String id) {
      if (!Objects.equals(id, this.hover)) {
         this.hover = id;
         this.dirtyLeft = true;
      }
   }

   public record Item(String id, double odds, @Nullable String rarity, String name, @Nullable StatsTable.Race race, @Nullable StatsTable.RaceClass cls) {
   }

   private record Layer(String key, int w, int h) {
   }

   private record LayerDef(int w, int h, Consumer<CloverTexelSurface> paint) {
   }

   private record Line(String text, int colour) {
   }

   public record Op(String target, String key, int x, int y, int w, int h, int colour, double alpha) {
   }

   private record PageOut(CloverTexelSurface surface, List<StatSheetLayout.Region> regions) {
   }

   public record Result(String race, @Nullable String cls) {
   }

   public static final class Roll {
      public final double at;
      public final double from;
      public final RaceRollView.Wheel wheel;
      @Nullable
      public String race;
      @Nullable
      public String cls;
      @Nullable
      public RaceRollScreenRules.Plan plan;
      public double cancelAt = Double.NaN;

      Roll(double at, double from, RaceRollView.Wheel wheel, @Nullable String race) {
         this.at = at;
         this.from = from;
         this.wheel = wheel;
         this.race = race;
      }
   }

   private record Trait(String name, String body, boolean has) {
   }

   public final class Wheel {
      public final String key;
      @Nullable
      public final StatsTable.Race race;
      public final List<RaceRollView.Item> items;
      public final List<RaceRollScreenRules.Arc> arcs;
      public final List<CloverUiThemes.Tones> tones;

      Wheel(@Nullable StatsTable.Race race) {
         Objects.requireNonNull(RaceRollView.this);
         super();
         this.key = race != null ? race.id() : "race";
         this.race = race;
         this.items = race != null
            ? RaceRollScreenRules.orderedClasses(race).stream().map(c -> RaceRollView.this.classItem(c)).toList()
            : RaceRollView.this.RACES;
         this.arcs = race != null ? RaceRollScreenRules.classArcs(race) : RaceRollScreenRules.arcs(RaceRollView.this.D);
         this.tones = this.items.stream().map(RaceRollView.this::toneOf).toList();
      }

      double special(int k) {
         int n = this.items.size() - 1;
         return this.race != null ? 0.35 + 0.65 * k / n : RaceRollView.SPECIAL.get(this.items.get(k).rarity());
      }

      String glow(int k) {
         return this.race != null ? this.race.id() : this.items.get(k).id();
      }
   }
}
