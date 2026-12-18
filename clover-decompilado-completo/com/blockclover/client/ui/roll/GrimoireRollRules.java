package com.blockclover.client.ui.roll;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.jspecify.annotations.Nullable;

public final class GrimoireRollRules {
   public static final double FADE_IN = 0.25;
   public static final double SUMMON_DUR = 1.15;
   public static final double ORBIT_CRUISE = 0.45;
   public static final double ORBIT_DECEL = 2.0;
   public static final double CONVERGE_DUR = 1.08;
   public static final double TWIST_DUR_4 = 1.55;
   public static final double TWIST_DUR_5 = 1.75;
   public static final double REVEAL_HOLD = 1.05;
   public static final double DECISION_IN = 0.35;
   public static final double ORBIT_SPEED = 8.5;
   public static final double ORBIT_DECEL_RING = 9.0;
   private static final double[] LEAF_FRACS = new double[]{0.14, 0.42, 0.7};

   private GrimoireRollRules() {
   }

   public static double ease(double x) {
      double v = x < 0.0 ? 0.0 : (x > 1.0 ? 1.0 : x);
      return v * v * (3.0 - 2.0 * v);
   }

   public static double easeOut(double x) {
      double v = x < 0.0 ? 0.0 : (x > 1.0 ? 1.0 : x);
      return 1.0 - StrictMath.pow(1.0 - v, 3.0);
   }

   public static GrimoireRollRules.Shelf shelfSchedule(int i, int n) {
      int side = i % 2;
      int rank = i / 2;
      int countOnSide = side == 0 ? (n + 1) / 2 : n / 2;
      int[] order = new int[]{2, 0, 4, 1, 5, 3};
      int slot = order[rank % order.length] % countOnSide;
      double yFrac = 0.19 + (double)slot / Math.max(1, countOnSide - 1) * 0.58;
      return new GrimoireRollRules.Shelf(side, yFrac, 0.05 + i * 0.058, 0.56);
   }

   public static double decelPow(int n) {
      return 27.0 / n;
   }

   public static GrimoireRollRules.Plan plan(String resultId, int leaves, int targetIdx, boolean[] rare, double answerAt) {
      int n = rare.length;
      double t0 = 1.15;
      double tc = Math.max(t0 + 0.45, answerAt + 0.35);
      double summonDist = 8.5 * t0 / 3.0;
      double cruiseDist = 8.5 * (tc - t0);
      double preDecelDist = summonDist + cruiseDist;
      double e = decelPow(n);
      double nominalD = 17.0 / e;
      double rem = ((targetIdx - preDecelDist % n) % n + n) % n;
      long loops = Math.max(1L, Math.round((nominalD - rem) / n));
      double decelDist = rem + loops * n;
      double decelDur = e * decelDist / 8.5;
      double convergeAt = tc + decelDur;
      double twistDur = leaves >= 5 ? 1.75 : (leaves == 4 ? 1.55 : 0.0);
      Double twistAt = leaves >= 4 ? convergeAt + 1.08 : null;
      double revealAt = convergeAt + 1.08 + twistDur;
      double decisionAt = revealAt + 1.05;
      List<GrimoireRollRules.Tick> ticks = new ArrayList<>();
      int totalItems = (int)Math.floor(preDecelDist + decelDist);
      double lastTick = -1.0;

      for (int k = 1; k <= totalItems; k++) {
         double t;
         if (k <= summonDist) {
            t = t0 * StrictMath.cbrt(k / summonDist);
         } else if (k <= preDecelDist) {
            t = t0 + (k - summonDist) / 8.5;
         } else {
            double left = Math.max(0.0, preDecelDist + decelDist - k);
            t = tc + decelDur - decelDur * StrictMath.pow(left / decelDist, 1.0 / e);
         }

         if (t - lastTick >= 0.055 && t < convergeAt - 0.04) {
            ticks.add(new GrimoireRollRules.Tick(t, rare[k % n]));
            lastTick = t;
         }
      }

      List<Double> shelfTicks = new ArrayList<>();

      for (int i = 0; i < n; i += 2) {
         shelfTicks.add(shelfSchedule(i, n).launchAt() + 0.02);
      }

      return new GrimoireRollRules.Plan(
         resultId,
         leaves,
         n,
         targetIdx,
         t0,
         tc,
         summonDist,
         cruiseDist,
         preDecelDist,
         decelDist,
         decelDur,
         convergeAt,
         twistAt,
         twistDur,
         revealAt,
         decisionAt,
         List.copyOf(ticks),
         List.copyOf(shelfTicks)
      );
   }

   public static double carouselPos(GrimoireRollRules.Plan plan, double t) {
      if (t <= 0.0) {
         return 0.0;
      } else if (t < plan.t0) {
         double u = t / plan.t0;
         return plan.summonDist * u * u * u;
      } else if (t < plan.tc) {
         return plan.summonDist + 8.5 * (t - plan.t0);
      } else {
         double u = Math.min(1.0, (t - plan.tc) / plan.decelDur);
         return plan.preDecelDist + plan.decelDist * (1.0 - StrictMath.pow(1.0 - u, decelPow(plan.n)));
      }
   }

