package com.blockclover.quest;

import java.util.HashSet;
import java.util.Set;

public final class CookedCredit {
   static final String PREFIX = "farm.cooked.";

   private CookedCredit() {
   }

   public static void remember(QuestState state, String dish) {
      state.flags.put("farm.cooked." + dish, true);
   }

   public static boolean settle(QuestRules.Ctx ctx, QuestState state) {
      prune(ctx, state);
      boolean any = false;

      for (int guard = 0; guard < 16; guard++) {
         String dish = null;
         String place = null;

         for (QuestData.Quest q : QuestRules.activeQuests(ctx.data(), state)) {
            QuestData.Step st = QuestRules.currentStep(ctx.data(), state, q.id);
            if (st != null && st.type.equals("cook") && state.flags.getOrDefault("farm.cooked." + st.dish, false)) {
               dish = st.dish;
               place = st.place;
               break;
            }
         }

         if (dish == null) {
            return any;
         }

         String was = state.place;
         if (place != null) {
            state.place = place;
         }

         boolean ok = QuestRules.act(ctx, state, new QuestRules.Event("cook", dish, false));
         state.place = was;
         if (!ok) {
            return any;
         }

         state.flags.remove("farm.cooked." + dish);
         any = true;
      }

      return any;
   }

   static void prune(QuestRules.Ctx ctx, QuestState state) {
      if (!state.flags.keySet().stream().noneMatch(k -> k.startsWith("farm.cooked."))) {
         Set<String> wanted = new HashSet<>();

         for (QuestData.Quest q : QuestRules.activeQuests(ctx.data(), state)) {
            QuestState.Progress progress = state.quests.get(q.id);
            int from = progress == null ? 0 : Math.max(0, progress.step);

            for (int i = from; i < q.steps.size(); i++) {
               QuestData.Step st = q.steps.get(i);
               if ("cook".equals(st.type) && st.dish != null) {
                  wanted.add("farm.cooked." + st.dish);
               }
            }
         }

         state.flags.keySet().removeIf(k -> k.startsWith("farm.cooked.") && !wanted.contains(k));
      }
   }
}
