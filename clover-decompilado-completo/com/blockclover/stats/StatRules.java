package com.blockclover.stats;

import java.util.List;
import java.util.function.ToDoubleFunction;

public final class StatRules {
   public static final String ANTI_MAGIC_BOOK = "asta";

   private StatRules() {
   }

   public static boolean antiMagic(String equippedBook) {
      return "asta".equals(equippedBook);
   }

   public static int stageOf(StatsTable data, int level) {
      return 9 - Math.floorDiv(clampLevel(data, level) - 1, data.levelsPerStage());
   }

   public static int clampLevel(StatsTable data, int level) {
      return Math.max(1, Math.min(data.maxLevel(), level));
   }

   public static StatsTable.Race findRace(StatsTable data, String id) {
      for (StatsTable.Race race : data.races()) {
         if (race.id().equals(id)) {
            return race;
         }
      }

      return data.races().get(0);
   }

   public static StatsTable.RaceClass findClass(StatsTable.Race race, String id) {
      for (StatsTable.RaceClass cls : race.classes()) {
         if (cls.id().equals(id)) {
            return cls;
         }
      }

      return race.classes().get(0);
   }

   public static StatsTable.Rarity findRarity(StatsTable data, StatsTable.Race race) {
      for (StatsTable.Rarity rarity : data.rarities()) {
         if (rarity.id().equals(race.rarity())) {
            return rarity;
         }
      }

      return data.rarities().get(0);
   }

   public static double rollOdds(StatsTable data, String raceId, String clsId) {
      StatsTable.Race race = findRace(data, raceId);
      return race.odds() * findClass(race, clsId).odds();
   }

   public static int capOf(StatsTable data, StatsTable.Race race, Stat stat) {
      return race.caps().getOrDefault(stat, data.trainedCap());
   }

   public static double bonusScale(StatsTable data, int level) {
      double g = data.bonusGrowthAtLevel1();
      return g + (1.0 - g) * (clampLevel(data, level) - 1) / (data.maxLevel() - 1);
   }

   public static StatsTable.Grimoire findGrimoire(StatsTable data, String id) {
      for (StatsTable.Grimoire grimoire : data.grimoires()) {
         if (grimoire.id().equals(id)) {
            return grimoire;
         }
      }

      return data.grimoires().get(0);
   }

   public static int pointsAvailable(StatsTable data, int level, StatsTable.RaceClass cls) {
      int lv = clampLevel(data, level);
      int bonus = 0;

      for (int at : cls.bonusPointLevels()) {
         if (at <= lv) {
            bonus++;
         }
      }

      return (lv - 1) * data.pointsPerLevel() + bonus;
   }

   public static double effective(StatsTable data, int total) {
      double left = Math.max(0, total);
      double from = 0.0;
      double eff = 0.0;

      for (StatsTable.SoftCap band : data.softCaps()) {
         double span = Math.min(left, band.upTo() - from);
         if (span <= 0.0) {
            break;
         }

         eff += span * band.weight();
         left -= span;
         from = band.upTo();
      }

      return eff;
   }

   public static double raceHealth(StatsTable.Race race, int level) {
      return race.healthBase() + race.healthPerLevel() * (level - 1);
   }

   public static double raceMana(StatsTable.Race race, int level) {
      return race.manaBase() + race.manaPerLevel() * (level - 1);
   }

   public static StatRules.Derived derive(StatsTable data, int inputLevel, String raceId, String clsId, String grimoireId, StatPoints trained) {
      int level = clampLevel(data, inputLevel);
      StatsTable.Race race = findRace(data, raceId);
      StatsTable.RaceClass cls = findClass(race, clsId);
      StatsTable.Grimoire grimoire = findGrimoire(data, grimoireId);
      StatsTable.PerEffective per = data.perEffective();
      double scale = bonusScale(data, level);
      int[] total = new int[3];
      double[] eff = new double[3];

      for (Stat s : Stat.values()) {
         int points = Math.max(0, Math.min(capOf(data, race, s), trained.get(s)));
         total[s.ordinal()] = points + race.tilt().get(s) + grimoire.tilt().get(s);
         eff[s.ordinal()] = effective(data, total[s.ordinal()]);
      }

      double effBody = eff[Stat.BODY.ordinal()];
      double effPower = eff[Stat.POWER.ordinal()];
      double effControl = eff[Stat.CONTROL.ordinal()];
      double health = (raceHealth(race, level) * cls.healthMult() + effBody * per.bodyHealth()) * grimoire.healthMult();
      double mana = (raceMana(race, level) * cls.manaMult() + effPower * per.powerMana()) * grimoire.manaMult();
      double regenMult = race.regen() * (1.0 + effControl * per.controlRegen());
      return new StatRules.Derived(
         level,
         stageOf(data, level),
         race.id(),
         cls.id(),
         grimoire.id(),
         pointsAvailable(data, level, cls),
         new StatPoints(total[0], total[1], total[2]),
         effBody,
         effPower,
         effControl,
         health,
         mana,
         mana * data.regen().active() * regenMult,
         mana * data.regen().resting() * regenMult,
         regenMult,
         1.0 + race.bonus().spellDamage() * scale + effPower * per.powerSpellDamage(),
         1.0 + race.bonus().meleeDamage() * scale + effBody * per.bodyMeleeDamage(),
         race.bonus().knockbackResist() * scale + effBody * per.bodyKnockbackResist(),
         1.0 + race.bonus().manaCost() * scale + effControl * per.controlManaCost(),
         1.0 + race.bonus().cooldown() * scale + effControl * per.controlCooldown()
      );
   }

   public static StatRules.Derived derive(StatsTable data, PlayerStats stats) {
      return derive(data, stats.level(), stats.race(), stats.cls(), stats.grimoire(), stats.trained());
   }

   public static StatRules.Roll roll(StatsTable data, double raceRoll, double classRoll) {
      String race = rollRace(data, raceRoll);
      return new StatRules.Roll(race, rollClass(data, race, classRoll));
   }

   private static <T> T walk(List<T> list, ToDoubleFunction<T> odds, double r) {
      for (T x : list) {
         r -= odds.applyAsDouble(x);
         if (r < 0.0) {
            return x;
         }
      }

      return list.get(list.size() - 1);
   }

   public static String rollRace(StatsTable data, double raceRoll) {
      return walk(data.races(), StatsTable.Race::odds, raceRoll).id();
   }

   public static String rollClass(StatsTable data, String raceId, double classRoll) {
      return walk(findRace(data, raceId).classes(), StatsTable.RaceClass::odds, classRoll).id();
   }

   public record Derived(
      int level,
      int stage,
      String race,
      String cls,
      String grimoire,
      int pointsAvailable,
      StatPoints total,
      double effBody,
      double effPower,
      double effControl,
      double health,
      double mana,
      double regenActive,
      double regenResting,
      double regenMult,
      double spellDamage,
      double meleeDamage,
      double knockbackResist,
      double manaCost,
      double cooldown
   ) {
      public double eff(Stat stat) {
         return switch (stat) {
            case BODY -> this.effBody;
            case POWER -> this.effPower;
            case CONTROL -> this.effControl;
         };
      }
   }

   public record Roll(String race, String cls) {
   }
}