   public static double carouselSpeed(GrimoireRollRules.Plan plan, double t) {
      if (t <= 0.0 || t >= plan.convergeAt) {
         return 0.0;
      } else if (t < plan.t0) {
         double u = t / plan.t0;
         return u * u;
      } else if (t < plan.tc) {
         return 1.0;
      } else {
         double u = Math.min(1.0, (t - plan.tc) / plan.decelDur);
         return StrictMath.pow(1.0 - u, decelPow(plan.n) - 1.0);
      }
   }

   public static GrimoireRollRules.Phase phase(GrimoireRollRules.Plan plan, double t) {
      if (t < plan.t0) {
         return GrimoireRollRules.Phase.SUMMON;
      } else if (t < plan.convergeAt) {
         return GrimoireRollRules.Phase.ORBIT;
      } else if (plan.twistAt != null && t < plan.twistAt) {
         return GrimoireRollRules.Phase.CONVERGE;
      } else if (plan.twistAt != null && t < plan.revealAt) {
         return GrimoireRollRules.Phase.TWIST;
      } else if (t < plan.revealAt) {
         return GrimoireRollRules.Phase.CONVERGE;
      } else {
         return t < plan.decisionAt ? GrimoireRollRules.Phase.REVEAL : GrimoireRollRules.Phase.DECISION;
      }
   }

   public static List<GrimoireRollRules.Cue> audioCues(GrimoireRollRules.Plan plan, double prevT, double currT) {
      List<GrimoireRollRules.Cue> out = new ArrayList<>();
      if (!(currT <= prevT) && !(currT - prevT > 0.45)) {
         if (prevT < 0.01 && currT >= 0.01) {
            out.add(new GrimoireRollRules.Cue("summon", 0, false, 0.0));
         }

         for (double st : plan.shelfTicks) {
            if (prevT < st && currT >= st) {
               out.add(new GrimoireRollRules.Cue("shelf_tick", 0, false, 0.0));
            }
         }

         for (GrimoireRollRules.Tick tk : plan.tickTimes) {
            if (prevT < tk.t && currT >= tk.t) {
               out.add(new GrimoireRollRules.Cue("tick", 0, tk.rare, carouselSpeed(plan, tk.t)));
            }
         }

         if (crossed(plan.convergeAt, prevT, currT)) {
            out.add(new GrimoireRollRules.Cue("converge", 0, false, 0.0));
         }

         for (int i = 0; i < LEAF_FRACS.length; i++) {
            if (crossed(plan.convergeAt + 1.08 * LEAF_FRACS[i], prevT, currT)) {
               out.add(new GrimoireRollRules.Cue("leaf_ignite", i + 1, false, 0.0));
            }
         }

         if (plan.twistAt != null) {
            if (plan.leaves >= 5) {
               if (crossed(plan.twistAt + 0.08, prevT, currT)) {
                  out.add(new GrimoireRollRules.Cue("leaf_ignite", 4, false, 0.0));
               }

               if (crossed(plan.twistAt + plan.twistDur * 0.34, prevT, currT)) {
                  out.add(new GrimoireRollRules.Cue("twist_5leaf", 0, false, 0.0));
               }
            } else if (crossed(plan.twistAt + plan.twistDur * 0.16, prevT, currT)) {
               out.add(new GrimoireRollRules.Cue("twist_4leaf", 0, false, 0.0));
            }
         }

         if (crossed(plan.revealAt, prevT, currT)) {
            out.add(new GrimoireRollRules.Cue("reveal", 0, false, 0.0));
         }

         return out;
      } else {
         return out;
      }
   }

   private static boolean crossed(double at, double prevT, double currT) {
      return prevT < at && currT >= at;
   }

   static String revealAction(String rarity) {
      return switch (rarity) {
         case "uncommon" -> "roll_reveal_uncommon";
         case "rare", "epic" -> "roll_reveal_rare";
         case "legendary" -> "roll_reveal_legendary";
         case "mythical" -> "roll_reveal_mythic";
         default -> "roll_reveal_common";
      };
   }

   public static String pctLabel(double p) {
      double v = p * 100.0;
      return (Math.abs(v - Math.round(v)) < 0.05 ? String.valueOf(Math.round(v)) : String.format(Locale.ROOT, "%.1f", v)) + "%";
   }

   public record Cue(String kind, int index, boolean rare, double speed) {
   }

   public static enum Phase {
      SUMMON,
      ORBIT,
      CONVERGE,
      TWIST,
      REVEAL,
      DECISION;
   }

   public record Plan(
      String resultId,
      int leaves,
      int n,
      int targetIdx,
      double t0,
      double tc,
      double summonDist,
      double cruiseDist,
      double preDecelDist,
      double decelDist,
      double decelDur,
      double convergeAt,
      @Nullable Double twistAt,
      double twistDur,
      double revealAt,
      double decisionAt,
      List<GrimoireRollRules.Tick> tickTimes,
      List<Double> shelfTicks
   ) {
   }

   public record Shelf(int side, double yFrac, double launchAt, double flightDur) {
   }

   public record Tick(double t, boolean rare) {
   }
}
