package net.samuel.softandwet.util;

import dev.architectury.registry.registries.RegistrySupplier;
import net.arna.jcraft.api.misc.BoundSoundPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

public final class PositionalSounds {
   private PositionalSounds() {
   }

   public static void play(Entity source, RegistrySupplier<SoundEvent> sound) {
      if (!source.level().isClientSide()) {
         if (source instanceof LivingEntity living) {
            BoundSoundPlayer.playSoundFrom(living, (SoundEvent)sound.get(), SoundSource.PLAYERS, 1.0F, 1.0F);
         } else {
            source.level().playSound(null, source.getX(), source.getY(), source.getZ(), (SoundEvent)sound.get(), SoundSource.PLAYERS, 1.0F, 1.0F);
         }
      }
   }
}
