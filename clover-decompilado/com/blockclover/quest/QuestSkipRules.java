package com.blockclover.quest;

import java.util.List;
import org.jspecify.annotations.Nullable;

public final class QuestSkipRules {
   public static final int MAX_SKIPS = 10;

   private QuestSkipRules() {
   }

   public static int clamp(int count) {
      return Math.max(1, Math.min(10, count));
   }

   @Nullable
   public static QuestData.Quest target(@Nullable String tracked, List<QuestData.Quest> active) {
      for (QuestData.Quest q : active) {
         if (q.id.equals(tracked)) {
            return q;
         }
      }

      for (QuestData.Quest qx : active) {
         if ("main".equals(qx.kind)) {
            return qx;
         }
      }

      return null;
   }
}
