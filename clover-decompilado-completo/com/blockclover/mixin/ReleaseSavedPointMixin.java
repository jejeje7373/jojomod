package com.blockclover.mixin;

import com.blockclover.client.release.ReleaseMapOverlay;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

@Pseudo
@Mixin(
   targets = {"xaero.common.minimap.waypoints.Waypoint"},
   remap = false
)
abstract class ReleaseSavedPointMixin implements ReleaseMapOverlay.SavedPoint {
}
