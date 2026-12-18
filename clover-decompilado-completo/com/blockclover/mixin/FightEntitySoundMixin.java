package com.blockclover.mixin;

import com.blockclover.encounter.FightCueOrigin;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;

@Mixin({Entity.class})
abstract class FightEntitySoundMixin {
   @WrapMethod(
      method = {"playSound(Lnet/minecraft/sounds/SoundEvent;FF)V"}
   )
   private void blockclover$actor(SoundEvent sound, float volume, float pitch, Operation<Void> original) {
      Entity entity = (Entity)this;
      if (entity.level() instanceof ServerLevel) {
         FightCueOrigin.run(entity, () -> original.call(new Object[]{sound, volume, pitch}));
      } else {
         original.call(new Object[]{sound, volume, pitch});
      }
   }
}
