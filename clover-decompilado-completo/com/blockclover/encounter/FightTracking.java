package com.blockclover.encounter;

import com.blockclover.network.FightArenaPayload;
import com.blockclover.network.GhostLookPayload;
import com.blockclover.network.GhostPosePayload;
import com.google.common.collect.MapMaker;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jspecify.annotations.Nullable;

public final class FightTracking {
   private static final Map<ServerPlayer, FightTracking.Stream> STREAMS = new IdentityHashMap<>();
   private static final Map<ServerPlayer, Set<ServerPlayer>> WATCHING = new IdentityHashMap<>();
   private static final Map<ServerPlayer, FightTracking.Waiting> WAITING = new IdentityHashMap<>();
   private static final Map<ServerPlayer, LinkedHashMap<Integer, FightTracking.Departed>> DEPARTED = new IdentityHashMap<>();

   private FightTracking() {
   }

   public static void register() {
      FightDrops.register();
      NeoForge.EVENT_BUS.addListener(event -> {
         ServerPlayer viewer = event.getPlayer();
         Set<Entity> ready = forgetChunk(viewer, event.getPos());
         if (ready != null) {
            FightTracking.Refresh map = (FightTracking.Refresh)viewer.level().getChunkSource().chunkMap;

            for (Entity subject : ready) {
               if (!subject.isRemoved() && subject.level() == viewer.level() && subject.chunkPosition().equals(event.getPos())) {
                  map.blockclover$refresh(subject, viewer);
               }
            }
         }
      });
      NeoForge.EVENT_BUS.addListener(event -> forgetChunk(event.getPlayer(), event.getPos()));
      NeoForge.EVENT_BUS.addListener(event -> {
         if (event.getEntity() instanceof ServerPlayer viewer) {
            Entity actor = event.getTarget();
            if ((actor instanceof LivingEntity || actor instanceof ItemEntity) && actor.isRemoved()) {
               Entity scope = actor instanceof ServerPlayer player ? FightVisibility.member(player).blockclover$admittedBoss() : actor;
               Set<UUID> members = scope == null ? Set.of() : FightGroups.roster(scope);
               LinkedHashMap<Integer, FightTracking.Departed> receipts = DEPARTED.computeIfAbsent(viewer, ignored -> new LinkedHashMap<>());
               receipts.put(actor.getId(), new FightTracking.Departed(members, viewer.level().getGameTime() + 100L));
               if (receipts.size() > 64) {
                  receipts.pollFirstEntry();
               }
            }
         }
      });
      NeoForge.EVENT_BUS.addListener(event -> {
         if (event.getEntity() instanceof ServerPlayer player && (player.tickCount & 1) == 0) {
            sample(player);
         }
      });
      NeoForge.EVENT_BUS.addListener(event -> {
         if (event.getEntity() instanceof ServerPlayer player) {
            leave(player);
         }
      });
      NeoForge.EVENT_BUS.addListener(event -> {
         FightGroups.resetCooks();
         STREAMS.keySet().forEach(subject -> FightGhostIndex.forgetSubject(ghostIndex(subject)));
         WATCHING.keySet().forEach(viewer -> FightGhostIndex.release(ghostIndex(viewer)));
         STREAMS.clear();
         WATCHING.clear();
         WAITING.clear();
         DEPARTED.clear();
         FightWireAudit.end();
      });
   }

   public static void beforePairing(ServerPlayer player) {
      FightTracking.Waiting waiting = WAITING.get(player);
      if (waiting != null && !waiting.center.equals(player.chunkPosition())) {
         waiting.center = player.chunkPosition();
         int limit = player.level().getServer().getPlayerList().getViewDistance() + 2;
         waiting.chunks
            .keySet()
            .removeIf(key -> Math.abs(ChunkPos.getX(key) - waiting.center.x()) > limit || Math.abs(ChunkPos.getZ(key) - waiting.center.z()) > limit);
         if (waiting.chunks.isEmpty()) {
            WAITING.remove(player);
         }
      }

      FightArenas.update(player);
   }

   public static void awaitChunk(Entity subject, ServerPlayer viewer) {
      FightTracking.Waiting waiting = WAITING.computeIfAbsent(viewer, FightTracking.Waiting::new);
      waiting.chunks
         .computeIfAbsent(subject.chunkPosition().pack(), key -> Collections.newSetFromMap(new MapMaker().concurrencyLevel(1).weakKeys().makeMap()))
         .add(subject);
   }

