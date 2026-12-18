package com.blockclover.client.ui.battle;

import org.jspecify.annotations.Nullable;

public final class MoveCooldownRules {
   public static final long HELD = Long.MAX_VALUE;
   public static final int GRACE = 100;

   private MoveCooldownRules() {
   }

   @Nullable
   public static MoveCooldownRules.Lock latest(long now, MoveCooldownRules.Lock... locks) {
      MoveCooldownRules.Lock last = null;
      long most = 0L;

      for (MoveCooldownRules.Lock lock : locks) {
         long left = lock == null ? 0L : lock.left(now);
         if (left > most) {
            most = left;
            last = lock;
         }
      }

      return last;
   }

   @Nullable
   public static Double done(@Nullable MoveCooldownRules.Lock lock, long now) {
      long left = lock == null ? 0L : lock.left(now);
      if (left <= 0L) {
         return null;
      } else if (left == Long.MAX_VALUE) {
         return 0.0;
      } else {
         long length = lock.length();
         int steps = Math.max(1, Math.round((float)length * 0.4F));
         double through = Math.max(0.0, 1.0 - (double)left / length);
         return Math.min((double)(steps - 1) / steps, Math.floor(through * steps) / steps);
      }
   }

   public record Lock(long start, long end) {
      public static MoveCooldownRules.Lock started(long now, int ticks) {
         return new MoveCooldownRules.Lock(now, ticks < 0 ? Long.MAX_VALUE : now + Math.max(1, ticks));
      }

      public long left(long now) {
         if (this.end == Long.MAX_VALUE) {
            return Long.MAX_VALUE;
         } else if (now < this.end) {
            return this.end - now;
         } else {
            return now < this.end + 100L ? 1L : 0L;
         }
      }

      long length() {
         return Math.max(1L, this.end - this.start);
      }
   }
}
