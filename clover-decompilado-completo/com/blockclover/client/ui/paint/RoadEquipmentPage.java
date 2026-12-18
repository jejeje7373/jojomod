package com.blockclover.client.ui.paint;

import com.blockclover.appearance.CloverPng;
import com.blockclover.loot.LootPopupRules;
import com.blockclover.loot.LootRules;
import com.blockclover.loot.RoadTrinkets;
import com.blockclover.loot.TrinketCompare;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;

public record RoadEquipmentPage(
   RoadTrinkets.Collection collection,
   String slot,
   String selected,
   boolean healthy,
   LootRules.Wearer wearer,
   String view,
   String colBase,
   @Nullable String hover,
   int colFirst,
   int ownFirst
) {
   public static final String LOADOUT = "loadout";
   public static final String COLLECTION = "collection";
   private static final int ROWS = 8;
   private static final int OWN_TOP = 181;
   private static final int OWN_RAIL_X = 512;
   private static final int COL_TOP = 84;
   private static final int COL_H = 289;
   private static final int COL_RAIL_X = 808;
   private static final List<String> GROUPS = List.of("general", "ward", "focus", "race", "keepsake", "road", "event");
   private static final List<String> TIERS = List.of("common", "uncommon", "rare");
   private static final int CELL = 36;
   private static final int PER_ROW = 13;
   private static final String COL = "blockclover.loot.collection.";
   @Nullable
   private static List<RoadEquipmentPage.Cell> cells;
   @Nullable
   private static List<Integer> rowYs;
   private static final Map<String, int[]> ICONS = new HashMap<>();
   private static final String KEY = "blockclover.gear.";

   private static boolean fits(String id, String slot) {
      LootRules.Base piece = id == null ? null : LootRules.findBase(LootRules.data(), id);
      return piece != null && piece.slot().equals(slot);
   }

   public List<String> owned() {
      return this.collection.pieces().stream().map(RoadTrinkets.Owned::base).filter(id -> fits(id, this.slot)).distinct().sorted().toList();
   }

   public int foundCount() {
      return (int)this.collection.pieces().stream().map(RoadTrinkets.Owned::base).distinct().count();
   }

   public String wornBase(String kind) {
      return worn(this.collection, kind);
   }

   public String instanceOf(String base) {
      RoadTrinkets.Owned best = this.collection.best(base);
      return best == null ? "" : best.id();
   }

   private static boolean road(String id) {
      return RoadTrinkets.PIECES.containsKey(id);
   }

   private static String name(StatSheetLayout.Lang lang, String id) {
      return lang.tr(road(id) ? "blockclover.gear." + id : "blockclover.loot.base." + id);
   }

   @Nullable
   public TrinketCompare.Compare compare(StatSheetLayout.Lang lang, String base) {
      RoadTrinkets.Owned best = this.collection.best(base);
      if (best == null) {
         return null;
      } else {
         String wornIn = this.wornSlot(base);
         if ("loadout".equals(this.view) && wornIn != null) {
            best = Objects.requireNonNull(this.collection.piece(this.collection.worn().get(wornIn)));
         }

         List<LootPopupRules.Item> worn = new ArrayList<>();

         for (String kind : RoadTrinkets.SLOTS) {
            RoadTrinkets.Owned o = this.collection.piece(this.collection.worn().get(kind));
            if (o != null) {
               worn.add(new LootPopupRules.Item(o.id(), o.base(), o.rarity()));
            }
         }

         return TrinketCompare.compare(LootRules.data(), lang::tr, this.wearer, worn, new LootPopupRules.Item(best.id(), best.base(), best.rarity()));
      }
   }

   @Nullable
   private static String hoveredBase(RoadTrinkets.Collection gear, @Nullable String region) {
      if (region == null) {
         return null;
      } else if (region.startsWith("gear.item.")) {
         return region.substring(10);
      } else {
         return region.startsWith("gear.slot.") ? worn(gear, region.substring(10)) : null;
      }
   }

   public void paintTip(CloverTexelSurface s, StatSheetLayout.Lang lang, @Nullable String region, @Nullable int[] pointer, List<StatSheetLayout.Region> regions) {
      if ("collection".equals(this.view) && region != null && region.startsWith("gear.cell.")) {
         String base = region.substring(10);
         TrinketCompare.Compare model = this.compare(lang, base);
         if (model != null) {
            List<TrinketTip.Copy> copies = this.copies(lang, base);
            TrinketTip.Layout layout = TrinketTip.layout(model, 824, false, copies);
            StatSheetLayout.Region at = regions.stream().filter(r -> r.id().equals(region)).findFirst().orElse(null);
            int[] xy = TrinketTip.place(layout, pointer, at, 840, 472);
            TrinketTip.paint(s, StatSheetLayout.pal(), model, layout, xy[0], xy[1], copies);
         }
      }
   }

   public int equippedCount() {
      return (int)RoadTrinkets.SLOTS.stream().filter(kind -> worn(this.collection, kind) != null).count();
   }

   private static String worn(RoadTrinkets.Collection gear, String kind) {
      String id = gear.wornBase(kind);
      return fits(id, kind) ? id : null;
   }

   public static String initialSlot(RoadTrinkets.Collection gear) {
      for (String kind : RoadTrinkets.SLOTS) {
         if (worn(gear, kind) != null) {
            return kind;
         }
      }

      for (String kindx : RoadTrinkets.SLOTS) {
         if (gear.pieces().stream().anyMatch(o -> fits(o.base(), kind))) {
            return kindx;
         }
      }

      return "bracelet";
   }

   public String choice() {
      List<String> owned = this.owned();
      if (owned.contains(this.selected)) {
         return this.selected;
      } else {
         String equipped = worn(this.collection, this.slot);
         return equipped != null ? equipped : (owned.isEmpty() ? "" : owned.getFirst());
      }
   }

   public static void icon(CloverTexelSurface surface, String id, int x, int y, int scale, boolean empty, int ink) {
      int[] pixels = ICONS.computeIfAbsent(id, k -> {
         try {
            int[] t$;
            try (InputStream source = RoadEquipmentPage.class.getResourceAsStream("/assets/blockclover/textures/gui/trinkets/" + k + ".png")) {
               t$ = CloverPng.decode(Objects.requireNonNull(source).readAllBytes()).argb();
            }

            return t$;
         } catch (IOException var6x) {
            throw new UncheckedIOException(var6x);
         }
      });

      for (int i = 0; i < 256; i++) {
         if (pixels[i] >>> 24 != 0
            && (!empty || i % 16 <= 0 || i % 16 >= 15 || i < 16 || i >= 240 || (pixels[i - 16] & pixels[i + 16] & pixels[i - 1] & pixels[i + 1]) >>> 24 == 0)) {
            surface.rect(x + i % 16 * scale, y + i / 16 * scale, scale, scale, empty ? ink : pixels[i]);
         }
      }
   }

   public static List<RoadEquipmentPage.Cell> cells() {
      if (cells == null) {
         LootRules.Data d = LootRules.data();
         List<RoadEquipmentPage.Cell> out = new ArrayList<>();
         int y = 84;

         for (String group : GROUPS) {
            List<LootRules.Base> in = LootRules.allBases(d).stream().filter(b -> LootRules.group(d, b).equals(group)).toList();

            for (int i = 0; i < in.size(); i++) {
               out.add(new RoadEquipmentPage.Cell(in.get(i).id(), group, 318 + i % 13 * 36, y + 10 + i / 13 * 36));
            }

            y += 12 + (in.size() + 13 - 1) / 13 * 36;
         }

         cells = List.copyOf(out);
      }

      return cells;
   }

   public RoadEquipmentPage withScroll(int col, int own) {
      return new RoadEquipmentPage(this.collection, this.slot, this.selected, this.healthy, this.wearer, this.view, this.colBase, this.hover, col, own);
   }

   private static List<Integer> rowYs() {
      if (rowYs == null) {
         rowYs = cells().stream().map(RoadEquipmentPage.Cell::y).distinct().toList();
      }

      return rowYs;
   }

   public static ScrollRail colRail() {
      List<ScrollRail.Row> rows = new ArrayList<>();
      RoadEquipmentPage.Cell prev = null;

      for (RoadEquipmentPage.Cell c : cells()) {
         boolean head = prev == null || !c.group().equals(prev.group());
         if (prev == null || c.y() != prev.y()) {
            rows.add(new ScrollRail.Row(c.y() - (head ? 10 : 2), (head ? 10 : 2) + 35));
         }

         prev = c;
      }

      return new ScrollRail(808, 84, 289, rows);
   }

   public static int colRow(String base) {
      return cells().stream().filter(c -> c.base().equals(base)).findFirst().map(c -> rowYs().indexOf(c.y())).orElse(-1);
   }

   public ScrollRail ownRail() {
      int n = this.owned().size();
      List<ScrollRail.Row> rows = new ArrayList<>(n);

      for (int i = 0; i < n; i++) {
         rows.add(new ScrollRail.Row(i * 25, 23));
      }

      return new ScrollRail(512, 181, 198, rows);
   }

   public int count(String base) {
      return (int)this.collection.pieces().stream().filter(o -> o.base().equals(base)).count();
   }

   public List<TrinketTip.Copy> copies(StatSheetLayout.Lang lang, String base) {
      if (this.count(base) < 2) {
         return List.of();
      } else {
         LootRules.Data d = LootRules.data();
         return this.collection
            .pieces()
            .stream()
            .filter(o -> o.base().equals(base))
            .collect(Collectors.groupingBy(RoadTrinkets.Owned::rarity, Collectors.counting()))
            .entrySet()
            .stream()
            .sorted(Comparator.comparingInt(e -> LootRules.rarityOrder(d, e.getKey())))
            .map(e -> new TrinketTip.Copy(e.getKey(), lang.tr("blockclover.loot.rarity." + e.getKey()) + " " + e.getValue()))
            .toList();
      }
   }

   public String colChoice() {
      List<RoadEquipmentPage.Cell> all = cells();
      return all.stream().anyMatch(c -> c.base().equals(this.colBase))
         ? this.colBase
         : all.stream().map(RoadEquipmentPage.Cell::base).filter(b -> this.collection.best(b) != null).findFirst().orElse(all.getFirst().base());
   }

   public String neighbour(String base, int dx, int dy) {
      List<RoadEquipmentPage.Cell> all = cells();
      int at = 0;

      for (int i = 0; i < all.size(); i++) {
         if (all.get(i).base().equals(base)) {
            at = i;
         }
      }

      if (dy == 0) {
         return all.get(Math.floorMod(at + dx, all.size())).base();
      } else {
         RoadEquipmentPage.Cell from = all.get(at);
         RoadEquipmentPage.Cell best = null;

         for (RoadEquipmentPage.Cell c : all) {
            if ((dy < 0 ? c.y() < from.y() : c.y() > from.y())
               && (
                  best == null
                     || Math.abs(c.y() - from.y()) < Math.abs(best.y() - from.y())
                     || c.y() == best.y() && Math.abs(c.x() - from.x()) < Math.abs(best.x() - from.x())
               )) {
               best = c;
            }
         }

         return best == null ? base : best.base();
      }
   }

   public String equipTarget(String base) {
      RoadTrinkets.Owned best = this.collection.best(base);
      LootRules.Base b = LootRules.findBase(LootRules.data(), base);
      return best != null && b != null && LootRules.canWear(LootRules.data(), b, this.wearer) && !best.id().equals(this.collection.worn().get(b.slot()))
         ? best.id()
         : "";
   }

   private static void seal(CloverTexelSurface s, int x, int y, StatSheetPaint.Pal pal) {
      WornSeal.paint(s, x, y, pal);
   }

   @Nullable
   public String wornSlot(String base) {
      return RoadTrinkets.SLOTS.stream().filter(slot -> base.equals(this.collection.wornBase(slot))).findFirst().orElse(null);
   }

   static CloverUiThemes.Tones tones(String rarity) {
      LootRules.Rarity r = LootRules.findRarity(LootRules.data(), rarity);
      return r == null ? null : new CloverUiThemes.Tones(r.tone("d"), r.tone("b"), r.tone("l"), r.tone("h"));
   }

   private void paintCollection(CloverTexelSurface s, StatSheetLayout.Lang lang, List<StatSheetLayout.Region> regions, StatSheetPaint.Pal pal) {
      LootRules.Data d = LootRules.data();
      List<RoadEquipmentPage.Cell> all = cells();
      int found = (int)all.stream().filter(c -> this.collection.best(c.base()) != null).count();
      StatSheetPaint.rule(
         s,
         320,
         50,
         330,
         lang.tr("blockclover.loot.collection"),
         pal,
         lang.tr("blockclover.loot.collection.found") + " " + lang.tr("blockclover.loot.collection.progress", found, all.size()),
         pal.head
      );
      int x = 320;

      for (String tier : TIERS) {
         int n = (int)all.stream().filter(c -> {
            RoadTrinkets.Owned o = this.collection.best(c.base());
            return o != null && LootRules.rarityOrder(d, o.rarity()) >= LootRules.rarityOrder(d, tier);
         }).count();
         CloverUiThemes.Tones t = tones(tier);
         x += s.type(
               lang.tr("blockclover.loot.collection.or_better", lang.tr("blockclover.loot.rarity." + tier)),
               x,
               69,
               CloverTexelSurface.Text.of("micro").tracking(1).colour(t.l())
            )
            + 5;
         x += s.type(n + " / " + all.size(), x, 69, CloverTexelSurface.Text.of("micro").tracking(1).colour(pal.text)) + 18;
      }

      String chosen = this.colChoice();
      String group = "";
      ScrollRail rail = colRail();
      int first = rail.clamp(this.colFirst);
      int end = rail.end(first);
      int shift = rail.shift(first);
      List<RoadEquipmentPage.Cell> shown = new ArrayList<>();

      for (RoadEquipmentPage.Cell c : all) {
         boolean head = !c.group().equals(group);
         group = c.group();
         int row = rowYs().indexOf(c.y());
         if (row >= first && row < end) {
            int x0 = c.x();
            int y0 = c.y() - shift;
            shown.add(new RoadEquipmentPage.Cell(c.base(), c.group(), x0, y0));
            if (head) {
               s.type(
                  lang.tr("blockclover.loot.collection.group." + group).toUpperCase(Locale.ROOT),
                  320,
                  y0 - 10,
                  CloverTexelSurface.Text.of("micro").tracking(1).colour(pal.head)
               );
            }

            RoadTrinkets.Owned best = this.collection.best(c.base());
            if (c.base().equals(chosen)) {
               s.hline(x0 - 1, y0 - 1, 36, pal.gold.l());
               s.hline(x0 - 1, y0 + 34, 36, pal.gold.l());
               s.vline(x0 - 1, y0 - 1, 36, pal.gold.l());
               s.vline(x0 + 34, y0 - 1, 36, pal.gold.l());
            }

            if (best == null) {
               s.rect(x0, y0, 34, 34, CloverTexelSurface.shade(pal.band, -0.25));
               s.hline(x0, y0, 34, pal.goldDim.d());
               s.hline(x0, y0 + 33, 34, pal.goldDim.d());
               s.vline(x0, y0, 34, pal.goldDim.d());
               s.vline(x0 + 33, y0, 34, pal.goldDim.d());
               icon(s, c.base(), x0 + 1, y0 + 1, 2, true, pal.goldDim.b());
            } else {
               CloverUiThemes.Tones t = tones(best.rarity());
               s.rect(x0, y0, 34, 34, CloverTexelSurface.mix(pal.band, t.d(), 0.6));
               s.hline(x0, y0, 34, t.b());
               s.hline(x0, y0 + 33, 34, t.b());
               s.vline(x0, y0, 34, t.b());
               s.vline(x0 + 33, y0, 34, t.b());
               s.px(x0, y0, t.l());
               s.px(x0 + 33, y0, t.l());
               s.px(x0, y0 + 33, t.l());
               s.px(x0 + 33, y0 + 33, t.l());
               icon(s, c.base(), x0 + 1, y0 + 1, 2, false, 0);
               int n = this.count(c.base());
               if (n > 1) {
                  s.type("x" + n, x0 + 2, y0 + 25, CloverTexelSurface.Text.of("micro").colour(t.hOrL()).shadow(pal.ink));
               }
            }

            regions.add(new StatSheetLayout.Region("gear.cell." + c.base(), x0, y0, 34, 34));
         }
      }

      for (RoadEquipmentPage.Cell cx : shown) {
         if (this.wornSlot(cx.base()) != null) {
            seal(s, cx.x() + 27, cx.y() - 2, pal);
         }
      }

      rail.paint(s, pal, first);
      if (rail.thumb(first) != null) {
         regions.add(new StatSheetLayout.Region("gear.rail.col", rail.x() - 2, rail.y(), 7, rail.h()));
      }

      StatSheetPaint.band(s, 318, 375, 496, 40, pal, true);
      RoadTrinkets.Owned bestx = this.collection.best(chosen);
      CloverTexelSurface.Text micro = CloverTexelSurface.Text.of("micro").tracking(1);
      if (bestx == null) {
         s.type("?", 326, 380, CloverTexelSurface.Text.of("text").colour(pal.textDim));
         s.type(lang.tr("blockclover.loot.collection.unseen"), 326, 393, micro.colour(pal.textMute));
      } else {
         s.type(name(lang, chosen), 326, 380, CloverTexelSurface.Text.of("text").colour(pal.hi).maxWidth(150));
         s.type(lang.tr("blockclover.loot.rarity." + bestx.rarity()), 326, 393, micro.colour(tones(bestx.rarity()).l()));
         int cxx = 326 + s.type(lang.tr("blockclover.loot.collection.count", this.count(chosen)), 326, 403, micro.colour(pal.textDim)) + 10;

         for (TrinketTip.Copy cp : this.copies(lang, chosen)) {
            cxx += s.type(cp.label(), cxx, 403, micro.colour(tones(cp.rarity()).l())) + 8;
         }

         LootRules.Base b = LootRules.findBase(d, chosen);
         String target = this.equipTarget(chosen);
         boolean worn = b != null && bestx.id().equals(this.collection.worn().get(b.slot()));
         String label = worn
            ? lang.tr("blockclover.gear.equipped")
            : lang.tr("blockclover.loot.collection." + (b != null && this.collection.worn().get(b.slot()) != null ? "swap" : "equip"));
         StatSheetPaint.button(s, 668, 380, 70, 17, pal, target.isEmpty() ? "off" : "primary", label, "micro");
         if (!target.isEmpty()) {
            regions.add(new StatSheetLayout.Region("gear.col.equip", 668, 380, 70, 17));
         }

         String wornIn = this.wornSlot(chosen);
         if (wornIn != null) {
            seal(s, 668, 401, pal);
            s.type(
               lang.tr("blockclover.loot.collection.worn_in", lang.tr("blockclover.loot.slot." + wornIn).toLowerCase(Locale.ROOT)),
               680,
               403,
               micro.colour(pal.gold.l())
            );
         }
      }
   }

   public void paint(CloverTexelSurface s, StatSheetLayout.Lang lang, List<StatSheetLayout.Region> regions) {
      StatSheetPaint.Pal pal = StatSheetLayout.pal();
      CloverTexelSurface.Text normal = CloverTexelSurface.Text.of("text").colour(pal.text);
      CloverTexelSurface.Text micro = CloverTexelSurface.Text.of("micro").colour(pal.head);
      boolean grid = "collection".equals(this.view);
      StatSheetPaint.button(s, 664, 50, 72, 13, pal, grid ? "idle" : "on", lang.tr("blockclover.loot.collection.loadout"), "micro");
      StatSheetPaint.button(s, 740, 50, 74, 13, pal, grid ? "on" : "idle", lang.tr("blockclover.loot.collection.view"), "micro");
      regions.add(new StatSheetLayout.Region("gear.view.loadout", 664, 50, 72, 13));
      regions.add(new StatSheetLayout.Region("gear.view.collection", 740, 50, 74, 13));
      if (grid) {
         this.paintCollection(s, lang, regions, pal);
      } else {
         StatSheetPaint.rule(
            s,
            320,
            50,
            330,
            lang.tr("blockclover.gear.loadout"),
            pal,
            lang.tr("blockclover.gear.loadout_count", this.equippedCount(), RoadTrinkets.SLOTS.size()),
            pal.head
         );

         for (int i = 0; i < 4; i++) {
            String kind = RoadTrinkets.SLOTS.get(i);
            String worn = worn(this.collection, kind);
            int x = 318 + i * 125;
            StatSheetPaint.band(s, x, 67, 121, 90, pal, false);
            StatSheetPaint.rim(s, x, 67, 121, 90, pal, 2, this.slot.equals(kind) ? pal.gold : pal.goldDim, !this.slot.equals(kind));
            s.type(lang.tr("blockclover.gear." + kind), x + 60, 74, micro.align(CloverTexelSurface.Align.CENTRE));
            String engraving = List.of("mural_circlet", "inkstone_pendant", "copper_cuff", "warden_iron_ring").get(i);
            icon(s, worn == null ? engraving : worn, x + 36, 84, 3, worn == null, pal.goldDim.b());
            int y = 136;

            for (String line : StatSheetPaint.wrapWords(worn == null ? lang.tr("blockclover.gear.empty") : name(lang, worn), "text", 110, null)) {
               s.type(line, x + 60, y, normal.align(CloverTexelSurface.Align.CENTRE));
               y += 10;
            }

            regions.add(new StatSheetLayout.Region("gear.slot." + kind, x, 67, 121, 90));
         }

         List<String> owned = this.owned();
         int found = this.foundCount();
         StatSheetPaint.rule(s, 320, 165, 190, lang.tr("blockclover.gear.owned." + this.slot), pal, Integer.toString(owned.size()), pal.head);
         StatSheetPaint.rule(s, 521, 165, 289, lang.tr("blockclover.gear.compare"), pal, lang.tr("blockclover.gear.found", found), pal.head);
         String chosen = this.choice();
         if (chosen.isEmpty()) {
            StatSheetPaint.band(s, 318, 181, 496, 111, pal, true);
            String title = lang.tr("blockclover.gear." + (found == 0 ? "none" : "none." + this.slot));
            s.type(title, 334, 199, CloverTexelSurface.Text.of("display").colour(pal.head).tracking(1));
            String guidance = lang.tr("blockclover.gear." + (found == 0 ? "first_reward" : "other_slot"));
            int lineY = 222;

            for (String line : StatSheetPaint.wrapWords(guidance, "text", 454, null)) {
               s.type(line, 334, lineY, normal);
               lineY += 12;
            }
         } else {
            String worn = worn(this.collection, this.slot);
            ScrollRail rail = this.ownRail();
            int first = rail.clamp(this.ownFirst);

            for (int i = first; i < rail.end(first); i++) {
               String id = owned.get(i);
               int y = 181 + 25 * (i - first);
               boolean on = chosen.equals(id);
               boolean hov = ("gear.item." + id).equals(this.hover);
               CloverUiThemes.Tones t = tones(this.collection.best(id).rarity());
               StatSheetPaint.band(s, 318, y, 192, 23, pal, on);
               if (hov) {
                  s.rect(319, y + 2, 190, 19, pal.rowHover);
               }

               if (on) {
                  s.rect(319, y + 3, 2, 17, pal.gold.l());
               }

               s.rect(325, y + 2, 18, 18, t.d());
               s.hline(325, y + 2, 18, t.b());
               s.hline(325, y + 19, 18, t.b());
               s.vline(325, y + 2, 18, t.b());
               s.vline(342, y + 2, 18, t.b());
               icon(s, id, 326, y + 3, 1, false, 0);
               s.type(name(lang, id), 349, y + 8, normal.maxWidth(144).colour(!on && !hov ? pal.text : pal.hi));
               if (id.equals(worn)) {
                  seal(s, 495, y + 7, pal);
               }

               regions.add(new StatSheetLayout.Region("gear.item." + id, 318, y, 192, 23));
            }

            rail.paint(s, pal, first);
            if (rail.thumb(first) != null) {
               regions.add(new StatSheetLayout.Region("gear.rail.own", rail.x() - 2, rail.y(), 7, rail.h()));
            }

            String shown = hoveredBase(this.collection, this.hover);
            TrinketCompare.Compare model = this.compare(lang, shown != null && this.collection.best(shown) != null ? shown : chosen);
            if (model != null) {
               TrinketTip.paint(s, pal, model, TrinketTip.layout(model, 296, true), 518, 181);
            }

            boolean remove = chosen.equals(worn);
            StatSheetPaint.button(
               s, 518, 392, 296, 23, pal, "primary", lang.tr("blockclover.gear." + (remove ? "remove" : (worn != null ? "swap" : "equip"))), "text"
            );
            regions.add(new StatSheetLayout.Region("gear.apply", 518, 392, 296, 23));
         }
      }
   }

   public record Cell(String base, String group, int x, int y) {
   }
}
