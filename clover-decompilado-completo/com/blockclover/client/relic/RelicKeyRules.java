package com.blockclover.client.relic;

import com.blockclover.relic.RelicState;
import com.blockclover.relic.Slot;

public final class RelicKeyRules {
   private RelicKeyRules() {
   }

   public static boolean sends(Slot slot, boolean switchOn, boolean inWorld, RelicState state) {
      if (switchOn && inWorld) {
         return switch (slot) {
            case TOME -> !state.ownedTomes().isEmpty();
            case SCROLL -> !state.equippedScroll().isEmpty() || !state.seenScrolls().isEmpty();
            case GRIMOIRE -> false;
         };
      } else {
         return false;
      }
   }

   static final class ScrollPress {
      private boolean pending;
      private boolean toolbar;

      void usedForToolbar() {
         this.toolbar = true;
      }

      boolean poll(boolean shared, boolean fresh, boolean down) {
         if (shared && down) {
            this.pending |= fresh;
            return false;
         } else {
            boolean cast = shared ? (this.pending || fresh) && !this.toolbar : fresh;
            this.pending = this.toolbar = false;
            return cast;
         }
      }
   }
}
