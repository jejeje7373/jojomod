package com.blockclover.combat;

public final class WarningRules {
   public static final double DELAY = 1.0;
   public static final int MAX_SAMPLES = 8;
   public static final double PREDICT_MAX = 0.08;
   public static final double MAX_SPEED = 2.0;
   public static final double MAX_TURN = 45.0;
   public static final double BLEND = 2.0;
   public static final double SYNC = 2.0;
   public static final double TELEPORT = 4.0;
   public static final double GLIDE = 3.0;
   public static final double FADE_IN = 4.0;
   public static final double FADE_OUT = 4.0;
   public static final int HEIGHT_TICKS = 2;
   public static final int LOCK_LEAD = 4;
   public static final int SETTLE = 4;
   public static final int LOCK_TO_HIT = 5;

   public static boolean takes(double jump, long now, long lockTick) {
      return lockTick <= 0L || now <= lockTick - 4L || jump <= 4.0;
   }

   private WarningRules() {
   }
}
