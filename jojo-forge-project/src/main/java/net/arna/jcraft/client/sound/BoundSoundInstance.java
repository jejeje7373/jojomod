package net.arna.jcraft.client.sound;

import net.arna.jcraft.api.stand.StandEntity;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

public class BoundSoundInstance extends AbstractTickableSoundInstance {
   private final long id;
   @Nullable
   private LivingEntity boundEntity;
   private final float originalVolume;

   public BoundSoundInstance(long id, LivingEntity boundEntity, SoundEvent soundEvent, SoundSource soundSource, float volume, float pitch) {
      super(soundEvent, soundSource, RandomSource.create());
      this.id = id;
      this.boundEntity = boundEntity;
      this.volume = volume;
      this.originalVolume = volume;
      this.pitch = pitch;
      Vec3 pos = boundEntity.position();
      this.x = pos.x;
      this.y = pos.y;
      this.z = pos.z;
   }

   public BoundSoundInstance(long id, Vec3 boundPosition, SoundEvent soundEvent, SoundSource soundSource, float volume, float pitch) {
      super(soundEvent, soundSource, RandomSource.create());
      this.id = id;
      this.boundEntity = null;
      this.volume = volume;
      this.originalVolume = volume;
      this.pitch = pitch;
      this.x = boundPosition.x;
      this.y = boundPosition.y;
      this.z = boundPosition.z;
   }

   public void tick() {
      if (this.boundEntity != null) {
         if (!this.boundEntity.isAlive()
            || this.boundEntity.isRemoved()
            || this.boundEntity instanceof StandEntity<?, ?> s && (s.getUser() == null || !s.getUser().isAlive() || s.getUser().isRemoved())) {
            label26:
            if (!BoundSoundClient.isPendingRemoval(this.boundEntity)) {
               if (this.boundEntity instanceof StandEntity<?, ?> sx && sx.getUser() != null && BoundSoundClient.isPendingRemoval(sx.getUser())) {
                  break label26;
               }

               this.stop();
               return;
            }

            this.volume = 0.0F;
         } else {
            this.volume = this.originalVolume;
            Vec3 pos = this.boundEntity.position();
            this.x = pos.x;
            this.y = pos.y;
            this.z = pos.z;
         }
      }
   }

   public boolean canPlaySound() {
      return !this.isStopped();
   }

   public void cancel() {
      this.stop();
   }

   public long getId() {
      return this.id;
   }

   @Nullable
   public LivingEntity getBoundEntity() {
      return this.boundEntity;
   }

   public void setBoundEntity(@Nullable LivingEntity boundEntity) {
      this.boundEntity = boundEntity;
   }
}
