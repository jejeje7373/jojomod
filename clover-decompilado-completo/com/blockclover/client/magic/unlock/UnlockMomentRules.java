package com.blockclover.client.magic.unlock;

import java.util.List;

public final class UnlockMomentRules {
   public static final int NEEDS_STEPS = 32;

   private UnlockMomentRules() {
   }

   public static boolean keyCounts(int code, boolean repeat, List<Integer> stale) {
      return !repeat && !stale.contains(code);
   }
}