   @Nullable
   private static Set<Entity> forgetChunk(ServerPlayer viewer, ChunkPos pos) {
      FightTracking.Waiting waiting = WAITING.get(viewer);
      if (waiting == null) {
         return null;
      } else {
         Set<Entity> subjects = waiting.chunks.remove(pos.pack());
         if (waiting.chunks.isEmpty()) {
            WAITING.remove(viewer);
         }

         return subjects;
      }
   }

   public static void refresh(ServerPlayer player) {
      if (player.connection != null && !player.isRemoved()) {
         ServerLevel level = player.level();
         ServerChunkCache cache = level.getChunkSource();
         if (cache.hasEntityWithId(player.getId())) {
            ChunkMap map = cache.chunkMap;
            FightTracking.Refresh tracking = (FightTracking.Refresh)map;
            double radius = (level.getServer().getPlayerList().getViewDistance() + 2) * 16.0;
            AABB near = new AABB(player.getX() - radius, -3.0E7, player.getZ() - radius, player.getX() + radius, 3.0E7, player.getZ() + radius);

            for (Entity entity : level.getEntitiesOfClass(Entity.class, near, entityx -> true)) {
               if (entity != player) {
                  if (entity instanceof ServerPlayer other) {
                     refreshPair(tracking, other, player);
                     refreshPair(tracking, player, other);
                  } else {
                     tracking.blockclover$refresh(entity, player);
                  }
               }
            }

            if (player.isReceivingWaypoints()) {
               level.getWaypointManager().updatePlayer(player);
            }

            if (player.isTransmittingWaypoint()) {
               level.getWaypointManager().updateWaypoint(player);
            }
         }
      }
   }

   private static void refreshPair(FightTracking.Refresh tracking, ServerPlayer subject, ServerPlayer viewer) {
      boolean wasGhost = watching(subject, viewer);
      if (wasGhost != FightGroups.shouldGhost(viewer, subject)) {
         FightPairingPackets.together(
            viewer.getId(),
            () -> tracking.blockclover$refresh(subject, viewer),
            packet -> FightPackets.allow(viewer, packet),
            packet -> FightPackets.sendApproved(viewer, packet)
         );
      } else {
         tracking.blockclover$refresh(subject, viewer);
      }
   }

   public static void refresh(Entity entity) {
      if (entity.level() instanceof ServerLevel level) {
         ServerChunkCache cache = level.getChunkSource();
         if (cache.hasEntityWithId(entity.getId())) {
            FightTracking.Refresh map = (FightTracking.Refresh)cache.chunkMap;
            HashSet<ServerPlayer> viewers = new HashSet<>(cache.chunkMap.getPlayers(entity.chunkPosition(), false));
            viewers.addAll(cache.chunkMap.getPlayersWatching(entity));

            for (ServerPlayer viewer : viewers) {
               map.blockclover$refresh(entity, viewer);
            }
         }
      }
   }

   public static void arena(ServerPlayer viewer, @Nullable Vec3 center, float radius) {
      arena(viewer, center, radius, center != null && FightGroups.inPrivateArena(viewer));
   }

   public static void arena(ServerPlayer viewer, @Nullable Vec3 center, float radius, boolean admitted) {
      if (viewer.connection != null) {
         PacketDistributor.sendToPlayer(viewer, new FightArenaPayload(center, radius, admitted), new CustomPacketPayload[0]);
      }
   }

   static boolean maySeeTail(ServerPlayer viewer, int id) {
      LinkedHashMap<Integer, FightTracking.Departed> receipts = DEPARTED.get(viewer);
      FightTracking.Departed known = receipts == null ? null : receipts.get(id);
      return known != null && known.until >= viewer.level().getGameTime() ? known.members.isEmpty() || known.members.contains(viewer.getUUID()) : false;
   }

   private static FightGhostIndex.Holder ghostIndex(ServerPlayer player) {
      return (FightGhostIndex.Holder)player;
   }

   public static boolean watching(ServerPlayer subject, ServerPlayer viewer) {
      return FightGhostIndex.watching(ghostIndex(subject), ghostIndex(viewer));
   }

