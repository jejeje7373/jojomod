package com.blockclover.client.ui.raceroll;

import com.blockclover.stats.Stat;
import com.blockclover.stats.StatRules;
import com.blockclover.stats.StatsTable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Function;
import java.util.function.ToDoubleFunction;
import org.jspecify.annotations.Nullable;

public final class RaceRollScreenRules {
   public static final List<RaceRollScreenRules.Metric> METRICS = metrics();
   public static final double SPIN_SPEED = 2.4;
   public static final double SPIN_UP = 0.35;
   public static final double SPIN_DOWN = 3.0;
   public static final double SPIN_SETTLE_EARLY = 0.15;
   public static final double SPIN_ROLLER_IN = 0.3;
   public static final double SPIN_HOLD = 1.3;
   public static final double SPIN_HAND_BACK = 0.5;
   public static final double SPIN_BURST = 1.0;
   public static final double SPIN_DREAD = 1.3;

   private RaceRollScreenRules() {
   }

   public static List<StatsTable.Race> ordered(StatsTable data) {
      return sorted(data.races(), StatsTable.Race::odds);
   }

   public static List<StatsTable.RaceClass> orderedClasses(StatsTable.Race race) {
      return sorted(race.classes(), StatsTable.RaceClass::odds);
   }

   private static <T> List<T> sorted(List<T> list, ToDoubleFunction<T> odds) {
      List<T> out = new ArrayList<>(list);
      out.sort(Comparator.comparingDouble(odds).reversed());
      return out;
   }

   public static <T> List<RaceRollScreenRules.Arc> arcs(List<T> shown, Function<T, String> id, ToDoubleFunction<T> odds) {
      double from = odds.applyAsDouble(shown.get(shown.size() - 1)) / 2.0;
      List<RaceRollScreenRules.Arc> out = new ArrayList<>();

      for (T item : shown) {
         RaceRollScreenRules.Arc a = new RaceRollScreenRules.Arc(id.apply(item), from, from + odds.applyAsDouble(item));
         from = a.to();
         out.add(a);
      }

      return out;
   }

   public static List<RaceRollScreenRules.Arc> arcs(StatsTable data) {
      return arcs(ordered(data), StatsTable.Race::id, StatsTable.Race::odds);
   }

   public static List<RaceRollScreenRules.Arc> classArcs(StatsTable.Race race) {
      return arcs(orderedClasses(race), StatsTable.RaceClass::id, StatsTable.RaceClass::odds);
   }

   public static int arcIndex(List<RaceRollScreenRules.Arc> arcs, double turn) {
      double a = (turn % 1.0 + 1.0) % 1.0;

      for (int k = 0; k < arcs.size(); k++) {
         if (a >= arcs.get(k).from() && a < arcs.get(k).to()) {
            return k;
         }
      }

      return arcs.size() - 1;
   }

   public static long oneIn(double p) {
      return Math.round(1.0 / p);
   }

   private static RaceRollScreenRules.Getter bonus(ToDoubleFunction<StatsTable.RaceBonus> key) {
      return (data, r, level) -> key.applyAsDouble(r.bonus()) * StatRules.bonusScale(data, level);
   }

   private static List<RaceRollScreenRules.Metric> metrics() {
      List<RaceRollScreenRules.Metric> m = new ArrayList<>(
         List.of(
            new RaceRollScreenRules.Metric("health", null, "pct", 1, 0.3, (data, r, level) -> StatRules.raceHealth(r, level)),
            new RaceRollScreenRules.Metric("mana", null, "pct", 1, 0.3, (data, r, level) -> StatRules.raceMana(r, level)),
            new RaceRollScreenRules.Metric("regen", null, "pct", 1, 0.3, (data, r, level) -> r.regen()),
            new RaceRollScreenRules.Metric("melee", null, "add", 1, 0.3, bonus(StatsTable.RaceBonus::meleeDamage)),
            new RaceRollScreenRules.Metric("spell", null, "add", 1, 0.3, bonus(StatsTable.RaceBonus::spellDamage)),
            new RaceRollScreenRules.Metric("knock", null, "add", 1, 0.3, bonus(StatsTable.RaceBonus::knockbackResist)),
            new RaceRollScreenRules.Metric("cost", null, "add", -1, 0.3, bonus(StatsTable.RaceBonus::manaCost)),
            new RaceRollScreenRules.Metric("cooldown", null, "add", -1, 0.3, bonus(StatsTable.RaceBonus::cooldown))
         )
      );

      for (Stat s : Stat.values()) {
         m.add(new RaceRollScreenRules.Metric("pts." + s.id(), s, "pts", 1, 16.0, (data, r, level) -> r.tilt().get(s)));
      }

      for (Stat s : Stat.values()) {
         m.add(new RaceRollScreenRules.Metric("cap." + s.id(), s, "cap", 1, 20.0, (data, r, level) -> StatRules.capOf(data, r, s)));
      }

      return List.copyOf(m);
   }

