package com.blockclover.stats;

import com.blockclover.BlockClover;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;

public record StatsTable(
   int version,
   int maxLevel,
   int levelsPerStage,
   int pointsPerLevel,
   int trainedCap,
   List<StatsTable.SoftCap> softCaps,
   StatsTable.PerEffective perEffective,
   StatsTable.Regen regen,
   StatsTable.HealthRecovery healthRecovery,
   StatsTable.Exhaustion exhaustion,
   StatsTable.SurpassLimits surpassLimits,
   double bonusGrowthAtLevel1,
   List<StatsTable.Rarity> rarities,
   List<StatsTable.Race> races,
   List<StatsTable.Grimoire> grimoires,
   StatsTable.Xp xp
) {
   public static final String RESOURCE = "/blockclover/stats_table.json";
   private static StatsTable loaded;

   public static synchronized StatsTable get() {
      if (loaded == null) {
         try (InputStream in = StatsTable.class.getResourceAsStream("/blockclover/stats_table.json")) {
            if (in == null) {
               throw new IllegalStateException("Missing /blockclover/stats_table.json: run node tools/labs/stats/export.mjs");
            }

            loaded = parse(JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject());
         } catch (IOException var5) {
            throw new IllegalStateException("Cannot read /blockclover/stats_table.json", var5);
         }

         BlockClover.LOGGER.info("Stats table v{}: {} races, level cap {}", new Object[]{loaded.version, loaded.races.size(), loaded.maxLevel});
      }

      return loaded;
   }

   public static StatsTable parse(JsonObject root) {
      List<String> statIds = new ArrayList<>();

      for (JsonElement stat : root.getAsJsonArray("stats")) {
         statIds.add(stat.getAsJsonObject().get("id").getAsString());
      }

      List<String> expected = new ArrayList<>();

      for (Stat stat : Stat.values()) {
         expected.add(stat.id());
      }

      if (!statIds.equals(expected)) {
         throw new IllegalStateException("Stats table lists stats " + statIds + ", the game knows " + expected);
      } else {
         List<StatsTable.SoftCap> softCaps = new ArrayList<>();

         for (JsonElement band : root.getAsJsonArray("softCaps")) {
            JsonObject b = band.getAsJsonObject();
            softCaps.add(new StatsTable.SoftCap(num(b, "upTo"), num(b, "weight")));
         }

         JsonObject per = root.getAsJsonObject("perEffective");
         JsonObject body = per.getAsJsonObject("body");
         JsonObject power = per.getAsJsonObject("power");
         JsonObject control = per.getAsJsonObject("control");
         StatsTable.PerEffective perEffective = new StatsTable.PerEffective(
            num(body, "health"),
            num(body, "meleeDamage"),
            num(body, "knockbackResist"),
            num(power, "mana"),
            num(power, "spellDamage"),
            num(control, "manaCost"),
            num(control, "cooldown"),
            num(control, "regen")
         );
         JsonObject regen = root.getAsJsonObject("regen");
         JsonObject healthRecovery = root.getAsJsonObject("healthRecovery");
         JsonObject exhaustion = root.getAsJsonObject("manaRules").getAsJsonObject("exhaustion");
         JsonObject surpass = root.getAsJsonObject("surpassLimits");
         List<StatsTable.Rarity> rarities = new ArrayList<>();

         for (JsonElement r : root.getAsJsonArray("rarities")) {
            JsonObject o = r.getAsJsonObject();
            rarities.add(new StatsTable.Rarity(o.get("id").getAsString(), num(o, "budgetMult")));
         }

         List<StatsTable.Race> races = new ArrayList<>();

         for (JsonElement r : root.getAsJsonArray("races")) {
            races.add(race(r.getAsJsonObject()));
         }

         List<StatsTable.Grimoire> grimoires = new ArrayList<>();

         for (JsonElement g : root.getAsJsonArray("grimoires")) {
            JsonObject o = g.getAsJsonObject();
            grimoires.add(new StatsTable.Grimoire(o.get("id").getAsString(), num(o, "healthMult"), num(o, "manaMult"), points(o.getAsJsonObject("tilt"))));
         }

         return new StatsTable(
            root.get("version").getAsInt(),
            root.get("maxLevel").getAsInt(),
            root.get("levelsPerStage").getAsInt(),
            root.get("pointsPerLevel").getAsInt(),
            root.get("trainedCap").getAsInt(),
            List.copyOf(softCaps),
            perEffective,
            new StatsTable.Regen(
               num(regen, "active"),
               num(regen, "resting"),
               num(regen, "restStillSeconds"),
               num(regen, "restCombatSeconds"),
               regen.get("sleepRefills").getAsBoolean()
            ),
            healthRecovery(healthRecovery),
            new StatsTable.Exhaustion(num(exhaustion, "lockoutSeconds"), num(exhaustion, "slow")),
            new StatsTable.SurpassLimits(
               num(surpass, "healthBelow"),
               surpass.get("enemyLevelAtLeast").getAsInt(),
               num(surpass, "bonusXp"),
               num(surpass, "cooldownSeconds"),
               surpass.get("lostToEnemyOnly").getAsBoolean()
            ),
            root.has("bonusGrowth") ? num(root.getAsJsonObject("bonusGrowth"), "atLevel1") : 1.0,
            List.copyOf(rarities),
            List.copyOf(races),
            List.copyOf(grimoires),
            xp(root.getAsJsonObject("xp"))
         );
      }
   }

   private static StatsTable.HealthRecovery healthRecovery(JsonObject o) {
      List<StatsTable.FoodBand> bands = new ArrayList<>();

      for (JsonElement element : o.getAsJsonArray("food")) {
         JsonObject band = element.getAsJsonObject();
         bands.add(new StatsTable.FoodBand(band.get("min").getAsInt(), num(band, "mult")));
      }

      bands.sort(Comparator.comparingInt(StatsTable.FoodBand::min).reversed());
      return new StatsTable.HealthRecovery(
         o.get("npcDelayTicks").getAsInt(),
         o.get("playerDelayTicks").getAsInt(),
         o.get("intervalTicks").getAsInt(),
         num(o, "outOfCombatPerSecond"),
         num(o, "inCombatPerSecond"),
         o.get("combatQuietTicks").getAsInt(),
         bands,
         num(o, "exhaustionPerPercent")
      );
   }

   private static StatsTable.Race race(JsonObject o) {
      JsonObject health = o.getAsJsonObject("health");
      JsonObject mana = o.getAsJsonObject("mana");
      Map<Stat, Integer> caps = new EnumMap<>(Stat.class);
      if (o.has("caps")) {
         for (Entry<String, JsonElement> cap : o.getAsJsonObject("caps").entrySet()) {
            Stat stat = Stat.byId(cap.getKey());
            if (stat == null) {
               throw new IllegalStateException("Race " + o.get("id") + " caps an unknown stat " + cap.getKey());
            }

            caps.put(stat, cap.getValue().getAsInt());
         }
      }

      JsonObject b = o.has("bonus") ? o.getAsJsonObject("bonus") : new JsonObject();
      StatsTable.RaceBonus bonus = new StatsTable.RaceBonus(
         numOr(b, "meleeDamage", 0.0), numOr(b, "spellDamage", 0.0), numOr(b, "knockbackResist", 0.0), numOr(b, "manaCost", 0.0), numOr(b, "cooldown", 0.0)
      );
      List<StatsTable.RaceClass> classes = new ArrayList<>();

      for (JsonElement c : o.getAsJsonArray("classes")) {
         JsonObject co = c.getAsJsonObject();
         List<Integer> bonusLevels = new ArrayList<>();

         for (JsonElement at : co.getAsJsonArray("bonusPointLevels")) {
            bonusLevels.add(at.getAsInt());
         }

         classes.add(
            new StatsTable.RaceClass(co.get("id").getAsString(), num(co, "odds"), num(co, "manaMult"), num(co, "healthMult"), List.copyOf(bonusLevels))
         );
      }

      return new StatsTable.Race(
         o.get("id").getAsString(),
         o.get("rarity").getAsString(),
         num(o, "odds"),
         num(health, "base"),
         num(health, "perLevel"),
         num(mana, "base"),
         num(mana, "perLevel"),
         num(o, "regen"),
         points(o.getAsJsonObject("tilt")),
         Map.copyOf(caps),
         bonus,
         o.has("ranked") && o.get("ranked").getAsBoolean(),
         List.copyOf(classes)
      );
   }

   private static StatsTable.Xp xp(JsonObject o) {
      JsonObject per = o.getAsJsonObject("enemiesPerLevel");
      JsonObject enemy = o.getAsJsonObject("enemy");
      List<StatsTable.Kind> kinds = new ArrayList<>();

      for (JsonElement k : o.getAsJsonArray("kinds")) {
         JsonObject ko = k.getAsJsonObject();
         kinds.add(new StatsTable.Kind(ko.get("id").getAsString(), num(ko, "mult")));
      }

      JsonObject gap = o.getAsJsonObject("levelGap");
      JsonObject party = o.getAsJsonObject("party");
      JsonObject gates = o.getAsJsonObject("stageGates");
      List<Integer> gateLevels = new ArrayList<>();

      for (JsonElement level : gates.getAsJsonArray("levels")) {
         gateLevels.add(level.getAsInt());
      }

      JsonObject missions = o.getAsJsonObject("missions");
      JsonObject af = o.getAsJsonObject("antiFarm");
      JsonObject area = af.getAsJsonObject("area");
      return new StatsTable.Xp(
         num(per, "base"),
         num(per, "perLevel"),
         num(o, "roundTo"),
         num(enemy, "base"),
         num(enemy, "perLevel"),
         List.copyOf(kinds),
         new StatsTable.LevelGap(
            gap.get("safeBase").getAsInt(),
            gap.get("safePerLevels").getAsInt(),
            num(gap, "fadeLevels"),
            num(gap, "aboveBonusPerLevel"),
            gap.get("aboveMaxLevels").getAsInt()
         ),
         new StatsTable.Party(num(party, "range"), num(party, "share")),
         List.copyOf(gateLevels),
         gates.get("holdXp").getAsBoolean(),
         new StatsTable.Missions(
            num(missions, "storyEnemies"), num(missions, "repeatEnemies"), missions.get("repeatFullPerDay").getAsInt(), num(missions, "repeatAfterMult")
         ),
         num(o.getAsJsonObject("training"), "dailyEnemies"),
         new StatsTable.AntiFarm(
            af.get("noXpFromDamageTaken").getAsBoolean(),
            num(af, "minDamageShare"),
            strings(af.getAsJsonArray("noXpSpawns")),
            strings(af.getAsJsonArray("noXpDeaths")),
            new StatsTable.Area(area.get("chunks").getAsInt(), num(area, "windowSeconds"), area.get("fullKills").getAsInt(), num(area, "afterMult")),
            num(af.getAsJsonObject("idle"), "seconds"),
            af.getAsJsonObject("inPlace").get("kills").getAsInt(),
            num(af.getAsJsonObject("inPlace"), "moveBlocks"),
            num(af, "serverRate")
         ),
         sources(o.getAsJsonArray("sources"))
      );
   }

   private static List<StatsTable.Source> sources(JsonArray array) {
      List<StatsTable.Source> out = new ArrayList<>();

      for (JsonElement e : array) {
         JsonObject so = e.getAsJsonObject();
         out.add(new StatsTable.Source(so.get("id").getAsString(), num(so, "share")));
      }

      return List.copyOf(out);
   }

   private static StatPoints points(JsonObject o) {
      return new StatPoints((int)numOr(o, "body", 0.0), (int)numOr(o, "power", 0.0), (int)numOr(o, "control", 0.0));
   }

   private static List<String> strings(JsonArray array) {
      List<String> out = new ArrayList<>();

      for (JsonElement e : array) {
         out.add(e.getAsString());
      }

      return List.copyOf(out);
   }

   private static double num(JsonObject o, String key) {
      JsonElement value = o.get(key);
      if (value == null) {
         throw new IllegalStateException("Stats table: missing number '" + key + "' in " + o);
      } else {
         return value.getAsDouble();
      }
   }

   private static double numOr(JsonObject o, String key, double fallback) {
      JsonElement value = o.get(key);
      return value == null ? fallback : value.getAsDouble();
   }

   public record AntiFarm(
      boolean noXpFromDamageTaken,
      double minDamageShare,
      List<String> noXpSpawns,
      List<String> noXpDeaths,
      StatsTable.Area area,
      double idleSeconds,
      int inPlaceKills,
      double inPlaceMoveBlocks,
      double serverRate
   ) {
   }

   public record Area(int chunks, double windowSeconds, int fullKills, double afterMult) {
   }

   public record Exhaustion(double lockoutSeconds, double slow) {
   }

   public record FoodBand(int min, double mult) {
      public FoodBand(int min, double mult) {
         if (min >= 0 && mult > 0.0 && mult <= 1.0) {
            this.min = min;
            this.mult = mult;
         } else {
            throw new IllegalArgumentException("Invalid health recovery food band");
         }
      }
   }

   public record Grimoire(String id, double healthMult, double manaMult, StatPoints tilt) {
   }

   public record HealthRecovery(
      int npcDelayTicks,
      int playerDelayTicks,
      int intervalTicks,
      double outOfCombatPerSecond,
      double inCombatPerSecond,
      int combatQuietTicks,
      List<StatsTable.FoodBand> food,
      double exhaustionPerPercent
   ) {
      public HealthRecovery(
         int npcDelayTicks,
         int playerDelayTicks,
         int intervalTicks,
         double outOfCombatPerSecond,
         double inCombatPerSecond,
         int combatQuietTicks,
         List<StatsTable.FoodBand> food,
         double exhaustionPerPercent
      ) {
         if (npcDelayTicks >= 1
            && playerDelayTicks >= 1
            && intervalTicks >= 1
            && combatQuietTicks >= 1
            && outOfCombatPerSecond > 0.0
            && outOfCombatPerSecond <= 1.0
            && inCombatPerSecond >= 0.0
            && inCombatPerSecond <= outOfCombatPerSecond
            && exhaustionPerPercent >= 0.0
            && food != null
            && !food.isEmpty()) {
            food = List.copyOf(food);
            this.npcDelayTicks = npcDelayTicks;
            this.playerDelayTicks = playerDelayTicks;
            this.intervalTicks = intervalTicks;
            this.outOfCombatPerSecond = outOfCombatPerSecond;
            this.inCombatPerSecond = inCombatPerSecond;
            this.combatQuietTicks = combatQuietTicks;
            this.food = food;
            this.exhaustionPerPercent = exhaustionPerPercent;
         } else {
            throw new IllegalArgumentException("Invalid health recovery settings");
         }
      }
   }

   public record Kind(String id, double mult) {
   }

   public record LevelGap(int safeBase, int safePerLevels, double fadeLevels, double aboveBonusPerLevel, int aboveMaxLevels) {
   }

   public record Missions(double storyEnemies, double repeatEnemies, int repeatFullPerDay, double repeatAfterMult) {
   }

   public record Party(double range, double share) {
   }

   public record PerEffective(
      double bodyHealth,
      double bodyMeleeDamage,
      double bodyKnockbackResist,
      double powerMana,
      double powerSpellDamage,
      double controlManaCost,
      double controlCooldown,
      double controlRegen
   ) {
   }

   public record Race(
      String id,
      String rarity,
      double odds,
      double healthBase,
      double healthPerLevel,
      double manaBase,
      double manaPerLevel,
      double regen,
      StatPoints tilt,
      Map<Stat, Integer> caps,
      StatsTable.RaceBonus bonus,
      boolean ranked,
      List<StatsTable.RaceClass> classes
   ) {
   }

   public record RaceBonus(double meleeDamage, double spellDamage, double knockbackResist, double manaCost, double cooldown) {
   }

   public record RaceClass(String id, double odds, double manaMult, double healthMult, List<Integer> bonusPointLevels) {
   }

   public record Rarity(String id, double budgetMult) {
   }

   public record Regen(double active, double resting, double restStillSeconds, double restCombatSeconds, boolean sleepRefills) {
   }

   public record SoftCap(double upTo, double weight) {
   }

   public record Source(String id, double share) {
   }

   public record SurpassLimits(double healthBelow, int enemyLevelAtLeast, double bonusXp, double cooldownSeconds, boolean lostToEnemyOnly) {
   }

   public record Xp(
      double enemiesPerLevelBase,
      double enemiesPerLevelPerLevel,
      double roundTo,
      double enemyBase,
      double enemyPerLevel,
      List<StatsTable.Kind> kinds,
      StatsTable.LevelGap levelGap,
      StatsTable.Party party,
      List<Integer> stageGateLevels,
      boolean holdXp,
      StatsTable.Missions missions,
      double trainingDailyEnemies,
      StatsTable.AntiFarm antiFarm,
      List<StatsTable.Source> sources
   ) {
   }
}
