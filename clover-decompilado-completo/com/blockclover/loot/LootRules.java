package com.blockclover.loot;

import com.google.gson.Gson;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Map.Entry;
import org.jspecify.annotations.Nullable;

public final class LootRules {
   @Nullable
   private static LootRules.Data data;
   private static final List<String> SUM_ROWS = List.of(
      "health",
      "mana",
      "activeRegen",
      "restingRegen",
      "meleeDamage",
      "manaCostCut",
      "movementSpeed",
      "knockbackResist",
      "cooldownCut",
      "wardMelee",
      "wardMagic",
      "hexSeconds"
   );

   private LootRules() {
   }

   public static synchronized LootRules.Data data() {
      if (data == null) {
         try (Reader in = new InputStreamReader(
               Objects.requireNonNull(LootRules.class.getResourceAsStream("/data/blockclover/loot/hage_loot.json"), "hage_loot.json"), StandardCharsets.UTF_8
            )) {
            data = parse(in);
         } catch (IOException var5) {
            throw new UncheckedIOException(var5);
         }
      }

      return data;
   }

   public static LootRules.Data parse(Reader in) {
      return (LootRules.Data)new Gson().fromJson(in, LootRules.Data.class);
   }

   public static int rarityOrder(LootRules.Data d, String id) {
      for (LootRules.Rarity r : d.rarities) {
         if (r.id.equals(id)) {
            return r.order;
         }
      }

      return -1;
   }

   @Nullable
   public static LootRules.Rarity findRarity(LootRules.Data d, String id) {
      for (LootRules.Rarity r : d.rarities) {
         if (r.id.equals(id)) {
            return r;
         }
      }

      return null;
   }

   @Nullable
   public static LootRules.Pool findPool(LootRules.Data d, String id) {
      for (LootRules.Pool p : d.pools) {
         if (p.id.equals(id)) {
            return p;
         }
      }

      return null;
   }

   public static List<LootRules.Base> allBases(LootRules.Data d) {
      List<LootRules.Base> all = new ArrayList<>(d.bases);
      all.addAll(d.keepsakes);
      all.addAll(d.road);
      return all;
   }

   @Nullable
   public static LootRules.Base findBase(LootRules.Data d, String id) {
      for (LootRules.Base b : d.bases) {
         if (b.id.equals(id)) {
            return b;
         }
      }

      for (LootRules.Base bx : d.keepsakes) {
         if (bx.id.equals(id)) {
            return bx;
         }
      }

      for (LootRules.Base bxx : d.road) {
         if (bxx.id.equals(id)) {
            return bxx;
         }
      }

      return null;
   }

   public static String group(LootRules.Data d, LootRules.Base b) {
      return b.group != null ? b.group : (d.road.contains(b) ? "road" : "");
   }

   @Nullable
   public static LootRules.Quest findQuest(LootRules.Data d, String id) {
      for (LootRules.Quest q : d.quests) {
         if (q.id.equals(id)) {
            return q;
         }
      }

      return null;
   }

   public static String elementOfBook(LootRules.Data d, String book) {
      for (LootRules.Element e : d.elements) {
         if (e.book.equals(book)) {
            return e.id;
         }
      }

      return "";
   }

   public static double effectValue(LootRules.Data d, LootRules.Effect effect, String rarity) {
      if (effect.pct != null) {
         return effect.pct;
      } else if (effect.flat != null) {
         return effect.flat;
      } else {
         double v = d.effectKinds.get(effect.kind).values.get(rarity);
         return Math.round(v * (effect.share != null ? effect.share : 1.0) * 2.0) / 2.0;
      }
   }

   public static List<LootRules.Row> value(LootRules.Data d, LootRules.Base base, String rarity) {
      List<LootRules.Row> out = new ArrayList<>();

      for (LootRules.Effect e : base.effects) {
         out.add(new LootRules.Row(e.row, e.element, effectValue(d, e, rarity)));
      }

      return out;
   }

   public static boolean canWear(LootRules.Data d, LootRules.Base base, LootRules.Wearer player) {
      if (base.race != null) {
         return player.race.equals(base.race);
      } else {
         return base.element != null ? player.elements.contains(base.element) : true;
      }
   }

   @Nullable
   public static String refusedKey(LootRules.Base base) {
      if (base.race != null) {
         return "blockclover.loot.refused.race." + base.race;
      } else {
         return base.element != null ? "blockclover.loot.refused.element." + base.element : null;
      }
   }

