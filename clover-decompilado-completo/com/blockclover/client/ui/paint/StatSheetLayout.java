package com.blockclover.client.ui.paint;

import com.blockclover.client.ui.StageTabRules;
import com.blockclover.client.ui.reveal.GrimoireRevealPaint;
import com.blockclover.loot.RoadTrinkets;
import com.blockclover.rerolls.RerollStore;
import com.blockclover.stats.LevelHolds;
import com.blockclover.stats.LevelRules;
import com.blockclover.stats.Stat;
import com.blockclover.stats.StatPoints;
import com.blockclover.stats.StatRules;
import com.blockclover.stats.StatsTable;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.function.ToDoubleFunction;
import org.jspecify.annotations.Nullable;

public final class StatSheetLayout {
   public static final int SHEET_W = 840;
   public static final int SHEET_H = 472;
   private static final String K = "blockclover.screen.stats.";
   public static final List<String> RAIL = List.of("status", "race", "stages", "grimoire", "inventory", "equipment", "party", "trade");
   public static final List<String> RAIL_RELICS = List.of("status", "race", "stages", "grimoire", "inventory", "equipment", "relics", "party", "trade");
   private static final List<String> EARLY_RAIL = RAIL.stream().filter(tab -> !tab.equals("stages")).toList();
   private static final List<String> EARLY_RAIL_RELICS = RAIL_RELICS.stream().filter(tab -> !tab.equals("stages")).toList();
   static final int RAIL_W = 420;
   public static final double GLOW_SECONDS = 0.75;
   private static final String[] BONUS_KEYS = new String[]{"meleeDamage", "spellDamage", "knockbackResist", "manaCost", "cooldown"};
   @Nullable
   private static StatSheetPaint.Pal pal;
   @Nullable
   private static CloverTexelSurface base;
   private final StatSheetLayout.Model m;
   private List<StatSheetPaint.Row> conditionDetails = List.of();
   @Nullable
   private RoadEquipmentPage equipment;
   private GrimoireBagView bag = GrimoireBagView.EMPTY;
   private final StatSheetLayout.Lang L;
   private final StatsTable D;
   private final StatSheetPaint.Pal P;
   @Nullable
   private StatResetPaint.Gate resetGate;
   @Nullable
   private PartyPage.State party;
   @Nullable
   private TradePage.State trade;
   @Nullable
   private RelicPagePaint.View relics;
   private final List<StatSheetLayout.Region> regions = new ArrayList<>();
   @Nullable
   private StatSheetLayout.Alerts alerts;
   private static final int[] LEFT = new int[]{14, 14, 286, 444};
   private static final int[] RIGHT = new int[]{310, 14, 516, 444};
   private static final int PLATE_CX = 157;
   private static final int PLATE_Y = 26;
   private static final int MEDAL_CX = 46;
   private static final int MEDAL_CY = 72;
   private static final int MEDAL_R = 17;
   private static final int[] PORTRAIT = new int[]{49, 102, 216, 184};
   private static final int GROUND_X0 = 62;
   private static final int GROUND_X1 = 252;
   private static final int GROUND_Y = 258;
   private static final int[] EDIT = new int[]{73, 279, 50, 11};
   private static final int[] OUTFITS = new int[]{133, 274, 108, 21};
   public static final int OUTFITS_OVERLAY_PAD = 3;
   public static final int OUTFITS_OVERLAY_X = OUTFITS[0] - 3;
   public static final int OUTFITS_OVERLAY_Y = OUTFITS[1] - 3;
   public static final int OUTFITS_OVERLAY_W = OUTFITS[2] + 6;
   public static final int OUTFITS_OVERLAY_H = OUTFITS[3] + 6;
   private static final int IDENT_X = 24;
   private static final int IDENT_Y = 306;
   private static final int IDENT_W = 266;
   private static final int IDENT_ROW = 22;
   private static final int VITALS_X = 24;
   private static final int VITALS_Y = 380;
   private static final int VITALS_W = 266;
   private static final int VITALS_ROW = 25;
   private static final int TABS_X = 322;
   private static final int TABS_Y = 22;
   private static final int TABS_H = 17;
   private static final int CONTENT_X = 318;
   private static final int CONTENT_Y = 48;
   private static final int CONTENT_W = 500;
   private static final int STAT_ROWS_Y = 60;
   private static final int STAT_ROWS_H = 54;
   private static final int STAT_ROWS_GAP = 4;
   private static final int FOOTER_Y = 424;
   private static final Map<String, StatSheetLayout.Derived> DERIVED = Map.of(
      "health",
      new StatSheetLayout.Derived("health", "health", StatRules.Derived::health, StatSheetLayout::fmtInt, 1),
      "mana",
      new StatSheetLayout.Derived("mana", "mana", StatRules.Derived::mana, StatSheetLayout::fmtInt, 1),
      "regen",
      new StatSheetLayout.Derived("regen", "regen", StatRules.Derived::regenActive, StatSheetLayout::fmtRegen, 1),
      "rest",
      new StatSheetLayout.Derived("rest", "rest", StatRules.Derived::regenResting, StatSheetLayout::fmtRegen, 1),
      "melee",
      new StatSheetLayout.Derived("melee", "melee", StatRules.Derived::meleeDamage, StatSheetLayout::fmtMult, 1),
      "spell",
      new StatSheetLayout.Derived("spell", "spell", StatRules.Derived::spellDamage, StatSheetLayout::fmtMult, 1),
      "knock",
      new StatSheetLayout.Derived("knock", "knock", StatRules.Derived::knockbackResist, v -> StatSheetPaint.round(v * 100.0) + "%", 1),
      "cost",
      new StatSheetLayout.Derived("cost", "cost", StatRules.Derived::manaCost, StatSheetLayout::fmtMult, -1),
      "cooldown",
      new StatSheetLayout.Derived("cooldown", "cooldown", StatRules.Derived::cooldown, StatSheetLayout::fmtMult, -1)
   );
   private static final Map<Stat, String[]> STAT_GIVES = Map.of(
      Stat.BODY,
      new String[]{"health", "melee", "knock"},
      Stat.POWER,
      new String[]{"mana", "spell"},
      Stat.CONTROL,
      new String[]{"regen", "rest", "cost", "cooldown"}
   );

   public static double displayMaxHealth(double derivedMax, double liveMaxHealth) {
      return Double.isFinite(liveMaxHealth) && liveMaxHealth > 0.0 ? liveMaxHealth : derivedMax;
   }

   public static double displayHealthFrac(double currentHealth, double displayMax) {
      return Double.isFinite(currentHealth) && Double.isFinite(displayMax) && displayMax > 0.0 ? Math.max(0.0, Math.min(1.0, currentHealth / displayMax)) : 0.0;
   }

   public static List<String> rail(boolean relics, int level) {
      if (!StageTabRules.unlocked(level)) {
         return relics ? EARLY_RAIL_RELICS : EARLY_RAIL;
      } else {
         return relics ? RAIL_RELICS : RAIL;
      }
   }

   private void alert(CloverTexelSurface s, int x, int y) {
      if (this.alerts != null) {
         this.alerts.anchors().add(new StatSheetLayout.Alert(x, y));
      } else {
         StatSheetPaint.badge(s, x, y, this.P, this.m.t());
      }
   }

   private StatSheetLayout(StatSheetLayout.Model m, StatSheetLayout.Lang lang, StatsTable table) {
      this.m = m;
      this.L = lang;
      this.D = table;
      this.P = pal();
   }

   public static synchronized StatSheetPaint.Pal pal() {
      if (pal == null) {
         pal = new StatSheetPaint.Pal(CloverUiThemes.grimoire());
      }

      return pal;
   }

   public static List<StatSheetLayout.Region> paintSheet(CloverTexelSurface out, StatSheetLayout.Model m, StatSheetLayout.Lang lang, StatsTable table) {
      return paintSheet(out, m, lang, table, null);
   }

   public static List<StatSheetLayout.Region> paintSheet(
      CloverTexelSurface out, StatSheetLayout.Model m, StatSheetLayout.Lang lang, StatsTable table, @Nullable RoadEquipmentPage equipment
   ) {
      return paintSheet(out, m, lang, table, equipment, null);
   }

   public static List<StatSheetLayout.Region> paintSheet(
      CloverTexelSurface out,
      StatSheetLayout.Model m,
      StatSheetLayout.Lang lang,
      StatsTable table,
      @Nullable RoadEquipmentPage equipment,
      @Nullable GrimoireBagView bag
   ) {
      return paintSheet(out, m, lang, table, equipment, bag, null);
   }

   public static List<StatSheetLayout.Region> paintSheet(
      CloverTexelSurface out,
      StatSheetLayout.Model m,
      StatSheetLayout.Lang lang,
      StatsTable table,
      @Nullable RoadEquipmentPage equipment,
      @Nullable GrimoireBagView bag,
      @Nullable StatResetPaint.Gate resetGate
   ) {
      return paintSheet(out, m, lang, table, equipment, bag, resetGate, null);
   }

   public static List<StatSheetLayout.Region> paintSheet(
      CloverTexelSurface out,
      StatSheetLayout.Model m,
      StatSheetLayout.Lang lang,
      StatsTable table,
      @Nullable RoadEquipmentPage equipment,
      @Nullable GrimoireBagView bag,
      @Nullable StatResetPaint.Gate resetGate,
      @Nullable PartyPage.State party
   ) {
      return paintSheet(out, m, lang, table, equipment, bag, resetGate, party, null);
   }

   public static List<StatSheetLayout.Region> paintSheet(
      CloverTexelSurface out,
      StatSheetLayout.Model m,
      StatSheetLayout.Lang lang,
      StatsTable table,
      @Nullable RoadEquipmentPage equipment,
      @Nullable GrimoireBagView bag,
      @Nullable StatResetPaint.Gate resetGate,
      @Nullable PartyPage.State party,
      @Nullable TradePage.State trade
   ) {
      return paintSheet(out, m, lang, table, equipment, bag, resetGate, party, trade, null);
   }

   public static List<StatSheetLayout.Region> paintSheet(
      CloverTexelSurface out,
      StatSheetLayout.Model m,
      StatSheetLayout.Lang lang,
      StatsTable table,
      @Nullable RoadEquipmentPage equipment,
      @Nullable GrimoireBagView bag,
      @Nullable StatResetPaint.Gate resetGate,
      @Nullable PartyPage.State party,
      @Nullable TradePage.State trade,
      @Nullable RelicPagePaint.View relics
   ) {
      return paintSheet(out, m, lang, table, equipment, bag, resetGate, party, trade, relics, null);
   }

   public static List<StatSheetLayout.Region> paintSheet(
      CloverTexelSurface out,
      StatSheetLayout.Model m,
      StatSheetLayout.Lang lang,
      StatsTable table,
      @Nullable RoadEquipmentPage equipment,
      @Nullable GrimoireBagView bag,
      @Nullable StatResetPaint.Gate resetGate,
      @Nullable PartyPage.State party,
      @Nullable TradePage.State trade,
      @Nullable RelicPagePaint.View relics,
      @Nullable StatSheetLayout.Alerts alerts
   ) {
      StatSheetLayout v = new StatSheetLayout(m, lang, table);
      v.alerts = alerts;
      v.relics = relics;
      v.resetGate = resetGate;
      v.party = party;
      v.trade = trade;
      v.equipment = equipment;
      v.bag = bag != null ? bag : GrimoireBagView.EMPTY;
      System.arraycopy(base(v.P).data, 0, out.data, 0, out.data.length);
      out.clearClip();
      v.paintLeft(out);
      v.paintTabs(out);
      String var12 = m.tab();
      switch (var12) {
         case "status":
            v.paintStatus(out);
            break;
         case "race":
            v.paintRace(out);
            break;
         case "grimoire":
            v.paintGrimoire(out);
            break;
         case "inventory":
            v.paintInventory(out);
            break;
         case "equipment":
            if (equipment != null) {
               equipment.paint(out, lang, v.regions);
            }
            break;
         case "relics":
            if (relics != null) {
               RelicPagePaint.paint(out, lang, v.P, relics, v.regions);
            }
            break;
         case "party":
            if (party != null) {
               PartyPage.paint(out, lang, v.P, party, m.hover(), v.regions);
            }
            break;
         case "trade":
            if (trade != null) {
               trade.onPaint().accept(TradePage.paint(out, trade.view(), lang, v.P, v.regions));
            } else {
               TradePage.paint(out, lang, v.P, m.hover(), v.regions);
            }
            break;
         case "stages":
            v.paintStages(out);
            break;
         default:
            v.paintStatus(out);
      }

      v.paintFooter(out);
      return List.copyOf(v.regions);
   }

   public static void paintTop(
      CloverTexelSurface out, StatSheetLayout.Model m, StatSheetLayout.Lang lang, StatsTable table, List<StatSheetLayout.Region> regions
   ) {
      paintTop(out, m, lang, table, regions, List.of());
   }

   public static void paintTop(
      CloverTexelSurface out,
      StatSheetLayout.Model m,
      StatSheetLayout.Lang lang,
      StatsTable table,
      List<StatSheetLayout.Region> regions,
      List<StatSheetPaint.Row> conditionDetails
   ) {
      paintTop(out, m, lang, table, regions, conditionDetails, null);
   }

   public static void paintTop(
      CloverTexelSurface out,
      StatSheetLayout.Model m,
      StatSheetLayout.Lang lang,
      StatsTable table,
      List<StatSheetLayout.Region> regions,
      List<StatSheetPaint.Row> conditionDetails,
      @Nullable RoadEquipmentPage equipment
   ) {
      paintTop(out, m, lang, table, regions, conditionDetails, equipment, null);
   }

   public static void paintTop(
      CloverTexelSurface out,
      StatSheetLayout.Model m,
      StatSheetLayout.Lang lang,
      StatsTable table,
      List<StatSheetLayout.Region> regions,
      List<StatSheetPaint.Row> conditionDetails,
      @Nullable RoadEquipmentPage equipment,
      @Nullable GrimoireBagView bag
   ) {
      paintTop(out, m, lang, table, regions, conditionDetails, equipment, bag, null, List.of());
   }

   public static void paintTop(
      CloverTexelSurface out,
      StatSheetLayout.Model m,
      StatSheetLayout.Lang lang,
      StatsTable table,
      List<StatSheetLayout.Region> regions,
      List<StatSheetPaint.Row> conditionDetails,
      @Nullable RoadEquipmentPage equipment,
      @Nullable GrimoireBagView bag,
      @Nullable TradePage.State trade,
      List<TradePage.RegionInfo> tradeRegions
   ) {
      Arrays.fill(out.data, 0);
      out.clearClip();
      StatSheetLayout v = new StatSheetLayout(m, lang, table);
      v.equipment = equipment;
      v.bag = bag != null ? bag : GrimoireBagView.EMPTY;
      v.trade = trade;
      v.regions.addAll(regions);
      v.conditionDetails = conditionDetails;
      if (trade != null && m.tab().equals("trade")) {
         String at = m.hover() != null && m.hover().startsWith("trade.") ? m.hover() : (m.hover() == null ? trade.view().focus() : null);
         TradePage.paintTip(out, at, v.P, lang, trade.compare(), tradeRegions, 840, 472);
      }

      v.paintTip(out);
      v.paintNotice(out);
   }

   @Nullable
   public static String hit(List<StatSheetLayout.Region> regions, int x, int y) {
      for (int i = regions.size() - 1; i >= 0; i--) {
         StatSheetLayout.Region r = regions.get(i);
         if (x >= r.x() && y >= r.y() && x < r.x() + r.w() && y < r.y() + r.h()) {
            return r.id();
         }
      }

      return null;
   }

   private static synchronized CloverTexelSurface base(StatSheetPaint.Pal P) {
      if (base == null) {
         base = paintBase(P);
      }

      return base;
   }

   public static void restoreOutfitsBackdrop(CloverTexelSurface sheet) {
      CloverTexelSurface backdrop = base(pal());

      for (int row = 0; row < OUTFITS_OVERLAY_H; row++) {
         int offset = (OUTFITS_OVERLAY_Y + row) * 840 + OUTFITS_OVERLAY_X;
         System.arraycopy(backdrop.data, offset, sheet.data, offset, OUTFITS_OVERLAY_W);
      }
   }

   public static void paintOutfitsOverlay(CloverTexelSurface out, boolean hover, boolean fresh, double t, StatSheetLayout.Lang lang) {
      Arrays.fill(out.data, 0);
      out.clearClip();
      StatSheetPaint.outfitsButton(out, 3, 3, OUTFITS[2], OUTFITS[3], pal(), hover, fresh, t, lang.tr("blockclover.screen.stats.outfits"));
   }

   public static int[] portraitBox() {
      return (int[])PORTRAIT.clone();
   }

   public static int feetY() {
      return 258;
   }

   private StatsTable.Race race() {
      return StatRules.findRace(this.D, this.m.race());
   }

   private StatsTable.RaceClass cls() {
      return StatRules.findClass(this.race(), this.m.cls());
   }

   public static int grimoireIconX() {
      return 85;
   }

   public static int grimoireIconY() {
      return 345;
   }

   private String grimoireName() {
      return this.m.boundBook().isEmpty()
         ? this.L.tr("blockclover.grimoire." + this.grim().id())
         : this.L.tr("blockclover.screen.stats.edition." + this.m.boundBook());
   }

   private StatsTable.Grimoire grim() {
      return StatRules.findGrimoire(this.D, this.m.hasGrimoire() ? this.m.grimoire() : "none");
   }

   private String statName(Stat s) {
      return this.m.anti() && s != Stat.BODY ? this.L.tr("blockclover.stat." + s.id() + ".anti") : this.L.tr("blockclover.stat." + s.id());
   }

   private String statShort(Stat s) {
      String name = this.statName(s);
      if (this.m.anti()) {
         return name.split(" ")[0];
      } else {
         String[] words = name.split(" ");
         return words[words.length - 1];
      }
   }

   private String raceName(StatsTable.Race r) {
      return this.L.tr("blockclover.race." + r.id());
   }

   private String className(StatsTable.RaceClass c) {
      return this.L.tr("blockclover.class." + c.id());
   }

   private CloverUiThemes.Tones sheetRaceTone(StatsTable.Race race) {
      return this.P.rarity.get(race.id().equals("dwarf") ? "uncommon" : race.rarity());
   }

   private String rarityName(StatsTable.Race r) {
      return this.L.tr("blockclover.screen.stats.rarity." + r.rarity());
   }

   private String grimRarityName(String tier) {
      return this.L.tr("blockclover.screen.grimoire.rarity." + tier);
   }

   private CloverUiThemes.Tones leafTones(int leaves) {
      return leaves >= 5 ? GrimoireBagData.tones("mythical") : (leaves == 4 ? GrimoireBagData.tones("legendary") : this.P.gold);
   }

   private String trait(StatsTable.Race r) {
      return this.L.tr("blockclover.screen.stats.trait." + r.id());
   }

   private boolean hasTrait(StatsTable.Race r) {
      return !this.trait(r).toLowerCase(Locale.ROOT).startsWith("no trait");
   }

   private int available() {
      return StatRules.pointsAvailable(this.D, this.m.level(), this.cls());
   }

   private int unspent() {
      return this.available() - this.m.trained().sum();
   }

   private int pendingTotal() {
      return this.m.pending().sum();
   }

   private StatPoints withPending() {
      StatPoints t = this.m.trained();
      StatPoints p = this.m.pending();
      return new StatPoints(t.body() + p.body(), t.power() + p.power(), t.control() + p.control());
   }

   private StatRules.Derived derive(StatPoints trained) {
      StatRules.Derived base = this.baseDerived(trained);
      return this.equipment == null ? base : RoadTrinkets.derive(this.equipment.collection(), this.equipment.wearer(), this.equipment.healthy(), base);
   }

   private StatRules.Derived baseDerived(StatPoints trained) {
      return StatRules.derive(this.D, this.m.level(), this.m.race(), this.m.cls(), this.grim().id(), trained);
   }

   private boolean isHeld() {
      return LevelHolds.closedAt(this.D, this.m.level(), this.m.gatesCleared());
   }

   private long xpNeed() {
      return LevelRules.xpToNext(this.D, this.m.level());
   }

   private long xpInto() {
      return this.isHeld() ? this.xpNeed() : Math.min(this.m.xp(), this.xpNeed());
   }

   private double xpFrac() {
      return this.m.level() >= this.D.maxLevel() ? 1.0 : (double)this.xpInto() / Math.max(1L, this.xpNeed());
   }

   private static int capOf(StatsTable D, StatsTable.Race r, Stat s) {
      return StatRules.capOf(D, r, s);
   }

   private static double raceBonus(StatsTable.Race r, String key) {
      return switch (key) {
         case "meleeDamage" -> r.bonus().meleeDamage();
         case "spellDamage" -> r.bonus().spellDamage();
         case "knockbackResist" -> r.bonus().knockbackResist();
         case "manaCost" -> r.bonus().manaCost();
         default -> r.bonus().cooldown();
      };
   }

   public static int[] trackCells(int trained, int pend, int tilt) {
      int gold = Math.max(0, trained + Math.min(0, tilt));
      int after = Math.max(0, trained + pend + Math.min(0, tilt));
      return new int[]{Math.max(0, tilt), gold, after - gold, Math.max(0, -tilt)};
   }

   private int tiltOf(Stat s) {
      return this.race().tilt().get(s) + this.grim().tilt().get(s);
   }

   public static String fmtInt(double n) {
      return String.format(Locale.US, "%,d", Math.round(n));
   }

   public static String fixed(double n, int digits) {
      String s = new BigDecimal(n).setScale(digits, RoundingMode.HALF_UP).toPlainString();
      return n < 0.0 && !s.startsWith("-") ? "-" + s : s;
   }

   public static String num(double n) {
      return n == Math.rint(n) && Math.abs(n) < 1.0E15 ? Long.toString((long)n) : Double.toString(n);
   }

   static String fmtMult(double n) {
      return "x" + fixed(n, 2);
   }

   static String fmtPct(double n) {
      return (n > 0.0 ? "+" : "") + fixed(Math.round(n * 1000.0) / 10.0, Math.abs(n * 100.0) < 10.0 ? 1 : 0) + "%";
   }

   static String fmtSigned(int n) {
      return (n > 0 ? "+" : (n < 0 ? "-" : "")) + Math.abs(n);
   }

   static String fmtRegen(double n) {
      return fixed(n, 1) + "/s";
   }

   static String pctOf(double w) {
      return StatSheetPaint.round(w * 100.0) + "%";
   }

