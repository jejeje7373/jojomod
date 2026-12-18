package com.blockclover.mixin;

import com.blockclover.config.CloverServerConfig;
import com.blockclover.party.Parties;
import com.blockclover.performance.LocatorOptimization;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Map.Entry;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.waypoints.ServerWaypointManager;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.waypoints.WaypointTransmitter;
import net.minecraft.world.waypoints.WaypointTransmitter.Connection;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({ServerWaypointManager.class})
abstract class ServerWaypointManagerMixin implements LocatorOptimization.FastWaypoints {
   @Shadow
   @Final
   private Set<WaypointTransmitter> waypoints;
   @Shadow
   @Final
   private Set<ServerPlayer> players;
   @Unique
   private final Map<ServerPlayer, Map<WaypointTransmitter, Connection>> blockclover$byPlayer = new HashMap<>();
   @Unique
   private final Map<WaypointTransmitter, Map<ServerPlayer, Connection>> blockclover$byWaypoint = new HashMap<>();
   @Unique
   private final Set<WaypointTransmitter> blockclover$nonPlayerWaypoints = new HashSet<>();
   @Unique
   private final Set<ServerPlayer> blockclover$dirtyPlayers = new HashSet<>();
   @Unique
   private final Set<WaypointTransmitter> blockclover$dirtyWaypoints = new HashSet<>();
   @Unique
   private boolean blockclover$locatorEnabled = true;
   @Unique
   private boolean blockclover$lastPartyOnly = true;

