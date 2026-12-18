package com.blockclover.client.ui.hud;

import org.jspecify.annotations.Nullable;

public final class CloverHudCrossfade<T> {
   private CloverHudFade now = new CloverHudFade();
   private CloverHudFade was = new CloverHudFade();
   @Nullable
   private T shown;
   @Nullable
   private T leaving;

   public void step(@Nullable T value, long nowMillis) {
      if (value != null && !value.equals(this.shown)) {
         if (this.shown != null && this.now.visible()) {
            CloverHudFade spare = this.was;
            this.was = this.now;
            this.now = spare;
            this.leaving = this.shown;
         }

         this.now.cut();
         this.shown = value;
      }

      this.now.step(value != null, nowMillis);
      this.was.step(false, nowMillis);
      if (!this.was.visible()) {
         this.leaving = null;
      }

      if (!this.now.visible() && value == null) {
         this.shown = null;
      }
   }

   @Nullable
   public T shown() {
      return this.now.visible() ? this.shown : null;
   }

   public double alpha() {
      return this.now.alpha();
   }

   @Nullable
   public T leaving() {
      return this.leaving;
   }

   public double leavingAlpha() {
      return this.was.alpha();
   }

   public void cut() {
      this.now.cut();
      this.was.cut();
      this.shown = this.leaving = null;
   }
}
