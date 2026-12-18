package com.blockclover.mixin;

import com.blockclover.audio.CloverPlayerSounds;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({Player.class})
abstract class PlayerServerSoundMixin {
   @Inject(
      method = {"playServerSideSound(Lnet/minecraft/sounds/SoundEvent;)V"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void blockclover$centerOwnAttackSound(SoundEvent sound, CallbackInfo ci) {
      Player self = (Player)this;
      if (self instanceof ServerPlayer player) {
         ServerLevel var6 = player.level();
         if (var6 instanceof ServerLevel) {
            CloverPlayerSounds.play(var6, player, player.position(), sound, player.getSoundSource(), 1.0F, 1.0F);
            ci.cancel();
         }
      }
   }

   @Redirect(
      method = {"deflectProjectile(Lnet/minecraft/world/entity/Entity;)Z"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/level/Level;playSound(Lnet/minecraft/world/entity/Entity;DDDLnet/minecraft/sounds/SoundEvent;Lnet/minecraft/sounds/SoundSource;)V"
      )
   )
   private void blockclover$centerOwnDeflectSound(Level level, @Nullable Entity except, double x, double y, double z, SoundEvent sound, SoundSource source) {
      Player self = (Player)this;
      if (except == null && self instanceof ServerPlayer player && level instanceof ServerLevel serverLevel) {
         CloverPlayerSounds.play(serverLevel, player, new Vec3(x, y, z), sound, source, 1.0F, 1.0F);
      } else {
         level.playSound(except, x, y, z, sound, source);
      }
   }
}
