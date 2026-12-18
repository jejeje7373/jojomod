package com.blockclover.mixin;

import com.blockclover.client.release.ClientReleaseGate;
import com.blockclover.client.release.ReleaseMapOverlay;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(
   targets = {"xaero.common.minimap.render.MinimapSafeModeRenderer"},
   remap = false
)
abstract class ReleaseSafeMinimapMixin {
   @Inject(
      method = {"getLoadedBlockColor"},
      at = {@At("HEAD")},
      cancellable = true,
      require = 0
   )
   private void blockclover$hideSample(
      @Coerce Object session, @Coerce Object processor, int[] rgb, int x, int z, int level, int brightness, boolean shaded, CallbackInfo ci
   ) {
      if (!ClientReleaseGate.allows(x, z) && ReleaseMapOverlay.inHage()) {
         rgb[0] = rgb[1] = rgb[2] = 1;
         ci.cancel();
      }
   }
}
