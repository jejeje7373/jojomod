package com.jojo.mod.client.sound;

import net.minecraft.client.resources.sounds.AbstractSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance.Attenuation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

final class TuskFixedSoundInstance extends AbstractSoundInstance {
   TuskFixedSoundInstance(SoundEvent sound, Vec3 position, float volume, float pitch) {
      super(sound, SoundSource.PLAYERS, RandomSource.create());
      Vec3 safePosition = position == null ? Vec3.ZERO : position;
      this.x = safePosition.x;
      this.y = safePosition.y;
      this.z = safePosition.z;
      this.volume = Math.max(0.0F, volume);
      this.pitch = Math.max(0.01F, pitch);
      this.looping = false;
      this.delay = 0;
      this.attenuation = Attenuation.LINEAR;
      this.relative = false;
   }
}
