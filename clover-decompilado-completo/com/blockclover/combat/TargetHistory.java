package com.blockclover.combat;

import java.util.Arrays;

public final class TargetHistory {
   public static final int TICKS = 10;
   private final long[] ticks = new long[10];
   private final double[][] boxes = new double[10][];
   private long lastDodge = Long.MIN_VALUE;

   public TargetHistory() {
      Arrays.fill(this.ticks, Long.MIN_VALUE);
   }

   public void record(long tick, double[] box) {
      int i = (int)Math.floorMod(tick, 10L);
      this.ticks[i] = tick;
      this.boxes[i] = (double[])box.clone();
   }

   public double[] at(long tick) {
      int i = (int)Math.floorMod(tick, 10L);
      return this.ticks[i] == tick ? (double[])this.boxes[i].clone() : null;
   }

   public void dodged(long tick) {
      this.lastDodge = Math.max(this.lastDodge, tick);
   }

   public long lastDodge() {
      return this.lastDodge;
   }
}
