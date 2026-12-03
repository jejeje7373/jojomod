package net.samuel.softandwet.util;

public final class LightInputState {
   private boolean held;
   private long pressedAt;

   public void update(boolean pressed, long tick) {
      this.held = pressed;
      if (pressed) {
         this.pressedAt = tick;
      }
   }

   public boolean isHeld() {
      return this.held;
   }

   public boolean canRepeat(long tick) {
      return this.held && tick - this.pressedAt >= 5L;
   }
}
