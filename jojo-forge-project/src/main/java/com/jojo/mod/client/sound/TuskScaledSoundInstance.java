package com.jojo.mod.client.sound;

import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.resources.sounds.TickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance.Attenuation;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;

class TuskScaledSoundInstance implements SoundInstance {
   protected final SoundInstance delegate;
   private final float volumeScale;

   TuskScaledSoundInstance(SoundInstance delegate, float volumeScale) {
      this.delegate = delegate;
      this.volumeScale = Math.max(0.0F, volumeScale);
   }

   static SoundInstance wrap(SoundInstance sound, float volumeScale) {
      return (SoundInstance)(sound instanceof TickableSoundInstance tickable
         ? new TuskScaledSoundInstance.Tickable(tickable, volumeScale)
         : new TuskScaledSoundInstance(sound, volumeScale));
   }

   public ResourceLocation getLocation() {
      return this.delegate.getLocation();
   }

   public WeighedSoundEvents resolve(SoundManager soundManager) {
      return this.delegate.resolve(soundManager);
   }

   public Sound getSound() {
      return this.delegate.getSound();
   }

   public SoundSource getSource() {
      return this.delegate.getSource();
   }

   public boolean isLooping() {
      return this.delegate.isLooping();
   }

   public boolean isRelative() {
      return this.delegate.isRelative();
   }

   public int getDelay() {
      return this.delegate.getDelay();
   }

   public float getVolume() {
      return this.delegate.getVolume() * this.volumeScale;
   }

   public float getPitch() {
      return this.delegate.getPitch();
   }

   public double getX() {
      return this.delegate.getX();
   }

   public double getY() {
      return this.delegate.getY();
   }

   public double getZ() {
      return this.delegate.getZ();
   }

   public Attenuation getAttenuation() {
      return this.delegate.getAttenuation();
   }

   public boolean canStartSilent() {
      return this.delegate.canStartSilent();
   }

   public boolean canPlaySound() {
      return this.delegate.canPlaySound();
   }

   private static final class Tickable extends TuskScaledSoundInstance implements TickableSoundInstance {
      private final TickableSoundInstance tickableDelegate;

      private Tickable(TickableSoundInstance delegate, float volumeScale) {
         super(delegate, volumeScale);
         this.tickableDelegate = delegate;
      }

      public boolean isStopped() {
         return this.tickableDelegate.isStopped();
      }

      public void tick() {
         this.tickableDelegate.tick();
      }
   }
}
