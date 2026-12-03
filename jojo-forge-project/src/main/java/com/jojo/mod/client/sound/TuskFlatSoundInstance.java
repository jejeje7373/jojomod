package com.jojo.mod.client.sound;

import net.minecraft.client.resources.sounds.AbstractSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance.Attenuation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;

final class TuskFlatSoundInstance extends AbstractSoundInstance {
   TuskFlatSoundInstance(SoundEvent sound, float volume, float pitch) {
      super(sound, SoundSource.PLAYERS, RandomSource.create());
      this.x = 0.0;
      this.y = 0.0;
      this.z = 0.0;
      this.volume = Math.max(0.0F, volume);
      this.pitch = Math.max(0.01F, pitch);
      this.looping = false;
      this.delay = 0;
      this.attenuation = Attenuation.NONE;
      this.relative = true;
   }
}
