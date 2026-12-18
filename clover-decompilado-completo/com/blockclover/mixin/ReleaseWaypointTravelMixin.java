package com.blockclover.mixin;

import com.blockclover.client.release.ReleaseMapOverlay;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(
   targets = {"xaero.hud.minimap.waypoint.WaypointTeleport"},
   remap = false
)
abstract class ReleaseWaypointTravelMixin {
   @Inject(
      method = {"teleportToWaypoint(Lxaero/common/minimap/waypoints/Waypoint;Lxaero/hud/minimap/world/MinimapWorld;Lnet/minecraft/client/gui/screens/Screen;Z)V"},
      at = {@At("HEAD")},
      cancellable = true,
      require = 0
   )
   private void blockclover$blockClosedLocation(@Coerce Object point, @Coerce Object world, Screen screen, boolean anyway, CallbackInfo ci) {
      if (ReleaseMapOverlay.hidden(point)) {
         ci.cancel();
      }
   }
}
