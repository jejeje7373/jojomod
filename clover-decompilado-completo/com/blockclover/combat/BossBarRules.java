package com.blockclover.combat;

import com.blockclover.combat.ai.FighterDef;
import com.blockclover.combat.ai.FighterDefs;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class BossBarRules {
   private static final Map<String, String> NAMES = Map.of(
      "chain_bandit",
      "blockclover.prelude.enemy.chain_bandit",
      "hage_trial_knight",
      "blockclover.prelude.q.sep_final_trial.knight",
      "hage_final_knight",
      "blockclover.prelude.q.sep_final_trial.knight",
      "vault_warden",
      "blockclover.prelude.enemy.vault_warden",
      "kiln_mother",
      "entity.blockclover.kiln_mother",
      "bell_colossus",
      "entity.blockclover.bell_colossus",
      "hage_stronghold_boss",
      "blockclover.fighter.hage_stronghold_boss",
      "temple_keeper",
      "blockclover.prelude.enemy.temple_keeper"
   );
   private static final double[] NO_MARKS = new double[0];

   private BossBarRules() {
   }

   public static boolean major(String kit) {
      return kit != null && NAMES.containsKey(kit);
   }

   public static String nameKey(String kit) {
      return NAMES.getOrDefault(kit, "");
   }

   public static int phase(String kit, int begun) {
      return thresholds(kit, begun).length;
   }

   public static double[] thresholds(String kit, int begun) {
      if (begun > 0 && major(kit)) {
         double[][] stages = BossBarRules.Marks.BY_KIT.get(kit);
         return stages == null ? NO_MARKS : stages[Math.min(begun, stages.length - 1)];
      } else {
         return NO_MARKS;
      }
   }

   private static final class Marks {
      static final Map<String, double[][]> BY_KIT = load();

      private static Map<String, double[][]> load() {
         HashMap<String, double[][]> marks = new HashMap<>();

         for (String kit : BossBarRules.NAMES.keySet()) {
            FighterDef def = FighterDefs.get().kit(kit);
            if (def != null) {
               List<FighterDef.Phase> phases = def.phases();
               double[][] stages = new double[phases.size() + 1][];
               stages[0] = BossBarRules.NO_MARKS;

               for (int i = 0; i < phases.size(); i++) {
                  FighterDef.Phase phase = phases.get(i);
                  double[] before = stages[i];
                  if (!phase.name().equals("moths") && !phase.name().equals("bats")) {
                     stages[i + 1] = Arrays.copyOf(before, before.length + 1);
                     stages[i + 1][before.length] = phase.below();
                  } else {
                     stages[i + 1] = before;
                  }
               }

               marks.put(kit, stages);
            }
         }

         return Map.copyOf(marks);
      }
   }
}
