package com.blockclover.mixin;

import com.blockclover.performance.LocatorOptimization;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.waypoints.ServerWaypointManager;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.waypoints.WaypointTransmitter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin({Entity.class})
abstract class EntityWaypointThrottleMixin {
   @Shadow
   private Level level;

   @Redirect(
      method = {"setPosRaw(DDD)V"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/waypoints/WaypointTransmitter;isTransmittingWaypoint()Z"
      )
   )
   private boolean blockclover$skipIdleWaypointMove(WaypointTransmitter waypoint) {
      return ((LocatorOptimization.FastWaypoints)((ServerLevel)this.level).getWaypointManager()).blockclover$shouldTrackWaypointMove(waypoint);
   }

   @Redirect(
      method = {"setPosRaw(DDD)V"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/server/waypoints/ServerWaypointManager;updateWaypoint(Lnet/minecraft/world/waypoints/WaypointTransmitter;)V"
      )
   )
   private void blockclover$markWaypointMove(ServerWaypointManager manager, WaypointTransmitter waypoint) {
      ((LocatorOptimization.FastWaypoints)manager).blockclover$markWaypointDirty(waypoint);
   }

   @Redirect(
      method = {"setPosRaw(DDD)V"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/server/level/ServerPlayer;isReceivingWaypoints()Z"
      )
   )
   private boolean blockclover$skipIdlePlayerMove(ServerPlayer player) {
      return ((LocatorOptimization.FastWaypoints)((ServerLevel)this.level).getWaypointManager()).blockclover$shouldTrackPlayerMove(player);
   }

   @Redirect(
      method = {"setPosRaw(DDD)V"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/server/waypoints/ServerWaypointManager;updatePlayer(Lnet/minecraft/server/level/ServerPlayer;)V"
      )
   )
   private void blockclover$markPlayerMove(ServerWaypointManager manager, ServerPlayer player) {
      ((LocatorOptimization.FastWaypoints)manager).blockclover$markPlayerDirty(player);
   }
}