   private String oneIn(double p) {
      return p >= 0.5 ? StatSheetPaint.round(p * 100.0) + "%" : this.L.tr("blockclover.screen.stats.common.one_in", fmtInt(1.0 / p));
   }

   private String derivedLabel(String key) {
      return this.L.tr("blockclover.screen.stats.attr." + key);
   }

   private CloverTexelSurface.Text tx() {
      return CloverTexelSurface.Text.of("text").colour(this.P.text).shadow(this.P.textShadow);
   }

   private CloverTexelSurface.Text mc() {
      return CloverTexelSurface.Text.of("micro").colour(this.P.textDim).tracking(1);
   }

   private void region(String id, int x, int y, int w, int h) {
      this.regions.add(new StatSheetLayout.Region(id, x, y, w, h));
   }

   private CloverUiThemes.Tones goldTones() {
      return this.P.gold;
   }

   private CloverUiThemes.Tones dimTones() {
      return StatSheetPaint.tones(this.P.goldDim.d(), this.P.goldDim.b(), this.P.goldDim.l(), this.P.goldDim.l());
   }

   private CloverUiThemes.Tones iconTones() {
      return this.goldTones();
   }

   private CloverUiThemes.Tones iconLit() {
      return StatSheetPaint.tones(this.P.gold.b(), this.P.gold.l(), this.P.gold.hOrL(), this.P.gold.hOrL());
   }

   private CloverUiThemes.Tones sealTones() {
      return StatSheetPaint.tones(this.P.seal.d(), this.P.seal.b(), this.P.seal.l(), this.P.seal.l());
   }

   private int markOn() {
      return this.P.touches ? this.P.leaf.l() : this.P.accent.b();
   }

   private static String upper(String s) {
      return s.toUpperCase(Locale.ROOT);
   }

   private static void hair(CloverTexelSurface s, int x, int y, int w, int colour, int seed) {
      for (int i = 0; i < w; i++) {
         int e = Math.min(i, w - 1 - i);
         double a = e < 16 ? e / 16.0 : 1.0;
         if ((i * 7 + seed * 13) % 97 / 97.0 < a) {
            s.px(x + i, y, colour);
         }
      }
   }

   private void divider(CloverTexelSurface s, int x, int y, int w, int seed) {
      int mid = x + (w >> 1);

      for (int i = 0; i < w; i++) {
         int px = x + i;
         if (Math.abs(px - mid) >= 9) {
            int e = Math.min(i, w - 1 - i);
            double a = e < 20 ? e / 20.0 : 1.0;
            if (CloverTexelSurface.hash01(px, y, seed) < a) {
               s.px(px, y, Math.abs(px - mid) < 14 ? this.P.gold.l() : this.P.gold.b());
            }

            if (CloverTexelSurface.hash01(px, y + 1, seed + 1) < a) {
               s.px(px, y + 1, this.P.ink);
            }

            if (CloverTexelSurface.hash01(px, y + 2, seed + 2) < a * 0.5) {
               s.px(px, y + 2, this.P.shadow);
            }
         }
      }

      StatSheetPaint.cross(s, mid, y, this.P, 3, 5, 3, 0, null);
   }

   private static CloverTexelSurface paintBase(StatSheetPaint.Pal P) {
      CloverTexelSurface s = new CloverTexelSurface(840, 472);
      StatSheetPaint.field(s, 0, 0, 840, 472, P.cover, "cover", 5);
      StatSheetPaint.rim(s, 0, 0, 840, 472, P, 4, P.gold, false);
      StatSheetPaint.tooling(s, 6, 6, 828, 460, P.cover, 3);
      StatSheetPaint.tooling(s, 9, 9, 822, 454, P.cover, 2);

      for (int[] r : new int[][]{LEFT, RIGHT}) {
         boolean left = r == LEFT;
         int[] inner = StatSheetPaint.panel(s, r[0], r[1], r[2], r[3], P, "page", null, true, left ? 13 : 17, 3, false);
         int deep = left ? 6 : 4;

         for (int d = 0; d < deep; d++) {
            int gx = left ? inner[0] + inner[2] - 1 - d : inner[0] + d;
            double a = 0.7 * (1.0 - (double)d / deep);

            for (int j = inner[1] + 1; j < inner[1] + inner[3] - 1; j++) {
               if (CloverTexelSurface.hash01(gx, j, 47) < a) {
                  s.px(gx, j, P.shadow);
               }
            }
         }

         int x1 = r[0] + r[2] - 1;
         int y1 = r[1] + r[3] - 1;
         StatSheetPaint.cornerCap(s, r[0], r[1], "tl", P, 12);
         StatSheetPaint.cornerCap(s, x1, r[1], "tr", P, 12);
         StatSheetPaint.cornerCap(s, r[0], y1, "bl", P, 12);
         StatSheetPaint.cornerCap(s, x1, y1, "br", P, 12);
      }

      int sx = LEFT[0] + LEFT[2];
      int sw = RIGHT[0] - sx;

      for (int jx = LEFT[1] + 2; jx < LEFT[1] + LEFT[3] - 2; jx++) {
         for (int i = 0; i < sw; i++) {
            s.px(sx + i, jx, i != 0 && i != sw - 1 ? CloverTexelSurface.shade(P.cover.d(), -0.3) : P.ink);
         }

         if (jx % 6 < 2) {
            s.px(sx + (sw >> 1), jx, P.touches && jx % 12 >= 6 ? P.leaf.b() : P.gold.d());
         }
      }

      StatSheetPaint.cross(s, sx + (sw >> 1), 236, P, 6, 9, 4, 1, P.leaf);

      for (int[] r : new int[][]{LEFT, RIGHT}) {
         StatSheetPaint.cross(s, r[0] + (r[2] >> 1), 7, P, 2, 4, 2, 0, null);
      }

      paintGrowth(s, P, true);
      StatSheetPaint.cornerCap(s, 0, 0, "tl", P, 22);
      StatSheetPaint.cornerCap(s, 839, 0, "tr", P, 22);
      StatSheetPaint.cornerCap(s, 0, 471, "bl", P, 22);
      StatSheetPaint.cornerCap(s, 839, 471, "br", P, 22);
      paintGrowth(s, P, false);
      hair(s, RIGHT[0] + 8, 424, RIGHT[2] - 16, P.gold.d(), 9);
      if (P.touches) {
         paintPageTouches(s, P);
      }

      return s;
   }

   private static void paintPageTouches(CloverTexelSurface s, StatSheetPaint.Pal P) {
      int R0 = 19;
      int[][] leaves = new int[][]{{140, 1}, {166, 1}, {192, 1}, {218, 1}, {40, -1}, {14, -1}, {-12, -1}, {-38, -1}};

      for (int[] l : leaves) {
         double th = l[0] * Math.PI / 180.0;
         double c = StrictMath.cos(th);
         double sn = StrictMath.sin(th);
         double dx = l[1] > 0 ? -sn : sn;
         double dy = l[1] > 0 ? c : -c;
         dx += c * 0.35;
         dy += sn * 0.35;
         double mm = StatSheetPaint.hypot(dx, dy);
         StatSheetPaint.leaf(s, 46.5 + R0 * c, 72.5 + R0 * sn, dx / mm, dy / mm, 6.0, 1.7, P, null);
      }

      CloverUiThemes.Tones G = P.leaf;
      int mid = StatSheetPaint.round(157.0);
      int period = 30;
      int gy = 258;

      for (int i = -30; i <= 30; i++) {
         int e = Math.abs(i);
         if (e <= 22 || CloverTexelSurface.hash01(mid + i, gy - 1, 95) < (30 - e) / 9.0) {
            s.px(mid + i, gy - 1, P.shadow);
         }

         if (e <= 14 || e <= 20 && CloverTexelSurface.hash01(mid + i, gy - 2, 96) < (20 - e) / 7.0) {
            s.px(mid + i, gy - 2, P.shadow);
         }
      }

      for (int x = 65; x <= 249; x++) {
         if (!front(x, period)) {
            strand(s, P, x, period);
         }
      }

      for (int xx = 62; xx <= 252; xx++) {
         s.px(xx, gy, P.ink);
         s.px(xx, gy + 1, P.gold.l());
         s.px(xx, gy + 2, P.gold.b());
         s.px(xx, gy + 3, P.gold.d());
         s.px(xx, gy + 4, P.ink);
      }

      StatSheetPaint.diamond(s, 58, gy, P, true);
      StatSheetPaint.diamond(s, 252, gy, P, true);

      for (int xx = 65; xx <= 249; xx++) {
         if (front(xx, period)) {
            strand(s, P, xx, period);
         }
      }

      for (int k = 0; 69.5 + k * period / 2.0 < 246.0; k++) {
         int xxx = StatSheetPaint.round(69.5 + k * period / 2.0);
         boolean up = k % 2 == 1;
         if (Math.abs(xxx - mid) >= 22) {
            StatSheetPaint.leaf(s, xxx + 0.5, wave(xxx, period) + (up ? 0.0 : 1.5), up ? 0.6 : -0.6, up ? -0.8 : 0.8, 6.0, 1.7, P, null);
         }
      }
   }

   private static double rodTheta(int x, int period) {
      return (double)(x - 62) / period * Math.PI * 2.0;
   }

   private static int wave(int x, int period) {
      return 260 + StatSheetPaint.round(4.0 * StrictMath.sin(rodTheta(x, period)));
   }

   private static boolean front(int x, int period) {
      return StrictMath.cos(rodTheta(x, period)) > 0.0;
   }

   private static void strand(CloverTexelSurface s, StatSheetPaint.Pal P, int x, int period) {
      int y = wave(x, period);
      s.px(x, y, CloverTexelSurface.hash01(x, y, 97) < 0.2 ? P.leaf.l() : P.leaf.b());
      s.px(x, y + 1, P.leaf.d());
   }

   private static boolean inPage(int x, int y, int inset) {
      for (int[] r : new int[][]{LEFT, RIGHT}) {
         if (x >= r[0] + inset && x < r[0] + r[2] - inset && y >= r[1] + inset && y < r[1] + r[3] - inset) {
            return true;
         }
      }

      return false;
   }

   private static boolean onCap(int x, int y) {
      for (int[] r : new int[][]{LEFT, RIGHT}) {
         if ((x >= r[0] - 1 && x <= r[0] + 13 || x >= r[0] + r[2] - 14 && x <= r[0] + r[2])
            && (y >= r[1] - 1 && y <= r[1] + 13 || y >= r[1] + r[3] - 14 && y <= r[1] + r[3])) {
            return true;
         }
      }

      return false;
   }

   private static void paintGrowth(CloverTexelSurface s, StatSheetPaint.Pal P, boolean vines) {
      int W = 840;
      int H = 472;
      if (vines) {
         StatSheetPaint.Mask mask = (x, y) -> !inPage(x, y, 4) && !onCap(x, y);
         StatSheetPaint.vine(s, StatSheetPaint.vinePath(16, H - 8, 1, 0, 236, 2.0, 52.0, 0.6), P, 3, 11, 30, new int[]{96, 188}, mask);
         StatSheetPaint.vine(s, StatSheetPaint.vinePath(7, H - 18, 0, -1, 168, 2.0, 46.0, 2.1), P, 6, 11, 30, new int[]{84}, mask);
         StatSheetPaint.vine(s, StatSheetPaint.vinePath(W - 17, 7, -1, 0, 204, 2.0, 50.0, 3.4), P, 9, 11, 30, new int[]{120}, mask);
         StatSheetPaint.vine(s, StatSheetPaint.vinePath(W - 8, 18, 0, 1, 132, 2.0, 44.0, 1.2), P, 12, 11, 30, new int[0], mask);
         int spine = LEFT[0] + LEFT[2] + (RIGHT[0] - LEFT[0] - LEFT[2] >> 1);
         StatSheetPaint.vine(s, StatSheetPaint.vinePath(spine, LEFT[1] + LEFT[3] + 3, 0, -1, 74, 1.0, 36.0, 0.0), P, 15, 13, 26, new int[0], mask);
         if (P.touches) {
            StatSheetPaint.vine(s, StatSheetPaint.vinePath(16, 7, 1, 0, 118, 2.0, 48.0, 4.0), P, 18, 11, 30, new int[]{64}, mask);
            StatSheetPaint.vine(s, StatSheetPaint.vinePath(7, 18, 0, 1, 86, 2.0, 42.0, 0.3), P, 21, 11, 30, new int[0], mask);
            StatSheetPaint.vine(s, StatSheetPaint.vinePath(W - 17, H - 8, -1, 0, 128, 2.0, 50.0, 1.9), P, 24, 11, 30, new int[]{72}, mask);
            StatSheetPaint.vine(s, StatSheetPaint.vinePath(W - 8, H - 18, 0, -1, 92, 2.0, 46.0, 5.1), P, 27, 11, 30, new int[0], mask);
            StatSheetPaint.vine(s, StatSheetPaint.vinePath(spine, LEFT[1] - 4, 0, 1, 58, 1.0, 34.0, 3.1), P, 30, 13, 24, new int[0], mask);
         }
      } else {
         StatSheetPaint.Mask mask = (x, y) -> !inPage(x, y, 0);
         StatSheetPaint.Grooves groove = (x, y) -> {
            for (int g : new int[]{6, 7, 9, 10}) {
               if (x == g || y == g || x == W - 1 - g || y == H - 1 - g) {
                  return true;
               }
            }

            return false;
         };
         List<int[]> patches = new ArrayList<>(
            List.of(
               new int[]{34, H - 6, 20, 6, 21},
               new int[]{6, H - 36, 6, 16, 22},
               new int[]{W - 36, 6, 20, 6, 23},
               new int[]{W - 6, 36, 6, 15, 24},
               new int[]{LEFT[0] + LEFT[2] + 5, H - 8, 9, 7, 25}
            )
         );
         if (P.touches) {
            patches.addAll(
               List.of(
                  new int[]{40, 6, 13, 5, 26},
                  new int[]{6, 40, 5, 11, 27},
                  new int[]{W - 40, H - 6, 14, 5, 28},
                  new int[]{W - 6, H - 40, 5, 12, 29},
                  new int[]{LEFT[0] + LEFT[2] + 5, 8, 8, 6, 30},
                  new int[]{W / 2 + 64, 6, 10, 4, 31},
                  new int[]{W / 2 + 150, H - 6, 11, 4, 32},
                  new int[]{6, H / 2 - 24, 4, 9, 33},
                  new int[]{W - 6, H / 2 + 34, 4, 9, 34}
               )
            );
         }

         for (int[] p : patches) {
            StatSheetPaint.moss(s, p[0], p[1], p[2], p[3], P, p[4], 0.6, mask, groove);
         }
      }
   }

   private void paintLeft(CloverTexelSurface s) {
      StatsTable.Race r = this.race();
      StatsTable.RaceClass c = this.cls();
      StatRules.Derived d = this.derive(this.m.trained());
      String plateText = upper(this.m.name());
      if (this.P.touches) {
         int pw = Math.max(120, CloverTexelSurface.measure(plateText, "display", 2, 1) + 20);
         int px0 = StatSheetPaint.round(157.0 - pw / 2.0);

         for (int[] e : new int[][]{{px0 - 2, -1}, {px0 + pw + 1, 1}}) {
            StatSheetPaint.leaf(s, e[0] + 0.5, 30.5, e[1] * 0.86, -0.5, 8.0, 2.0, this.P, null);
            StatSheetPaint.leaf(s, e[0] + 0.5, 36.5, e[1] * 0.86, 0.5, 7.0, 1.8, this.P, null);
         }
      }

      StatSheetPaint.plate(s, 157, 26, plateText, this.P, 120);
      this.region("name", 77, 26, 160, 15);
      StatSheetPaint.medallion(s, 46, 72, 17, this.P, this.P.medal);
      s.type(
         String.valueOf(d.stage()),
         47,
         63,
         CloverTexelSurface.Text.of("display").scale(2).colour(this.P.gold.hOrL()).align(CloverTexelSurface.Align.CENTRE).shadow(this.P.ink)
      );
      s.type(this.L.tr("blockclover.screen.stats.left.stage"), 46, 93, this.mc().align(CloverTexelSurface.Align.CENTRE).colour(this.P.head).tracking(2));
      boolean stages = StageTabRules.unlocked(this.m.level());
      if (stages) {
         this.region("stage", 29, 55, 34, 46);
      }

      int lx = 75;
      s.type(this.L.tr("blockclover.screen.stats.left.level"), lx, 56, this.mc().colour(this.P.textDim).tracking(2));
      int lw = s.type(
         String.valueOf(this.m.level()), lx, 64, CloverTexelSurface.Text.of("display").scale(2).colour(this.P.text).shadow(this.P.textShadow).tracking(2)
      );
      s.type("/ " + this.D.maxLevel(), lx + lw + 5, 75, this.tx().colour(this.P.textMute).shadow(null));
      this.region("level", lx, 54, lw + 40, 30);
      int from = (9 - d.stage()) * this.D.levelsPerStage() + 1;
      int edge = LEFT[0] + LEFT[2] - 12;
      s.type(
         this.L.tr("blockclover.screen.stats.left.magic_stage", d.stage()),
         edge,
         58,
         this.mc().align(CloverTexelSurface.Align.RIGHT).colour(this.P.head).tracking(2)
      );
      String span = stages
         ? this.L.tr("blockclover.screen.stats.left.levels", from, from + this.D.levelsPerStage() - 1)
         : this.L.tr("blockclover.screen.stats.left.stage_intro", this.D.levelsPerStage());
      s.type(span, edge, 68, this.tx().align(CloverTexelSurface.Align.RIGHT).colour(this.P.textDim).shadow(null));
      if (this.isHeld()) {
         s.type(
            this.L.tr("blockclover.screen.stats.left.gate_held"), edge, 80, this.mc().align(CloverTexelSurface.Align.RIGHT).colour(this.P.seal.l()).tracking(1)
         );
      }

      this.region("portrait", PORTRAIT[0], PORTRAIT[1], PORTRAIT[2], PORTRAIT[3]);
      StatSheetPaint.button(
         s, EDIT[0], EDIT[1], EDIT[2], EDIT[3], this.P, "edit".equals(this.m.hover()) ? "hover" : "idle", this.L.tr("blockclover.screen.stats.edit"), "text"
      );
      this.region("edit", EDIT[0], EDIT[1], EDIT[2], EDIT[3]);
      StatSheetPaint.outfitsButton(
         s,
         OUTFITS[0],
         OUTFITS[1],
         OUTFITS[2],
         OUTFITS[3],
         this.P,
         "outfits".equals(this.m.hover()),
         this.m.outfitsFresh(),
         this.m.t(),
         this.L.tr("blockclover.screen.stats.outfits")
      );
      this.region("outfits", OUTFITS[0], OUTFITS[1], OUTFITS[2], OUTFITS[3]);
      CloverUiThemes.Tones rt = this.sheetRaceTone(r);
      String[][] rows = new String[][]{
         {"race", this.L.tr("blockclover.screen.stats.left.race"), this.raceName(r), upper(this.rarityName(r))},
         {
               "class",
               this.L.tr("blockclover.screen.stats." + (r.ranked() ? "common.rank" : "common.class")),
               this.className(c),
               this.L.tr("blockclover.screen.stats.left.class_roll", pctLabel(c.odds()))
         },
         {
               "grimoire",
               this.L.tr("blockclover.screen.stats.left.grimoire"),
               this.m.hasGrimoire() ? this.grimoireName() : this.L.tr("blockclover.screen.stats.left.not_received"),
               this.m.hasGrimoire() ? "" : this.L.tr("blockclover.screen.stats.left.from_quest")
         }
      };
      int y = 306;
      String roleBook = this.m.hasGrimoire() ? this.m.boundBook() : null;
      boolean roled = GrimoireRoleEmblems.words(roleBook) != null;

      for (int i = 0; i < rows.length; i++) {
         if (i % 2 == 0) {
            StatSheetPaint.band(s, 20, y + i * 22 - 6, 274, 21 + (rows[i][0].equals("grimoire") && roled ? 12 : 0), this.P, true);
         }
      }

      for (String[] row : rows) {
         boolean hov = row[0].equals(this.m.hover());
         boolean gem = row[0].equals("race");
         boolean lock = row[0].equals("grimoire") && !this.m.hasGrimoire();
         s.type(row[1], 24, y + 1, CloverTexelSurface.Text.of("text").colour(hov ? this.P.hi : this.P.head).tracking(2).shadow(this.P.ink));
         int vx = 103;
         if (gem) {
            StatSheetPaint.iconAt(s, "gem", vx - 11, y + 1, rt, this.P, true);
         }

         if (row[0].equals("grimoire") && roled) {
            GrimoireRevealPaint.Book rb = GrimoireRevealPaint.book(roleBook, 0.0, List.of(), null);
            GrimoireRoleEmblems.paint(s, roleBook, vx - 15, y + 13, this.P, rb != null ? rb.glow() : this.P.gold, GrimoireRoleEmblems.Form.SHORT, 0);
         }

         if (lock) {
            StatSheetPaint.iconAt(s, "lock", vx - 13, y, this.dimTones(), this.P, true);
         }

         s.type(
            upper(row[2]),
            vx,
            y,
            CloverTexelSurface.Text.of("display").tracking(1).colour(lock ? this.P.textDim : (hov ? this.P.hi : this.P.bright)).shadow(this.P.textShadow)
         );
         if (gem) {
            this.pill(s, row[3], 290, y + 1, rt);
         } else if (row[0].equals("grimoire") && this.m.hasGrimoire() && !this.m.boundBook().isEmpty()) {
            String tier = GrimoireBagData.rarity(this.m.boundBook());
            this.pill(s, upper(this.grimRarityName(tier)), 290, y + 1, GrimoireBagData.tones(tier));
         } else if (!row[3].isEmpty()) {
            s.type(row[3], 290, y + 3, this.mc().align(CloverTexelSurface.Align.RIGHT).colour(this.P.textDim).tracking(1));
         }

         this.region(row[0], 20, y - 4, 274, 20);
         y += 22;
      }

      StatRules.Derived dp = this.pendingTotal() != 0 ? this.derive(this.withPending()) : null;
      double maxHealth = displayMaxHealth(d.health(), this.m.liveMaxHealth());
      double health = maxHealth * this.m.healthFrac();
      double mana = d.mana() * this.m.manaFrac();
      boolean exhausted = this.m.exhausted();
      boolean top = this.m.level() >= this.D.maxLevel();
      int var45 = 380;

      for (int v = 0; v < 3; v++) {
         String id = v == 0 ? "bar.health" : (v == 1 ? "bar.mana" : "bar.xp");
         String icon = v == 0 ? "health" : (v == 1 ? "mana" : "xp");
         CloverUiThemes.Tones tones = v == 0 ? this.P.health : (v == 1 ? this.P.mana : this.P.xp);
         String label = v == 0
            ? this.L.tr("blockclover.screen.stats.vitals.health")
            : (
               v == 1
                  ? this.L.tr("blockclover.screen.stats." + (exhausted ? "vitals.mana_exhausted" : "vitals.mana"))
                  : this.L.tr("blockclover.screen.stats." + (this.isHeld() ? "vitals.xp_held" : (top ? "vitals.xp_top" : "vitals.xp")))
            );
         double frac = v == 0 ? this.m.healthFrac() : (v == 1 ? this.m.manaFrac() : this.xpFrac());
         boolean sealed = v == 1 ? exhausted : v == 2 && this.isHeld();
         String value = v == 0
            ? fmtInt(health) + " / " + fmtInt(maxHealth)
            : (
               v == 1
                  ? fmtInt(mana) + " / " + fmtInt(d.mana())
                  : (top ? this.L.tr("blockclover.screen.stats.common.max") : fmtInt(this.xpInto()) + " / " + fmtInt(this.xpNeed()))
            );
         String preview = null;
         if (dp != null && v == 0 && this.m.liveMaxHealth() <= 0.0 && StatSheetPaint.round(dp.health()) != StatSheetPaint.round(d.health())) {
            preview = fmtInt(dp.health());
         } else if (dp != null && v == 1 && StatSheetPaint.round(dp.mana()) != StatSheetPaint.round(d.mana())) {
            preview = fmtInt(dp.mana());
         }

         boolean hovx = id.equals(this.m.hover());
         StatSheetPaint.iconAt(
            s,
            icon,
            24,
            var45 - 1,
            v == 2 ? this.iconTones() : StatSheetPaint.tones(tones.d(), tones.b(), tones.l(), CloverTexelSurface.shade(tones.l(), 0.3)),
            this.P,
            true
         );
         s.type(
            label,
            37,
            var45,
            CloverTexelSurface.Text.of("text").colour(sealed ? this.P.seal.l() : (hovx ? this.P.hi : this.P.text)).tracking(2).shadow(this.P.ink)
         );
         int vxx = 290;
         if (preview != null) {
            int pw = s.type(preview, vxx, var45, this.tx().align(CloverTexelSurface.Align.RIGHT).colour(this.P.up).shadow(this.P.textShadow));
            vxx -= pw + 3;
            s.type(">", vxx, var45, CloverTexelSurface.Text.of("text").colour(this.P.up).align(CloverTexelSurface.Align.RIGHT));
            vxx -= 7;
         }

         s.type(value, vxx, var45, this.tx().align(CloverTexelSurface.Align.RIGHT).colour(hovx ? this.P.hi : this.P.bright));
         StatSheetPaint.bar(
            s, 24, var45 + 10, 266, 8, frac, tones, this.P, v == 2 ? 1 : 0, v == 2 ? 10 : 1, sealed, this.m.t(), hovx ? this.P.gold.d() : this.P.goldDim.b()
         );
         this.region(id, 22, var45 - 3, 270, 23);
         var45 += 25;
      }
   }