   public static LootRules.Weights rollWeights(LootRules.Data d, LootRules.Pool pool, LootRules.Counters pity, int rollIndex) {
      LootRules.PityRules p = d.pity;
      int rare = pool.weights.get("rare") > 0 ? Math.min(p.rareCap, pool.weights.get("rare") + pity.rare * p.rareStep) : 0;
      int uncommon = Math.min(10000 - rare, pool.weights.get("uncommon") + pity.uncommon * p.uncommonStep);
      int common = 10000 - rare - uncommon;
      boolean force = rollIndex == 0 && (pool.firstRollMin.equals("uncommon") || pity.uncommon >= p.uncommonGuaranteeAfter);
      if (force) {
         uncommon += common;
         common = 0;
      }

      return new LootRules.Weights(common, uncommon, rare);
   }

   public static String rollRarity(LootRules.Data d, LootRules.Pool pool, LootRules.Counters pity, int rollIndex, LootRules.Rng rng) {
      LootRules.Weights w = rollWeights(d, pool, pity, rollIndex);
      int r = rng.nextInt(10000);
      if (r < w.rare) {
         return "rare";
      } else {
         return r < w.rare + w.uncommon ? "uncommon" : "common";
      }
   }

   public static LootRules.Base pickBase(LootRules.Data d, LootRules.Pool pool, LootRules.Wearer player, LootRules.Rng rng, List<String> taken) {
      List<String> groups = d.groups;
      int total = 0;

      for (String g : groups) {
         total += pool.groupWeights.getOrDefault(g, 0);
      }

      int r = rng.nextInt(total);
      String group = groups.get(groups.size() - 1);

      for (String g : groups) {
         r -= pool.groupWeights.getOrDefault(g, 0);
         if (r < 0) {
            group = g;
            break;
         }
      }

      String chosen = group;
      List<LootRules.Base> inGroup = d.bases.stream().filter(b -> chosen.equals(b.group) && !taken.contains(b.id)).toList();
      if (!d.smartLoot.groups.contains(group)) {
         return inGroup.get(rng.nextInt(inGroup.size()));
      } else {
         List<LootRules.Base> own = inGroup.stream().filter(b -> canWear(d, b, player)).toList();
         List<LootRules.Base> others = inGroup.stream().filter(b -> !canWear(d, b, player)).toList();
         boolean smart = rng.next() < d.smartLoot.share;
         List<LootRules.Base> list = (!smart || own.isEmpty()) && !others.isEmpty() ? others : own;
         return list.get(rng.nextInt(list.size()));
      }
   }

   public static LootRules.Counters updatePity(LootRules.Data d, LootRules.Pool pool, LootRules.Counters pity, List<String> rarities) {
      int best = -1;

      for (String r : rarities) {
         best = Math.max(best, rarityOrder(d, r));
      }

      boolean rareCounts = pool.weights.get("rare") > 0;
      return new LootRules.Counters(
         best >= rarityOrder(d, "uncommon") ? 0 : pity.uncommon + 1, best >= rarityOrder(d, "rare") ? 0 : (rareCounts ? pity.rare + 1 : pity.rare)
      );
   }

   public static LootRules.Chest rollChest(LootRules.Data d, String poolId, LootRules.Wearer player, LootRules.Counters pity, LootRules.Rng rng) {
      LootRules.Pool pool = Objects.requireNonNull(findPool(d, poolId), poolId);
      String max = d.chapters.stream().filter(c -> c.id.equals(pool.chapter)).findFirst().orElseThrow().maxRarity;
      int ceiling = rarityOrder(d, max);
      List<LootRules.Rolled> pieces = new ArrayList<>();
      List<String> taken = new ArrayList<>();
      List<String> rarities = new ArrayList<>();

      for (int i = 0; i < pool.rolls; i++) {
         String rarity = rollRarity(d, pool, pity, i, rng);
         if (rarityOrder(d, rarity) > ceiling) {
            rarity = d.rarities.get(ceiling).id;
         }

         LootRules.Base base = pickBase(d, pool, player, rng, taken);
         taken.add(base.id);
         pieces.add(new LootRules.Rolled(base.id, rarity, canWear(d, base, player)));
         rarities.add(rarity);
      }

      return new LootRules.Chest(pieces, updatePity(d, pool, pity, rarities));
   }

