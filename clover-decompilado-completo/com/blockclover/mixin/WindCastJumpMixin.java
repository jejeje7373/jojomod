package com.blockclover.mixin;

import com.blockclover.magic.CloverCastService;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({LivingEntity.class})
abstract class WindCastJumpMixin {
   @Inject(
      method = {"jumpFromGround"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void blockclover$windCastJump(CallbackInfo ci) {
      if (CloverCastService.locksWindJump((LivingEntity)this)) {
         ci.cancel();
      }
   }
}