   private void paintTabs(CloverTexelSurface s) {
      int railY = 39;
      hair(s, RIGHT[0] + 6, railY, RIGHT[2] - 12, this.P.gold.b(), 5);
      hair(s, RIGHT[0] + 6, railY + 1, RIGHT[2] - 12, this.P.ink, 6);
      int x = 322;
      boolean badgeOn = this.unspent() - this.pendingTotal() > 0;
      int textW = 0;
      List<String> rail = rail(this.relics != null, this.m.level());

      for (String tab : rail) {
         textW += CloverTexelSurface.measure(upper(this.L.tr("blockclover.screen.stats.tab." + tab)), "micro", 1, 1);
      }

      int pad = Math.max(10, Math.min(28, (420 - textW - 2 * (rail.size() - 1)) / rail.size()));

      for (String tab : rail) {
         String label = this.L.tr("blockclover.screen.stats.tab." + tab);
         int w = CloverTexelSurface.measure(upper(label), "micro", 1, 1) + pad;
         boolean on = this.m.tab().equals(tab);
         boolean hov = ("tab." + tab).equals(this.m.hover());
         StatSheetPaint.tab(s, x, 22, w, 17, this.P, on ? "on" : (hov ? "hover" : "idle"), label);

         boolean mark = switch (tab) {
            case "status" -> badgeOn;
            case "stages" -> this.isHeld();
            case "grimoire" -> this.m.hasGrimoire() && (this.m.skillTreePoints() > 0 || this.alerts != null && this.alerts.newPages());
            case "equipment" -> this.alerts != null && this.alerts.newGear();
            case "party" -> this.party != null && this.party.view().badge();
            case "relics" -> this.relics != null && this.relics.view().pendingPick();
            case "trade" -> this.trade != null && this.trade.badge() != TradePage.Badge.NONE;
            default -> false;
         };
         if (mark) {
            this.alert(s, x + w - 7, 20 + (on ? 0 : 2));
         }

         this.region("tab." + tab, x, 22, w, 17);
         x += w + 2;
      }

      int kx = RIGHT[0] + RIGHT[2] - 14;
      int kw = Math.max(9, CloverTexelSurface.measure("TAB", "micro", null, 1) + 6);
      StatSheetPaint.keycap(s, kx - kw, 27, "TAB", this.P);
      s.type(
         this.L.tr("blockclover.screen.stats.tab.page"), kx - kw - 5, 29, this.mc().align(CloverTexelSurface.Align.RIGHT).colour(this.P.textMute).tracking(1)
      );
   }

   private void paintFooter(CloverTexelSurface s) {
      int y = 430;
      List<String> lines = StatSheetPaint.wrapWords(this.helpLine(), "text", 300, null);

      for (int i = 0; i < Math.min(2, lines.size()); i++) {
         s.type(lines.get(i), 322, y + i * 10, this.tx().colour(this.P.textDim).shadow(null));
      }

      int right = RIGHT[0] + RIGHT[2] - 14;
      int n = this.pendingTotal();
      if (n <= 0 && !this.m.waiting()) {
         int x = this.hint(s, right, y, this.m.closeKey(), this.L.tr("blockclover.screen.stats.footer.close"));
         if (this.m.tab().equals("status")) {
            this.hint(s, x, y, "< >", this.L.tr("blockclover.screen.stats.footer.train"));
         }
      } else {
         int cw = 92;
         int uw = 58;
         String cState = this.m.waiting() ? "off" : ("confirm".equals(this.m.hover()) ? "primaryHover" : "primary");
         StatSheetPaint.button(
            s,
            right - cw,
            y - 1,
            cw,
            18,
            this.P,
            cState,
            this.m.waiting() ? this.L.tr("blockclover.screen.stats.footer.saving") : this.L.tr("blockclover.screen.stats.footer.confirm", n),
            "micro"
         );
         this.region("confirm", right - cw, y - 1, cw, 18);
         StatSheetPaint.button(
            s,
            right - cw - uw - 6,
            y - 1,
            uw,
            18,
            this.P,
            this.m.waiting() ? "off" : ("undo".equals(this.m.hover()) ? "hover" : "idle"),
            this.L.tr("blockclover.screen.stats.footer.undo"),
            "micro"
         );
         this.region("undo", right - cw - uw - 6, y - 1, uw, 18);
      }
   }

   private int hint(CloverTexelSurface s, int x, int y, String key, String words) {
      int w = CloverTexelSurface.measure(words, "micro", 1, 1);
      s.type(words, x, y + 5, this.mc().align(CloverTexelSurface.Align.RIGHT).colour(this.P.textMute));
      x -= w + 4;
      int kw = CloverTexelSurface.measure(key, "micro", null, 1) + 6;
      StatSheetPaint.keycap(s, x - kw, y + 3, key, this.P);
      return x - kw - 10;
   }

   @Nullable
   private Stat statOf(@Nullable String h) {
      if (h == null) {
         return null;
      } else {
         for (Stat st : Stat.values()) {
            if (h.equals("stat." + st.id()) || h.equals("minus." + st.id()) || h.equals("plus." + st.id())) {
               return st;
            }
         }

         return null;
      }
   }

   private String helpLine() {
      if (this.m.reservesFooter()) {
         return "";
      } else if ("store.open".equals(this.m.hover())) {
         return this.L.tr("blockclover.store.open_hint");
      } else if (this.m.tab().equals("trade") && this.trade != null) {
         return "";
      } else {
         String h = this.m.hover() != null ? this.m.hover() : "";
         Stat stat = this.statOf(h);
         if (stat != null) {
            return this.L
               .tr("blockclover.screen.stats.help.stat", this.statName(stat), this.L.tr("blockclover.screen.stats.gives." + stat.id()), this.softCapLine());
         } else if (h.startsWith("row.")) {
            return this.L.tr("blockclover.screen.stats.help.row", this.derivedLabel(h.substring(4)));
         } else if (h.equals("reset.open") && this.resetGate != null) {
            return this.resetGate.enabled() ? this.L.tr("blockclover.screen.stats.reset.help") : this.resetGate.reason();
         } else if (h.equals("confirm")) {
            return this.L.tr("blockclover.screen.stats.help.confirm");
         } else if (h.equals("undo")) {
            return this.L.tr("blockclover.screen.stats.help.undo");
         } else if (h.equals("edit")) {
            return this.L.tr("blockclover.screen.stats.help.edit");
         } else if (h.equals("outfits")) {
            return this.L.tr("blockclover.screen.stats." + (this.m.outfitsFresh() ? "help.outfits_fresh" : "help.outfits_visited"));
         } else if (h.equals("race")) {
            return this.L.tr("blockclover.screen.stats.help.race");
         } else if (h.equals("grimoire")) {
            return !this.m.boundBook().isEmpty()
               ? this.L.tr("blockclover.screen.stats." + (this.m.bookCount() > 1 ? "help.switch_edition" : "help.bound_edition"))
               : this.L.tr("blockclover.screen.stats." + (this.m.hasGrimoire() ? "help.grimoire" : "help.grimoire_none"));
         } else if (h.equals("bar.xp")) {
            return this.L.tr("blockclover.screen.stats." + (this.isHeld() ? "help.xp_held" : "help.xp"));
         } else if (h.equals("bar.mana") && this.m.exhausted()) {
            return this.L.tr("blockclover.screen.stats.help.mana_exhausted", pctOf(this.D.exhaustion().slow()));
         } else if (h.equals("bar.mana")) {
            return this.L.tr("blockclover.screen.stats.help.mana");
         } else if (h.startsWith("tab.")) {
            return this.L.tr("blockclover.screen.stats.help.tabs_all", rail(this.relics != null, this.m.level()).size());
         } else if (h.equals("info.second")) {
            return this.L.tr("blockclover.screen.stats.help.second");
         } else if (this.m.tab().equals("party") && this.party != null) {
            return PartyPage.help(this.L, this.party, h);
         } else if (h.equals("act.choose_grimoire")) {
            return this.L.tr("blockclover.screen.stats.choice.help");
         } else if (h.equals("act.roll_grimoire") && !this.bag.pending().isEmpty()) {
            return this.L.tr("blockclover.screen.stats.bag.resume");
         } else if (!this.bag.solo() || !this.m.tab().equals("inventory") && (!this.m.tab().equals("grimoire") || this.showPages())) {
            if (this.m.tab().equals("grimoire")) {
               return this.showPages()
                  ? this.L.tr("blockclover.screen.stats.help.grimoire_page")
                  : this.L.tr("blockclover.screen.stats." + (this.bag.bagOwned() ? "bag.help_owned" : "bag.help_none"));
            } else if (this.m.tab().equals("inventory")) {
               return this.L.tr("blockclover.screen.stats.help.inventory_page");
            } else if (this.m.tab().equals("relics")) {
               return this.L.tr("blockclover.screen.relics.help");
            } else if (this.m.tab().equals("equipment")) {
               return this.L
                  .tr(this.equipment != null && "collection".equals(this.equipment.view()) ? "blockclover.gear.help_collection" : "blockclover.gear.help");
            } else if (this.m.tab().equals("status")) {
               return "";
            } else {
               return this.m.tab().equals("race")
                  ? this.L
                     .tr(
                        "blockclover.screen.stats.help.race_page",
                        this.L.tr("blockclover.screen.stats." + (this.race().ranked() ? "common.rank_word" : "common.class_word"))
                     )
                  : this.L.tr("blockclover.screen.stats.help.stages_page");
            }
         } else {
            return this.L.tr("blockclover.screen.stats." + (this.m.bookCount() > 0 ? "choice.help" : "choice.receive"));
         }
      }
   }

   private StatSheetLayout.Band bandOf(int total) {
      List<StatsTable.SoftCap> caps = this.D.softCaps();

      for (int i = 0; i < caps.size(); i++) {
         if (total <= caps.get(i).upTo()) {
            return new StatSheetLayout.Band(i, caps.get(i).weight());
         }
      }

      int ix = caps.size() - 1;
      return new StatSheetLayout.Band(ix, caps.get(ix).weight());
   }

   private int[] notches() {
      List<StatsTable.SoftCap> caps = this.D.softCaps();
      int[] out = new int[caps.size() - 1];

      for (int i = 0; i < out.length; i++) {
         out[i] = (int)caps.get(i).upTo();
      }

      return out;
   }

   private String softCapLine() {
      List<StatsTable.SoftCap> caps = this.D.softCaps();
      List<String> parts = new ArrayList<>();

      for (int i = 0; i < caps.size() - 1; i++) {
         parts.add(this.L.tr("blockclover.screen.stats.softcap.band", num(caps.get(i).upTo()), pctOf(caps.get(i + 1).weight())));
      }

      return String.join(this.L.tr("blockclover.screen.stats.softcap.join"), parts);
   }

   private void paintStatus(CloverTexelSurface s) {
      StatRules.Derived now = this.derive(this.m.trained());
      int n = this.pendingTotal();
      StatRules.Derived after = n != 0 ? this.derive(this.withPending()) : null;
      int u = this.unspent();
      int cx = 318;
      int cw = 500;
      String right = n != 0
         ? this.L.tr("blockclover.screen.stats.status.points_pending", u, u - n)
         : this.L
            .tr("blockclover.screen.stats.status.to_spend", this.L.tr("blockclover.screen.stats." + (u == 1 ? "status.point_one" : "status.point_many"), u));
      StatSheetPaint.rule(
         s, cx + 2, 50, cw - 4, this.L.tr("blockclover.screen.stats.status.training"), this.P, right, u - n > 0 ? this.P.up : this.P.textMute, "text", "text"
      );
      Stat hoverStat = this.statOf(this.m.hover());
      Set<String> lit = new HashSet<>(hoverStat != null ? List.of(STAT_GIVES.get(hoverStat)) : List.of());
      StatsTable.Race rc = this.race();
      int vx = cx + cw - 58;
      int trackX = cx + 34;
      int trackRoom = vx - 52 - trackX;
      int maxEnd = 0;

      for (Stat st : Stat.values()) {
         maxEnd = Math.max(maxEnd, capOf(this.D, rc, st) + Math.max(0, this.tiltOf(st)));
      }

      int cell = maxEnd * 3 + maxEnd / 10 + 2 <= trackRoom ? 3 : 2;
      Stat[] stats = Stat.values();

      for (int i = 0; i < stats.length; i += 2) {
         StatSheetPaint.band(s, cx, rowY(i), cw, 54, this.P, true);
      }

      for (int i = 0; i < stats.length - 1; i++) {
         this.divider(s, cx + 6, rowY(i) + 54 + 1, cw - 12, i + 20);
      }

      for (int i = 0; i < stats.length; i++) {
         Stat st = stats[i];
         int y = rowY(i);
         int cap = capOf(this.D, rc, st);
         int tilt = this.tiltOf(st);
         int trained = this.m.trained().get(st);
         int pend = this.m.pending().get(st);
         int total = trained + tilt;
         int totalAfter = total + pend;
         boolean focus = this.m.focus() == st;
         boolean hov = hoverStat == st;
         double glowAge = this.m.glow() != null && this.m.glow().stats().contains(st) ? this.m.glow().age() : Double.POSITIVE_INFINITY;
         boolean glowing = glowAge >= 0.0 && glowAge < 0.75;
         StatSheetPaint.medallion(s, cx + 15, y + 19, 11, this.P, this.P.medal);
         if (glowing) {
            StatSheetPaint.glowRing(s, cx + 15, y + 19, 11, this.P, glowAge / 0.75, this.P.accent);
         }

         StatSheetPaint.iconAt(s, st.id(), cx + 7, y + 11, !focus && !hov && !glowing ? this.goldTones() : this.iconLit(), this.P, false);
         s.type(
            upper(this.statName(st)),
            trackX,
            y + 8,
            CloverTexelSurface.Text.of("display").colour(!focus && !hov ? this.P.text : this.P.hi).shadow(this.P.textShadow).tracking(2)
         );
         s.type(
            this.L.tr("blockclover.screen.stats.status.gives_" + st.id()),
            trackX,
            y + 21,
            this.mc().colour(!focus && !hov ? this.P.textMute : this.P.textDim).tracking(1)
         );
         int[] cells = trackCells(trained, pend, tilt);
         List<StatSheetPaint.Seg> segs = new ArrayList<>();
         if (tilt > 0) {
            segs.add(
               new StatSheetPaint.Seg(tilt, StatSheetPaint.tones(CloverTexelSurface.shade(this.P.textMute, -0.3), this.P.textMute, this.P.textDim), false)
            );
         }

         segs.add(new StatSheetPaint.Seg(cells[1], StatSheetPaint.tones(this.P.gold.b(), this.P.gold.l(), this.P.gold.hOrL()), false));
         if (pend != 0) {
            segs.add(
               new StatSheetPaint.Seg(
                  cells[2], StatSheetPaint.tones(CloverTexelSurface.shade(this.P.up, -0.3), this.P.up, CloverTexelSurface.shade(this.P.up, 0.35)), false
               )
            );
         }

         if (tilt < 0) {
            segs.add(new StatSheetPaint.Seg(-tilt, StatSheetPaint.tones(this.P.down, this.P.down, this.P.down), true));
         }

         StatSheetPaint.pips(s, trackX, y + 35, 6, cap, segs, this.P, this.notches(), cap + Math.max(0, tilt), cell);
         int showN = pend != 0 ? totalAfter : total;
         int nw = s.type(
            String.valueOf(showN),
            vx,
            y + 8,
            CloverTexelSurface.Text.of("display")
               .colour(pend != 0 ? this.P.up : this.P.text)
               .align(CloverTexelSurface.Align.RIGHT)
               .shadow(this.P.textShadow)
               .tracking(2)
         );
         if (pend != 0) {
            s.type("+" + pend, vx - nw - 4, y + 9, this.tx().align(CloverTexelSurface.Align.RIGHT).colour(this.P.up));
         }

         String how = tilt != 0 ? this.L.tr("blockclover.screen.stats.status.track_lean", trained + pend, cap, fmtSigned(tilt)) : trained + pend + " / " + cap;
         s.type(how, vx, y + 21, this.mc().align(CloverTexelSurface.Align.RIGHT).colour(this.P.textMute));
         boolean atCap = trained + pend >= cap;
         StatSheetLayout.Band next = this.bandOf(totalAfter + 1);
         String word = atCap
            ? this.L.tr("blockclover.screen.stats.status.at_cap")
            : (next.weight() >= 1.0 ? "" : this.L.tr("blockclover.screen.stats.status.gain", pctOf(next.weight())));
         int wordColour = atCap ? this.P.head : (next.i() == 1 ? this.P.accent.l() : this.P.down);
         if (!word.isEmpty()) {
            s.type(word, vx, y + 36, this.mc().align(CloverTexelSurface.Align.RIGHT).colour(wordColour).tracking(1));
         }

         this.region("stat." + st.id(), cx, y, cw - 50, 54);
         boolean canMinus = pend > 0 && !this.m.waiting();
         boolean canPlus = !atCap && u - n > 0 && !this.m.waiting();
         int bx = cx + cw - 46;
         int by = y + 18;
         StatSheetPaint.button(s, bx, by, 20, 18, this.P, !canMinus ? "off" : (("minus." + st.id()).equals(this.m.hover()) ? "hover" : "idle"), "-", "text");
         StatSheetPaint.button(
            s,
            bx + 23,
            by,
            20,
            18,
            this.P,
            !canPlus ? "off" : (("plus." + st.id()).equals(this.m.hover()) ? "hover" : (focus ? "on" : "idle")),
            "+",
            "text",
            canPlus ? this.P.up : null
         );
         this.region("minus." + st.id(), bx, by, 20, 18);
         this.region("plus." + st.id(), bx + 23, by, 20, 18);
      }

      int ay = rowY(stats.length - 1) + 54 + 6;
      StatSheetPaint.rule(
         s,
         cx + 2,
         ay,
         cw - 4,
         this.L.tr("blockclover.screen.stats.status.attributes"),
         this.P,
         n != 0 ? this.L.tr("blockclover.screen.stats.status.now_after") : null,
         this.P.up
      );
      int colW = 236;
      int rowH = 15;
      int col2 = cx + 4 + colW + 20;
      int below = 13;
      int groupGap = 6;
      int castY = ay + 12 + below + 3 * rowH + groupGap;
      Object[][] groups = new Object[][]{
         {cx + 4, ay + 12, "status.vitals", new String[]{"health", "mana", "regen", "rest"}},
         {col2, ay + 12, "status.offence", new String[]{"melee", "spell", "knock"}},
         {col2, castY, "status.casting", new String[]{"cost", "cooldown"}}
      };

      for (Object[] gr : groups) {
         int gx = (Integer)gr[0];
         int gy = (Integer)gr[1];
         String[] keys = (String[])gr[3];
         this.groupTitle(s, this.L.tr("blockclover.screen.stats." + gr[2]), gx, gy);
         int yx = gy + below;
         this.rowBands(s, gx - 3, yx, colW + 2, keys.length, rowH);

         for (String key : keys) {
            StatSheetLayout.Derived def = DERIVED.get(key);
            boolean hovx = ("row." + key).equals(this.m.hover());
            boolean on = lit.contains(key);
            if (on) {
               s.rect(gx - 3, yx - 2, 2, rowH - 4, this.markOn());
            }

            StatSheetPaint.iconAt(s, def.icon(), gx, yx - 1, !on && !hovx ? this.iconTones() : this.iconLit(), this.P, false);
            s.type(this.derivedLabel(key), gx + 13, yx, this.tx().colour(!on && !hovx ? this.P.textDim : this.P.text).shadow(null));
            double v0 = def.get().applyAsDouble(now);
            int rx = gx + colW - 4;
            if (after != null) {
               double v1 = def.get().applyAsDouble(after);
               String s0 = def.fmt().apply(v0);
               String s1 = def.fmt().apply(v1);
               if (!s0.equals(s1)) {
                  boolean good = (v1 - v0) * def.better() > 0.0;
                  int w1 = s.type(s1, rx, yx, this.tx().align(CloverTexelSurface.Align.RIGHT).colour(good ? this.P.up : this.P.down));
                  rx -= w1 + 3;
                  s.type(">", rx, yx, CloverTexelSurface.Text.of("text").colour(good ? this.P.up : this.P.down).align(CloverTexelSurface.Align.RIGHT));
                  rx -= 7;
                  s.type(s0, rx, yx, this.tx().align(CloverTexelSurface.Align.RIGHT).colour(this.P.textMute).shadow(null));
               } else {
                  s.type(s0, rx, yx, this.tx().align(CloverTexelSurface.Align.RIGHT).colour(this.P.text));
               }
            } else {
               s.type(def.fmt().apply(v0), rx, yx, this.tx().align(CloverTexelSurface.Align.RIGHT).colour(!on && !hovx ? this.P.text : this.P.hi));
            }

            this.region("row." + key, gx - 3, yx - 3, colW + 2, rowH - 2);
            yx += rowH;
         }
      }

      int ly = ay + 12 + below + 4 * rowH + groupGap;
      this.groupTitle(s, this.L.tr("blockclover.screen.stats.status.training_points"), cx + 4, ly);
      StatsTable.RaceClass c = this.cls();
      int byLevel = (this.m.level() - 1) * this.D.pointsPerLevel();
      int bonus = 0;

      for (int at : c.bonusPointLevels()) {
         if (at <= this.m.level()) {
            bonus++;
         }
      }

      Object[][] ledger = new Object[][]{
         {this.L.tr("blockclover.screen.stats.status.from_levels"), String.valueOf(byLevel), null},
         {
               this.L
                  .tr(
                     "blockclover.screen.stats.status.from_your",
                     this.L.tr("blockclover.screen.stats." + (this.race().ranked() ? "common.rank_word" : "common.class_word"))
                  ),
               !c.bonusPointLevels().isEmpty()
                  ? this.L.tr("blockclover.screen.stats.status.bonus_of", bonus, c.bonusPointLevels().size())
                  : this.L.tr("blockclover.screen.stats.common.none"),
               null
         },
         {this.L.tr("blockclover.screen.stats.status.spent"), String.valueOf(this.m.trained().sum()), null},
         {this.L.tr("blockclover.screen.stats.status.to_spend_row"), String.valueOf(u - n), u - n > 0 ? this.P.up : this.P.textMute}
      };
      int yx = ly + below;
      this.rowBands(s, cx + 1, yx, colW + 2, ledger.length, rowH);

      for (Object[] row : ledger) {
         s.type((String)row[0], cx + 17, yx, this.tx().colour(this.P.textDim).shadow(null));
         s.type((String)row[1], cx + 4 + colW - 4, yx, this.tx().align(CloverTexelSurface.Align.RIGHT).colour(row[2] != null ? (Integer)row[2] : this.P.text));
         yx += rowH;
      }

      StatSheetLayout.Region ledgerRegion = new StatSheetLayout.Region("ledger", cx, ly - 2, colW + 8, below + 4 * rowH);
      this.regions.add(ledgerRegion);
      if (this.resetGate != null) {
         this.regions.add(StatResetPaint.control(s, ledgerRegion, this.resetGate, this.m.hover(), this.P, this.L.tr("blockclover.screen.stats.reset.button")));
      }

      this.paintSoftCaps(s, col2, castY + below + 2 * rowH + groupGap, colW - 4);
   }

