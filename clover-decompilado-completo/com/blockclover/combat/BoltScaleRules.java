package com.blockclover.combat;

import java.util.List;
import java.util.Map;

public final class BoltScaleRules {
   private static final double MAX_SCALE = 1.8;
   private static final Map<String, Double> BASE_RADIUS = Map.of(
      "hage_three_leaf_mana_bolt",
      0.33,
      "mage_ember_bolt",
      0.55,
      "mage_water_lash",
      0.5,
      "bandit_mana_lash",
      0.6,
      "hunter_throwing_knife",
      0.3,
      "hunter_throwing_knife_quick",
      0.3
   );

   private BoltScaleRules() {
   }

   public static double modelScale(String moveId, String layerId) {
      return moveId != null && layerId != null && !layerId.equals("tell") && !layerId.startsWith("tell_") ? scaleForMove(moveId, CombatTable.get()) : 1.0;
   }

   public static double particleScale(String moveId) {
      double s = scaleForMove(moveId, CombatTable.get());
      return s <= 1.0 ? 1.0 : 1.0 + (s - 1.0) * 0.5;
   }

   public static float thrownScale(String moveId) {
      double s = scaleForMove(moveId, CombatTable.get());
      return (float)Math.clamp(s, 1.0, 1.5);
   }

   public static double scaleForMove(String moveId, CombatTable table) {
      Double base = BASE_RADIUS.get(moveId);
      if (base != null && !(base <= 0.0)) {
         List<CombatTable.ShapeRow> rows = table.moves().get(moveId);
         if (rows != null && !rows.isEmpty()) {
            double radius = rows.getFirst().radius();
            return radius <= base ? 1.0 : Math.clamp(radius / base, 1.0, 1.8);
         } else {
            return 1.0;
         }
      } else {
         return 1.0;
      }
   }
}