   public static LootRules.Gear gearRows(LootRules.Data d, List<LootRules.Worn> worn, LootRules.Wearer player, boolean healthy, boolean afterKill) {
      Map<String, Double> sum = new LinkedHashMap<>();

      for (String row : SUM_ROWS) {
         sum.put(row, 0.0);
      }

      Map<String, Double> ward = new LinkedHashMap<>();
      Map<String, Double> focus = new LinkedHashMap<>();
      double restDelay = 10.0;

      for (LootRules.Worn w : worn) {
         LootRules.Base base = findBase(d, w.base);
         if (base != null && canWear(d, base, player)) {
            for (LootRules.Row e : value(d, base, w.rarity != null ? w.rarity : base.rarity)) {
               add(sum, ward, focus, e.row, e.element, e.pct);
            }

            if ("composure".equals(base.perk) && healthy) {
               add(sum, ward, focus, "meleeDamage", null, 8.0);
               add(sum, ward, focus, "activeRegen", null, 20.0);
            }

            if ("hunters_rush".equals(base.perk) && afterKill) {
               add(sum, ward, focus, "meleeDamage", null, 8.0);
               add(sum, ward, focus, "movementSpeed", null, 10.0);
            }

            if ("quick_rest".equals(base.perk)) {
               restDelay = 6.0;
            }
         }
      }

      if (player.elements.contains("anti_magic") && focus.getOrDefault("anti_magic", 0.0) != 0.0) {
         sum.merge("meleeDamage", focus.get("anti_magic"), Double::sum);
      }

      Map<String, Double> caps = d.rowCaps;
      Map<String, Double> rows = new LinkedHashMap<>();

      for (Entry<String, Double> e : sum.entrySet()) {
         rows.put(e.getKey(), e.getKey().equals("hexSeconds") ? e.getValue() : Math.min(caps.get(e.getKey()), e.getValue()));
      }

      Map<String, Double> outWard = new LinkedHashMap<>();

      for (Entry<String, Double> e : ward.entrySet()) {
         outWard.put(e.getKey(), Math.min(caps.get("ward"), e.getValue()));
      }

      Map<String, Double> outFocus = new LinkedHashMap<>();

      for (LootRules.Element el : d.elements) {
         if (!el.id.equals("anti_magic")) {
            double f = focus.getOrDefault(el.id, 0.0) + focus.getOrDefault("all", 0.0);
            if (f > 0.0) {
               outFocus.put(el.id, Math.min(caps.get("focus"), f));
            }
         }
      }

      return new LootRules.Gear(rows, outWard, outFocus, restDelay);
   }

   private static void add(Map<String, Double> sum, Map<String, Double> ward, Map<String, Double> focus, String row, @Nullable String element, double pct) {
      if (row.equals("ward")) {
         ward.merge(element, pct, Double::sum);
      } else if (row.equals("focus")) {
         focus.merge(element, pct, Double::sum);
      } else {
         sum.merge(row, pct, Double::sum);
      }
   }

   public static LootRules.Geared applyGear(
      LootRules.Data d, LootRules.Stats derived, List<LootRules.Worn> worn, LootRules.Wearer player, boolean healthy, boolean afterKill
   ) {
      return applyGear(derived, gearRows(d, worn, player, healthy, afterKill));
   }

   public static LootRules.Geared applyGear(LootRules.Stats derived, LootRules.Gear g) {
      LootRules.Stats s = new LootRules.Stats(
         derived.health * (1.0 + g.row("health") / 100.0),
         derived.mana * (1.0 + g.row("mana") / 100.0),
         derived.active * (1.0 + g.row("activeRegen") / 100.0),
         derived.resting * (1.0 + g.row("restingRegen") / 100.0),
         derived.meleeDamage + g.row("meleeDamage") / 100.0,
         Math.min(1.0, derived.knockbackResist + g.row("knockbackResist") / 100.0),
         derived.movementSpeed * (1.0 + g.row("movementSpeed") / 100.0),
         derived.cooldown * (1.0 - g.row("cooldownCut") / 100.0),
         derived.manaCost * (1.0 - g.row("manaCostCut") / 100.0)
      );
      Map<String, Double> ward = new LinkedHashMap<>();
      g.ward.forEach((k, v) -> ward.put(k, v / 100.0));
      Map<String, Double> focus = new LinkedHashMap<>();
      g.focus.forEach((k, v) -> focus.put(k, v / 100.0));
      return new LootRules.Geared(s, g.row("wardMelee") / 100.0, g.row("wardMagic") / 100.0, ward, focus, g.row("hexSeconds"), g.restDelay, g);
   }

