package com.blockclover.client.appearance;

import com.blockclover.appearance.PlayerPortraitKey;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;
import org.jspecify.annotations.Nullable;

public final class PortraitHistory<S> {
   private final LinkedHashMap<UUID, PortraitHistory.CacheKey> shown = new LinkedHashMap<>(32, 0.75F, true);
   private final Map<PortraitHistory.CacheKey, S> slots;
   private final Predicate<S> ready;
   private final int limit;

   public PortraitHistory(Map<PortraitHistory.CacheKey, S> slots, Predicate<S> ready, int limit) {
      this.slots = slots;
      this.ready = ready;
      this.limit = limit;
   }

   @Nullable
   public PortraitHistory.CacheKey last(@Nullable UUID player) {
      return player == null ? null : this.shown.get(player);
   }

   @Nullable
   public S select(@Nullable UUID player, PortraitHistory.CacheKey key, @Nullable S requested) {
      if (player == null) {
         return requested;
      } else if (requested != null && this.ready.test(requested)) {
         this.shown.put(player, key);
         if (this.shown.size() > this.limit) {
            this.shown.pollFirstEntry();
         }

         return requested;
      } else {
         PortraitHistory.CacheKey old = this.last(player);
         if (old == null) {
            return requested;
         } else {
            S previous = this.slots.get(old);
            return previous != null && this.ready.test(previous) ? previous : requested;
         }
      }
   }

   public void clear() {
      this.shown.clear();
   }

   public record CacheKey(PlayerPortraitKey look, int px) {
   }
}
