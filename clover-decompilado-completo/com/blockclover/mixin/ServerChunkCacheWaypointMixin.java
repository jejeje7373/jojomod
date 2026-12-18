package com.blockclover.mixin;

import com.blockclover.performance.LocatorOptimization;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.waypoints.ServerWaypointManager;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin({ServerChunkCache.class})
abstract class ServerChunkCacheWaypointMixin {
   @Shadow
   @Final
   public ServerLevel level;

   @Redirect(
      method = {"move(Lnet/minecraft/server/level/ServerPlayer;)V"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/server/level/ServerPlayer;isReceivingWaypoints()Z"
      )
   )
   private boolean blockclover$skipIdleChunkMove(ServerPlayer player) {
      return ((LocatorOptimization.FastWaypoints)this.level.getWaypointManager()).blockclover$shouldTrackPlayerMove(player);
   }

   @Redirect(
      method = {"move(Lnet/minecraft/server/level/ServerPlayer;)V"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/server/waypoints/ServerWaypointManager;updatePlayer(Lnet/minecraft/server/level/ServerPlayer;)V"
      )
   )
   private void blockclover$markChunkMove(ServerWaypointManager manager, ServerPlayer player) {
      ((LocatorOptimization.FastWaypoints)manager).blockclover$markPlayerDirty(player);
   }
}
