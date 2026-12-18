package com.blockclover.performance;

import java.util.List;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.waypoints.ServerWaypointManager;
import net.minecraft.world.waypoints.WaypointTransmitter;
import net.neoforged.neoforge.common.NeoForge;

public final class LocatorOptimization {
   private LocatorOptimization() {
   }

   static void register() {
      NeoForge.EVENT_BUS.addListener(event -> {
         for (ServerLevel level : event.getServer().getAllLevels()) {
            ((LocatorOptimization.FastWaypoints)level.getWaypointManager()).blockclover$flushDirty(level, level.getGameTime());
         }
      });
   }

   public static void partyChanged(List<ServerPlayer> affected) {
      for (ServerPlayer member : affected) {
         if (member.connection != null && !member.isRemoved()) {
            ServerWaypointManager waypoints = member.level().getWaypointManager();
            if (member.isReceivingWaypoints()) {
               waypoints.updatePlayer(member);
            }

            if (member.isTransmittingWaypoint()) {
               waypoints.updateWaypoint(member);
            }
         }
      }
   }

   public static boolean allowedAudience(boolean partyOnly, boolean transmitterIsPlayer, boolean sameParty) {
      return !partyOnly || !transmitterIsPlayer || sameParty;
   }

   public static boolean shouldFlush(long gameTime, int intervalTicks) {
      return intervalTicks <= 1 || Math.floorMod(gameTime, intervalTicks) == 0;
   }

   public interface FastWaypoints {
      boolean blockclover$shouldTrackWaypointMove(WaypointTransmitter var1);

      boolean blockclover$shouldTrackPlayerMove(ServerPlayer var1);

      void blockclover$markWaypointDirty(WaypointTransmitter var1);

      void blockclover$markPlayerDirty(ServerPlayer var1);

      void blockclover$flushDirty(ServerLevel var1, long var2);

      int blockclover$connectionCount();
   }
}
