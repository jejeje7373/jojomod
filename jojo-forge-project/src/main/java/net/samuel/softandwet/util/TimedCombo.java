package net.samuel.softandwet.util;

public final class TimedCombo {
   private final int stages;
   private final int[] windows;
   private int stage;
   private long lastPress;
   private boolean held;
   private long queuedUntil = -9223372036854775808L;

   public TimedCombo(int... windows) {
      if (windows.length != 0 && windows.length % 2 == 0) {
         this.windows = (int[])windows.clone();
         this.stages = windows.length / 2 + 1;
      } else {
         throw new IllegalArgumentException("Each follow-up requires a minimum and maximum delay");
      }
   }

   public int nextStage(long now) {
      if (this.stage != 0 && this.stage != this.stages && now >= this.lastPress) {
         int index = (this.stage - 1) * 2;
         long elapsed = now - this.lastPress;
         if (elapsed > (long)this.windows[index + 1]) {
            return 1;
         } else {
            return elapsed >= (long)this.windows[index] ? this.stage + 1 : 0;
         }
      } else {
         return 1;
      }
   }

   public void accept(int stage, long now) {
      this.stage = stage;
      this.lastPress = now;
      this.queuedUntil = -9223372036854775808L;
   }

   public boolean press() {
      if (this.held) {
         return false;
      } else {
         this.held = true;
         return true;
      }
   }

   public void release() {
      this.held = false;
   }

   public void queue(long now) {
      this.queuedUntil = now + 20L;
   }

   public boolean hasQueuedInput(long now) {
      return now <= this.queuedUntil;
   }

   public void clearQueuedInput() {
      this.queuedUntil = -9223372036854775808L;
   }

   public void reset() {
      this.stage = 0;
      this.queuedUntil = -9223372036854775808L;
   }
}
