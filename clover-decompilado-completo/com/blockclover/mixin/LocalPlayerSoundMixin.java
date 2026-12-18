package com.blockclover.mixin;

import com.blockclover.client.audio.CloverLocalAudio;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin({LocalPlayer.class})
abstract class LocalPlayerSoundMixin {
   @Redirect(
      method = {"playSound(Lnet/minecraft/sounds/SoundEvent;FF)V"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/level/Level;playLocalSound(DDDLnet/minecraft/sounds/SoundEvent;Lnet/minecraft/sounds/SoundSource;FFZ)V"
      )
   )
   private void blockclover$centerOwnSound(
      Level level, double x, double y, double z, SoundEvent sound, SoundSource source, float volume, float pitch, boolean distanceDelay
   ) {
      CloverLocalAudio.play(sound, source, volume, pitch);
   }
}
