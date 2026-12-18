package com.blockclover.quest.site;

import com.blockclover.quest.QuestData;
import com.blockclover.quest.QuestRules;
import com.blockclover.quest.QuestState;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;

public final class YardTargetProgress {
   private YardTargetProgress() {
   }

   public static Set<String> active(QuestData data, QuestState state) {
      Set<String> drills = new HashSet<>();

      for (QuestData.Quest quest : QuestRules.activeQuests(data, state)) {
         QuestData.Step step = QuestRules.currentStep(data, state, quest.id);
         if (step != null && "drill".equals(step.type)) {
            drills.add(step.drill);
         }
      }

      return drills;
   }

   public static Map<String, Integer> faces(QuestState state, Set<String> drills, @Nullable String trackedStep) {
      Map<String, Integer> banks = new HashMap<>();

      for (String drill : drills) {
         add(banks, state, drill);
      }

      if (trackedStep != null && trackedStep.startsWith("drill:")) {
         add(banks, state, trackedStep.substring(6));
      }

      return Map.copyOf(banks);
   }

   private static void add(Map<String, Integer> banks, QuestState state, String drill) {
      if (drill.equals("mana_rest")) {
         banks.put("cast_target", 0);
         banks.put("swing_target", 0);
      } else {
         String kind = switch (drill) {
            case "dummies" -> "training_dummy";
            case "cast_targets", "cast_range" -> "cast_target";
            case "moving_target" -> "swing_target";
            default -> null;
         };
         if (kind != null) {
            DrillRules.Spec spec = DrillRules.SPECS.get(drill);
            Map<Integer, Integer> hits = state.drillHits.getOrDefault(drill, Map.of());
            int complete = 0;

            for (int spot = 0; spot < spec.spots(); spot++) {
               if (hits.getOrDefault(spot, 0) >= spec.cap()) {
                  complete |= 1 << spot;
               }
            }

            banks.merge(kind, complete, (previous, next) -> previous & next);
         }
      }
   }
}
