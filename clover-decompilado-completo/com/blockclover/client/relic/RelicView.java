package com.blockclover.client.relic;

import com.blockclover.relic.RelicState;
import com.blockclover.relic.Slot;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;

public record RelicView(
   Map<String, Integer> ownedTomes,
   String equippedTome,
   double tomeLeft,
   Map<String, Integer> counts,
   Set<String> seenScrolls,
   String equippedScroll,
   double scrollLeft,
   @Nullable String casting,
   boolean held,
   boolean pendingPick
) {
   public int count(String id) {
      return this.counts.getOrDefault(id, 0);
   }

   public boolean owned(String tome) {
      return this.ownedTomes.containsKey(tome);
   }

   public boolean seen(String scroll) {
      return this.seenScrolls.contains(scroll) || this.count(scroll) > 0;
   }

   public boolean any() {
      return !this.ownedTomes.isEmpty() || !this.seenScrolls.isEmpty() || !this.counts.isEmpty();
   }

   public RelicView coarse(double step) {
      return new RelicView(
         this.ownedTomes,
         this.equippedTome,
         step <= 0.0 ? 0.0 : Math.ceil(this.tomeLeft / step) * step,
         this.counts,
         this.seenScrolls,
         this.equippedScroll,
         step <= 0.0 ? 0.0 : Math.ceil(this.scrollLeft / step) * step,
         this.casting,
         this.held,
         this.pendingPick
      );
   }

   public static RelicView current(@Nullable String casting, boolean held) {
      RelicState s = RelicClientState.state();
      return new RelicView(
         s.ownedTomes(),
         s.equippedTome(),
         RelicClientState.cooldownLeft(Slot.TOME) / 20.0,
         s.counts(),
         s.seenScrolls(),
         s.equippedScroll(),
         RelicClientState.cooldownLeft(Slot.SCROLL) / 20.0,
         casting,
         held,
         !s.picks().isEmpty()
      );
   }
}
