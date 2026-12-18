package com.blockclover.mixin;

import com.blockclover.client.release.ReleaseMapOverlay;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(
   targets = {"xaero.common.gui.GuiWaypoints"},
   remap = false
)
abstract class ReleaseWaypointListMixin {
   @Inject(
      method = {"getWaypointFilterMatch"},
      at = {@At("HEAD")},
      cancellable = true,
      require = 0
   )
   private void blockclover$filterLocations(@Coerce Object point, CallbackInfoReturnable<Integer> ci) {
      if (ReleaseMapOverlay.hidden(point)) {
         ci.setReturnValue(-1);
      }
   }
}
