package com.blockclover.combat.ai;

import org.jspecify.annotations.Nullable;

public final class PerceptionBuffer {
   private final Snapshot[] ring;
   private int next;
   private int size;

   public PerceptionBuffer(int capacity) {
      this.ring = new Snapshot[capacity];
   }

   public void add(Snapshot s) {
      this.ring[this.next] = s;
      this.next = (this.next + 1) % this.ring.length;
      this.size = Math.min(this.size + 1, this.ring.length);
   }

   @Nullable
   public Snapshot at(long tick) {
      for (int i = 1; i <= this.size; i++) {
         Snapshot s = this.ring[Math.floorMod(this.next - i, this.ring.length)];
         if (s.tick() <= tick) {
            return s;
         }
      }

      return null;
   }

   public boolean swungWithin(long tick, int ticks) {
      for (int i = 1; i <= this.size; i++) {
         Snapshot s = this.ring[Math.floorMod(this.next - i, this.ring.length)];
         if (s.tick() <= tick - ticks) {
            return false;
         }

         if (s.tick() <= tick && s.swung()) {
            return true;
         }
      }

      return false;
   }
}