   private static int rowY(int i) {
      return 60 + i * 58;
   }

   private void pill(CloverTexelSurface s, String text, int x, int y, CloverUiThemes.Tones T) {
      int w = CloverTexelSurface.measure(text, "micro", 1, 1) + 8;
      int x0 = x - w;
      s.rect(x0 + 1, y - 2, w - 2, 9, T.d());
      s.hline(x0 + 1, y - 2, w - 2, T.b());
      s.hline(x0 + 1, y + 6, w - 2, CloverTexelSurface.shade(T.d(), -0.35));
      s.vline(x0, y - 1, 7, T.b());
      s.vline(x0 + w - 1, y - 1, 7, CloverTexelSurface.shade(T.d(), -0.2));
      s.type(text, x0 + 4, y, CloverTexelSurface.Text.of("micro").colour(T.hOrL()).tracking(1));
   }

   private void rowBands(CloverTexelSurface s, int x, int y, int w, int n, int step) {
      for (int i = 0; i < n; i += 2) {
         StatSheetPaint.band(s, x, y + i * step - 3, w, step - 2, this.P, false);
      }
   }

   private int[] bigBox(CloverTexelSurface s, int x, int y, int w, int h) {
      StatSheetPaint.band(s, x, y, w, h, this.P, true);
      return new int[]{x + 3, y + 3, w - 6, h - 6};
   }

   private void groupTitle(CloverTexelSurface s, String title, int x, int y) {
      s.type(title, x, y, CloverTexelSurface.Text.of("text").colour(this.P.bright).tracking(2).shadow(this.P.ink));
   }

   private void paintSoftCaps(CloverTexelSurface s, int x, int y, int w) {
      this.groupTitle(s, this.L.tr("blockclover.screen.stats.softcap.title"), x, y);
      int capN = this.D.trainedCap();
      int gap = 3;
      List<StatsTable.SoftCap> caps = this.D.softCaps();
      int last = caps.size() - 1;
      int room = w - gap * last;
      double from = 0.0;
      int sx = x;

      for (int i = 0; i < caps.size(); i++) {
         StatsTable.SoftCap b = caps.get(i);
         double to = Math.min(b.upTo(), (double)capN);
         int sw = i == last ? x + w - sx : StatSheetPaint.round(room * (to - from) / capN);
         CloverUiThemes.Tones T = i == 0
            ? StatSheetPaint.tones(this.P.gold.b(), this.P.gold.l(), this.P.gold.hOrL())
            : (
               i == 1
                  ? StatSheetPaint.tones(this.P.gold.d(), this.P.gold.b(), this.P.gold.l())
                  : StatSheetPaint.tones(CloverTexelSurface.shade(this.P.gold.d(), -0.3), this.P.gold.d(), this.P.gold.b())
            );
         StatSheetPaint.bar(s, sx, y + 12, sw, 7, 1.0, T, this.P, 0, 1, false, 0.0, null);
         int rw = s.type(num(from + 1.0) + (i == last ? "+" : "-" + num(b.upTo())), sx, y + 23, this.mc().colour(this.P.textMute).tracking(1));
         s.type(
            b.weight() >= 1.0 ? this.L.tr("blockclover.screen.stats.softcap.full") : pctOf(b.weight()),
            sx + rw + 5,
            y + 23,
            this.mc().colour(i == 0 ? this.P.textDim : (i == 1 ? this.P.accent.l() : this.P.down)).tracking(1)
         );
         sx += sw + gap;
         from = b.upTo();
      }

      this.region("softcaps", x - 3, y - 3, w + 6, 34);
   }

   private static String traitName(String trait) {
      int at = trait.indexOf(58);
      return at < 0 ? trait : trait.substring(0, at);
   }

   private void paintGrimoire(CloverTexelSurface s) {
      int cx = 318;
      int cw = 500;
      GrimoireRevealPaint.Book b = GrimoireRevealPaint.book(this.m.boundBook(), 0.0, List.of(), null);
      StatSheetLayout.Grim g = this.m.grim();
      boolean noBook = !this.m.hasGrimoire();
      GrimoirePagesPaint.Pages pages = g != null && !noBook ? g.pages() : null;
      boolean showPages = this.showPages();
      String rarity = GrimoireBagData.rarity(this.m.boundBook());
      CloverUiThemes.Tones glow = b != null ? GrimoireBagData.tones(rarity) : this.P.gold;
      StatSheetPaint.rule(
         s,
         cx + 2,
         50,
         cw - 4,
         this.L.tr("blockclover.screen.stats.grim.equipped"),
         this.P,
         b != null
            ? this.L.tr("blockclover.screen.stats.grim.leaf_magic", b.leaves(), upper(b.magic()))
            : (noBook ? this.L.tr("blockclover.screen.stats.bag.none_received") : null),
         b != null ? glow.l() : this.P.textMute
      );
      int ey = 64;
      this.bigBox(s, cx, ey, cw, 102);
      int dx = cx + 79;
      if (noBook) {
         StatSheetPaint.dropShadow(s, cx + 11, ey + 11, 56, 80, this.P, 2);
         s.hline(cx + 11, ey + 10, 56, this.P.goldDim.b());
         s.hline(cx + 11, ey + 91, 56, this.P.goldDim.d());
         s.vline(cx + 10, ey + 11, 80, this.P.goldDim.b());
         s.vline(cx + 67, ey + 11, 80, this.P.goldDim.d());
         s.rect(cx + 11, ey + 11, 56, 80, this.P.ink);
         s.rect(cx + 12, ey + 12, 54, 78, 1446420);
         StatSheetPaint.iconAt(s, "lock", cx + 35, ey + 46, this.P.gold, this.P, true);
         s.type(
            this.L.tr("blockclover.screen.stats.bag.no_grimoire"),
            dx,
            ey + 14,
            CloverTexelSurface.Text.of("display").scale(2).colour(this.P.textDim).tracking(2).shadow(this.P.ink)
         );
         List<String> lines = StatSheetPaint.wrapWords(
            this.L.tr("blockclover.screen.stats." + (this.bag.solo() ? "choice.receive" : "bag.no_grimoire_line")), "text", 278, null
         );

         for (int i = 0; i < Math.min(3, lines.size()); i++) {
            s.type(lines.get(i), dx, ey + 44 + i * 12, this.tx().colour(this.P.textMute).shadow(null));
         }
      } else {
         if (b != null) {
            StatSheetPaint.dropShadow(s, cx + 11, ey + 11, 56, 80, this.P, 2);
            GrimoireRevealPaint.bookCover(s, this.m.boundBook(), cx + 11, ey + 11, 56, 80, this.P, glow);
         }

         s.type(upper(this.grimoireName()), dx, ey + 11, CloverTexelSurface.Text.of("display").scale(2).colour(glow.hOrL()).tracking(2).shadow(this.P.ink));
         if (b != null) {
            String tier = upper(this.grimRarityName(rarity)) + (this.bag.solo() ? "" : " " + pctLabel(GrimoireBagData.chance(this.m.boundBook())));
            String leaf = this.L.tr("blockclover.screen.stats.grim.leaf", b.leaves());
            int tierRight = dx + CloverTexelSurface.measure(tier, "micro", 1, 1) + 8;
            int leafRight = tierRight + 6 + CloverTexelSurface.measure(leaf, "micro", 1, 1) + 8;
            this.pill(s, tier, tierRight, ey + 36, glow);
            this.pill(s, leaf, leafRight, ey + 36, this.leafTones(b.leaves()));
            s.type(b.magic(), dx, ey + 50, this.tx().colour(this.P.head));
            this.region("grim.equipped", cx + 8, ey + 8, 64, 86);
         }

         int roleW = b != null ? GrimoireRoleEmblems.size(this.m.boundBook(), GrimoireRoleEmblems.Form.LINE, 0)[0] : 0;
         if (roleW > 0) {
            int hy = 50;
            int from = cx + 12 + CloverTexelSurface.measure(upper(this.L.tr("blockclover.screen.stats.grim.equipped")), "text", 2, 1) + 5;
            int end = cx
               + cw
               - 2
               - CloverTexelSurface.measure(this.L.tr("blockclover.screen.stats.grim.leaf_magic", b.leaves(), upper(b.magic())), "micro", 1, 1)
               - 6;
            int rx = Math.max(from + 8, from + end - roleW >> 1);

            for (int i = rx - 6; i < rx + roleW + 6; i++) {
               for (int j = 1; j <= 3; j++) {
                  s.px(i, hy + j, s.get(i, hy + 6));
               }
            }

            GrimoireRoleEmblems.paint(s, this.m.boundBook(), rx, hy - 4, this.P, b.glow(), GrimoireRoleEmblems.Form.LINE, 0);
            this.region("info.role", rx, hy - 4, roleW, 12);
         }

         if (this.race().id().equals("dwarf")) {
            String label = this.L.tr("blockclover.screen.stats.grim.second");
            String line = this.L.tr("blockclover.screen.stats.grim.second_line");
            int right = cx + cw - 134 - 10;
            int tw = CloverTexelSurface.measure(line, "text", null, 1);
            int lx = right - tw - 6 - CloverTexelSurface.measure(label, "micro", 1, 1);
            s.type(label, lx, ey + 51, CloverTexelSurface.Text.of("micro").colour(glow.l()).tracking(1).shadow(this.P.ink));
            s.type(line, right - tw, ey + 50, this.tx().colour(this.P.textDim).shadow(null));
            this.region("info.second", lx, ey + 48, right - lx, 11);
         }

         if (pages == null) {
            if (g != null) {
               List<String> lines = StatSheetPaint.wrapWords(
                  this.L.tr("blockclover.screen.stats.grim.pages_line", String.join(", ", g.pageNames())), "text", 278, null
               );

               for (int i = 0; i < Math.min(2, lines.size()); i++) {
                  s.type(lines.get(i), dx, ey + 64 + i * 11, this.tx().colour(this.P.textDim).shadow(null));
               }
            }
         } else {
            boolean hasTree = g != null && g.skillTreeEntry();
            String[] ids = hasTree ? new String[]{"act.grim_pages", "act.grim_bag", "act.skill_tree"} : new String[]{"act.grim_pages", "act.grim_bag"};
            String bagLabel = this.L.tr("blockclover.screen.stats." + (this.bag.solo() ? "choice.bag" : "bag.to_bag"));
            String[] labels = hasTree
               ? new String[]{
                  this.L.tr("blockclover.screen.stats.pages.to_pages", pages.written(), pages.of()), bagLabel, this.L.tr("blockclover.screen.skilltree.entry")
               }
               : new String[]{this.L.tr("blockclover.screen.stats.pages.to_pages", pages.written(), pages.of()), bagLabel};
            int bw = hasTree ? 88 : 98;
            int gap = hasTree ? 4 : 6;

            for (int i = 0; i < ids.length; i++) {
               boolean on = i == 0 ? showPages : i == 1 && !showPages;
               int bx = dx + i * (bw + gap);
               StatSheetPaint.button(s, bx, ey + 66, bw, 20, this.P, on ? "on" : (ids[i].equals(this.m.hover()) ? "hover" : "idle"), labels[i], "micro");
               this.region(ids[i], bx, ey + 66, bw, 20);
               if ("act.skill_tree".equals(ids[i]) && g.skillTreePoints() > 0) {
                  this.alert(s, bx + bw - 7, ey + 64);
               }
            }
         }

         if (g != null && !g.dodgeKey().isEmpty()) {
            this.paintDodge(s, dx, ey + 90, cx + cw - 10 - dx, g.dodgeKey(), glow);
         }
      }

      int ax = cx + cw - 134;
      int aw = 124;
      boolean locked = this.bag.solo() && this.m.bookCount() == 0;
      int rolls = this.bag.grimoireRerolls();
      boolean deciding = !this.bag.pending().isEmpty();
      boolean canRoll = rolls > 0 || deciding;
      String rollId = this.bag.solo() ? "act.choose_grimoire" : (canRoll ? "act.roll_grimoire" : "store.grimoire_reroll");
      String rollLabel = this.bag.solo()
         ? this.L.tr("blockclover.screen.stats.choice.title")
         : (
            deciding
               ? this.L.tr("blockclover.screen.stats.bag.decide")
               : (
                  canRoll
                     ? this.L.tr("blockclover.screen.stats.bag.reroll_n", rolls)
                     : this.L.tr("blockclover.screen.stats.bag.buy_rerolls", price("grimoire_reroll"))
               )
         );
      boolean rollHov = rollId.equals(this.m.hover());
      StatSheetPaint.button(s, ax, ey + 14, aw, 26, this.P, locked ? "off" : (rollHov ? "primaryHover" : "primary"), rollLabel, "micro");
      if (!locked) {
         this.region(rollId, ax, ey + 14, aw, 26);
      }

      int free = this.bagFree();
      String ruleNote = this.bag.solo()
         ? this.L.tr("blockclover.screen.stats." + (locked ? "choice.locked" : "choice.free"))
         : (
            !this.bag.bagOwned()
               ? this.L.tr("blockclover.screen.stats.bag.note_none")
               : (
                  free > 0
                     ? this.L.tr("blockclover.screen.stats." + (free == 1 ? "bag.note_free_one" : "bag.note_free"), free)
                     : this.L.tr("blockclover.screen.stats.bag.note_full", this.bag.slots(), this.bag.slots())
               )
         );
      int noteColour = this.bag.solo()
         ? (locked ? this.P.textDim : this.P.up)
         : (!this.bag.bagOwned() ? this.P.textMute : (free > 0 ? this.P.up : this.P.down));
      s.type(ruleNote, ax + (aw >> 1), ey + 46, this.mc().align(CloverTexelSurface.Align.CENTRE).colour(noteColour));
      StatSheetPaint.button(
         s,
         ax,
         ey + 66,
         aw,
         20,
         this.P,
         "act.to_inventory".equals(this.m.hover()) ? "hover" : "idle",
         this.L.tr("blockclover.screen.stats." + (this.bag.solo() ? "choice.inventory" : "bag.to_inventory")),
         "micro"
      );
      this.region("act.to_inventory", ax, ey + 66, aw, 20);
      int by = 176;
      if (showPages) {
         StatSheetPaint.rule(
            s,
            cx + 2,
            by,
            cw - 4,
            this.L.tr("blockclover.screen.stats.pages.head"),
            this.P,
            this.L.tr("blockclover.screen.stats.pages.count", pages.written(), pages.of()),
            this.P.hi
         );
         GrimoirePagesPaint.paint(s, cx, by + 14, cw, 414 - (by + 14), this.P, pageWords(this.L), pages, this::region);
      } else {
         this.paintBag(s, by, noBook);
         if (!this.bag.solo()) {
            this.paintOdds(s, noBook);
         }
      }
   }

   private void paintDodge(CloverTexelSurface s, int x, int y, int w, String key, CloverUiThemes.Tones glow) {
      String label = this.L.tr("blockclover.screen.stats.grim.dodge");
      s.type(label, x, y, CloverTexelSurface.Text.of("micro").colour(glow.l()).tracking(1).shadow(this.P.ink));
      int kx = x + CloverTexelSurface.measure(label, "micro", 1, 1) + 6;
      int kw = CloverTexelSurface.measure(key, "micro", 1, 1) + 8;
      this.pill(s, key, kx + kw, y, this.P.gold);
      StatSheetLayout.Lang var10000 = this.L;
      String lx = this.m.boundBook();

      String line = var10000.tr("blockclover.screen.stats." + switch (lx) {
         case "luck" -> "grim.dodge_line_luck";
         case "heath" -> "grim.dodge_line_heath";
         default -> "grim.dodge_line";
      });
      int lx = kx + kw + 6;
      List<String> fit = StatSheetPaint.wrapWords(line, "text", x + w - lx, null);
      s.type(fit.isEmpty() ? "" : fit.get(0), lx, y - 1, this.tx().colour(this.P.textDim).shadow(null));
      this.region("info.dodge", x, y - 2, w, 10);
   }

   private boolean showPages() {
      StatSheetLayout.Grim g = this.m.grim();
      return this.m.hasGrimoire() && g != null && g.pages() != null && "pages".equals(this.bag.section());
   }

   private String bagItem(int i) {
      return i < this.bag.slots() && i < this.bag.stored().size() ? this.bag.stored().get(i) : "";
   }

   private int bagUsed() {
      int n = 0;

      for (int i = 0; this.bag.bagOwned() && i < this.bag.slots(); i++) {
         if (!this.bagItem(i).isEmpty()) {
            n++;
         }
      }

      return n;
   }

   private int bagFree() {
      return this.bag.bagOwned() ? this.bag.slots() - this.bagUsed() : 0;
   }

   private boolean canBuySlot() {
      return this.bag.bagOwned() && this.bag.slots() < GrimoireBagData.maxSlots();
   }

   private void bagIcon(CloverTexelSurface s, String name, int x, int y, CloverUiThemes.Tones t, boolean outline) {
      String[] rows = CloverUiIcons.get("bag", name);
      if (rows != null) {
         Map<Character, Integer> pal = new HashMap<>();
         if (outline) {
            pal.put('o', this.P.ink);
         }

         pal.put('h', t.hOrL());
         pal.put('l', t.l());
         pal.put('b', t.b());
         pal.put('d', t.d());
         s.sprite(x, y, rows, pal);
      }
   }

   private CloverUiThemes.Tones goldLit() {
      return StatSheetPaint.tones(this.P.gold.b(), this.P.gold.l(), this.P.gold.hOrL(), this.P.gold.hOrL());
   }

   private String editionName(String id) {
      return this.L.tr("blockclover.screen.stats.edition." + id);
   }

   static String pctLabel(double p) {
      double v = p * 100.0;
      return (Math.abs(v - Math.round(v)) < 0.05 ? String.valueOf(Math.round(v)) : fixed(v, 1)) + "%";
   }

