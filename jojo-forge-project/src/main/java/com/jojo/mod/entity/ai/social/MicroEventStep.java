package com.jojo.mod.entity.ai.social;

import java.util.function.Consumer;
import javax.annotation.Nullable;
import net.minecraft.core.particles.ParticleOptions;

/**
 * Immutable step in an NPC social micro-event timeline.
 */
public record MicroEventStep(
   int speakerIndex,
   int listenerIndex,
   String line,
   int bubbleDurationTicks,
   int delayAfterTicks,
   boolean sendNearbyChat,
   @Nullable ParticleOptions particle,
   int particleCount,
   float voicePitchMultiplier,
   boolean swingArm,
   boolean jump,
   @Nullable Consumer<ActiveSocialEvent> onExecute
) {
   public static Builder builder(int speakerIndex, int listenerIndex, String line) {
      return new Builder(speakerIndex, listenerIndex, line);
   }

   public static final class Builder {
      private final int speakerIndex;
      private final int listenerIndex;
      private final String line;
      private int bubbleDurationTicks = 75;
      private int delayAfterTicks = 48;
      private boolean sendNearbyChat = true;
      @Nullable
      private ParticleOptions particle;
      private int particleCount = 0;
      private float voicePitchMultiplier = 1.0F;
      private boolean swingArm = true;
      private boolean jump = false;
      @Nullable
      private Consumer<ActiveSocialEvent> onExecute;

      private Builder(int speakerIndex, int listenerIndex, String line) {
         this.speakerIndex = speakerIndex;
         this.listenerIndex = listenerIndex;
         this.line = line == null ? "" : line;
      }

      public Builder bubbleDuration(int ticks) {
         this.bubbleDurationTicks = Math.max(20, ticks);
         return this;
      }

      public Builder delayAfter(int ticks) {
         this.delayAfterTicks = Math.max(10, ticks);
         return this;
      }

      public Builder nearbyChat(boolean send) {
         this.sendNearbyChat = send;
         return this;
      }

      public Builder particle(@Nullable ParticleOptions particle, int count) {
         this.particle = particle;
         this.particleCount = Math.max(0, count);
         return this;
      }

      public Builder pitch(float multiplier) {
         this.voicePitchMultiplier = multiplier;
         return this;
      }

      public Builder swingArm(boolean swing) {
         this.swingArm = swing;
         return this;
      }

      public Builder jump(boolean jump) {
         this.jump = jump;
         return this;
      }

      public Builder onExecute(@Nullable Consumer<ActiveSocialEvent> action) {
         this.onExecute = action;
         return this;
      }

      public MicroEventStep build() {
         return new MicroEventStep(
            this.speakerIndex,
            this.listenerIndex,
            this.line,
            this.bubbleDurationTicks,
            this.delayAfterTicks,
            this.sendNearbyChat,
            this.particle,
            this.particleCount,
            this.voicePitchMultiplier,
            this.swingArm,
            this.jump,
            this.onExecute
         );
      }
   }
}
