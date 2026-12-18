package com.blockclover.combat;

import com.blockclover.magic.CloverLotusKit;

final class SmokeExposure {
   int stacks;
   long next;
   boolean inside;
   long lockUntil = Long.MIN_VALUE;
   int cleanDelay;
   int lastSoleDewOwnerId = -1;
   long lastSoleDewCast = Long.MIN_VALUE;

   boolean advance(boolean occupied, long tick) {
      return this.advance(occupied, tick, false, true, true);
   }

   boolean advance(boolean occupied, long tick, boolean contact, boolean live) {
      return this.advance(occupied, tick, contact, live, true);
   }

   boolean advance(boolean occupied, long tick, boolean contact, boolean live, boolean hot) {
      return this.advance(occupied, false, tick, contact, live, hot);
   }

   boolean advance(boolean occupied, boolean seeping, long tick, boolean contact, boolean live, boolean hot) {
      CloverLotusKit.Exposure rules = CloverLotusKit.exposure();
      if (occupied) {
         this.cleanDelay = 0;
         if (!this.inside) {
            this.next = tick + rules.every() - 1L;
         }

         this.inside = true;
         if (!hot && !contact) {
            this.next = tick + rules.every();
            return false;
         } else if (tick < this.next && !contact) {
            return false;
         } else {
            this.next = tick + rules.every();
            if (!live) {
               return false;
            } else {
               this.stacks = Math.min(rules.max(), this.stacks + 1);
               this.lockUntil = tick + LotusSmokeRules.contactLock();
               return true;
            }
         }
      } else if (seeping) {
         this.inside = false;
         this.cleanDelay = 0;
         this.next = tick + rules.decay();
         return false;
      } else {
         if (this.inside) {
            this.next = tick + rules.decay() + this.cleanDelay - 1L;
         }

         this.inside = false;
         if (this.stacks > 0 && tick >= this.next) {
            this.stacks--;
            this.cleanDelay = 0;
            this.next = tick + rules.decay();
         }

         return false;
      }
   }

   void seepTo(int newStacks, long tick) {
      if (newStacks > this.stacks) {
         this.stacks = Math.min(CloverLotusKit.exposure().max(), newStacks);
      }

      this.cleanDelay = 0;
      if (!this.inside) {
         this.next = tick + CloverLotusKit.exposure().decay();
      }
   }

   int decaySpan() {
      return CloverLotusKit.exposure().decay() + this.cleanDelay;
   }

   boolean hasCleanDelay() {
      return this.cleanDelay > 0;
   }

   boolean matchesSoleDew(int ownerId, long castStart) {
      return this.lastSoleDewOwnerId == ownerId && this.lastSoleDewCast == castStart;
   }

   void recordSoleDew(int ownerId, long castStart) {
      this.lastSoleDewOwnerId = ownerId;
      this.lastSoleDewCast = castStart;
   }

   void clearSoleDew() {
      this.lastSoleDewOwnerId = -1;
      this.lastSoleDewCast = Long.MIN_VALUE;
   }

   void clearCleanDelay() {
      this.cleanDelay = 0;
      this.clearSoleDew();
   }

   boolean contactOpen(long tick) {
      return tick >= this.lockUntil;
   }

   void bossContact(long tick) {
      this.cleanDelay = 0;
      this.stacks = Math.min(CloverLotusKit.exposure().max(), this.stacks + 1);
      if (!this.inside) {
         this.next = tick + CloverLotusKit.exposure().decay() - 1L;
      }
   }
}
