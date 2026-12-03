package com.jojo.mod.mixin.client;

import com.jojo.mod.client.stand.ClientTimeStopState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({LivingEntity.class})
public abstract class LivingEntityTimeStopInterpolationMixin {
   @Inject(
      method = {"lerpHeadTo"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void jojo$freezeHeadInterpolation(float yaw, int steps, CallbackInfo ci) {
      if (ClientTimeStopState.shouldFreezeEntity((Entity)(Object)this)) {
         ci.cancel();
      }
   }
}
