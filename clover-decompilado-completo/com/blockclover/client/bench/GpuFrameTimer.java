package com.blockclover.client.bench;

import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.GpuQueryPool;
import com.mojang.blaze3d.systems.RenderSystem;
import java.util.OptionalLong;

final class GpuFrameTimer implements AutoCloseable {
   private static final int SLOTS = 4;
   private static final int MIN_AGE_FRAMES = 3;
   private static final byte FREE = 0;
   private static final byte OPEN = 1;
   private static final byte PENDING = 2;
   private final GpuQueryPool pool;
   private final CommandEncoder encoder;
   private final double nanosPerTick;
   private final long[] slotFrame = new long[4];
   private final byte[] state = new byte[4];
   private int open = -1;

   private GpuFrameTimer(GpuQueryPool pool) {
      this.pool = pool;
      this.encoder = RenderSystem.getDevice().createCommandEncoder();
      this.nanosPerTick = RenderSystem.getDevice().getDeviceInfo().timestampPeriod();
   }

   static GpuFrameTimer create() {
      return new GpuFrameTimer(RenderSystem.getDevice().createTimestampQueryPool(8));
   }

   void begin(long frame) {
      if (this.open < 0) {
         for (int slot = 0; slot < 4; slot++) {
            if (this.state[slot] == 0) {
               this.encoder.writeTimestamp(this.pool, 2 * slot);
               this.state[slot] = 1;
               this.slotFrame[slot] = frame;
               this.open = slot;
               return;
            }
         }
      }
   }

   void end() {
      if (this.open >= 0) {
         this.encoder.writeTimestamp(this.pool, 2 * this.open + 1);
         this.state[this.open] = 2;
         this.open = -1;
      }
   }

   long poll(long frame) {
      for (int slot = 0; slot < 4; slot++) {
         if (this.state[slot] == 2 && frame - this.slotFrame[slot] >= 3L) {
            OptionalLong[] values = this.pool.getValues(2 * slot, 2);
            if (!values[0].isEmpty() && !values[1].isEmpty()) {
               this.state[slot] = 0;
               long ticks = values[1].getAsLong() - values[0].getAsLong();
               return ticks > 0L ? Math.round(ticks * this.nanosPerTick) : -1L;
            }

            return -1L;
         }
      }

      return -1L;
   }

   @Override
   public void close() {
      this.pool.close();
   }
}
