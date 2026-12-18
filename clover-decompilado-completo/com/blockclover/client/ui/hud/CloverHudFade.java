package com.blockclover.client.ui.hud;

public final class CloverHudFade {
   public static final double IN_SECONDS = 0.22;
   public static final double OUT_SECONDS = 0.4;
   public static final int RISE = 6;
   private static final double MAX_STEP = 0.1;
   private double k;
   private long last = Long.MIN_VALUE;

   public double step(boolean shown, long nowMillis) {
      double dt = this.last == Long.MIN_VALUE ? 0.0 : Math.min(0.1, Math.max(0.0, (nowMillis - this.last) / 1000.0));
      this.last = nowMillis;
      this.k = shown ? Math.min(1.0, this.k + dt / 0.22) : Math.max(0.0, this.k - dt / 0.4);
      return this.k;
   }

   public void cut() {
      this.k = 0.0;
      this.last = Long.MIN_VALUE;
   }

   public double alpha() {
      return this.k;
   }

   public boolean visible() {
      return this.k > 0.0;
   }

   public static int tint(int argb, double alpha) {
      if (alpha >= 1.0) {
         return argb;
      } else {
         int a = (int)Math.round((argb >>> 24) * Math.max(0.0, alpha));
         return (a == 0 ? 0 : Math.max(4, a)) << 24 | argb & 16777215;
      }
   }

   public int rise(boolean reducedMotion) {
      return reducedMotion ? 0 : (int)Math.round((1.0 - this.k) * (1.0 - this.k) * 6.0);
   }
}
