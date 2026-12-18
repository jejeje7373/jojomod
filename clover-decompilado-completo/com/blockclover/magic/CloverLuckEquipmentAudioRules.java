package com.blockclover.magic;

import java.util.EnumMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Objects;
import java.util.Map.Entry;
import org.jspecify.annotations.Nullable;

public final class CloverLuckEquipmentAudioRules {
   private final CloverLuckScore.EquipmentMix mix;
   private final EnumMap<CloverLuckEquipmentAudioRules.State, CloverLuckEquipmentAudioRules.Bed> beds = new EnumMap<>(CloverLuckEquipmentAudioRules.State.class);
   private CloverLuckEquipmentAudioRules.State state = CloverLuckEquipmentAudioRules.State.OFF;
   private double clockSeconds = Double.NEGATIVE_INFINITY;
   private boolean disposed;

   public CloverLuckEquipmentAudioRules(CloverLuckScore.EquipmentMix mix) {
      this.mix = Objects.requireNonNull(mix, "mix");
   }

   public CloverLuckEquipmentAudioRules.State state() {
      return this.state;
   }

   public double clockSeconds() {
      return this.clockSeconds;
   }

   public boolean disposed() {
      return this.disposed;
   }

   public Map<CloverLuckEquipmentAudioRules.State, CloverLuckEquipmentAudioRules.Bed> beds() {
      return Map.copyOf(this.beds);
   }

   @Nullable
   public CloverLuckEquipmentAudioRules.Bed bed(CloverLuckEquipmentAudioRules.State target) {
      return this.beds.get(target);
   }

   public boolean hasActiveTargetBed() {
      CloverLuckEquipmentAudioRules.Bed current = this.beds.get(this.state);
      return this.state != CloverLuckEquipmentAudioRules.State.OFF && current != null && !current.fadingOut();
   }

   public boolean isEmpty() {
      return this.beds.isEmpty();
   }

   public double advance(double timeSeconds, CloverLuckEquipmentAudioRules.Listener listener) {
      double time = Math.max(this.clockSeconds, timeSeconds);
      this.clockSeconds = time;
      if (this.disposed) {
         return time;
      } else {
         Iterator<Entry<CloverLuckEquipmentAudioRules.State, CloverLuckEquipmentAudioRules.Bed>> it = this.beds.entrySet().iterator();

         while (it.hasNext()) {
            CloverLuckEquipmentAudioRules.Bed bed = it.next().getValue();
            if (bed.stopAtSeconds <= time) {
               it.remove();
               listener.onStop(bed, time, false);
            }
         }

         return time;
      }
   }

   public void setState(CloverLuckEquipmentAudioRules.State next, double atSeconds, CloverLuckEquipmentAudioRules.Listener listener) {
      if (!this.disposed && this.state != next) {
         double time = this.advance(atSeconds, listener);
         double seconds = next == CloverLuckEquipmentAudioRules.State.OFF
            ? this.mix.releaseSeconds()
            : (!this.beds.isEmpty() ? this.mix.switchSeconds() : this.mix.attackSeconds());

         for (Entry<CloverLuckEquipmentAudioRules.State, CloverLuckEquipmentAudioRules.Bed> entry : this.beds.entrySet()) {
            if (entry.getKey() != next) {
               CloverLuckEquipmentAudioRules.Bed bed = entry.getValue();
               bed.ramp(time, 0.0, seconds);
               bed.scheduleStop(time + seconds);
            }
         }

         if (next != CloverLuckEquipmentAudioRules.State.OFF) {
            CloverLuckEquipmentAudioRules.Bed returning = this.beds.get(next);
            if (returning != null) {
               returning.clearStop();
               returning.ramp(time, this.mix.gain(), seconds);
            } else {
               CloverLuckEquipmentAudioRules.Bed fresh = new CloverLuckEquipmentAudioRules.Bed(next, time, time, 0.0);
               fresh.ramp(time, this.mix.gain(), seconds);
               this.beds.put(next, fresh);
               listener.onStart(fresh, time);
            }
         }

         this.state = next;
      }
   }

   public void dispose(double atSeconds, CloverLuckEquipmentAudioRules.Listener listener) {
      if (!this.disposed) {
         this.disposed = true;
         double time = Math.max(this.clockSeconds, atSeconds);
         this.clockSeconds = time;

         for (CloverLuckEquipmentAudioRules.Bed bed : this.beds.values()) {
            listener.onStop(bed, time, true);
         }

         this.beds.clear();
         this.state = CloverLuckEquipmentAudioRules.State.OFF;
      }
   }

   public static final class Bed {
      private final CloverLuckEquipmentAudioRules.State state;
      private final double originSeconds;
      private double beginSeconds;
      private double endSeconds;
      private double fromGain;
      private double toGain;
      private double stopAtSeconds = Double.POSITIVE_INFINITY;

      Bed(CloverLuckEquipmentAudioRules.State state, double originSeconds, double timeSeconds, double initialGain) {
         this.state = state;
         this.originSeconds = originSeconds;
         this.beginSeconds = timeSeconds;
         this.endSeconds = timeSeconds;
         this.fromGain = initialGain;
         this.toGain = initialGain;
      }

      public CloverLuckEquipmentAudioRules.State state() {
         return this.state;
      }

      public double originSeconds() {
         return this.originSeconds;
      }

      public double stopAtSeconds() {
         return this.stopAtSeconds;
      }

      public boolean fadingOut() {
         return Double.isFinite(this.stopAtSeconds);
      }

      public double levelAt(double timeSeconds) {
         if (!(timeSeconds >= this.endSeconds) && !(this.endSeconds <= this.beginSeconds)) {
            double progress = Math.max(0.0, (timeSeconds - this.beginSeconds) / (this.endSeconds - this.beginSeconds));
            return this.fromGain + (this.toGain - this.fromGain) * progress;
         } else {
            return this.toGain;
         }
      }

      public double phaseOffsetSeconds(double timeSeconds, double clipDurationSeconds) {
         if (clipDurationSeconds <= 0.0) {
            return 0.0;
         } else {
            double elapsed = Math.max(0.0, timeSeconds - this.originSeconds);
            double phase = elapsed % clipDurationSeconds;
            return phase < 0.0 ? phase + clipDurationSeconds : phase;
         }
      }

      void ramp(double timeSeconds, double targetGain, double durationSeconds) {
         double from = this.levelAt(timeSeconds);
         this.beginSeconds = timeSeconds;
         this.endSeconds = timeSeconds + durationSeconds;
         this.fromGain = from;
         this.toGain = targetGain;
      }

      void scheduleStop(double atSeconds) {
         this.stopAtSeconds = atSeconds;
      }

      void clearStop() {
         this.stopAtSeconds = Double.POSITIVE_INFINITY;
      }
   }

   public interface Listener {
      void onStart(CloverLuckEquipmentAudioRules.Bed var1, double var2);

      void onStop(CloverLuckEquipmentAudioRules.Bed var1, double var2, boolean var4);
   }

   public static enum State {
      OFF(null),
      BOOTS("luck_thunder_god_boots"),
      GLOVES("luck_thunder_god_gloves"),
      BOTH("luck_full_charge");

      @Nullable
      private final String heldKey;

      private State(@Nullable String heldKey) {
         this.heldKey = heldKey;
      }

      @Nullable
      public String heldKey() {
         return this.heldKey;
      }

      public static CloverLuckEquipmentAudioRules.State of(boolean boots, boolean gloves) {
         if (boots && gloves) {
            return BOTH;
         } else if (boots) {
            return BOOTS;
         } else {
            return gloves ? GLOVES : OFF;
         }
      }
   }
}
