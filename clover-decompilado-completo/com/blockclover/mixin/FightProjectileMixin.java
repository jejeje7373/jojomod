package com.blockclover.mixin;

import com.blockclover.encounter.FightGroups;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Projectile;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin({Projectile.class})
abstract class FightProjectileMixin {
   @Inject(
      method = {"canHitEntity"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void blockclover$passThroughStrangers(Entity target, CallbackInfoReturnable<Boolean> ci) {
      if (!FightGroups.canInteract((Projectile)this, target)) {
         ci.setReturnValue(false);
      }
   }
}