   @Inject(
      method = {"trackWaypoint(Lnet/minecraft/world/waypoints/WaypointTransmitter;)V"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void blockclover$trackWaypoint(WaypointTransmitter waypoint, CallbackInfo ci) {
      this.waypoints.add(waypoint);
      boolean isPlayer = waypoint instanceof ServerPlayer;
      if (!isPlayer) {
         this.blockclover$nonPlayerWaypoints.add(waypoint);
      }

      if (this.blockclover$locatorActiveFor(waypoint)) {
         boolean partyOnly = CloverServerConfig.locatorPartyOnly();
         if (partyOnly && isPlayer) {
            ServerPlayer source = (ServerPlayer)waypoint;

            for (ServerPlayer member : Parties.members(source)) {
               if (member != source && member.level() == source.level() && this.players.contains(member)) {
                  this.blockclover$createConn(member, source);
               }
            }
         } else {
            for (ServerPlayer player : this.players) {
               this.blockclover$createConn(player, waypoint);
            }
         }
      }

      ci.cancel();
   }

   @Inject(
      method = {"updateWaypoint(Lnet/minecraft/world/waypoints/WaypointTransmitter;)V"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void blockclover$updateWaypoint(WaypointTransmitter waypoint, CallbackInfo ci) {
      this.blockclover$dirtyWaypoints.remove(waypoint);
      if (!this.waypoints.contains(waypoint)) {
         ci.cancel();
      } else if (!this.blockclover$locatorActiveFor(waypoint)) {
         ci.cancel();
      } else {
         boolean partyOnly = CloverServerConfig.locatorPartyOnly();
         boolean isPlayer = waypoint instanceof ServerPlayer;
         Map<ServerPlayer, Connection> existing = this.blockclover$byWaypoint.get(waypoint);
         if (existing != null && !existing.isEmpty()) {
            for (Entry<ServerPlayer, Connection> entry : new ArrayList<>(existing.entrySet())) {
               ServerPlayer viewer = entry.getKey();
               Connection conn = entry.getValue();
               if (partyOnly && isPlayer && !Parties.together(viewer, (ServerPlayer)waypoint)) {
                  conn.disconnect();
                  this.blockclover$removeConn(viewer, waypoint);
               } else {
                  this.blockclover$updateConn(viewer, waypoint, conn);
               }
            }
         }

         Map<ServerPlayer, Connection> current = this.blockclover$byWaypoint.get(waypoint);
         if (partyOnly && isPlayer) {
            ServerPlayer source = (ServerPlayer)waypoint;

            for (ServerPlayer member : Parties.members(source)) {
               if (member != source && member.level() == source.level() && this.players.contains(member) && (current == null || !current.containsKey(member))) {
                  this.blockclover$createConn(member, source);
               }
            }
         } else {
            for (ServerPlayer player : this.players) {
               if (player != waypoint && (current == null || !current.containsKey(player))) {
                  this.blockclover$createConn(player, waypoint);
               }
            }
         }

         ci.cancel();
      }
   }

   @Inject(
      method = {"untrackWaypoint(Lnet/minecraft/world/waypoints/WaypointTransmitter;)V"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void blockclover$untrackWaypoint(WaypointTransmitter waypoint, CallbackInfo ci) {
      this.blockclover$dirtyWaypoints.remove(waypoint);
      this.blockclover$nonPlayerWaypoints.remove(waypoint);
      Map<ServerPlayer, Connection> viewers = this.blockclover$byWaypoint.remove(waypoint);
      if (viewers != null) {
         for (Entry<ServerPlayer, Connection> entry : viewers.entrySet()) {
            entry.getValue().disconnect();
            Map<WaypointTransmitter, Connection> row = this.blockclover$byPlayer.get(entry.getKey());
            if (row != null) {
               row.remove(waypoint);
               if (row.isEmpty()) {
                  this.blockclover$byPlayer.remove(entry.getKey());
               }
            }
         }
      }

      this.waypoints.remove(waypoint);
      ci.cancel();
   }

   @Inject(
      method = {"addPlayer"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void blockclover$addPlayer(ServerPlayer player, CallbackInfo ci) {
      this.players.add(player);
      boolean enabled = (Boolean)player.level().getGameRules().get(GameRules.LOCATOR_BAR);
      this.blockclover$locatorEnabled = enabled;
      if (enabled) {
         boolean partyOnly = CloverServerConfig.locatorPartyOnly();
         if (partyOnly) {
            for (WaypointTransmitter wp : this.blockclover$nonPlayerWaypoints) {
               this.blockclover$createConn(player, wp);
            }

            for (ServerPlayer member : Parties.members(player)) {
               if (member != player && member.level() == player.level() && this.waypoints.contains(member)) {
                  this.blockclover$createConn(player, member);
               }
            }
         } else {
            for (WaypointTransmitter wp : this.waypoints) {
               this.blockclover$createConn(player, wp);
            }
         }
      }

      if (player.isTransmittingWaypoint()) {
         ((ServerWaypointManager)this).trackWaypoint(player);
      }

      ci.cancel();
   }

   @Inject(
      method = {"updatePlayer"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void blockclover$updatePlayer(ServerPlayer player, CallbackInfo ci) {
      this.blockclover$dirtyPlayers.remove(player);
      if (!this.players.contains(player)) {
         ci.cancel();
      } else {
         boolean enabled = (Boolean)player.level().getGameRules().get(GameRules.LOCATOR_BAR);
         this.blockclover$locatorEnabled = enabled;
         if (!enabled) {
            ci.cancel();
         } else {
            boolean partyOnly = CloverServerConfig.locatorPartyOnly();
            Map<WaypointTransmitter, Connection> existing = this.blockclover$byPlayer.get(player);
            if (existing != null && !existing.isEmpty()) {
               for (Entry<WaypointTransmitter, Connection> entry : new ArrayList<>(existing.entrySet())) {
                  WaypointTransmitter wp = entry.getKey();
                  Connection conn = entry.getValue();
                  if (partyOnly && wp instanceof ServerPlayer source && !Parties.together(player, source)) {
                     conn.disconnect();
                     this.blockclover$removeConn(player, wp);
                  } else {
                     this.blockclover$updateConn(player, wp, conn);
                  }
               }
            }

            Map<WaypointTransmitter, Connection> current = this.blockclover$byPlayer.get(player);
            if (partyOnly) {
               for (ServerPlayer member : Parties.members(player)) {
                  if (member != player
                     && member.level() == player.level()
                     && this.waypoints.contains(member)
                     && (current == null || !current.containsKey(member))) {
                     this.blockclover$createConn(player, member);
                  }
               }

               if (!this.blockclover$nonPlayerWaypoints.isEmpty()) {
                  for (WaypointTransmitter wp : this.blockclover$nonPlayerWaypoints) {
                     if (current == null || !current.containsKey(wp)) {
                        this.blockclover$createConn(player, wp);
                     }
                  }
               }
            } else {
               for (WaypointTransmitter wpx : this.waypoints) {
                  if (wpx != player && (current == null || !current.containsKey(wpx))) {
                     this.blockclover$createConn(player, wpx);
                  }
               }
            }

            ci.cancel();
         }
      }
   }

   @Inject(
      method = {"removePlayer"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void blockclover$removePlayer(ServerPlayer player, CallbackInfo ci) {
      this.blockclover$dirtyPlayers.remove(player);
      Map<WaypointTransmitter, Connection> row = this.blockclover$byPlayer.remove(player);
      if (row != null) {
         for (Entry<WaypointTransmitter, Connection> entry : row.entrySet()) {
            entry.getValue().disconnect();
            Map<ServerPlayer, Connection> col = this.blockclover$byWaypoint.get(entry.getKey());
            if (col != null) {
               col.remove(player);
               if (col.isEmpty()) {
                  this.blockclover$byWaypoint.remove(entry.getKey());
               }
            }
         }
      }

      ((ServerWaypointManager)this).untrackWaypoint(player);
      this.players.remove(player);
      ci.cancel();
   }

   @Inject(
      method = {"breakAllConnections"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void blockclover$breakAllConnections(CallbackInfo ci) {
      this.blockclover$locatorEnabled = false;
      this.blockclover$dirtyPlayers.clear();
      this.blockclover$dirtyWaypoints.clear();

      for (Map<WaypointTransmitter, Connection> row : this.blockclover$byPlayer.values()) {
         for (Connection conn : row.values()) {
            conn.disconnect();
         }
      }

      this.blockclover$byPlayer.clear();
      this.blockclover$byWaypoint.clear();
      ci.cancel();
   }

   @Inject(
      method = {"remakeConnections"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void blockclover$remakeConnections(WaypointTransmitter waypoint, CallbackInfo ci) {
      this.blockclover$dirtyWaypoints.remove(waypoint);
      if (!this.blockclover$locatorActiveFor(waypoint)) {
         ci.cancel();
      } else {
         boolean partyOnly = CloverServerConfig.locatorPartyOnly();
         if (partyOnly && waypoint instanceof ServerPlayer source) {
            Map<ServerPlayer, Connection> existing = this.blockclover$byWaypoint.get(source);
            if (existing != null && !existing.isEmpty()) {
               for (Entry<ServerPlayer, Connection> entry : new ArrayList<>(existing.entrySet())) {
                  if (!Parties.together((Entity)entry.getKey(), source)) {
                     entry.getValue().disconnect();
                     this.blockclover$removeConn(entry.getKey(), source);
                  }
               }
            }

            for (ServerPlayer member : Parties.members(source)) {
               if (member != source && member.level() == source.level() && this.players.contains(member)) {
                  this.blockclover$createConn(member, source);
               }
            }
         } else {
            for (ServerPlayer player : this.players) {
               this.blockclover$createConn(player, waypoint);
            }
         }

         ci.cancel();
      }
   }

   @Override
   public boolean blockclover$shouldTrackWaypointMove(WaypointTransmitter waypoint) {
      return this.blockclover$locatorEnabled && this.waypoints.contains(waypoint)
         ? !(CloverServerConfig.locatorPartyOnly() && waypoint instanceof ServerPlayer player)
            || !Parties.partyId(player).isEmpty()
            || this.blockclover$byWaypoint.containsKey(player)
         : false;
   }

   @Override
   public boolean blockclover$shouldTrackPlayerMove(ServerPlayer player) {
      return !this.blockclover$locatorEnabled || !this.players.contains(player)
         ? false
         : !CloverServerConfig.locatorPartyOnly()
            || !Parties.partyId(player).isEmpty()
            || !this.blockclover$nonPlayerWaypoints.isEmpty()
            || this.blockclover$byPlayer.containsKey(player);
   }

   @Override
   public void blockclover$markWaypointDirty(WaypointTransmitter waypoint) {
      this.blockclover$dirtyWaypoints.add(waypoint);
   }

   @Override
   public void blockclover$markPlayerDirty(ServerPlayer player) {
      this.blockclover$dirtyPlayers.add(player);
   }

   @Override
   public int blockclover$connectionCount() {
      int total = 0;

      for (Map<WaypointTransmitter, Connection> row : this.blockclover$byPlayer.values()) {
         total += row.size();
      }

      return total;
   }

   @Override
   public void blockclover$flushDirty(ServerLevel level, long gameTime) {
      boolean enabled = (Boolean)level.getGameRules().get(GameRules.LOCATOR_BAR);
      this.blockclover$locatorEnabled = enabled;
      if (!enabled) {
         this.blockclover$dirtyPlayers.clear();
         this.blockclover$dirtyWaypoints.clear();
      } else {
         boolean partyOnly = CloverServerConfig.locatorPartyOnly();
         if (partyOnly != this.blockclover$lastPartyOnly) {
            this.blockclover$lastPartyOnly = partyOnly;
            this.blockclover$dirtyPlayers.clear();
            this.blockclover$dirtyWaypoints.clear();
            ServerWaypointManager self = (ServerWaypointManager)this;

            for (ServerPlayer player : List.copyOf(this.players)) {
               self.updatePlayer(player);
            }
         } else if (!this.blockclover$dirtyWaypoints.isEmpty() || !this.blockclover$dirtyPlayers.isEmpty()) {
            if (LocatorOptimization.shouldFlush(gameTime, CloverServerConfig.locatorUpdateIntervalTicks())) {
               ServerWaypointManager self = (ServerWaypointManager)this;
               if (!this.blockclover$dirtyWaypoints.isEmpty()) {
                  List<WaypointTransmitter> pending = new ArrayList<>(this.blockclover$dirtyWaypoints);
                  this.blockclover$dirtyWaypoints.clear();

                  for (WaypointTransmitter wp : pending) {
                     if (this.waypoints.contains(wp) && !(wp instanceof Entity e && e.isRemoved())) {
                        self.updateWaypoint(wp);
                     }
                  }
               }

               if (!this.blockclover$dirtyPlayers.isEmpty()) {
                  List<ServerPlayer> pending = new ArrayList<>(this.blockclover$dirtyPlayers);
                  this.blockclover$dirtyPlayers.clear();

                  for (ServerPlayer player : pending) {
                     if (this.players.contains(player) && !player.isRemoved() && player.connection != null) {
                        self.updatePlayer(player);
                     }
                  }
               }
            }
         }
      }
   }

   @Unique
   private boolean blockclover$locatorActiveFor(WaypointTransmitter waypoint) {
      if (waypoint instanceof Entity entity && entity.level() instanceof ServerLevel level) {
         this.blockclover$locatorEnabled = (Boolean)level.getGameRules().get(GameRules.LOCATOR_BAR);
      }

      return this.blockclover$locatorEnabled;
   }

   @Unique
   private void blockclover$putConn(ServerPlayer player, WaypointTransmitter waypoint, Connection conn) {
      this.blockclover$byPlayer.computeIfAbsent(player, ignored -> new HashMap<>()).put(waypoint, conn);
      this.blockclover$byWaypoint.computeIfAbsent(waypoint, ignored -> new HashMap<>()).put(player, conn);
   }

   @Unique
   private Connection blockclover$removeConn(ServerPlayer player, WaypointTransmitter waypoint) {
      Connection removed = null;
      Map<WaypointTransmitter, Connection> row = this.blockclover$byPlayer.get(player);
      if (row != null) {
         removed = row.remove(waypoint);
         if (row.isEmpty()) {
            this.blockclover$byPlayer.remove(player);
         }
      }

      Map<ServerPlayer, Connection> col = this.blockclover$byWaypoint.get(waypoint);
      if (col != null) {
         Connection colRemoved = col.remove(player);
         if (removed == null) {
            removed = colRemoved;
         }

         if (col.isEmpty()) {
            this.blockclover$byWaypoint.remove(waypoint);
         }
      }

      return removed;
   }

   @Unique
   private void blockclover$createConn(ServerPlayer player, WaypointTransmitter waypoint) {
      if (player != waypoint) {
         if (!(Boolean)player.level().getGameRules().get(GameRules.LOCATOR_BAR)) {
            this.blockclover$locatorEnabled = false;
         } else if (CloverServerConfig.locatorPartyOnly() && waypoint instanceof ServerPlayer source && !Parties.together(player, source)) {
            Connection prior = this.blockclover$removeConn(player, waypoint);
            if (prior != null) {
               prior.disconnect();
            }
         } else {
            waypoint.makeWaypointConnectionWith(player).ifPresentOrElse(conn -> {
               this.blockclover$putConn(player, waypoint, conn);
               conn.connect();
            }, () -> {
               Connection priorx = this.blockclover$removeConn(player, waypoint);
               if (priorx != null) {
                  priorx.disconnect();
               }
            });
         }
      }
   }

   @Unique
   private void blockclover$updateConn(ServerPlayer player, WaypointTransmitter waypoint, Connection conn) {
      if (player != waypoint) {
         if (!(Boolean)player.level().getGameRules().get(GameRules.LOCATOR_BAR)) {
            this.blockclover$locatorEnabled = false;
         } else {
            if (!conn.isBroken()) {
               conn.update();
            } else {
               waypoint.makeWaypointConnectionWith(player).ifPresentOrElse(next -> {
                  next.connect();
                  this.blockclover$putConn(player, waypoint, next);
               }, () -> {
                  conn.disconnect();
                  this.blockclover$removeConn(player, waypoint);
               });
            }
         }
      }
   }
}
