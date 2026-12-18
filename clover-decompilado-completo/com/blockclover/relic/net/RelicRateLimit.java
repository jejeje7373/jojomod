package com.blockclover.relic.net;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class RelicRateLimit {
   private final int max;
   private final int windowTicks;
   private final Map<UUID, long[]> windows = new HashMap<>();

   public RelicRateLimit(int max, int windowTicks) {
      this.max = max;
      this.windowTicks = windowTicks;
   }

   public static RelicRateLimit standard() {
      return new RelicRateLimit(4, 20);
   }

   public boolean allow(UUID player, long now) {
      long[] w = this.windows.computeIfAbsent(player, id -> new long[]{now, 0L});
      if (now - w[0] >= this.windowTicks || now < w[0]) {
         w[0] = now;
         w[1] = 0L;
      }

      return ++w[1] <= this.max;
   }

   public void forget(UUID player) {
      this.windows.remove(player);
   }
}