   public static double damageTakenMult(LootRules.Data d, LootRules.Geared geared, boolean melee, @Nullable String element) {
      if (melee) {
         return 1.0 - geared.wardMelee;
      } else {
         double w = geared.wardMagic + (element != null ? geared.ward.getOrDefault(element, 0.0) : 0.0);
         return 1.0 - Math.min(d.rowCaps.get("magicTaken") / 100.0, w);
      }
   }

   public static double spellHitMult(LootRules.Geared geared, String element) {
      return 1.0 + geared.elementFocus.getOrDefault(element, 0.0);
   }

   public static LootRules.Wearer rollPlayer(LootRules.Data d, LootRules.Rng rng) {
      String race = walk(Objects.requireNonNull(d.simulation).races, rng.next());
      String element = walk(d.simulation.elements, rng.next());
      return new LootRules.Wearer(race, List.of(element));
   }

   private static String walk(List<LootRules.Odds> list, double r) {
      for (LootRules.Odds x : list) {
         r -= x.odds;
         if (r < 0.0) {
            return x.id;
         }
      }

      return list.get(list.size() - 1).id;
   }

   public static List<LootRules.Quest> route(LootRules.Data d, String kind) {
      return d.quests.stream().filter(q -> kind.equals("full") || q.main).toList();
   }

   public static LootRules.Run runPlayer(LootRules.Data d, LootRules.Wearer player, String routeKind, LootRules.Rng rng) {
      LootRules.Counters pity = LootRules.Counters.ZERO;
      int rare = 0;
      int uncommon = 0;
      int chests = 0;
      int streak = 0;
      int worstStreak = 0;
      int smartRolls = 0;
      int smartFits = 0;

      for (LootRules.Quest q : route(d, routeKind)) {
         LootRules.Chest res = rollChest(d, q.pool, player, pity, rng);
         pity = res.pity;
         chests++;
         boolean hit = false;

         for (LootRules.Rolled p : res.pieces) {
            if (p.rarity.equals("rare")) {
               rare++;
            }

            if (p.rarity.equals("uncommon")) {
               uncommon++;
            }

            if (!p.rarity.equals("common")) {
               hit = true;
            }

            if (d.smartLoot.groups.contains(group(d, Objects.requireNonNull(findBase(d, p.base))))) {
               smartRolls++;
               if (p.fits) {
                  smartFits++;
               }
            }
         }

         streak = hit ? 0 : streak + 1;
         worstStreak = Math.max(worstStreak, streak);
      }

      return new LootRules.Run(rare, uncommon, chests, worstStreak, smartRolls, smartFits, pity);
   }

   public static LootRules.Sim simulate(LootRules.Data d, String routeKind, int players, int seed) {
      LootRules.Rng rng = new LootRules.Rng(seed);
      int[] rareDist = new int[4];
      List<Integer> uncDist = new ArrayList<>();
      int anyRare = 0;
      int chests = 0;
      int uncommon = 0;
      int rare = 0;
      int worst = 0;
      int smartRolls = 0;
      int smartFits = 0;

      for (int i = 0; i < players; i++) {
         LootRules.Run run = runPlayer(d, rollPlayer(d, rng), routeKind, rng);
         if (run.rare > 0) {
            anyRare++;
         }

         rareDist[Math.min(3, run.rare)]++;

         while (uncDist.size() <= run.uncommon) {
            uncDist.add(0);
         }

         uncDist.set(run.uncommon, uncDist.get(run.uncommon) + 1);
         chests += run.chests;
         uncommon += run.uncommon;
         rare += run.rare;
         worst = Math.max(worst, run.worstStreak);
         smartRolls += run.smartRolls;
         smartFits += run.smartFits;
      }

      double n = players;
      return new LootRules.Sim(
         chests / n,
         anyRare / n,
         Arrays.stream(rareDist).mapToObj(x -> x / n).toList(),
         rare / n,
         uncommon / n,
         uncDist.stream().map(x -> x.intValue() / n).toList(),
         uncommon > 0 ? (double)chests / uncommon : Double.POSITIVE_INFINITY,
         (double)rare / chests,
         worst,
         smartRolls > 0 ? (double)smartFits / smartRolls : 0.0
      );
   }

