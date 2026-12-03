package com.jojo.mod.stand.tusk;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class TuskLeftClickCooldowns {
   private static final Map<UUID, Long> LAST_SHOT_TICK = new ConcurrentHashMap<>();

   private TuskLeftClickCooldowns() {
   }

   public static boolean tryAcquire(UUID var0, long var1, long var3) {
      if (var0 == null) {
         return false;
      } else {
         Long var5 = LAST_SHOT_TICK.get(var0);
         if (var5 != null && var1 - var5 < var3) {
            return false;
         } else {
            LAST_SHOT_TICK.put(var0, var1);
            return true;
         }
      }
   }

   public static void clear(UUID playerUuid) {
      if (playerUuid != null) {
         LAST_SHOT_TICK.remove(playerUuid);
      }
   }
}