   public static void watch(ServerPlayer subject, ServerPlayer viewer, boolean ghost) {
      FightTracking.Stream stream = STREAMS.get(subject);
      if (ghost) {
         if (stream == null) {
            stream = new FightTracking.Stream(subject);
            STREAMS.put(subject, stream);
         }

         if (stream.viewers.add(viewer)) {
            FightGhostIndex.open(ghostIndex(subject), ghostIndex(viewer));
            WATCHING.computeIfAbsent(viewer, ignored -> Collections.newSetFromMap(new IdentityHashMap<>())).add(subject);
            PacketDistributor.sendToPlayer(viewer, stream.look, new CustomPacketPayload[]{stream.last});
         }
      } else if (stream != null && stream.viewers.remove(viewer)) {
         FightGhostIndex.close(ghostIndex(subject), ghostIndex(viewer), stream.viewers.isEmpty());
         if (stream.viewers.isEmpty()) {
            STREAMS.remove(subject);
         }

         Set<ServerPlayer> watched = WATCHING.get(viewer);
         watched.remove(subject);
         if (watched.isEmpty()) {
            WATCHING.remove(viewer);
            FightGhostIndex.release(ghostIndex(viewer));
         }

         PacketDistributor.sendToPlayer(viewer, GhostPosePayload.removal(subject.getId()), new CustomPacketPayload[0]);
      }
   }

   private static GhostPosePayload pose(ServerPlayer player, boolean moving) {
      Vec3 feet = player.position();
      return new GhostPosePayload(
         player.getId(),
         new Vec3(grid(feet.x), grid(feet.y), grid(feet.z)),
         (byte)Math.round(player.yBodyRot * 256.0F / 360.0F) * 360.0F / 256.0F,
         moving,
         player.isCrouching(),
         false
      );
   }

   private static double grid(double coord) {
      return Math.rint(coord * 256.0) / 256.0;
   }

   private static void sample(ServerPlayer player) {
      FightTracking.Stream stream = STREAMS.get(player);
      if (stream != null) {
         Vec3 feet = player.position();
         boolean moving = feet.subtract(stream.previous).horizontalDistanceSqr() > 4.0E-4;
         stream.previous = feet;
         GhostPosePayload pose = pose(player, moving);
         if (!pose.equals(stream.last)) {
            stream.last = pose;

            for (ServerPlayer viewer : stream.viewers) {
               PacketDistributor.sendToPlayer(viewer, pose, new CustomPacketPayload[0]);
            }
         }
      }
   }

   public static void appearanceChanged(ServerPlayer player) {
      FightTracking.Stream stream = STREAMS.get(player);
      if (stream != null) {
         GhostLookPayload next = GhostLookPayload.of(player);
         if (!next.equals(stream.look)) {
            stream.look = next;

            for (ServerPlayer viewer : stream.viewers) {
               PacketDistributor.sendToPlayer(viewer, next, new CustomPacketPayload[0]);
            }
         }
      }
   }

   private static void leave(ServerPlayer player) {
      WAITING.remove(player);
      DEPARTED.remove(player);
      Set<ServerPlayer> watched = WATCHING.remove(player);
      if (watched != null) {
         for (ServerPlayer subject : watched) {
            FightTracking.Stream stream = STREAMS.get(subject);
            stream.viewers.remove(player);
            FightGhostIndex.close(ghostIndex(subject), ghostIndex(player), stream.viewers.isEmpty());
            if (stream.viewers.isEmpty()) {
               STREAMS.remove(subject);
            }
         }

         FightGhostIndex.release(ghostIndex(player));
      }

      FightTracking.Stream stream = STREAMS.get(player);
      if (stream != null) {
         for (ServerPlayer viewer : List.copyOf(stream.viewers)) {
            watch(player, viewer, false);
         }
      }
   }

   private record Departed(Set<UUID> members, long until) {
   }

   public interface Entry {
      void updatePlayer(ServerPlayer var1);
   }

   public interface Refresh {
      void blockclover$refresh(Entity var1, ServerPlayer var2);
   }

   private static final class Stream {
      final Set<ServerPlayer> viewers = Collections.newSetFromMap(new IdentityHashMap<>());
      GhostPosePayload last;
      GhostLookPayload look;
      Vec3 previous;

      Stream(ServerPlayer player) {
         this.look = GhostLookPayload.of(player);
         this.previous = player.position();
         this.last = FightTracking.pose(player, false);
      }
   }

   private static final class Waiting {
      final Map<Long, Set<Entity>> chunks = new HashMap<>();
      ChunkPos center;

      Waiting(ServerPlayer viewer) {
         this.center = viewer.chunkPosition();
      }
   }
}