   private void paintBag(CloverTexelSurface s, int by, boolean noBook) {
      int cx = 318;
      int cw = 500;
      int max = GrimoireBagData.maxSlots();
      boolean owned = this.bag.bagOwned();
      String bagRight = !owned
         ? this.L.tr("blockclover.screen.stats.bag.not_owned")
         : this.L.tr("blockclover.screen.stats.bag.slots_right", this.bagUsed(), this.bag.slots(), max);
      StatSheetPaint.rule(
         s,
         cx + 2,
         by,
         cw - 4,
         this.L.tr("blockclover.screen.stats.bag.head"),
         this.P,
         bagRight,
         !owned ? this.P.textMute : (this.bagFree() > 0 ? this.P.up : this.P.accent.l())
      );
      if (!owned) {
         int ny = 190;
         this.bigBox(s, cx, ny, cw, 144);
         StatSheetPaint.medallion(s, cx + 40, ny + 68, 25, this.P, this.P.medal);
         this.bagIcon(s, "bag", cx + 32, ny + 60, this.dimTones(), false);
         StatSheetPaint.iconAt(s, "lock", cx + 52, ny + 80, this.P.gold, this.P, true);
         int tx = cx + 78;
         s.type(
            this.L.tr("blockclover.screen.stats.bag.no_bag"),
            tx,
            ny + 18,
            CloverTexelSurface.Text.of("display").scale(2).colour(this.P.bright).tracking(1).shadow(this.P.ink)
         );
         List<String> a = StatSheetPaint.wrapWords(
            this.L.tr("blockclover.screen.stats." + (this.bag.solo() ? "choice.storage" : "bag.no_bag_line")), "text", 276, null
         );

         for (int i = 0; i < Math.min(3, a.size()); i++) {
            s.type(a.get(i), tx, ny + 48 + i * 12, this.tx().colour(this.P.textDim).shadow(null));
         }

         List<String> c = StatSheetPaint.wrapWords(this.L.tr("blockclover.screen.stats.bag.no_bag_buy", max), "text", 276, null);

         for (int i = 0; i < Math.min(3, c.size()); i++) {
            s.type(c.get(i), tx, ny + 88 + i * 12, this.tx().colour(this.P.textMute).shadow(null));
         }

         int bx = cx + cw - 134;
         int bw = 124;
         StatSheetPaint.button(
            s,
            bx,
            ny + 42,
            bw,
            28,
            this.P,
            "store.bag".equals(this.m.hover()) ? "primaryHover" : "primary",
            this.L.tr("blockclover.screen.stats.bag.buy_bag"),
            "micro"
         );
         this.region("store.bag", bx, ny + 42, bw, 28);
         s.type(
            this.L.tr("blockclover.screen.stats.bag.cost", price("bag")),
            bx + (bw >> 1),
            ny + 76,
            this.mc().align(CloverTexelSurface.Align.CENTRE).colour(this.P.gold.l())
         );
         s.type(
            this.L.tr("blockclover.screen.stats.bag.includes", 1),
            bx + (bw >> 1),
            ny + 90,
            this.mc().align(CloverTexelSurface.Align.CENTRE).colour(this.P.textMute)
         );
         s.type(
            this.L.tr("blockclover.screen.stats.bag.expandable", max),
            bx + (bw >> 1),
            ny + 101,
            this.mc().align(CloverTexelSurface.Align.CENTRE).colour(this.P.textMute)
         );
      } else {
         int sy = 190;
         int sh = 102;
         int sw = 78;
         int gap = 6;

         for (int i = 0; i < max; i++) {
            int x = cx + 1 + i * (sw + gap);
            boolean unlocked = i < this.bag.slots();
            String item = unlocked ? this.bagItem(i) : "";
            boolean nextBuy = !unlocked && i == this.bag.slots();
            boolean sel = this.bag.selected() == i;
            String regId = nextBuy ? "store.slot" : "bagslot." + i;
            boolean hov = regId.equals(this.m.hover());
            String slotLabel = this.L.tr("blockclover.screen.stats.bag.slot", i + 1);
            if (!item.isEmpty()) {
               String tier = GrimoireBagData.rarity(item);
               CloverUiThemes.Tones ir = GrimoireBagData.tones(tier);
               int fill = hov ? this.P.rowHover : this.P.band;
               if (sel) {
                  StatSheetPaint.panel(
                     s,
                     x,
                     sy,
                     sw,
                     sh,
                     this.P,
                     "page",
                     StatSheetPaint.tones(this.P.page.d(), this.P.rowOn, CloverTexelSurface.shade(this.P.rowOn, 0.06)),
                     false,
                     81 + i,
                     2,
                     true,
                     ir
                  );
               } else {
                  StatSheetPaint.well(s, x, sy, sw, sh, this.P, fill);
                  if (hov) {
                     s.hline(x + 1, sy + 1, sw - 2, ir.b());
                  }
               }

               s.type(slotLabel, x + 5, sy + 5, this.mc().colour(this.P.textMute));
               int leaves = GrimoireBagData.leaves(item);
               s.type(
                  this.L.tr("blockclover.screen.stats.bag.leaves_short", leaves),
                  x + sw - 5,
                  sy + 5,
                  this.mc().align(CloverTexelSurface.Align.RIGHT).colour(leaves == 4 ? this.leafTones(4).hOrL() : this.leafTones(leaves).l())
               );
               if (GrimoireRevealPaint.book(item, 0.0, List.of(), null) != null) {
                  int bx = x + (sw - 40 >> 1);
                  GrimoireRevealPaint.bookCover(s, item, bx, sy + 15, 40, 56, this.P, sel ? ir : StatSheetPaint.tones(fill, fill, fill, fill));
                  StatSheetPaint.dropShadow(s, bx, sy + 15, 40, 56, this.P, 1);
               }

               s.type(
                  this.editionName(item),
                  x + (sw >> 1),
                  sy + 77,
                  this.tx().align(CloverTexelSurface.Align.CENTRE).colour(!sel && !hov ? ir.l() : ir.hOrL()).maxWidth(sw - 8)
               );
               s.type(upper(this.grimRarityName(tier)), x + (sw >> 1), sy + 90, this.mc().align(CloverTexelSurface.Align.CENTRE).colour(ir.l()));
            } else if (unlocked) {
               StatSheetPaint.well(s, x, sy, sw, sh, this.P, hov ? this.P.rowHover : this.P.well);
               s.type(slotLabel, x + 5, sy + 5, this.mc().colour(this.P.textMute));
               this.bagIcon(
                  s, "clover3", x + (sw - 11 >> 1), sy + 36, StatSheetPaint.tones(this.P.well, this.P.pipEmpty, this.P.pipEmpty, this.P.pipEmpty), false
               );
               s.type(
                  this.L.tr("blockclover.screen.stats.bag.empty"),
                  x + (sw >> 1),
                  sy + 56,
                  this.mc().align(CloverTexelSurface.Align.CENTRE).colour(this.P.textMute)
               );
               s.type(
                  this.L.tr("blockclover.screen.stats.bag.open_slot"),
                  x + (sw >> 1),
                  sy + 68,
                  this.mc().align(CloverTexelSurface.Align.CENTRE).colour(this.P.goldDim.l())
               );
            } else if (nextBuy) {
               StatSheetPaint.band(s, x, sy, sw, sh, this.P, true);
               if (hov) {
                  s.tint(x + 2, sy + 2, sw - 4, sh - 4, this.P.gold.d(), 0.18);
               }

               s.type(slotLabel, x + 5, sy + 5, this.mc().colour(this.P.gold.b()));
               StatSheetPaint.medallion(s, x + (sw >> 1), sy + 38, 14, this.P, this.P.medal);
               this.bagIcon(s, "slotPlus", x + (sw >> 1) - 8, sy + 30, hov ? this.goldLit() : this.goldTones(), false);
               StatSheetPaint.button(
                  s, x + 5, sy + 55, sw - 10, 18, this.P, hov ? "primaryHover" : "primary", this.L.tr("blockclover.screen.stats.bag.buy_slot"), "micro"
               );
               s.type(price("slot"), x + (sw >> 1), sy + 77, this.mc().align(CloverTexelSurface.Align.CENTRE).colour(this.P.textDim));
               s.type(
                  this.L.tr("blockclover.screen.stats.bag.currency"),
                  x + (sw >> 1),
                  sy + 87,
                  this.mc().align(CloverTexelSurface.Align.CENTRE).colour(this.P.textMute)
               );
            } else {
               StatSheetPaint.well(s, x, sy, sw, sh, this.P, CloverTexelSurface.shade(this.P.well, -0.22));
               s.type(slotLabel, x + 5, sy + 5, this.mc().colour(this.P.pipEmpty));
               StatSheetPaint.iconAt(s, "lock", x + (sw - 9 >> 1), sy + 40, this.dimTones(), this.P, true);
               s.type(
                  this.L.tr("blockclover.screen.stats.bag.locked"),
                  x + (sw >> 1),
                  sy + 58,
                  this.mc().align(CloverTexelSurface.Align.CENTRE).colour(this.P.pipEmpty)
               );
            }

            this.region(regId, x, sy, sw, sh);
         }

         int ay = 298;
         StatSheetPaint.band(s, cx, ay, cw, 36, this.P, true);
         int selIdx = this.bag.selected();
         String selItem = selIdx >= 0 ? this.bagItem(selIdx) : "";
         if (!selItem.isEmpty()) {
            String rarity = GrimoireBagData.rarity(selItem);
            CloverUiThemes.Tones sr = GrimoireBagData.tones(rarity);
            GrimoireRevealPaint.Book sb = GrimoireRevealPaint.book(selItem, 0.0, List.of(), null);
            s.type(
               this.L.tr("blockclover.screen.stats.bag.sel_title", selIdx + 1, upper(this.editionName(selItem))),
               cx + 10,
               ay + 8,
               CloverTexelSurface.Text.of("display").colour(sr.hOrL()).tracking(1).shadow(this.P.ink)
            );
            s.type(
               this.L.tr("blockclover.screen.stats.bag.sel_line", this.grimRarityName(rarity), GrimoireBagData.leaves(selItem), sb != null ? sb.magic() : ""),
               cx + 10,
               ay + 21,
               this.tx().colour(this.P.textDim).shadow(null)
            );
            boolean confirming = this.bag.confirmDiscard() == selIdx;
            int discW = confirming ? 92 : 66;
            int eqW = 98;
            int eqX = cx + cw - 8 - discW - 6 - eqW;
            StatSheetPaint.button(
               s,
               eqX,
               ay + 7,
               eqW,
               22,
               this.P,
               "act.bag_equip".equals(this.m.hover()) ? "primaryHover" : "primary",
               this.L.tr("blockclover.screen.stats." + (noBook ? "bag.equip" : "bag.equip_swap")),
               "micro"
            );
            this.region("act.bag_equip", eqX, ay + 7, eqW, 22);
            int discX = cx + cw - 8 - discW;
            StatSheetPaint.button(
               s,
               discX,
               ay + 7,
               discW,
               22,
               this.P,
               "act.bag_discard".equals(this.m.hover()) ? "hover" : (confirming ? "on" : "idle"),
               this.L.tr("blockclover.screen.stats." + (confirming ? "bag.confirm_drop" : "bag.discard")),
               "micro"
            );
            this.region("act.bag_discard", discX, ay + 7, discW, 22);
         } else {
            s.type(
               this.L.tr("blockclover.screen.stats." + (this.bag.solo() ? "choice.select" : "bag.strip_hint")),
               cx + 10,
               ay + 14,
               this.tx().colour(this.P.textDim).shadow(null)
            );
            if (this.canBuySlot()) {
               int bw = 112;
               StatSheetPaint.button(
                  s,
                  cx + cw - 8 - bw,
                  ay + 7,
                  bw,
                  22,
                  this.P,
                  "store.slot_bar".equals(this.m.hover()) ? "primaryHover" : "primary",
                  this.L.tr("blockclover.screen.stats.bag.buy_bag_slot", price("slot")),
                  "micro"
               );
               this.region("store.slot_bar", cx + cw - 8 - bw, ay + 7, bw, 22);
            } else {
               s.type(
                  this.L.tr("blockclover.screen.stats.bag.all_slots", max),
                  cx + cw - 10,
                  ay + 16,
                  this.mc().align(CloverTexelSurface.Align.RIGHT).colour(this.P.up)
               );
            }
         }
      }
   }

   private void paintOdds(CloverTexelSurface s, boolean noBook) {
      int cx = 318;
      int cw = 500;
      int ry = 346;
      StatSheetPaint.rule(s, cx + 2, ry, cw - 4, this.L.tr("blockclover.screen.stats.bag.odds_head"), this.P, null, null);
      List<GrimoireBagData.Tier> tiers = GrimoireBagData.tiers();
      int gap = 5;
      int cardW = (cw - gap * (tiers.size() - 1)) / tiers.size();
      int cardH = 52;
      int cardY = ry + 14;
      String mineId = !noBook && !this.m.boundBook().isEmpty() ? GrimoireBagData.rarity(this.m.boundBook()) : "";

      for (int i = 0; i < tiers.size(); i++) {
         GrimoireBagData.Tier tier = tiers.get(i);
         int kx = cx + i * (cardW + gap);
         boolean hov = ("grimtier." + tier.id()).equals(this.m.hover());
         boolean mine = tier.id().equals(mineId);
         CloverUiThemes.Tones T = tier.tones();
         if (mine) {
            StatSheetPaint.panel(
               s,
               kx,
               cardY,
               cardW,
               cardH,
               this.P,
               "page",
               StatSheetPaint.tones(this.P.page.d(), this.P.rowOn, CloverTexelSurface.shade(this.P.rowOn, 0.06)),
               false,
               91 + i,
               2,
               true,
               T
            );
         } else {
            StatSheetPaint.well(s, kx, cardY, cardW, cardH, this.P, hov ? this.P.rowHover : this.P.well);
         }

         StatSheetPaint.iconAt(s, "gem", kx + 6, cardY + 6, T, this.P, true);
         s.type(this.grimRarityName(tier.id()), kx + 15, cardY + 6, this.tx().colour(!mine && !hov ? T.l() : T.hOrL()));
         s.type(
            pctLabel(tier.odds()),
            kx + cardW - 5,
            cardY + 18,
            this.tx().align(CloverTexelSurface.Align.RIGHT).colour(mine ? this.P.bright : this.P.gold.l()).shadow(null)
         );
         s.type(this.L.tr("blockclover.screen.stats.grim.leaf", GrimoireBagData.tierLeaves(tier)), kx + 6, cardY + 20, this.mc().colour(T.l()));
         List<String> names = new ArrayList<>();

         for (String id : tier.books()) {
            names.add(this.editionName(id));
         }

         for (int n = 0; n < names.size(); n += 2) {
            String line = String.join(", ", names.subList(n, Math.min(n + 2, names.size())));
            s.type(upper(line), kx + 6, cardY + 28 + n / 2 * 7, this.mc().colour(mine ? this.P.textDim : this.P.textMute).tracking(0).maxWidth(cardW - 12));
         }

         int track = cardW - 14;
         double fill = Math.ceil(tier.odds() * track) / track;
         StatSheetPaint.bar(s, kx + 6, cardY + 43, cardW - 12, 5, fill, T, this.P, 0, 1, false, 0.0, null);
         this.region("grimtier." + tier.id(), kx, cardY, cardW, cardH);
      }
   }

   private static String price(String product) {
      return String.format(Locale.US, "%,d", RerollStore.price(product));
   }

   private void paintInventory(CloverTexelSurface s) {
      int cx = 318;
      int cw = 500;
      StatsTable.Race r = this.race();
      StatsTable.RaceClass c = this.cls();
      boolean noBook = !this.m.hasGrimoire();
      boolean owned = this.bag.bagOwned();
      int total = (this.bag.solo() ? 0 : this.bag.grimoireRerolls()) + this.bag.raceRerolls() + this.bag.statusRerolls();
      StatSheetPaint.rule(
         s,
         cx + 2,
         50,
         cw - 4,
         this.L.tr("blockclover.screen.stats." + (this.bag.solo() ? "choice.head" : "inv.head")),
         this.P,
         this.L.tr("blockclover.screen.stats." + (total == 1 ? "inv.owned_one" : "inv.owned_n"), total),
         total > 0 ? this.P.accent.l() : this.P.textMute
      );
      int free = this.bagFree();
      GrimoireRevealPaint.Book b = GrimoireRevealPaint.book(this.m.boundBook(), 0.0, List.of(), null);
      int eqLeaves = b != null ? b.leaves() : GrimoireBagData.leaves(this.m.boundBook());
      String eqTier = GrimoireBagData.rarity(this.m.boundBook());
      String[] ids = new String[]{"grimoire", "race", "status"};
      String[] icons = new String[]{"rerollGrim", "rerollRace", "rerollStatus"};
      int[] counts = new int[]{this.bag.grimoireRerolls(), this.bag.raceRerolls(), this.bag.statusRerolls()};
      String[] sub1 = new String[]{
         noBook
            ? this.L.tr("blockclover.screen.stats.inv.equipped_none")
            : this.L.tr("blockclover.screen.stats.inv.equipped", upper(this.grimoireName()), upper(this.grimRarityName(eqTier)), eqLeaves),
         this.L.tr("blockclover.screen.stats.inv.race_now", upper(this.raceName(r)), upper(this.rarityName(r))),
         this.L
            .tr(
               "blockclover.screen.stats.inv.status_now",
               this.L.tr("blockclover.screen.stats." + (r.ranked() ? "common.rank" : "common.class")),
               upper(this.className(c)),
               pctLabel(c.odds())
            )
      };
      String grimSub2 = !owned
         ? this.L.tr("blockclover.screen.stats.inv.grim_no_bag")
         : (
            free > 0
               ? this.L.tr("blockclover.screen.stats." + (free == 1 ? "inv.grim_store_one" : "inv.grim_store"), free)
               : this.L.tr("blockclover.screen.stats.inv.grim_full", this.bag.slots(), this.bag.slots())
         );
      int grimSub2Colour = !owned ? this.P.textMute : (free > 0 ? this.P.up : this.P.down);

      for (int i = 0; i < 3; i += 2) {
         StatSheetPaint.band(s, cx, 64 + i * 63, cw, 54, this.P, true);
      }

      for (int i = 0; i < 2; i++) {
         this.divider(s, cx + 6, 64 + i * 63 + 57, cw - 12, i + 40);
      }

      for (int i = 0; i < 3; i++) {
         int y = 64 + i * 63;
         if (i == 0 && this.bag.solo()) {
            String id = "act.choose_grimoire";
            int bx = cx + cw - 134;
            boolean ready = this.m.bookCount() > 0 && b != null;
            if (ready) {
               StatSheetPaint.dropShadow(s, cx + 6, y + 8, 26, 38, this.P, 2);
               GrimoireRevealPaint.bookCover(s, this.m.boundBook(), cx + 6, y + 8, 26, 38, this.P, GrimoireBagData.tones(eqTier));
            } else {
               StatSheetPaint.iconAt(s, "lock", cx + 14, y + 22, this.P.gold, this.P, true);
            }

            s.type(
               this.L.tr("blockclover.screen.stats.choice.row"),
               cx + 40,
               y + 8,
               CloverTexelSurface.Text.of("display").colour(this.P.bright).tracking(2).shadow(this.P.textShadow)
            );
            s.type(sub1[i], cx + 40, y + 23, this.tx().colour(ready ? GrimoireBagData.tones(eqTier).hOrL() : this.P.textDim).shadow(null));
            s.type(
               this.L.tr("blockclover.screen.stats." + (ready ? "choice.free" : "choice.tower")),
               cx + 40,
               y + 38,
               this.mc().colour(ready ? this.P.up : this.P.textDim)
            );
            StatSheetPaint.button(
               s,
               bx,
               y + 14,
               124,
               26,
               this.P,
               !ready ? "off" : (id.equals(this.m.hover()) ? "primaryHover" : "primary"),
               this.L.tr("blockclover.screen.stats.choice.title"),
               "micro"
            );
            if (ready) {
               this.region(id, bx, y + 14, 124, 26);
            }
         } else {
            String rollId = "act.roll_" + ids[i];
            String buyId = "store." + ids[i] + "_reroll";
            boolean hovRow = ("inv." + ids[i]).equals(this.m.hover()) || rollId.equals(this.m.hover()) || buyId.equals(this.m.hover());
            StatSheetPaint.medallion(s, cx + 18, y + 27, 13, this.P, this.P.medal);
            this.bagIcon(s, icons[i], cx + 10, y + 19, hovRow ? this.goldLit() : this.goldTones(), false);
            int tx = cx + 40;
            s.type(
               this.L.tr("blockclover.screen.stats.inv." + ids[i] + "_title"),
               tx,
               y + 8,
               CloverTexelSurface.Text.of("display").colour(hovRow ? this.P.hi : this.P.bright).tracking(2).shadow(this.P.textShadow)
            );
            s.type(sub1[i], tx, y + 23, this.tx().colour(i == 0 && !noBook ? GrimoireBagData.tones(eqTier).hOrL() : this.P.textDim).shadow(null));
            if (i > 0) {
               StatSheetPaint.iconAt(s, "lock", tx, y + 36, this.dimTones(), this.P, false);
               s.type(this.L.tr("blockclover.screen.stats.inv.applied"), tx + 12, y + 38, this.mc().colour(this.P.textMute));
            } else {
               s.type(grimSub2, tx, y + 38, this.mc().colour(grimSub2Colour));
            }

            int bxx = cx + cw - 84;
            int bw = 76;
            int countX = bxx - 14;
            s.type(this.L.tr("blockclover.screen.stats.inv.owned"), countX, y + 9, this.mc().align(CloverTexelSurface.Align.RIGHT).colour(this.P.textMute));
            s.type(
               this.L.tr("blockclover.screen.stats.inv.count", counts[i]),
               countX,
               y + 18,
               CloverTexelSurface.Text.of("display")
                  .scale(2)
                  .align(CloverTexelSurface.Align.RIGHT)
                  .colour(counts[i] > 0 ? this.P.gold.hOrL() : this.P.textMute)
                  .shadow(this.P.ink)
                  .tracking(1)
            );
            boolean deciding = i == 0 && !this.bag.pending().isEmpty();
            boolean some = counts[i] > 0 || deciding;
            int buyY = y + (some ? 29 : 16);
            if (some) {
               StatSheetPaint.button(
                  s,
                  bxx,
                  y + 3,
                  bw,
                  22,
                  this.P,
                  rollId.equals(this.m.hover()) ? "primaryHover" : "primary",
                  this.L.tr("blockclover.screen.stats." + (deciding ? "bag.decide" : "inv.reroll")),
                  "micro"
               );
               this.region(rollId, bxx, y + 3, bw, 22);
            }

            StatSheetPaint.button(
               s,
               bxx,
               buyY,
               bw,
               22,
               this.P,
               buyId.equals(this.m.hover()) ? "primaryHover" : "primary",
               this.L.tr("blockclover.screen.stats.inv.buy", price(ids[i] + "_reroll")),
               "micro"
            );
            this.region("inv." + ids[i], cx, y, cw - bw - 10, 54);
            this.region(buyId, bxx, buyY, bw, 22);
         }
      }

      StatSheetPaint.rule(
         s, cx + 2, 256, cw - 4, this.L.tr("blockclover.screen.stats.inv.storage_head"), this.P, this.L.tr("blockclover.screen.stats.inv.storage_right"), null
      );
      int cardY = 270;
      int cardW = 244;
      int cardH = 52;
      StatSheetPaint.band(s, cx, cardY, cardW, cardH, this.P, true);
      StatSheetPaint.medallion(s, cx + 22, cardY + 26, 13, this.P, this.P.medal);
      this.bagIcon(s, "bag", cx + 14, cardY + 18, owned ? this.goldTones() : this.dimTones(), false);
      s.type(this.L.tr("blockclover.screen.stats.inv.bag_title"), cx + 42, cardY + 11, CloverTexelSurface.Text.of("display").colour(this.P.text).tracking(1));
      s.type(
         this.L.tr("blockclover.screen.stats." + (owned ? "inv.bag_owned" : "inv.bag_not_owned")),
         cx + 42,
         cardY + 24,
         this.tx().colour(owned ? this.P.up : this.P.textMute).shadow(null)
      );
      s.type(this.L.tr("blockclover.screen.stats." + (owned ? "inv.bag_swap" : "inv.bag_needed")), cx + 42, cardY + 37, this.mc().colour(this.P.textMute));
      String bagBtnId = owned ? "act.to_grimoire" : "store.bag";
      boolean bagHov = bagBtnId.equals(this.m.hover());
      StatSheetPaint.button(
         s,
         cx + cardW - 76,
         cardY + 15,
         68,
         22,
         this.P,
         owned ? (bagHov ? "hover" : "idle") : (bagHov ? "primaryHover" : "primary"),
         owned ? this.L.tr("blockclover.screen.stats.inv.open_bag") : this.L.tr("blockclover.screen.stats.inv.buy", price("bag")),
         "micro"
      );
      this.region(bagBtnId, cx + cardW - 76, cardY + 15, 68, 22);
      int rx = cx + cardW + 12;
      int max = GrimoireBagData.maxSlots();
      StatSheetPaint.band(s, rx, cardY, cardW, cardH, this.P, true);
      StatSheetPaint.medallion(s, rx + 22, cardY + 26, 13, this.P, this.P.medal);
      this.bagIcon(s, "slotPlus", rx + 14, cardY + 18, owned ? this.goldTones() : this.dimTones(), false);
      s.type(this.L.tr("blockclover.screen.stats.inv.slots_title"), rx + 42, cardY + 11, CloverTexelSurface.Text.of("display").colour(this.P.text).tracking(1));
      s.type(
         this.L.tr("blockclover.screen.stats.inv.slots_unlocked", this.bag.slots(), max),
         rx + 42,
         cardY + 24,
         this.tx().colour(owned ? this.P.gold.hOrL() : this.P.textMute).shadow(null)
      );
      s.type(
         owned ? this.L.tr("blockclover.screen.stats.inv.slots_used", this.bagUsed(), free) : this.L.tr("blockclover.screen.stats.inv.buy_bag_first"),
         rx + 42,
         cardY + 37,
         this.mc().colour(this.P.textMute)
      );
      boolean canBuy = this.canBuySlot();
      String slotLabel = owned && !canBuy ? this.L.tr("blockclover.screen.stats.inv.maxed") : this.L.tr("blockclover.screen.stats.inv.add_slot", price("slot"));
      StatSheetPaint.button(
         s,
         rx + cardW - 76,
         cardY + 15,
         68,
         22,
         this.P,
         !canBuy ? "off" : ("store.slot".equals(this.m.hover()) ? "primaryHover" : "primary"),
         slotLabel,
         "micro"
      );
      if (canBuy) {
         this.region("store.slot", rx + cardW - 76, cardY + 15, 68, 22);
      }

      StatSheetPaint.rule(
         s, cx + 2, 334, cw - 4, this.L.tr("blockclover.screen.stats.inv.store_head"), this.P, this.L.tr("blockclover.screen.stats.bag.currency"), null
      );
      int boxY = 348;
      this.bigBox(s, cx, boxY, cw, 64);
      ManaEssenceIcon.draw(s, cx + 13, boxY + 17, 31);
      s.type(
         this.L.tr("blockclover.screen.stats.inv.store_title"),
         cx + 54,
         boxY + 14,
         CloverTexelSurface.Text.of("display").colour(this.P.gold.hOrL()).tracking(2).shadow(this.P.ink)
      );
      s.type(this.L.tr("blockclover.screen.stats.inv.store_line"), cx + 54, boxY + 36, this.tx().colour(this.P.textDim).shadow(null).maxWidth(cw - 320));
      StatSheetPaint.button(
         s,
         cx + cw - 258,
         boxY + 19,
         90,
         26,
         this.P,
         "store.open".equals(this.m.hover()) ? "primaryHover" : "primary",
         this.L.tr("blockclover.store.open"),
         "micro"
      );
      this.region("store.open", cx + cw - 258, boxY + 19, 90, 26);
      s.type(
         this.L.tr("blockclover.screen.stats.inv.balance"), cx + cw - 16, boxY + 12, this.mc().align(CloverTexelSurface.Align.RIGHT).colour(this.P.textMute)
      );
      String balance = this.bag.balance() < 0L ? this.L.tr("blockclover.screen.stats.inv.loading") : String.format(Locale.US, "%,d", this.bag.balance());
      s.type(
         balance,
         cx + cw - 16,
         boxY + 26,
         CloverTexelSurface.Text.of("display")
            .scale(this.bag.balance() < 10000000L ? 2 : 1)
            .align(CloverTexelSurface.Align.RIGHT)
            .colour(this.P.gold.hOrL())
            .tracking(1)
            .shadow(this.P.ink)
            .maxWidth(144)
      );
   }

