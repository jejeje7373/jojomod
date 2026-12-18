package com.blockclover.mixin;

import com.blockclover.client.combat.ClientHitFeel;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin({LivingEntityRenderer.class})
abstract class HitFeelOverlayMixin {
   @Inject(
      method = {"getOverlayCoords"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private static void blockclover$hitFlash(LivingEntityRenderState state, float whiteOverlayProgress, CallbackInfoReturnable<Integer> cir) {
      if (ClientHitFeel.flashing()) {
         int overlay = ClientHitFeel.flashOverlay(state);
         if (overlay != 0) {
            cir.setReturnValue(overlay);
         }
      }
   }
}
