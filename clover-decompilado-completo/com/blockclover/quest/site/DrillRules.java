package com.blockclover.quest.site;

import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;

public final class DrillRules {
   public static final int DEFAULT_HIT_COOLDOWN = 8;
   public static final int DUMMY_HAND_COOLDOWN = 1;
   public static final double RANGE_DISTANCE = 8.0;
   public static final Map<String, DrillRules.Spec> SPECS = Map.of(
      "dummies",
      new DrillRules.Spec(4, 6, 24),
      "log_carry",
      new DrillRules.Spec(1, 3, 3),
      "cast_targets",
      new DrillRules.Spec(5, 1, 5),
      "mana_rest",
      new DrillRules.Spec(1, 8, 8),
      "cast_range",
      new DrillRules.Spec(5, 1, 5),
      "moving_target",
      new DrillRules.Spec(3, 1, 3),
      "scare_crows",
      new DrillRules.Spec(5, 1, 5),
      "mana_storm",
      new DrillRules.Spec(5, 1, 5)
   );
   public static final double MARK_GAP = 0.3;

   public static int hitCooldown(boolean dummy, boolean hand) {
      return dummy && hand ? 1 : 8;
   }

   private DrillRules() {
   }

   public static int total(Map<Integer, Integer> hits) {
      return hits.values().stream().mapToInt(Integer::intValue).sum();
   }

   public static boolean count(DrillRules.Spec spec, Map<Integer, Integer> hits, int spot) {
      if (spot >= 0 && spot < spec.spots && hits.getOrDefault(spot, 0) < spec.cap) {
         hits.merge(spot, 1, Integer::sum);
         return true;
      } else {
         return false;
      }
   }

   public static boolean done(DrillRules.Spec spec, Map<Integer, Integer> hits) {
      return total(hits) >= spec.need;
   }

   @Nullable
   public static String bankHint(boolean swinging, Set<String> drills) {
      boolean fixed = drills.contains("cast_targets") || drills.contains("cast_range");
      boolean swing = drills.contains("moving_target");
      if (drills.contains("mana_rest")) {
         return null;
      } else if (swinging && !swing && fixed) {
         return "wrong_fixed";
      } else {
         return !swinging && !fixed && swing ? "wrong_swing" : null;
      }
   }

   public static double swing(double gameTime, int spot) {
      return Math.toRadians(38.0) * Math.sin((Math.PI * 2) * (gameTime / 64.0 + spot / 6.0));
   }

   static double swingHalfSpan(double alongFace, double alongRope) {
      return Math.max(
            Math.max(8.0 * alongFace + 2.0 * alongRope, 7.0 * alongFace + 4.0 * alongRope),
            Math.max(6.0 * alongFace + 6.0 * alongRope, 4.0 * alongFace + 8.0 * alongRope)
         )
         / 16.0;
   }

   public static boolean allowsSprint(boolean carryingLog) {
      return !carryingLog;
   }

   public static boolean effectiveSprint(boolean requestedSprint, boolean carryingLog) {
      return requestedSprint && allowsSprint(carryingLog);
   }

   public static boolean canLiftLog(boolean story, boolean logCarryWanted, boolean carryingLog) {
      return story && logCarryWanted && !carryingLog;
   }

   public static boolean canDropLog(boolean carryingLog) {
      return carryingLog;
   }

   public static int logCarryPromptRow(int rows, int barHeight, int promptHeight) {
      return Math.max(8, rows - 6 - barHeight - 4 - promptHeight);
   }

   public record Spec(int spots, int cap, int need) {
   }
}