   public static GrimoirePagesPaint.Words pageWords(StatSheetLayout.Lang L) {
      return new GrimoirePagesPaint.Words(
         L.tr("blockclover.screen.stats.pages.written"),
         L.tr("blockclover.screen.stats.pages.next"),
         L.tr("blockclover.screen.stats.pages.locked"),
         L.tr("blockclover.screen.stats.pages.mode"),
         L.tr("blockclover.screen.stats.pages.fresh"),
         L.tr("blockclover.screen.stats.pages.footer")
      );
   }

   private void paintRace(CloverTexelSurface s) {
      StatsTable.Race r = this.race();
      StatsTable.RaceClass c = this.cls();
      int cx = 318;
      int cw = 500;
      CloverUiThemes.Tones rt = this.sheetRaceTone(r);
      StatSheetPaint.rule(
         s,
         cx + 2,
         50,
         cw - 4,
         this.L.tr("blockclover.screen.stats.tab.race"),
         this.P,
         this.L.tr("blockclover.screen.stats.race.rolled", upper(this.oneIn(StatRules.rollOdds(this.D, r.id(), c.id())))),
         this.P.textDim
      );
      int y0 = 64;
      int nw = s.type(
         upper(this.raceName(r)), cx + 6, y0, CloverTexelSurface.Text.of("display").scale(2).colour(this.P.text).shadow(this.P.textShadow).tracking(2)
      );
      StatSheetPaint.iconAt(s, "gem", cx + 6 + nw + 10, y0 + 2, rt, this.P, true);
      s.type(this.rarityName(r), cx + 6 + nw + 21, y0 + 2, this.tx().colour(rt.l()));
      s.type(
         this.L.tr("blockclover.screen.stats.race.of_rolls", StatSheetPaint.round(r.odds() * 100.0) + "%"),
         cx + 6 + nw + 10,
         y0 + 13,
         this.mc().colour(this.P.textMute)
      );
      int kx = cx + cw - 6;
      s.type(
         this.L.tr("blockclover.screen.stats." + (r.ranked() ? "common.rank" : "common.class")),
         kx,
         y0,
         this.mc().align(CloverTexelSurface.Align.RIGHT).colour(this.P.textMute).tracking(2)
      );
      s.type(
         upper(this.className(c)),
         kx,
         y0 + 8,
         CloverTexelSurface.Text.of("display").colour(this.P.hi).align(CloverTexelSurface.Align.RIGHT).shadow(this.P.textShadow).tracking(2)
      );
      s.type(
         this.L.tr("blockclover.screen.stats.race.of_race", pctLabel(c.odds()), upper(this.raceName(r))),
         kx,
         y0 + 21,
         this.mc().align(CloverTexelSurface.Align.RIGHT).colour(this.P.textMute)
      );
      int ty = y0 + 34;
      int th = 50;
      int[] inner = this.bigBox(s, cx + 2, ty, cw - 4, th);
      boolean trait = this.hasTrait(r);
      String full = this.trait(r);
      int colon = full.indexOf(58);
      String tname = colon < 0 ? full : full.substring(0, colon);
      String tbody = (colon < 0 ? "" : full.substring(colon + 1)).trim().replaceAll("\\s*\\(.*?\\)", "");
      StatSheetPaint.medallion(s, inner[0] + 12, inner[1] + 13, 8, this.P, this.P.medal);
      StatSheetPaint.iconAt(s, trait ? "spell" : "lock", inner[0] + 8, inner[1] + 9, trait ? this.goldTones() : this.dimTones(), this.P, false);
      s.type(this.L.tr("blockclover.screen.stats.race.trait"), inner[0] + 26, inner[1] + 4, this.mc().colour(this.P.textMute).tracking(2));
      s.type(tname.trim(), inner[0] + 26, inner[1] + 12, this.tx().colour(trait ? this.P.hi : this.P.textDim));
      String body = tbody.isEmpty() ? "" : upper(tbody.substring(0, 1)) + tbody.substring(1);
      List<String> bodyLines = StatSheetPaint.wrapWords(body, "text", inner[2] - 40, null);

      for (int i = 0; i < Math.min(2, bodyLines.size()); i++) {
         s.type(bodyLines.get(i), inner[0] + 26, inner[1] + 23 + i * 10, this.tx().colour(this.P.textDim).shadow(null));
      }

      if (trait) {
         String tag = this.L.tr("blockclover.screen.stats.race.comes_with_spells");
         int tw = CloverTexelSurface.measure(tag, "micro", 1, 1) + 10;
         StatSheetPaint.button(s, inner[0] + inner[2] - tw - 4, inner[1] + 3, tw, 11, this.P, "off", tag, "micro");
      }

      this.region("trait", cx + 2, ty, cw - 4, th);
      int my = ty + th + 14;
      int x0 = cx + 2;
      int w0 = 300;
      int x1 = cx + 316;
      int w1 = cw - 318;
      double scale = StatRules.bonusScale(this.D, this.m.level());
      StatSheetPaint.rule(
         s, x0, my, w0, this.L.tr("blockclover.screen.stats.race.bonuses"), this.P, this.L.tr("blockclover.screen.stats.race.full_at", this.D.maxLevel()), null
      );
      int rowH = 15;
      int below = 13;
      List<String> keys = new ArrayList<>();

      for (String k : BONUS_KEYS) {
         if (raceBonus(r, k) != 0.0) {
            keys.add(k);
         }
      }

      int y = my + below;
      this.rowBands(s, x0 + 1, y, w0 + 3, Math.max(1, keys.size()), rowH);
      if (keys.isEmpty()) {
         s.type(this.L.tr("blockclover.screen.stats.race.no_bonuses"), x0 + 6, y, this.tx().colour(this.P.textDim).shadow(null));
         y += rowH;
      }

      for (String kxx : keys) {
         double fullV = raceBonus(r, kxx);
         double nowV = fullV * scale;
         boolean good = !kxx.equals("manaCost") && !kxx.equals("cooldown") ? fullV > 0.0 : fullV < 0.0;
         boolean hov = ("bonus." + kxx).equals(this.m.hover());
         String rowKey = bonusRowKey(kxx);
         StatSheetPaint.iconAt(s, rowKey, x0 + 4, y - 1, hov ? this.iconLit() : this.iconTones(), this.P, false);
         s.type(this.derivedLabel(rowKey), x0 + 17, y, this.tx().colour(hov ? this.P.text : this.P.textDim).shadow(null));
         s.type(fmtPct(nowV), x0 + 148, y, this.tx().align(CloverTexelSurface.Align.RIGHT).colour(good ? this.P.up : this.P.down));
         StatSheetPaint.bar(s, x0 + 156, y + 1, 104, 6, scale, good ? this.P.xp : this.P.bad, this.P, 1, 10, false, this.m.t(), null);
         s.type(fmtPct(fullV), x0 + w0, y + 1, this.mc().align(CloverTexelSurface.Align.RIGHT).colour(this.P.textMute));
         this.region("bonus." + kxx, x0, y - 3, w0, rowH - 2);
         y += rowH;
      }

      StatSheetPaint.rule(s, x1, my, w1, this.L.tr("blockclover.screen.stats.race.stats"), this.P, null, null);
      s.type(
         this.L.tr("blockclover.screen.stats.race.lean"),
         x1 + 118,
         my + 12,
         this.mc().align(CloverTexelSurface.Align.RIGHT).colour(this.P.textMute).tracking(1)
      );
      s.type(
         this.L.tr("blockclover.screen.stats.race.cap"), x1 + w1, my + 12, this.mc().align(CloverTexelSurface.Align.RIGHT).colour(this.P.textMute).tracking(1)
      );
      int sy = my + 23;
      this.rowBands(s, x1 + 1, sy, w1 + 3, Stat.values().length, rowH);

      for (Stat st : Stat.values()) {
         int lean = r.tilt().get(st);
         int capV = capOf(this.D, r, st);
         s.type(this.statName(st), x1 + 4, sy, this.tx().colour(this.P.textDim).shadow(null));
         s.type(
            fmtSigned(lean),
            x1 + 118,
            sy,
            this.tx().align(CloverTexelSurface.Align.RIGHT).colour(lean > 0 ? this.P.up : (lean < 0 ? this.P.down : this.P.textMute))
         );
         s.type(
            String.valueOf(capV),
            x1 + w1,
            sy,
            this.tx().align(CloverTexelSurface.Align.RIGHT).colour(capV != this.D.trainedCap() ? this.P.accent.l() : this.P.text)
         );
         sy += rowH;
      }

      this.region("leans", x1, my + 8, w1, sy - my - 8);
      int fy = Math.max(Math.max(y, my + below + 4 * rowH), sy) + 12;
      StatSheetPaint.rule(s, x0, fy, w0, this.L.tr("blockclover.screen.stats.race.base"), this.P, null, null);
      StatSheetPaint.rule(s, x1, fy, w1, this.L.tr("blockclover.screen.stats." + (r.ranked() ? "common.rank_title" : "common.class_title")), this.P, null, null);
      String[][] facts = new String[][]{
         {
               this.L.tr("blockclover.screen.stats.common.health"),
               this.L.tr("blockclover.screen.stats.race.per_level", num(r.healthBase()), num(r.healthPerLevel()))
         },
         {this.L.tr("blockclover.screen.stats.common.mana"), this.L.tr("blockclover.screen.stats.race.per_level", num(r.manaBase()), num(r.manaPerLevel()))},
         {this.L.tr("blockclover.screen.stats.common.mana_regen"), fmtMult(r.regen())}
      };
      y = fy + below;
      this.rowBands(s, x0 + 1, y, w0 + 3, facts.length, rowH);

      for (String[] f : facts) {
         s.type(f[0], x0 + 6, y, this.tx().colour(this.P.textDim).shadow(null));
         s.type(f[1], x0 + w0, y, this.tx().align(CloverTexelSurface.Align.RIGHT).colour(this.P.text));
         y += rowH;
      }

      Object[][] cfacts = new Object[][]{
         {
               this.L.tr("blockclover.screen.stats.common.health"),
               fmtMult(c.healthMult()),
               c.healthMult() > 1.0 ? this.P.up : (c.healthMult() < 1.0 ? this.P.down : null)
         },
         {this.L.tr("blockclover.screen.stats.common.mana"), fmtMult(c.manaMult()), c.manaMult() > 1.0 ? this.P.up : (c.manaMult() < 1.0 ? this.P.down : null)},
         {
               this.L.tr("blockclover.screen.stats.common.bonus_points"),
               !c.bonusPointLevels().isEmpty() ? "+" + c.bonusPointLevels().size() : this.L.tr("blockclover.screen.stats.common.none"),
               null
         }
      };
      int cy = fy + below;
      this.rowBands(s, x1 + 1, cy, w1 + 3, cfacts.length, rowH);

      for (Object[] f : cfacts) {
         s.type((String)f[0], x1 + 4, cy, this.tx().colour(this.P.textDim).shadow(null));
         s.type((String)f[1], x1 + w1, cy, this.tx().align(CloverTexelSurface.Align.RIGHT).colour(f[2] != null ? (Integer)f[2] : this.P.text));
         cy += rowH;
      }

      if (!c.bonusPointLevels().isEmpty()) {
         StringBuilder lv = new StringBuilder();

         for (int at : c.bonusPointLevels()) {
            lv.append(lv.isEmpty() ? "" : " ").append(at);
         }

         List<String> atLines = StatSheetPaint.wrapWords(this.L.tr("blockclover.screen.stats.race.at_lv", lv.toString()), "micro", w1 - 8, null);

         for (int i = 0; i < Math.min(2, atLines.size()); i++) {
            s.type(atLines.get(i), x1 + w1, cy + 1 + i * 8, this.mc().align(CloverTexelSurface.Align.RIGHT).colour(this.P.textMute));
         }
      }

      int ry = Math.max(y, cy + 16) + 14;
      StatSheetPaint.rule(
         s, cx + 2, ry, cw - 4, this.L.tr("blockclover.screen.stats.race.all_races"), this.P, this.L.tr("blockclover.screen.stats.race.odds_first_login"), null
      );
      List<StatsTable.Race> races = this.D.races();
      int n = races.size();
      int gap = 5;
      int cardW = (cw - 4 - gap * (n - 1)) / n;
      int cardH = 52;
      int cardY = ry + 11;

      for (int i = 0; i < n; i++) {
         StatsTable.Race x = races.get(i);
         int kx2 = cx + 2 + i * (cardW + gap);
         boolean mine = x.id().equals(r.id());
         boolean hov = ("racecard." + x.id()).equals(this.m.hover());
         CloverUiThemes.Tones T = this.sheetRaceTone(x);
         if (mine) {
            StatSheetPaint.panel(
               s,
               kx2,
               cardY,
               cardW,
               cardH,
               this.P,
               "page",
               StatSheetPaint.tones(this.P.page.d(), this.P.rowOn, CloverTexelSurface.shade(this.P.rowOn, 0.06)),
               false,
               75 + i,
               2,
               true
            );
         } else {
            StatSheetPaint.well(s, kx2, cardY, cardW, cardH, this.P, hov ? this.P.rowHover : this.P.well);
         }

         StatSheetPaint.iconAt(s, "gem", kx2 + 6, cardY + 6, T, this.P, true);
         s.type(this.raceName(x), kx2 + 16, cardY + 6, this.tx().colour(mine ? this.P.hi : this.P.text));
         s.type(
            pctOf(x.odds()),
            kx2 + cardW - 6,
            cardY + 6,
            this.tx().align(CloverTexelSurface.Align.RIGHT).colour(mine ? this.P.text : this.P.textDim).shadow(null)
         );
         s.type(upper(this.rarityName(x)), kx2 + 6, cardY + 18, this.mc().colour(T.l()).tracking(1));
         String tn = this.hasTrait(x) ? traitName(this.trait(x)).replaceAll("\\s*\\(.*?\\)", "") : this.L.tr("blockclover.screen.stats.race.no_trait");
         s.type(upper(tn), kx2 + 6, cardY + 28, this.mc().colour(mine ? this.P.textDim : this.P.textMute).tracking(1));
         StatSheetPaint.bar(s, kx2 + 6, cardY + 40, cardW - 12, 6, x.odds(), T, this.P, 0, 1, false, 0.0, null);
         this.region("racecard." + x.id(), kx2, cardY, cardW, cardH);
      }
   }

   private static String bonusRowKey(String k) {
      return switch (k) {
         case "meleeDamage" -> "melee";
         case "spellDamage" -> "spell";
         case "knockbackResist" -> "knock";
         case "manaCost" -> "cost";
         default -> "cooldown";
      };
   }

   private CloverUiThemes.Tones[] sourceTones() {
      return new CloverUiThemes.Tones[]{this.P.xp, this.P.bad, this.P.seal, this.P.mana, this.P.rarity.get("uncommon"), this.P.gold};
   }