   public record Base(
      String id,
      @Nullable String group,
      String slot,
      @Nullable String race,
      @Nullable String element,
      @Nullable String rarity,
      @Nullable Boolean bound,
      @Nullable String perk,
      @Nullable String quest,
      List<LootRules.Effect> effects
   ) {
      public boolean isBound() {
         return Boolean.TRUE.equals(this.bound);
      }
   }

   public record Chapter(String id, String maxRarity) {
   }

   public record Chest(List<LootRules.Rolled> pieces, LootRules.Counters pity) {
   }

   public record Counters(int uncommon, int rare) {
      public static final LootRules.Counters ZERO = new LootRules.Counters(0, 0);
   }

   public record Data(
      List<LootRules.Rarity> rarities,
      Map<String, LootRules.EffectKind> effectKinds,
      Map<String, Double> rowCaps,
      List<LootRules.Chapter> chapters,
      List<String> slots,
      List<LootRules.Element> elements,
      List<String> races,
      List<String> groups,
      List<LootRules.Base> bases,
      List<LootRules.Base> keepsakes,
      List<LootRules.Base> road,
      Map<String, String> roadTierMap,
      List<LootRules.Pool> pools,
      LootRules.SmartLoot smartLoot,
      LootRules.PityRules pity,
      List<LootRules.Quest> quests,
      @Nullable LootRules.Simulation simulation
   ) {
   }

   public record Effect(String row, @Nullable String element, @Nullable String kind, @Nullable Double share, @Nullable Double pct, @Nullable Double flat) {
   }

   public record EffectKind(Map<String, Double> values) {
   }

   public record Element(String id, String book) {
   }

   public record Gear(Map<String, Double> rows, Map<String, Double> ward, Map<String, Double> focus, double restDelay) {
      public double row(String name) {
         return this.rows.getOrDefault(name, 0.0);
      }
   }

   public record Geared(
      LootRules.Stats stats,
      double wardMelee,
      double wardMagic,
      Map<String, Double> ward,
      Map<String, Double> elementFocus,
      double hexSeconds,
      double restDelay,
      LootRules.Gear gear
   ) {
   }

   public record Odds(String id, double odds) {
   }

   public record PityRules(int uncommonStep, int uncommonGuaranteeAfter, int rareStep, int rareCap) {
   }

   public record Pool(String id, String chapter, int rolls, String firstRollMin, Map<String, Integer> weights, Map<String, Integer> groupWeights) {
   }

   public record Quest(String id, String pool, boolean main, @Nullable String keepsake) {
   }

   public record Rarity(String id, int order, @Nullable Map<String, String> tones) {
      public int tone(String key) {
         String hex = this.tones == null ? null : this.tones.get(key);
         return hex == null ? 0 : Integer.parseInt(hex.substring(1), 16);
      }
   }

   public static final class Rng {
      private int s;

      public Rng(int seed) {
         this.s = seed;
      }

      public double next() {
         this.s += 1831565813;
         int t = this.s;
         t = (t ^ t >>> 15) * (t | 1);
         t ^= t + (t ^ t >>> 7) * (t | 61);
         return ((t ^ t >>> 14) & 4294967295L) / 4.2949673E9F;
      }

      public int nextInt(int n) {
         return (int)Math.floor(this.next() * n);
      }
   }

   public record Rolled(String base, String rarity, boolean fits) {
   }

   public record Row(String row, @Nullable String element, double pct) {
   }

   public record Run(int rare, int uncommon, int chests, int worstStreak, int smartRolls, int smartFits, LootRules.Counters pity) {
   }

   public record Sim(
      double chestsPerPlayer,
      double anyRare,
      List<Double> rareDist,
      double meanRare,
      double meanUncommon,
      List<Double> uncommonDist,
      double chestsPerUncommon,
      double rarePerChest,
      int worstUncommonDrought,
      double smartShare
   ) {
   }

   public record Simulation(List<LootRules.Odds> races, List<LootRules.Odds> elements) {
   }

   public record SmartLoot(double share, List<String> groups) {
   }

   public record Stats(
      double health,
      double mana,
      double active,
      double resting,
      double meleeDamage,
      double knockbackResist,
      double movementSpeed,
      double cooldown,
      double manaCost
   ) {
   }

   public record Wearer(String race, List<String> elements) {
   }

   public record Weights(int common, int uncommon, int rare) {
   }

   public record Worn(String base, @Nullable String rarity) {
   }
}
