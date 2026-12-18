package com.blockclover.mixin;

import com.blockclover.client.release.ClientReleaseGate;
import com.blockclover.client.release.ReleaseMapOverlay;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(
   targets = {"xaero.map.mods.gui.WaypointReader", "xaero.hud.minimap.waypoint.render.WaypointMapRenderReader", "xaero.hud.minimap.waypoint.render.world.WaypointWorldRenderReader"},
   remap = false
)
abstract class ReleaseMapWaypointMixin implements ReleaseMapOverlay.WaypointReader {
   @Inject(
      method = {"isHidden(Lxaero/map/mods/gui/Waypoint;Lxaero/map/mods/gui/WaypointRenderContext;)Z", "isHidden(Lxaero/common/minimap/waypoints/Waypoint;Lxaero/hud/minimap/waypoint/render/WaypointMapRenderContext;)Z", "isHidden(Lxaero/common/minimap/waypoints/Waypoint;Lxaero/hud/minimap/waypoint/render/world/WaypointWorldRenderContext;)Z"},
      at = {@At("HEAD")},
      cancellable = true,
      require = 0
   )
   private void blockclover$hideClosedWaypoint(@Coerce Object point, @Coerce Object context, CallbackInfoReturnable<Boolean> ci) {
      if (ReleaseMapOverlay.inHage() && !ClientReleaseGate.allows(this.getRenderX(point, context, 0.0F), this.getRenderZ(point, context, 0.0F))) {
         ci.setReturnValue(true);
      }
   }
}
