package com.jojo.mod.mixin.client;

import com.jojo.mod.client.stand.ClientTimeStopState;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({Entity.class})
public abstract class EntityTimeStopInterpolationMixin {
   @Inject(
      method = {"lerpTo"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void jojo$freezePositionInterpolation(double x, double y, double z, float yaw, float pitch, int steps, boolean teleport, CallbackInfo ci) {
      if (ClientTimeStopState.shouldFreezeEntity((Entity)(Object)this)) {
         ci.cancel();
      }
   }

   @Inject(
      method = {"lerpMotion"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void jojo$freezeMotionInterpolation(double x, double y, double z, CallbackInfo ci) {
      if (ClientTimeStopState.shouldFreezeEntity((Entity)(Object)this)) {
         ci.cancel();
      }
   }
}