   private void paintStages(CloverTexelSurface s) {
      int cx = 318;
      int cw = 500;
      StatRules.Derived d = this.derive(this.m.trained());
      StatSheetPaint.rule(
         s,
         cx + 2,
         50,
         cw - 4,
         this.L.tr("blockclover.screen.stats.stages.title"),
         this.P,
         this.L.tr("blockclover.screen.stats.stages.level_of", this.m.level(), this.D.maxLevel()),
         this.P.textDim
      );
      int py = 82;
      int x0 = cx + 26;
      int step = 50;

      for (int k = 0; k < 10; k++) {
         int stage = 9 - k;
         int x = x0 + k * step;
         if (k < 9) {
            boolean passed = stage > d.stage();

            for (int i = x + 12; i < x + step - 12; i++) {
               s.px(i, py, passed ? this.P.gold.l() : this.P.goldDim.b());
               s.px(i, py + 1, this.P.ink);
            }

            int gateLevel = (k + 1) * this.D.levelsPerStage();
            boolean cleared = this.m.gatesCleared().contains(gateLevel);
            boolean here = gateLevel == this.m.level() && this.isHeld();
            int gx = x + step / 2 - 4;
            StatSheetPaint.iconAt(s, "lock", gx, py - 5, here ? this.sealTones() : (cleared ? this.iconTones() : this.dimTones()), this.P, true);
            if (cleared) {
               s.px(gx + 2, py - 4, this.P.ink);
               s.px(gx + 2, py - 3, this.P.ink);
            }

            this.region("gate." + gateLevel, gx - 2, py - 7, 13, 14);
         }

         boolean cur = stage == d.stage();
         boolean passed = stage > d.stage();
         if (cur) {
            for (int a = 0; a < 40; a++) {
               double th = a / 40.0 * Math.PI * 2.0;
               int rr = 15 + ((a + (int)Math.floor(this.m.t() * 6.0)) % 4 == 0 ? 1 : 0);
               s.px(StatSheetPaint.round(x + StrictMath.cos(th) * rr), StatSheetPaint.round(py + StrictMath.sin(th) * rr), this.P.accent.l());
            }
         }

         StatSheetPaint.medallion(s, x, py, 11, this.P, passed ? CloverTexelSurface.shade(this.P.gold.d(), -0.2) : this.P.medal);
         s.type(
            String.valueOf(stage),
            x + 1,
            py - 4,
            CloverTexelSurface.Text.of("display")
               .colour(cur ? this.P.gold.hOrL() : (passed ? this.P.gold.l() : this.P.goldDim.l()))
               .align(CloverTexelSurface.Align.CENTRE)
               .shadow(this.P.ink)
         );
         int from = k * 10 + 1;
         s.type(from + "-" + (from + 9), x, py + 17, this.mc().align(CloverTexelSurface.Align.CENTRE).colour(cur ? this.P.text : this.P.textMute));
         this.region("stagenode." + stage, x - 12, py - 12, 24, 36);
      }

      int sy = py + 32;
      int[] inner = this.bigBox(s, cx + 2, sy, cw - 4, 88);
      int from = (9 - d.stage()) * this.D.levelsPerStage() + 1;
      s.type(
         this.L.tr("blockclover.screen.stats.stages.stage", d.stage()),
         inner[0] + 6,
         inner[1] + 5,
         CloverTexelSurface.Text.of("display").colour(this.P.hi).shadow(this.P.textShadow).tracking(2)
      );
      s.type(this.L.tr("blockclover.screen.stats.stages.levels", from, from + 9), inner[0] + 6, inner[1] + 17, this.mc().colour(this.P.textMute).tracking(1));
      int gateLevel = from + 9;
      boolean gateDone = this.m.gatesCleared().contains(gateLevel) || d.stage() == 0;
      String gateText = d.stage() == 0
         ? this.L.tr("blockclover.screen.stats.stages.top_stage")
         : this.L
            .tr("blockclover.screen.stats.stages.gate", gateLevel, this.L.tr("blockclover.screen.stats." + (gateDone ? "stages.done" : "stages.not_done")));
      s.type(
         gateText,
         inner[0] + inner[2] - 6,
         inner[1] + 7,
         this.mc().align(CloverTexelSurface.Align.RIGHT).colour(gateDone ? this.P.head : this.P.seal.l()).tracking(1)
      );
      int cellW = (inner[2] - 12 - 27) / 10;
      int cy = inner[1] + 30;

      for (int k = 0; k < 10; k++) {
         int lv = from + k;
         int xx = inner[0] + 6 + k * (cellW + 3);
         boolean done = lv < this.m.level();
         boolean cur = lv == this.m.level();
         double frac = done ? 1.0 : (cur ? this.xpFrac() : 0.0);
         StatSheetPaint.well(s, xx, cy, cellW, 40, this.P, cur ? this.P.rowOn : this.P.page.b());
         s.type(
            this.L.tr("blockclover.screen.stats.stages.lv", lv), xx + 4, cy + 4, this.mc().colour(cur ? this.P.hi : (done ? this.P.textDim : this.P.textMute))
         );
         long need = LevelRules.xpToNext(this.D, lv);
         s.type(
            lv >= this.D.maxLevel() ? this.L.tr("blockclover.screen.stats.stages.top") : fmtInt(need),
            xx + cellW - 4,
            cy + 14,
            this.mc().align(CloverTexelSurface.Align.RIGHT).colour(this.P.textMute)
         );
         boolean gate = LevelRules.isStageGate(this.D, lv);
         StatSheetPaint.bar(s, xx + 3, cy + 30, cellW - 6, 6, frac, this.P.xp, this.P, 0, 1, gate && cur && this.isHeld(), this.m.t(), null);
         if (gate) {
            StatSheetPaint.iconAt(s, "lock", xx + cellW - 12, cy + 3, this.m.gatesCleared().contains(lv) ? this.iconTones() : this.sealTones(), this.P, true);
         }

         this.region("lvcell." + lv, xx, cy, cellW, 40);
      }

      int ey = sy + 100;
      StatSheetPaint.rule(s, cx + 2, ey, cw - 4, this.L.tr("blockclover.screen.stats.stages.experience"), this.P, null, null);
      long total = LevelRules.xpTotal(this.D, this.m.level()) + this.xpInto();
      long all = LevelRules.xpTotal(this.D, this.D.maxLevel());
      boolean top = this.m.level() >= this.D.maxLevel();
      Object[][] rows = new Object[][]{
         {
               this.L.tr("blockclover.screen.stats.stages.this_level"),
               top ? this.L.tr("blockclover.screen.stats.common.max") : fmtInt(this.xpInto()) + " / " + fmtInt(this.xpNeed()),
               this.xpFrac()
         },
         {this.L.tr("blockclover.screen.stats.stages.to_level", this.D.maxLevel()), fmtInt(total) + " / " + fmtInt(all), (double)total / all}
      };
      int rowH = 15;
      int below = 13;
      int y = ey + below;
      this.rowBands(s, cx + 3, y, cw - 4, rows.length, rowH);

      for (int i = 0; i < rows.length; i++) {
         s.type((String)rows[i][0], cx + 8, y, this.tx().colour(this.P.textDim).shadow(null));
         s.type((String)rows[i][1], cx + 236, y, this.tx().align(CloverTexelSurface.Align.RIGHT).colour(this.P.text));
         StatSheetPaint.bar(s, cx + 246, y + 1, cw - 252, 6, (Double)rows[i][2], this.P.xp, this.P, 1, 10, i == 0 && this.isHeld(), this.m.t(), null);
         y += rowH;
      }

      int xy = y + 10;
      StatSheetPaint.rule(
         s, cx + 2, xy, cw - 4, this.L.tr("blockclover.screen.stats.stages.xp_sources"), this.P, this.L.tr("blockclover.screen.stats.stages.share"), null
      );
      List<StatsTable.Source> srcs = this.D.xp().sources();
      CloverUiThemes.Tones[] toneOf = this.sourceTones();
      int bx = cx + 4;
      int bw = cw - 8;
      int gap = 2;
      int room = bw - gap * (srcs.size() - 1);
      int sx = bx;

      for (int i = 0; i < srcs.size(); i++) {
         StatsTable.Source src = srcs.get(i);
         int w = i == srcs.size() - 1 ? bx + bw - sx : StatSheetPaint.round(room * src.share());
         boolean hov = ("source." + src.id()).equals(this.m.hover());
         CloverUiThemes.Tones T = hov ? StatSheetPaint.tones(toneOf[i].b(), toneOf[i].l(), CloverTexelSurface.shade(toneOf[i].l(), 0.25)) : toneOf[i];
         StatSheetPaint.bar(s, sx, xy + 11, w, 8, 1.0, T, this.P, 0, 1, false, 0.0, null);
         this.region("source." + src.id(), sx, xy + 9, w, 12);
         sx += w + gap;
      }

      for (int i = 0; i < srcs.size(); i++) {
         StatsTable.Source src = srcs.get(i);
         int lx = bx + i % 3 * 166;
         int lyy = xy + 25 + i / 3 * 10;
         CloverUiThemes.Tones T = toneOf[i];
         s.rect(lx, lyy, 5, 5, T.b());
         s.hline(lx, lyy, 5, T.l());
         s.hline(lx, lyy + 4, 5, T.d());
         String label = upper(this.L.tr("blockclover.screen.stats.source." + src.id()));
         int lw = s.type(label, lx + 8, lyy, this.mc().colour(("source." + src.id()).equals(this.m.hover()) ? this.P.text : this.P.textDim).tracking(1));
         s.type(pctOf(src.share()), lx + 8 + lw + 5, lyy, this.mc().colour(this.P.textMute).tracking(1));
         this.region("source." + src.id(), lx - 2, lyy - 2, 160, 9);
      }

      int ny = xy + 54;
      StatSheetPaint.rule(s, cx + 2, ny, cw - 4, this.L.tr("blockclover.screen.stats.stages.xp_rules"), this.P, null, null);
      int safe = LevelRules.safeGap(this.D, this.m.level());
      StatsTable.Xp X = this.D.xp();
      String[][] notes = new String[][]{
         {"xp", this.L.tr("blockclover.screen.stats.xp.full", Math.max(1, this.m.level() - safe), num(X.levelGap().fadeLevels()))},
         {"spell", this.L.tr("blockclover.screen.stats.xp.stronger", "+" + pctOf(X.levelGap().aboveBonusPerLevel()), X.levelGap().aboveMaxLevels())},
         {"rest", this.L.tr("blockclover.screen.stats.xp.idle", num(X.antiFarm().idleSeconds()))},
         {
               "cooldown",
               this.L
                  .tr("blockclover.screen.stats.xp.area", X.antiFarm().area().fullKills(), StatSheetPaint.round(X.antiFarm().area().afterMult() * 100.0) + "%")
         }
      };
      y = ny + below;
      this.rowBands(s, cx + 3, y, cw - 4, notes.length, rowH);

      for (String[] note : notes) {
         StatSheetPaint.iconAt(s, note[0], cx + 8, y - 1, this.dimTones(), this.P, false);
         s.type(note[1], cx + 22, y, this.tx().colour(this.P.textDim).shadow(null));
         y += rowH;
      }
   }

   private StatSheetPaint.Row row(String labelKey, String value, Object... args) {
      return new StatSheetPaint.Row(this.L.tr("blockclover.screen.stats." + labelKey, args), value);
   }

   @Nullable
   private StatSheetLayout.Tip tipFor(String id) {
      StatsTable.Race r = this.race();
      StatsTable.RaceClass c = this.cls();
      StatsTable.Grimoire g = this.grim();
      StatRules.Derived d = this.derive(this.m.trained());
      int lv = this.m.level();
      double sc = StatRules.bonusScale(this.D, lv);
      StatsTable.PerEffective per = this.D.perEffective();
      Stat st = this.statOf(id);
      if (st != null) {
         int tilt = r.tilt().get(st);
         int gt = g.tilt().get(st);
         int tr = this.m.trained().get(st);
         int pend = this.m.pending().get(st);
         int total = tr + pend + tilt + gt;
         return new StatSheetLayout.Tip(
            this.statName(st),
            List.of(
               new StatSheetPaint.Row(this.L.tr("blockclover.screen.stats.tooltip.trained"), tr + (pend != 0 ? " +" + pend : ""), pend != 0 ? this.P.up : null),
               this.row("tooltip.race_lean", fmtSigned(tilt), this.raceName(r)),
               new StatSheetPaint.Row(
                  this.L.tr("blockclover.screen.stats.tooltip.grimoire"),
                  this.m.hasGrimoire() ? fmtSigned(gt) : this.L.tr("blockclover.screen.stats.tooltip.none_yet"),
                  this.m.hasGrimoire() ? null : this.P.textMute
               ),
               this.row("tooltip.total", String.valueOf(total)),
               new StatSheetPaint.Row(this.L.tr("blockclover.screen.stats.tooltip.counts_as"), fixed(StatRules.effective(this.D, total), 1), this.P.gold.hOrL()),
               this.row("tooltip.cap_trained", String.valueOf(capOf(this.D, r, st)))
            ),
            upper(this.L.tr("blockclover.screen.stats.tooltip.points", this.softCapLine()))
         );
      } else if (id.startsWith("row.")) {
         String key = id.substring(4);
         String classRow = this.L.tr("blockclover.screen.stats." + (r.ranked() ? "tooltip.rank_named" : "tooltip.class_named"), this.className(c));

         List<StatSheetPaint.Row> rows = switch (key) {
            case "health" -> List.of(
               this.row("tooltip.race_at_lv", fixed(StatRules.raceHealth(r, lv), 1), lv),
               new StatSheetPaint.Row(classRow, fmtMult(c.healthMult())),
               this.row("tooltip.body_times", "+" + fixed(d.effBody() * per.bodyHealth(), 1), fixed(d.effBody(), 1), num(per.bodyHealth())),
               this.row("tooltip.grimoire", fmtMult(g.healthMult())),
               new StatSheetPaint.Row(this.derivedLabel("health"), fixed(d.health(), 1), this.P.gold.hOrL())
            );
            case "mana" -> List.of(
               this.row("tooltip.race_at_lv", fixed(StatRules.raceMana(r, lv), 1), lv),
               new StatSheetPaint.Row(classRow, fmtMult(c.manaMult())),
               this.row("tooltip.power_times", "+" + fixed(d.effPower() * per.powerMana(), 1), fixed(d.effPower(), 1), num(per.powerMana())),
               this.row("tooltip.grimoire", fmtMult(g.manaMult())),
               new StatSheetPaint.Row(this.derivedLabel("mana"), fixed(d.mana(), 1), this.P.gold.hOrL())
            );
            case "regen" -> List.of(
               this.row("tooltip.of_max_mana", fixed(this.D.regen().active() * 100.0, 1) + "%"),
               this.row("tooltip.race", fmtMult(r.regen())),
               this.row("tooltip.control", "+" + fixed(d.effControl() * per.controlRegen() * 100.0, 1) + "%", fixed(d.effControl(), 1)),
               new StatSheetPaint.Row(this.L.tr("blockclover.screen.stats.tooltip.in_combat"), fmtRegen(d.regenActive()), this.P.gold.hOrL())
            );
            case "rest" -> List.of(
               this.row("tooltip.of_max_mana", fixed(this.D.regen().resting() * 100.0, 1) + "%"),
               this.row("tooltip.same_race", fmtMult(d.regenMult())),
               new StatSheetPaint.Row(this.L.tr("blockclover.screen.stats.tooltip.resting"), fmtRegen(d.regenResting()), this.P.gold.hOrL()),
               new StatSheetPaint.Row(
                  this.L.tr("blockclover.screen.stats.tooltip.rest_rule", num(this.D.regen().restStillSeconds()), num(this.D.regen().restCombatSeconds())),
                  null
               )
            );
            case "melee" -> List.of(
               this.row("tooltip.base", "x1.00"),
               this.bonusRow(r, "meleeDamage", sc, lv),
               this.row("tooltip.body", fmtPct(d.effBody() * per.bodyMeleeDamage()), fixed(d.effBody(), 1)),
               new StatSheetPaint.Row(this.derivedLabel("melee"), fmtMult(d.meleeDamage()), this.P.gold.hOrL())
            );
            case "spell" -> List.of(
               this.row("tooltip.base", "x1.00"),
               this.bonusRow(r, "spellDamage", sc, lv),
               this.row("tooltip.power", fmtPct(d.effPower() * per.powerSpellDamage()), fixed(d.effPower(), 1)),
               new StatSheetPaint.Row(this.derivedLabel("spell"), fmtMult(d.spellDamage()), this.P.gold.hOrL())
            );
            case "knock" -> List.of(
               this.bonusRow(r, "knockbackResist", sc, lv),
               this.row("tooltip.body", fmtPct(d.effBody() * per.bodyKnockbackResist()), fixed(d.effBody(), 1)),
               new StatSheetPaint.Row(this.derivedLabel("knock"), StatSheetPaint.round(d.knockbackResist() * 100.0) + "%", this.P.gold.hOrL())
            );
            case "cost" -> List.of(
               this.row("tooltip.base", "x1.00"),
               this.bonusRow(r, "manaCost", sc, lv),
               this.row("tooltip.control", fmtPct(d.effControl() * per.controlManaCost()), fixed(d.effControl(), 1)),
               new StatSheetPaint.Row(this.derivedLabel("cost"), fmtMult(d.manaCost()), this.P.gold.hOrL())
            );
            default -> List.of(
               this.row("tooltip.base", "x1.00"),
               this.bonusRow(r, "cooldown", sc, lv),
               this.row("tooltip.control", fmtPct(d.effControl() * per.controlCooldown()), fixed(d.effControl(), 1)),
               new StatSheetPaint.Row(this.derivedLabel("cooldown"), fmtMult(d.cooldown()), this.P.gold.hOrL())
            );
         };
         String note = !key.equals("health") && !key.equals("mana")
            ? this.L.tr("blockclover.screen.stats." + (!key.equals("regen") && !key.equals("rest") ? "tooltip.note_spells" : "tooltip.note_healing"))
            : null;
         return new StatSheetLayout.Tip(this.derivedLabel(key), rows, note);
      } else if (id.equals("race")) {
         return new StatSheetLayout.Tip(
            this.L.tr("blockclover.screen.stats.tooltip.name_rarity", this.raceName(r), this.rarityName(r)),
            List.of(
               this.row("tooltip.rolled", this.oneIn(r.odds())),
               this.row("tooltip.with", this.oneIn(StatRules.rollOdds(this.D, r.id(), c.id())), this.className(c)),
               this.row(
                  "tooltip.worth",
                  this.L
                     .tr(
                        "blockclover.screen.stats.tooltip.over_human",
                        "+" + StatSheetPaint.round((StatRules.findRarity(this.D, r).budgetMult() - 1.0) * 100.0) + "%"
                     )
               )
            ),
            this.L.tr("blockclover.screen.stats.tooltip.note_race_page")
         );
      } else if (id.equals("class")) {
         return new StatSheetLayout.Tip(
            this.className(c),
            List.of(
               this.row("common.health", fmtMult(c.healthMult())),
               this.row("common.mana", fmtMult(c.manaMult())),
               this.row(
                  "common.bonus_points",
                  !c.bonusPointLevels().isEmpty() ? "+" + c.bonusPointLevels().size() : this.L.tr("blockclover.screen.stats.common.none")
               ),
               this.row("tooltip.rolled", pctLabel(c.odds()))
            ),
            null
         );
      } else if (!this.bag.solo() && id.startsWith("grimtier.")) {
         for (GrimoireBagData.Tier tier : GrimoireBagData.tiers()) {
            if (id.equals("grimtier." + tier.id())) {
               List<StatSheetPaint.Row> rows = new ArrayList<>();

               for (String book : tier.books()) {
                  rows.add(
                     new StatSheetPaint.Row(
                        this.editionName(book), this.L.tr("blockclover.screen.stats.grim.leaf", GrimoireBagData.leaves(book)), tier.tones().l()
                     )
                  );
               }

               return new StatSheetLayout.Tip(
                  this.L.tr("blockclover.screen.stats.bag.tier_tip", this.grimRarityName(tier.id()), pctLabel(tier.odds())),
                  rows,
                  this.L.tr("blockclover.screen.stats.bag.tier_note")
               );
            }
         }

         return null;
      } else if (!id.equals("grimoire") && !id.equals("grim.equipped")) {
         if (id.equals("outfits")) {
            return new StatSheetLayout.Tip(
               this.L.tr("blockclover.screen.stats.tooltip.outfits_title"),
               List.of(
                  new StatSheetPaint.Row(
                     this.L.tr("blockclover.screen.stats.tooltip.outfits_stock"),
                     this.L.tr("blockclover.screen.stats." + (this.m.outfitsFresh() ? "tooltip.outfits_new" : "tooltip.outfits_visited")),
                     this.m.outfitsFresh() ? this.P.gold.hOrL() : this.P.textDim
                  ),
                  new StatSheetPaint.Row(
                     this.L.tr("blockclover.screen.stats.tooltip.outfits_shortcut"), this.L.tr("blockclover.screen.stats.tooltip.outfits_key"), this.P.gold.l()
                  )
               ),
               this.L.tr("blockclover.screen.stats.tooltip.outfits_note")
            );
         } else if (id.equals("bar.health")) {
            double maxHealth = displayMaxHealth(d.health(), this.m.liveMaxHealth());
            ArrayList<StatSheetPaint.Row> rows = new ArrayList<>(
               List.of(this.row("tooltip.now", fixed(maxHealth * this.m.healthFrac(), 1)), this.row("tooltip.max", fixed(maxHealth, 1)))
            );
            rows.addAll(this.conditionDetails);
            return new StatSheetLayout.Tip(this.L.tr("blockclover.screen.stats.common.health"), rows, null);
         } else if (id.equals("bar.mana")) {
            List<StatSheetPaint.Row> rows = new ArrayList<>(
               List.of(
                  this.row("tooltip.now", fixed(d.mana() * this.m.manaFrac(), 1)),
                  this.row("tooltip.max", fixed(d.mana(), 1)),
                  this.row("tooltip.regen", fmtRegen(d.regenActive())),
                  this.row("tooltip.resting", fmtRegen(d.regenResting()))
               )
            );
            if (this.m.exhausted()) {
               rows.add(
                  new StatSheetPaint.Row(
                     this.L.tr("blockclover.screen.stats.tooltip.exhausted"),
                     this.L.tr("blockclover.screen.stats.tooltip.exhausted_line", pctOf(this.D.exhaustion().slow())),
                     this.P.down
                  )
               );
            }

            return new StatSheetLayout.Tip(this.L.tr("blockclover.screen.stats.common.mana"), rows, null);
         } else if (id.equals("bar.xp")) {
            List<StatSheetPaint.Row> rows = new ArrayList<>();
            if (lv >= this.D.maxLevel()) {
               rows.add(this.row("tooltip.top_level", ""));
            } else {
               rows.add(this.row("vitals.xp", fmtInt(this.xpInto()) + " / " + fmtInt(this.xpNeed())));
               rows.add(this.row("tooltip.to_next", fmtInt(this.xpNeed() - this.xpInto())));
               if (this.isHeld()) {
                  rows.add(
                     new StatSheetPaint.Row(
                        this.L.tr("blockclover.screen.stats.tooltip.held"), this.L.tr("blockclover.screen.stats.tooltip.held_by"), this.P.seal.l()
                     )
                  );
               }
            }

            return new StatSheetLayout.Tip(
               this.L.tr("blockclover.screen.stats.tooltip.level", lv), rows, this.isHeld() ? this.L.tr("blockclover.screen.stats.tooltip.note_xp_held") : null
            );
         } else if (id.equals("stage")) {
            return new StatSheetLayout.Tip(
               this.L.tr("blockclover.screen.stats.tooltip.magic_stage", d.stage()),
               List.of(
                  this.row("tooltip.levels", (9 - d.stage()) * 10 + 1 + "-" + ((9 - d.stage()) * 10 + 10)),
                  this.row("tooltip.top_stage", this.L.tr("blockclover.screen.stats.tooltip.top_stage_levels"))
               ),
               null
            );
         } else if (id.startsWith("gate.")) {
            int lvG = Integer.parseInt(id.substring(5));
            boolean done = this.m.gatesCleared().contains(lvG);
            return new StatSheetLayout.Tip(
               this.L.tr("blockclover.screen.stats.tooltip.gate_at", lvG),
               List.of(
                  new StatSheetPaint.Row(
                     this.L.tr("blockclover.screen.stats.tooltip.story_mission"),
                     this.L.tr("blockclover.screen.stats." + (done ? "tooltip.done" : "tooltip.not_done")),
                     done ? this.P.gold.l() : this.P.seal.l()
                  ),
                  this.row("tooltip.opens", this.L.tr("blockclover.screen.stats.tooltip.stage_n", num(9.0 - lvG / 10.0)))
               ),
               null
            );
         } else if (id.startsWith("lvcell.")) {
            int lvC = Integer.parseInt(id.substring(7));
            return new StatSheetLayout.Tip(
               this.L.tr("blockclover.screen.stats.tooltip.level", lvC),
               List.of(
                  this.row("tooltip.xp_to_next", lvC >= this.D.maxLevel() ? "-" : fmtInt(LevelRules.xpToNext(this.D, lvC))),
                  this.row("tooltip.one_enemy", this.L.tr("blockclover.screen.stats.tooltip.xp_amount", fmtInt(LevelRules.enemyXp(this.D, lvC))))
               ),
               null
            );
         } else if (id.startsWith("bonus.")) {
            double full = raceBonus(r, id.substring(6));
            return new StatSheetLayout.Tip(
               this.L.tr("blockclover.screen.stats.tooltip.race_bonus"),
               List.of(
                  this.row("tooltip.at_level", fmtPct(full * StatRules.bonusScale(this.D, 1)), 1),
                  this.row("tooltip.now_lv", fmtPct(full * sc), lv),
                  this.row("tooltip.at_level", fmtPct(full), this.D.maxLevel())
               ),
               null
            );
         } else if (id.startsWith("racecard.")) {
            StatsTable.Race x = StatRules.findRace(this.D, id.substring(9));
            List<String> lean = new ArrayList<>();

            for (Stat s : Stat.values()) {
               lean.add(this.statShort(s) + " " + fmtSigned(x.tilt().get(s)));
            }

            return new StatSheetLayout.Tip(
               this.L.tr("blockclover.screen.stats.tooltip.name_rarity", this.raceName(x), this.rarityName(x)),
               List.of(
                  this.row("tooltip.rolled", this.oneIn(x.odds())),
                  this.row("tooltip.trait", this.hasTrait(x) ? traitName(this.trait(x)) : this.L.tr("blockclover.screen.stats.common.none")),
                  this.row("tooltip.stat_lean", String.join("  ", lean))
               ),
               null
            );
         } else if (id.equals("leans")) {
            List<StatSheetPaint.Row> rows = new ArrayList<>();

            for (Stat s : Stat.values()) {
               rows.add(
                  new StatSheetPaint.Row(
                     this.statName(s), this.L.tr("blockclover.screen.stats.tooltip.lean_cap", fmtSigned(r.tilt().get(s)), capOf(this.D, r, s))
                  )
               );
            }

            return new StatSheetLayout.Tip(
               this.L.tr("blockclover.screen.stats.tooltip.race_stats", this.raceName(r)), rows, this.L.tr("blockclover.screen.stats.tooltip.note_lean")
            );
         } else if (id.equals("softcaps")) {
            List<StatsTable.SoftCap> caps = this.D.softCaps();
            List<StatSheetPaint.Row> rows = new ArrayList<>();

            for (int i = 0; i < caps.size(); i++) {
               StatsTable.SoftCap b = caps.get(i);
               String lo = num(i > 0 ? caps.get(i - 1).upTo() + 1.0 : 1.0);
               String range = b.upTo() >= 999.0
                  ? this.L.tr("blockclover.screen.stats.tooltip.band_up", lo)
                  : this.L.tr("blockclover.screen.stats.tooltip.band_to", lo, num(b.upTo()));
               rows.add(new StatSheetPaint.Row(range, this.L.tr("blockclover.screen.stats.tooltip.a_point", pctOf(b.weight()))));
            }

            return new StatSheetLayout.Tip(
               this.L.tr("blockclover.screen.stats.tooltip.how_points"), rows, this.L.tr("blockclover.screen.stats.tooltip.note_notches")
            );
         } else {
            if (id.startsWith("effect.") && this.m.grim() != null && this.m.grim().pages() != null) {
               String[] at = id.substring(7).split("\\.");
               List<GrimoirePagesPaint.Row> pageRows = this.m.grim().pages().rows();
               int i = Integer.parseInt(at[0]);
               int k = Integer.parseInt(at[1]);
               if (i < pageRows.size() && k < pageRows.get(i).effects().size()) {
                  GrimoirePagesPaint.Effect e = pageRows.get(i).effects().get(k);
                  return new StatSheetLayout.Tip(e.name(), List.of(new StatSheetPaint.Row(e.line(), "")), this.L.tr("blockclover.screen.stats.help.effect"));
               }
            }

            if (id.equals("info.role")) {
               GrimoireRoleEmblems.Words role = GrimoireRoleEmblems.words(this.m.boundBook());
               return role == null ? null : new StatSheetLayout.Tip(role.name(), List.of(new StatSheetPaint.Row(role.line(), "")), upper(role.word()));
            } else if (id.equals("info.second")) {
               return new StatSheetLayout.Tip(
                  this.L.tr("blockclover.screen.stats.grim.second_title"), List.of(), this.L.tr("blockclover.screen.stats.grim.second_note")
               );
            } else {
               if (id.startsWith("source.")) {
                  String sid = id.substring(7);

                  for (StatsTable.Source src : this.D.xp().sources()) {
                     if (src.id().equals(sid)) {
                        return new StatSheetLayout.Tip(
                           this.L.tr("blockclover.screen.stats.source." + sid),
                           List.of(this.row("tooltip.share", pctOf(src.share()))),
                           upper(this.L.tr("blockclover.screen.stats.source." + sid + ".how"))
                        );
                     }
                  }
               }

               return null;
            }
         }
      } else if (!this.m.boundBook().isEmpty()) {
         String tierx = GrimoireBagData.rarity(this.m.boundBook());
         String title = this.L.tr("item.blockclover." + this.m.boundBook() + "_grimoire");
         List<StatSheetPaint.Row> rows = new ArrayList<>();
         if (!this.bag.solo()) {
            rows.add(
               new StatSheetPaint.Row(
                  this.L.tr("blockclover.screen.stats.tooltip.roll_odds"),
                  pctLabel(GrimoireBagData.chance(this.m.boundBook())),
                  GrimoireBagData.tones(tierx).l()
               )
            );
         }

         rows.add(this.row("common.health", fmtMult(g.healthMult())));
         rows.add(this.row("common.mana", fmtMult(g.manaMult())));
         rows.add(new StatSheetPaint.Row(this.L.tr("blockclover.stat.control"), fmtSigned(g.tilt().control())));
         return new StatSheetLayout.Tip(
            this.L.tr("blockclover.screen.stats.tooltip.name_rarity", title, this.grimRarityName(tierx)),
            rows,
            this.L.tr("blockclover.screen.stats." + (this.m.bookCount() > 1 ? "help.switch_edition" : "help.bound_edition"))
         );
      } else {
         return this.m.hasGrimoire()
            ? new StatSheetLayout.Tip(
               this.grimoireName(),
               List.of(
                  this.row("common.health", fmtMult(g.healthMult())),
                  this.row("common.mana", fmtMult(g.manaMult())),
                  new StatSheetPaint.Row(this.L.tr("blockclover.stat.control"), fmtSigned(g.tilt().control()))
               ),
               this.L.tr("blockclover.screen.stats.tooltip.note_grimoire")
            )
            : new StatSheetLayout.Tip(
               this.L.tr("blockclover.screen.stats.tooltip.no_grimoire"),
               List.of(this.row("tooltip.received", this.L.tr("blockclover.screen.stats.tooltip.received_when"))),
               null
            );
      }
   }