   public static RaceRollScreenRules.Comparison compare(StatsTable data, String raceId) {
      int level = data.maxLevel();
      StatsTable.Race r = StatRules.findRace(data, raceId);
      StatsTable.Race base = data.races().get(0);
      List<RaceRollScreenRules.Row> strengths = new ArrayList<>();
      List<RaceRollScreenRules.Row> weaknesses = new ArrayList<>();

      for (RaceRollScreenRules.Metric m : METRICS) {
         double value = m.get().at(data, r, level);
         double b = m.get().at(data, base, level);
         double delta = m.kind().equals("pct") ? value / b - 1.0 : value - b;
         if (!(Math.abs(delta) < 1.0E-9)) {
            RaceRollScreenRules.Row row = new RaceRollScreenRules.Row(m.id(), m.stat(), m.kind(), value, delta, Math.min(1.0, Math.abs(delta) / m.full()));
            (delta * m.better() > 0.0 ? strengths : weaknesses).add(row);
         }
      }

      return new RaceRollScreenRules.Comparison(strengths, weaknesses);
   }

   public static double rollerAlpha(@Nullable RaceRollScreenRules.Plan plan, double t) {
      double up = ease(t / 0.3);
      return plan != null ? Math.min(up, 1.0 - ease((t - plan.settle() - 1.3) / 0.5)) : up;
   }

   public static RaceRollScreenRules.Plan planSpin(double from, double target, double answerAt) {
      double w = 2.4;
      double tc = Math.max(answerAt, 0.35);
      double aC = from + w * 0.35 / 2.0 + w * (tc - 0.35);
      double D = ((target - aC) % 1.0 + 1.0) % 1.0;
      D += Math.max(1L, Math.round(w * 3.0 / 3.0 - D));
      double Td = 3.0 * D / w;
      return new RaceRollScreenRules.Plan(from, tc, aC, D, Td, tc + Td - 0.15);
   }

   public static double spinAngle(RaceRollScreenRules.Plan plan, double t) {
      double w = 2.4;
      double up = 0.35;
      if (t <= 0.0) {
         return plan.from();
      } else if (t < up) {
         double x = t / up;
         return plan.from() + w * up * (x * x * x - x * x * x * x / 2.0);
      } else if (t < plan.tc()) {
         return plan.from() + w * up / 2.0 + w * (t - up);
      } else {
         double u = Math.min(1.0, (t - plan.tc()) / plan.Td());
         return plan.aC() + plan.D() * (1.0 - StrictMath.pow(1.0 - u, 3.0));
      }
   }

   public static double cruiseAngle(double from, double t) {
      return spinAngle(new RaceRollScreenRules.Plan(from, Double.POSITIVE_INFINITY, 0.0, 0.0, 0.0, 0.0), t);
   }

   public static double ease(double x) {
      double v = x < 0.0 ? 0.0 : (x > 1.0 ? 1.0 : x);
      return v * v * (3.0 - 2.0 * v);
   }

   public static double easeOut(double x) {
      double v = x < 0.0 ? 0.0 : (x > 1.0 ? 1.0 : x);
      return 1.0 - StrictMath.pow(1.0 - v, 3.0);
   }

   public record Arc(String id, double from, double to) {
   }

   public record Comparison(List<RaceRollScreenRules.Row> strengths, List<RaceRollScreenRules.Row> weaknesses) {
   }

   @FunctionalInterface
   public interface Getter {
      double at(StatsTable var1, StatsTable.Race var2, int var3);
   }

   public record Metric(String id, @Nullable Stat stat, String kind, int better, double full, RaceRollScreenRules.Getter get) {
   }

   public record Plan(double from, double tc, double aC, double D, double Td, double settle) {
   }

   public record Row(String id, @Nullable Stat stat, String kind, double value, double delta, double mag) {
   }
}
