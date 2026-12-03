package com.jojo.mod.client.sound;

import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance.Attenuation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;

final class TuskFollowingSoundInstance extends AbstractTickableSoundInstance {
   private final Entity source;

   TuskFollowingSoundInstance(SoundEvent sound, Entity source, float volume, float pitch) {
      super(sound, SoundSource.PLAYERS, RandomSource.create());
      this.source = source;
      this.volume = Math.max(0.0F, volume);
      this.pitch = Math.max(0.01F, pitch);
      this.looping = false;
      this.delay = 0;
      this.attenuation = Attenuation.LINEAR;
      this.relative = false;
      this.updatePosition();
   }

   public void tick() {
      if (this.source != null && !this.source.isRemoved()) {
         this.updatePosition();
      } else {
         this.stop();
      }
   }

   private void updatePosition() {
      if (this.source != null) {
         this.x = this.source.getX();
         this.y = this.source.getY() + (double)this.source.getBbHeight() * 0.5;
         this.z = this.source.getZ();
      }
   }
}
