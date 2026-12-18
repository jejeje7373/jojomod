package com.blockclover.combat;

import java.util.random.RandomGenerator;
import org.jspecify.annotations.Nullable;

public final class LocomotionAudioRules {
   public static final int VARIANTS = 4;
   public static final float PITCH_JITTER = 0.03F;
   public static final float FOOT_SKEW = 0.01F;
   public static final float MAX_CUT_DB = 1.5F;
   public static final double LANDING_COVERS_TICKS = 3.0;
   public static final double SAFE_FALL = 3.0;
   public static final double LOCAL_RISE = 0.15;
   public static final double TRACKED_RISE = 0.6;
   public static final int TAKEOFF_WINDOW = 5;
   public static final int MIN_AIR_TICKS = 3;

   private LocomotionAudioRules() {
   }

   public static float gain(float cutDb) {
      return (float)Math.pow(10.0, -Math.abs(cutDb) / 20.0F);
   }

   public static enum Jump {
      NONE,
      TAKEOFF,
      LANDING;
   }

   public static final class JumpTracker {
      private boolean onFloor;
      private boolean intent;
      private boolean jumped;
      private int air = -1;
      private double floorY;
      private double apexY;

      public LocomotionAudioRules.Jump update(boolean floor, double y, boolean eligible, boolean intentNow, double minRise) {
         if (!eligible) {
            this.onFloor = this.jumped = this.intent = false;
            this.air = -1;
            return LocomotionAudioRules.Jump.NONE;
         } else if (!floor) {
            if (this.onFloor) {
               this.onFloor = false;
               this.air = 0;
               this.apexY = y;
               this.intent = intentNow;
            } else if (this.air < 0) {
               return LocomotionAudioRules.Jump.NONE;
            }

            this.air++;
            this.apexY = Math.max(this.apexY, y);
            if (this.intent && !this.jumped && this.air <= 5 && y - this.floorY >= minRise) {
               this.jumped = true;
               return LocomotionAudioRules.Jump.TAKEOFF;
            } else {
               return LocomotionAudioRules.Jump.NONE;
            }
         } else {
            boolean land = this.jumped && this.air >= 3 && this.apexY - y <= 3.0;
            this.onFloor = true;
            this.jumped = this.intent = false;
            this.air = -1;
            this.floorY = y;
            return land ? LocomotionAudioRules.Jump.LANDING : LocomotionAudioRules.Jump.NONE;
         }
      }

      public boolean jumped() {
         return this.jumped;
      }
   }

   public static final class StepBag {
      private final RandomGenerator random;
      private final int[] bag = new int[4];
      private int next = 4;
      private int last = -1;
      @Nullable
      private LocomotionAudioRules.Take pending;

      public StepBag(RandomGenerator random) {
         this.random = random;
         int i = 0;

         while (i < 4) {
            this.bag[i] = i++;
         }
      }

      public LocomotionAudioRules.Take peek() {
         if (this.pending == null) {
            if (this.next >= 4) {
               this.refill();
            }

            this.pending = new LocomotionAudioRules.Take(
               this.bag[this.next], (this.random.nextFloat() * 2.0F - 1.0F) * 0.03F, LocomotionAudioRules.gain(this.random.nextFloat() * 1.5F)
            );
         }

         return this.pending;
      }

      public LocomotionAudioRules.Take commit() {
         LocomotionAudioRules.Take take = this.peek();
         this.next++;
         this.last = take.slot();
         this.pending = null;
         return take;
      }

      private void refill() {
         for (int i = 3; i > 0; i--) {
            int j = this.random.nextInt(i + 1);
            int t = this.bag[i];
            this.bag[i] = this.bag[j];
            this.bag[j] = t;
         }

         if (this.bag[0] == this.last) {
            int j = 1 + this.random.nextInt(3);
            this.bag[0] = this.bag[j];
            this.bag[j] = this.last;
         }

         this.next = 0;
      }
   }

   public record Take(int slot, float jitter, float gain) {
      public float pitch(boolean rightFoot) {
         return 1.0F + this.jitter + (rightFoot ? 0.01F : -0.01F);
      }
   }
}