   private StatSheetPaint.Row bonusRow(StatsTable.Race r, String k, double sc, int lv) {
      double b = raceBonus(r, k);
      return new StatSheetPaint.Row(this.L.tr("blockclover.screen.stats.tooltip.race_bonus_at_lv", lv), fmtPct(b * sc), b != 0.0 ? null : this.P.textMute);
   }

   private void paintTip(CloverTexelSurface s) {
      String id = this.m.hover();
      if (id != null) {
         if (this.equipment != null && this.m.tab().equals("equipment")) {
            this.equipment.paintTip(s, this.L, id, this.m.pointer(), this.regions);
         }

         StatSheetLayout.Tip tip = this.tipFor(id);
         if (tip != null) {
            int w = Math.max(150, CloverTexelSurface.measure(tip.title(), "text", null, 1) + 16 + (this.P.touches ? 9 : 0));

            for (StatSheetPaint.Row row : tip.rows()) {
               String b = row.value();
               w = Math.max(
                  w,
                  CloverTexelSurface.measure(row.label(), "text", null, 1)
                     + (b != null && !b.isEmpty() ? CloverTexelSurface.measure(b, "text", null, 1) + 18 : 8)
               );
            }

            int h = StatSheetPaint.tooltipHeight(tip.rows().size(), tip.note() != null ? StatSheetPaint.wrapWords(tip.note(), "micro", w - 12, 1).size() : 0);
            StatSheetLayout.Region reg = null;

            for (StatSheetLayout.Region r : this.regions) {
               if (r.id().equals(id)) {
                  reg = r;
                  break;
               }
            }

            int px = 400;
            int py = 200;
            int[] pointer = this.m.pointer();
            if (pointer != null) {
               px = pointer[0] + 10;
               py = pointer[1] + 10;
               if (px + w > 832) {
                  px = pointer[0] - w - 8;
               }
            } else if (reg != null) {
               px = reg.x() + reg.w() / 2.0 > 420.0 ? reg.x() + reg.w() - w : reg.x();
               py = reg.y() + reg.h() + 4;
               if (py + h > 464) {
                  py = reg.y() - h - 4;
               }
            }

            if (py + h > 464) {
               py = 464 - h;
            }

            StatSheetPaint.tooltip(s, Math.max(8, px), Math.max(8, py), tip.title(), tip.rows(), this.P, w, tip.note());
         }
      }
   }

   private void paintNotice(CloverTexelSurface s) {
      StatSheetLayout.Notice n = this.m.notice();
      if (n != null) {
         int w = CloverTexelSurface.measure(n.text(), "text", null, 1) + 30;
         int h = 20;
         int x = 318;
         int y = 428;
         int dy = n.age() < 0.16 ? StatSheetPaint.round((1.0 - n.age() / 0.16) * 3.0) * 2 : 0;
         StatSheetPaint.dropShadow(s, x, y + dy, w, h, this.P, 3);
         StatSheetPaint.field(s, x, y + dy, w, h, this.P.tip, "page", 81);
         StatSheetPaint.rim(
            s,
            x,
            y + dy,
            w,
            h,
            this.P,
            2,
            n.ok() ? this.P.gold : StatSheetPaint.tones(CloverTexelSurface.shade(this.P.down, -0.4), this.P.down, CloverTexelSurface.shade(this.P.down, 0.3)),
            true
         );
         StatSheetPaint.iconAt(
            s,
            n.ok() ? "xp" : "lock",
            x + 6,
            y + dy + 6,
            n.ok()
               ? this.goldTones()
               : StatSheetPaint.tones(CloverTexelSurface.shade(this.P.down, -0.45), CloverTexelSurface.shade(this.P.down, -0.2), this.P.down, this.P.down),
            this.P,
            false
         );
         s.type(n.text(), x + 20, y + dy + 7, CloverTexelSurface.Text.of("text").colour(this.P.text).shadow(this.P.ink));
      }
   }

   public record Alert(int x, int y) {
   }

   public record Alerts(List<StatSheetLayout.Alert> anchors, boolean newPages, boolean newGear) {
   }

   private record Band(int i, double weight) {
   }

   private record Derived(String key, String icon, ToDoubleFunction<StatRules.Derived> get, Function<Double, String> fmt, int better) {
   }

   public record Glow(Set<Stat> stats, double age) {
   }

   public record Grim(@Nullable GrimoirePagesPaint.Pages pages, List<String> pageNames, String dodgeKey, boolean skillTreeEntry, int skillTreePoints) {
      public Grim(@Nullable GrimoirePagesPaint.Pages pages, List<String> pageNames) {
         this(pages, pageNames, "", false, 0);
      }

      public Grim(@Nullable GrimoirePagesPaint.Pages pages, List<String> pageNames, String dodgeKey) {
         this(pages, pageNames, dodgeKey, false, 0);
      }
   }

   @FunctionalInterface
   public interface Lang {
      String tr(String var1, Object... var2);
   }

   public record Model(
      String tab,
      String name,
      String race,
      String cls,
      String grimoire,
      boolean hasGrimoire,
      String boundBook,
      int bookCount,
      int level,
      long xp,
      List<Integer> gatesCleared,
      StatPoints trained,
      StatPoints pending,
      double healthFrac,
      double manaFrac,
      boolean exhausted,
      boolean anti,
      @Nullable String hover,
      Stat focus,
      @Nullable int[] pointer,
      boolean waiting,
      @Nullable StatSheetLayout.Notice notice,
      @Nullable StatSheetLayout.Glow glow,
      double t,
      String closeKey,
      @Nullable StatSheetLayout.Grim grim,
      int skillTreePoints,
      double liveMaxHealth,
      boolean outfitsFresh
   ) {
      private static final StatSheetLayout.Notice FOOTER_TAKEN = new StatSheetLayout.Notice("", false, 0.0);

      public Model(
         String tab,
         String name,
         String race,
         String cls,
         String grimoire,
         boolean hasGrimoire,
         String boundBook,
         int bookCount,
         int level,
         long xp,
         List<Integer> gatesCleared,
         StatPoints trained,
         StatPoints pending,
         double healthFrac,
         double manaFrac,
         boolean exhausted,
         boolean anti,
         @Nullable String hover,
         Stat focus,
         int[] pointer,
         boolean waiting,
         @Nullable StatSheetLayout.Notice notice,
         @Nullable StatSheetLayout.Glow glow,
         double t,
         String closeKey,
         @Nullable StatSheetLayout.Grim grim,
         int skillTreePoints,
         double liveMaxHealth,
         boolean outfitsFresh
      ) {
         if ("stages".equals(tab) && !StageTabRules.unlocked(level)) {
            tab = "status";
            hover = null;
            pointer = null;
         }

         this.tab = tab;
         this.name = name;
         this.race = race;
         this.cls = cls;
         this.grimoire = grimoire;
         this.hasGrimoire = hasGrimoire;
         this.boundBook = boundBook;
         this.bookCount = bookCount;
         this.level = level;
         this.xp = xp;
         this.gatesCleared = gatesCleared;
         this.trained = trained;
         this.pending = pending;
         this.healthFrac = healthFrac;
         this.manaFrac = manaFrac;
         this.exhausted = exhausted;
         this.anti = anti;
         this.hover = hover;
         this.focus = focus;
         this.pointer = pointer;
         this.waiting = waiting;
         this.notice = notice;
         this.glow = glow;
         this.t = t;
         this.closeKey = closeKey;
         this.grim = grim;
         this.skillTreePoints = skillTreePoints;
         this.liveMaxHealth = liveMaxHealth;
         this.outfitsFresh = outfitsFresh;
      }

      public Model(
         String tab,
         String name,
         String race,
         String cls,
         String grimoire,
         boolean hasGrimoire,
         String boundBook,
         int bookCount,
         int level,
         long xp,
         List<Integer> gatesCleared,
         StatPoints trained,
         StatPoints pending,
         double healthFrac,
         double manaFrac,
         boolean exhausted,
         boolean anti,
         @Nullable String hover,
         Stat focus,
         @Nullable int[] pointer,
         boolean waiting,
         @Nullable StatSheetLayout.Notice notice,
         @Nullable StatSheetLayout.Glow glow,
         double t,
         String closeKey
      ) {
         this(
            tab,
            name,
            race,
            cls,
            grimoire,
            hasGrimoire,
            boundBook,
            bookCount,
            level,
            xp,
            gatesCleared,
            trained,
            pending,
            healthFrac,
            manaFrac,
            exhausted,
            anti,
            hover,
            focus,
            pointer,
            waiting,
            notice,
            glow,
            t,
            closeKey,
            null,
            0,
            0.0,
            true
         );
      }

      public Model(
         String tab,
         String name,
         String race,
         String cls,
         String grimoire,
         boolean hasGrimoire,
         String boundBook,
         int bookCount,
         int level,
         long xp,
         List<Integer> gatesCleared,
         StatPoints trained,
         StatPoints pending,
         double healthFrac,
         double manaFrac,
         boolean exhausted,
         boolean anti,
         @Nullable String hover,
         Stat focus,
         @Nullable int[] pointer,
         boolean waiting,
         @Nullable StatSheetLayout.Notice notice,
         @Nullable StatSheetLayout.Glow glow,
         double t,
         String closeKey,
         @Nullable StatSheetLayout.Grim grim
      ) {
         this(
            tab,
            name,
            race,
            cls,
            grimoire,
            hasGrimoire,
            boundBook,
            bookCount,
            level,
            xp,
            gatesCleared,
            trained,
            pending,
            healthFrac,
            manaFrac,
            exhausted,
            anti,
            hover,
            focus,
            pointer,
            waiting,
            notice,
            glow,
            t,
            closeKey,
            grim,
            0,
            0.0,
            true
         );
      }

      public Model(
         String tab,
         String name,
         String race,
         String cls,
         String grimoire,
         boolean hasGrimoire,
         String boundBook,
         int bookCount,
         int level,
         long xp,
         List<Integer> gatesCleared,
         StatPoints trained,
         StatPoints pending,
         double healthFrac,
         double manaFrac,
         boolean exhausted,
         boolean anti,
         @Nullable String hover,
         Stat focus,
         @Nullable int[] pointer,
         boolean waiting,
         @Nullable StatSheetLayout.Notice notice,
         @Nullable StatSheetLayout.Glow glow,
         double t,
         String closeKey,
         @Nullable StatSheetLayout.Grim grim,
         int skillTreePoints
      ) {
         this(
            tab,
            name,
            race,
            cls,
            grimoire,
            hasGrimoire,
            boundBook,
            bookCount,
            level,
            xp,
            gatesCleared,
            trained,
            pending,
            healthFrac,
            manaFrac,
            exhausted,
            anti,
            hover,
            focus,
            pointer,
            waiting,
            notice,
            glow,
            t,
            closeKey,
            grim,
            skillTreePoints,
            0.0,
            true
         );
      }

      public Model(
         String tab,
         String name,
         String race,
         String cls,
         String grimoire,
         boolean hasGrimoire,
         String boundBook,
         int bookCount,
         int level,
         long xp,
         List<Integer> gatesCleared,
         StatPoints trained,
         StatPoints pending,
         double healthFrac,
         double manaFrac,
         boolean exhausted,
         boolean anti,
         @Nullable String hover,
         Stat focus,
         @Nullable int[] pointer,
         boolean waiting,
         @Nullable StatSheetLayout.Notice notice,
         @Nullable StatSheetLayout.Glow glow,
         double t,
         String closeKey,
         @Nullable StatSheetLayout.Grim grim,
         int skillTreePoints,
         double liveMaxHealth
      ) {
         this(
            tab,
            name,
            race,
            cls,
            grimoire,
            hasGrimoire,
            boundBook,
            bookCount,
            level,
            xp,
            gatesCleared,
            trained,
            pending,
            healthFrac,
            manaFrac,
            exhausted,
            anti,
            hover,
            focus,
            pointer,
            waiting,
            notice,
            glow,
            t,
            closeKey,
            grim,
            skillTreePoints,
            liveMaxHealth,
            true
         );
      }

      private boolean reservesFooter() {
         return this.notice != null && (this.tab.equals("inventory") || this.tab.equals("grimoire"));
      }

      public StatSheetLayout.Model sheetOnly() {
         return new StatSheetLayout.Model(
            this.tab,
            this.name,
            this.race,
            this.cls,
            this.grimoire,
            this.hasGrimoire,
            this.boundBook,
            this.bookCount,
            this.level,
            this.xp,
            this.gatesCleared,
            this.trained,
            this.pending,
            this.healthFrac,
            this.manaFrac,
            this.exhausted,
            this.anti,
            this.hover,
            this.focus,
            null,
            this.waiting,
            this.reservesFooter() ? FOOTER_TAKEN : null,
            this.glow,
            this.t,
            this.closeKey,
            this.grim,
            this.skillTreePoints,
            this.liveMaxHealth,
            this.outfitsFresh
         );
      }

      @Override
      public boolean equals(Object o) {
         return o instanceof StatSheetLayout.Model m
            && this.tab.equals(m.tab)
            && this.name.equals(m.name)
            && this.race.equals(m.race)
            && this.cls.equals(m.cls)
            && this.boundBook.equals(m.boundBook)
            && this.bookCount == m.bookCount
            && this.grimoire.equals(m.grimoire)
            && this.hasGrimoire == m.hasGrimoire
            && this.level == m.level
            && this.xp == m.xp
            && this.gatesCleared.equals(m.gatesCleared)
            && this.trained.equals(m.trained)
            && this.pending.equals(m.pending)
            && this.healthFrac == m.healthFrac
            && this.manaFrac == m.manaFrac
            && this.exhausted == m.exhausted
            && this.anti == m.anti
            && Objects.equals(this.hover, m.hover)
            && this.focus == m.focus
            && Arrays.equals(this.pointer, m.pointer)
            && this.waiting == m.waiting
            && Objects.equals(this.notice, m.notice)
            && Objects.equals(this.glow, m.glow)
            && this.t == m.t
            && this.closeKey.equals(m.closeKey)
            && Objects.equals(this.grim, m.grim)
            && this.skillTreePoints == m.skillTreePoints
            && Double.compare(this.liveMaxHealth, m.liveMaxHealth) == 0
            && this.outfitsFresh == m.outfitsFresh;
      }

      @Override
      public int hashCode() {
         return Objects.hash(
            this.tab,
            this.level,
            this.xp,
            this.trained,
            this.pending,
            this.hover,
            this.focus,
            Arrays.hashCode(this.pointer),
            this.notice,
            this.glow,
            this.skillTreePoints,
            this.liveMaxHealth,
            this.outfitsFresh
         );
      }
   }

   public record Notice(String text, boolean ok, double age) {
   }

   public record Region(String id, int x, int y, int w, int h) {
   }

   private record Tip(String title, List<StatSheetPaint.Row> rows, @Nullable String note) {
   }
}
