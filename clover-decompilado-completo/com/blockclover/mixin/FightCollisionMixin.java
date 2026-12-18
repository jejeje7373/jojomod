package com.blockclover.mixin;

import com.blockclover.encounter.FightGroups;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin({Entity.class})
abstract class FightCollisionMixin {
   @Inject(
      method = {"push(Lnet/minecraft/world/entity/Entity;)V"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void blockclover$separatePush(Entity other, CallbackInfo ci) {
      if (!FightGroups.canInteract((Entity)this, other)) {
         ci.cancel();
      }
   }

   @Inject(
      method = {"canCollideWith"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void blockclover$separateBodies(Entity other, CallbackInfoReturnable<Boolean> ci) {
      if (!FightGroups.canInteract((Entity)this, other)) {
         ci.setReturnValue(false);
      }
   }
}
