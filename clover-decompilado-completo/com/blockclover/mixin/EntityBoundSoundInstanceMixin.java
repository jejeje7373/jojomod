package com.blockclover.mixin;

import com.blockclover.client.audio.CloverLocalAudio;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.EntityBoundSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance.Attenuation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({EntityBoundSoundInstance.class})
abstract class EntityBoundSoundInstanceMixin extends AbstractTickableSoundInstance {
   @Shadow
   @Final
   private Entity entity;

   private EntityBoundSoundInstanceMixin(SoundEvent event, SoundSource source, RandomSource random) {
      super(event, source, random);
   }

   @Inject(
      method = {"<init>"},
      at = {@At("RETURN")}
   )
   private void blockclover$centerLocalPlayerEntitySound(CallbackInfo ci) {
      if (CloverLocalAudio.isLocalPlayer(this.entity)) {
         this.relative = true;
         this.attenuation = Attenuation.NONE;
         this.x = 0.0;
         this.y = 0.0;
         this.z = 0.0;
      }
   }

   @Inject(
      method = {"tick()V"},
      at = {@At("RETURN")}
   )
   private void blockclover$keepCentered(CallbackInfo ci) {
      if (this.relative) {
         this.x = 0.0;
         this.y = 0.0;
         this.z = 0.0;
      }
   }
}
