package com.blockclover.cutscene;

import com.blockclover.BlockClover;
import com.blockclover.combat.CloverTaskLock;
import com.blockclover.encounter.FightGroups;
import com.blockclover.encounter.FightTracking;
import com.blockclover.mixin.SceneChunkMapAccessor;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.stats.CloverStats;
import com.blockclover.worldevent.WorldEvents;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.Map.Entry;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.jspecify.annotations.Nullable;

public final class SceneCamera {
   public static final DeferredRegister<TicketType> TICKET_TYPES = DeferredRegister.create(Registries.TICKET_TYPE, "blockclover");
   static final DeferredHolder<TicketType, TicketType> SCENE_TICKET = TICKET_TYPES.register("scene", () -> new TicketType(0L, 2));
   public static final int PRELOAD_RADIUS = Math.clamp((long)Integer.getInteger("blockclover.sceneRadius", 10).intValue(), 4, 12);
   static final int HOLD_CAP_TICKS = 100;
   static final int PRELOAD_WAIT_TICKS = 60;
   static final int HOLD_MIN_TICKS = 4;
   static final int CAPTURE_WAIT_TICKS = 20;
   private static final int FINISH_GRACE_TICKS = 6;
   private static final double BODY_MOVED_SQR = 0.25;
   private static final List<SceneCamera.EndListener> END_LISTENERS = new CopyOnWriteArrayList<>();
   private static final Map<UUID, SceneCamera.Session> SESSIONS = new HashMap<>();
   private static final Map<UUID, SceneCamera.Pending> PENDING = new HashMap<>();
   private static final Map<SceneCamera.PreloadKey, ScenePreload> PRELOADS = new HashMap<>();
   private static boolean registered;

   private SceneCamera() {
   }

   public static void register() {
      if (!registered) {
         registered = true;
         NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, e -> {
            if (e.getEntity() instanceof ServerPlayer p && active(p)) {
               e.setCanceled(true);
            }
         });
         NeoForge.EVENT_BUS.addListener(e -> tick(e.getServer()));
         NeoForge.EVENT_BUS.addListener(e -> {
            if (e.getEntity() instanceof ServerPlayer p) {
               end(p, SceneCamera.Reason.DEATH);
            }
         });
         NeoForge.EVENT_BUS.addListener(e -> {
            PENDING.remove(e.getEntity().getUUID());
            if (e.getEntity() instanceof ServerPlayer p) {
               end(p, SceneCamera.Reason.DISCONNECT);
            }
         });
         NeoForge.EVENT_BUS.addListener(e -> {
            if (e.getEntity() instanceof ServerPlayer p) {
               end(p, SceneCamera.Reason.DIMENSION);
            }
         });
         NeoForge.EVENT_BUS.addListener(e -> {
            for (UUID id : List.copyOf(SESSIONS.keySet())) {
               ServerPlayer p = e.getServer().getPlayerList().getPlayer(id);
               if (p != null) {
                  end(p, SceneCamera.Reason.SERVER_STOP);
               } else {
                  SESSIONS.remove(id);
               }
            }

            SESSIONS.clear();
            PENDING.clear();
            PRELOADS.values().forEach(ScenePreload::release);
            PRELOADS.clear();
         });
      }
   }

   public static void onEnd(SceneCamera.EndListener listener) {
      END_LISTENERS.add(listener);
   }

   public static boolean active(ServerPlayer player) {
      return SESSIONS.containsKey(player.getUUID());
   }

   public static boolean active(UUID player) {
      return SESSIONS.containsKey(player);
   }

   public static boolean skippable(ServerPlayer player) {
      SceneCamera.Session s = SESSIONS.get(player.getUUID());
      return s != null && s.skippable;
   }

   @Nullable
   public static ChunkPos viewCentre(ServerPlayer player) {
      if (SESSIONS.isEmpty()) {
         return null;
      } else {
         SceneCamera.Session s = SESSIONS.get(player.getUUID());
         return s != null && s.centre != null && player.level().dimension() == s.dimension ? s.centre : null;
      }
   }

   @Nullable
   public static Vec3 heldBody(ServerPlayer player) {
      if (SESSIONS.isEmpty()) {
         return null;
      } else {
         SceneCamera.Session s = SESSIONS.get(player.getUUID());
         return s == null ? null : s.body;
      }
   }

   public static double preloadMs(ServerPlayer player) {
      SceneCamera.Session s = SESSIONS.get(player.getUUID());
      return s != null && s.preload != null ? s.preload.ms : -1.0;
   }

   public static boolean pending(ServerPlayer player) {
      return PENDING.containsKey(player.getUUID());
   }

   public static boolean inCombat(ServerPlayer player) {
      return CloverStats.recentCombat(player) || FightGroups.inPrivateArena(player) || WorldEvents.inEventFight(player);
   }

   public static boolean start(ServerPlayer player, String sceneId) {
      return start(player, sceneId, true, false, "");
   }

   public static boolean start(ServerPlayer player, String sceneId, boolean skippable, boolean preview, String questStep) {
      return start(player, sceneId, skippable, preview, questStep, p -> true);
   }

   public static boolean start(ServerPlayer player, String sceneId, boolean skippable, boolean preview, String questStep, Predicate<ServerPlayer> wanted) {
      if (!player.isAlive() || player.isSpectator() || player.connection == null || !HageOverlookCutsceneData.exists(sceneId)) {
         return false;
      } else if (inCombat(player)) {
         PENDING.put(player.getUUID(), new SceneCamera.Pending(sceneId, skippable, preview, questStep, wanted));
         if (!active(player)) {
            player.setData(CloverAttachments.SCENE_MARKER, new SceneMarker(sceneId, questStep, false));
         }

         BlockClover.LOGGER.info("Scene camera: {} is fighting; {} waits", player.getPlainTextName(), sceneId);
         return true;
      } else {
         PENDING.remove(player.getUUID());
         end(player, SceneCamera.Reason.REPLACED);
         player.stopRiding();
         HageOverlookCutsceneData data = HageOverlookCutsceneData.scene(sceneId);
         ServerLevel level = player.level();
         long now = level.getGameTime();
         SceneCamera.Session s = new SceneCamera.Session(sceneId, data, preview, preview || skippable, player, now);
         SESSIONS.put(player.getUUID(), s);
         if (data.viewCentre != null) {
            ChunkPos centre = ChunkPos.containing(BlockPos.containing(data.viewCentre));
            s.preload = PRELOADS.computeIfAbsent(new SceneCamera.PreloadKey(s.dimension, centre), k -> new ScenePreload(level, centre, PRELOAD_RADIUS));
            if (s.preload.releasing()) {
               s.preload.revive();
            }

            s.preload.users++;
         }

         CloverTaskLock.enter(player);
         player.setDeltaMovement(Vec3.ZERO);
         player.hurtMarked = true;
         FightGroups.setScene(player, true);
         player.setData(CloverAttachments.SCENE_MARKER, new SceneMarker(sceneId, questStep, false));
         send(player, s);
         BlockClover.LOGGER
            .info("Scene camera: {} started {} (radius {}, skippable {})", new Object[]{player.getPlainTextName(), sceneId, PRELOAD_RADIUS, s.skippable});
         return true;
      }
   }

   public static boolean skip(ServerPlayer player) {
      SceneCamera.Session s = SESSIONS.get(player.getUUID());
      return s != null && s.skippable && end(player, SceneCamera.Reason.SKIP);
   }

   static void clientReady(ServerPlayer player, int holdSeq, boolean built) {
      SceneCamera.Session s = SESSIONS.get(player.getUUID());
      if (s != null && s.holdStart >= 0L && s.holdSeq == holdSeq) {
         if (built) {
            s.ready = true;
         } else {
            s.captured = true;
         }
      }
   }

   public static boolean end(ServerPlayer player, SceneCamera.Reason reason) {
      SceneCamera.Session s = SESSIONS.remove(player.getUUID());
      if (s == null) {
         return false;
      } else {
         boolean connected = reason != SceneCamera.Reason.DISCONNECT && !player.hasDisconnected();
         boolean moved = s.centre != null;
         s.centre = null;
         SceneMarker marker = (SceneMarker)player.getData(CloverAttachments.SCENE_MARKER);
         if (!marker.isNone() && (reason == SceneCamera.Reason.FINISH || reason == SceneCamera.Reason.SKIP)) {
            player.setData(CloverAttachments.SCENE_MARKER, marker.finish());
         }

         FightGroups.setScene(player, false);
         releasePreload(s);
         ServerLevel origin = player.level().getServer().getLevel(s.dimension);
         if (moved && origin != null && player.level() == origin && connected) {
            retrack(player);
         }

         if (connected) {
            player.setDeltaMovement(Vec3.ZERO);
            if (reason != SceneCamera.Reason.DEATH) {
               player.connection.teleport(player.getX(), player.getY(), player.getZ(), player.getYRot(), player.getXRot());
            }

            player.onUpdateAbilities();
            PacketDistributor.sendToPlayer(player, HageOverlookCutscenePayload.STOP, new CustomPacketPayload[0]);
         }

         BlockClover.LOGGER.info("Scene camera: {} ended {} ({})", new Object[]{player.getPlainTextName(), s.scene, reason});

         for (SceneCamera.EndListener listener : END_LISTENERS) {
            listener.ended(player, s.scene, reason, s.preview);
         }

         return true;
      }
   }

   @Nullable
   public static SceneMarker loginCheck(ServerPlayer player) {
      SceneMarker marker = (SceneMarker)player.getData(CloverAttachments.SCENE_MARKER);
      if (!marker.isNone() && !active(player)) {
         player.removeData(CloverAttachments.SCENE_MARKER);
         FightGroups.setScene(player, false);
         retrack(player);
         player.onUpdateAbilities();
         FightTracking.refresh(player);
         BlockClover.LOGGER
            .info("Scene camera: {} login cleaned marker {} (finished {})", new Object[]{player.getPlainTextName(), marker.scene(), marker.finished()});
         return marker.finished() ? null : marker;
      } else {
         return null;
      }
   }

   private static void retrack(ServerPlayer player) {
      ((SceneChunkMapAccessor)player.level().getChunkSource().chunkMap).blockclover$updateChunkTracking(player);
   }

   private static void releasePreload(SceneCamera.Session s) {
      ScenePreload preload = s.preload;
      s.preload = null;
      if (preload != null && --preload.users <= 0) {
         preload.beginRelease(preload.level.getServer());
      }
   }

   public static int preloadUsers() {
      int n = 0;

      for (ScenePreload p : PRELOADS.values()) {
         n += p.users;
      }

      return n;
   }

   private static void stepReleases(MinecraftServer server) {
      PRELOADS.values().removeIf(p -> p.users == 0 && p.releasing() && p.releaseStep(server));
   }

   private static void send(ServerPlayer player, SceneCamera.Session s) {
      double holdAt = s.holdStart >= 0L ? s.data.veils.get(s.nextVeil).at() : -1.0;
      PacketDistributor.sendToPlayer(
         player, new HageOverlookCutscenePayload(true, s.startTick, s.preview, s.skippable, s.scene, holdAt, s.holdSeq), new CustomPacketPayload[0]
      );
   }

   private static void tick(MinecraftServer server) {
      if (!PENDING.isEmpty()) {
         startWaiting(server);
      }

      if (!PRELOADS.isEmpty()) {
         stepReleases(server);
      }

      if (!SESSIONS.isEmpty()) {
         for (UUID id : List.copyOf(SESSIONS.keySet())) {
            SceneCamera.Session s = SESSIONS.get(id);
            ServerPlayer player = server.getPlayerList().getPlayer(id);
            if (s != null) {
               if (player == null) {
                  SESSIONS.remove(id);
                  releasePreload(s);
               } else if (player.isAlive() && !player.isSpectator()) {
                  if (player.level().dimension() != s.dimension) {
                     end(player, SceneCamera.Reason.DIMENSION);
                  } else if (player.position().distanceToSqr(s.body) > 0.25) {
                     end(player, SceneCamera.Reason.TELEPORT);
                  } else {
                     step(player, s, player.level().getGameTime());
                  }
               } else {
                  end(player, SceneCamera.Reason.INVALID);
               }
            }
         }
      }
   }

   private static void startWaiting(MinecraftServer server) {
      for (Entry<UUID, SceneCamera.Pending> entry : List.copyOf(PENDING.entrySet())) {
         ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
         SceneCamera.Pending p = entry.getValue();
         if (player == null) {
            PENDING.remove(entry.getKey());
         } else if (!p.wanted().test(player)) {
            PENDING.remove(entry.getKey());
            SceneMarker marker = (SceneMarker)player.getData(CloverAttachments.SCENE_MARKER);
            if (!active(player) && p.scene().equals(marker.scene()) && !marker.finished()) {
               player.removeData(CloverAttachments.SCENE_MARKER);
            }
         } else if (player.isAlive() && !inCombat(player)) {
            start(player, p.scene(), p.skippable(), p.preview(), p.questStep(), p.wanted());
         }
      }
   }

   private static boolean allFighting(MinecraftServer server, ScenePreload preload) {
      for (Entry<UUID, SceneCamera.Session> e : SESSIONS.entrySet()) {
         if (e.getValue().preload == preload) {
            ServerPlayer p = server.getPlayerList().getPlayer(e.getKey());
            if (p != null && !inCombat(p)) {
               return false;
            }
         }
      }

      return true;
   }

   private static void step(ServerPlayer player, SceneCamera.Session s, long now) {
      if (s.preload != null && !s.preloadLogged) {
         s.preload.advance(player.level().getServer(), allFighting(player.level().getServer(), s.preload));
         if (s.preload.done()) {
            s.preloadLogged = true;
            BlockClover.LOGGER
               .info(
                  "Scene camera: preload radius {} ({} chunks) took {} ms", new Object[]{PRELOAD_RADIUS, s.preload.size(), String.format("%.1f", s.preload.ms)}
               );
         }
      }

      if (s.holdStart >= 0L) {
         hold(player, s, now);
      } else {
         double seconds = s.seconds(now);
         if (s.nextVeil < s.data.veils.size() && seconds >= s.data.veils.get(s.nextVeil).at()) {
            s.holdStart = now;
            s.switchTick = -1L;
            s.captured = false;
            s.ready = false;
            s.holdSeq++;
            send(player, s);
            hold(player, s, now);
         } else {
            if (s.centre != null && seconds >= s.nextViewAt) {
               ChunkPos next = trackingCentre(player, s, seconds);
               if (!next.equals(s.centre)) {
                  s.centre = next;
                  retrack(player);
               }
            }

            if (seconds >= s.data.duration + 0.3) {
               end(player, SceneCamera.Reason.FINISH);
            }
         }
      }
   }

   private static ChunkPos trackingCentre(ServerPlayer player, SceneCamera.Session s, double seconds) {
      int distance = Math.min(player.requestedViewDistance(), player.level().getServer().getPlayerList().getViewDistance());
      s.nextViewAt = Double.POSITIVE_INFINITY;
      if (distance < 13) {
         for (HageOverlookCutsceneData.ShotMeta shot : s.data.shots()) {
            if (!(shot.start() <= seconds)) {
               s.nextViewAt = shot.start();
               break;
            }
         }
      }

      return ChunkPos.containing(BlockPos.containing(s.data.trackingCentre(seconds, distance)));
   }

   private static void hold(ServerPlayer player, SceneCamera.Session s, long now) {
      HageOverlookCutsceneData.Veil veil = s.data.veils.get(s.nextVeil);
      long held = now - s.holdStart;
      if (s.switchTick < 0L) {
         boolean toScene = veil.toScene() && s.data.viewCentre != null;
         if (!s.captured && held < 20L) {
            return;
         }

         if (toScene && s.preload != null && !s.preload.done() && held < 60L) {
            return;
         }

         s.centre = toScene ? trackingCentre(player, s, veil.at()) : null;
         retrack(player);
         s.switchTick = now;
      }

      boolean settled = s.ready && now - s.switchTick >= 4L;
      if (settled || held >= 100L) {
         s.startTick += held;
         s.holdStart = -1L;
         s.nextVeil++;
         send(player, s);
      }
   }

   public interface EndListener {
      void ended(ServerPlayer var1, String var2, SceneCamera.Reason var3, boolean var4);
   }

   private record Pending(String scene, boolean skippable, boolean preview, String questStep, Predicate<ServerPlayer> wanted) {
   }

   private record PreloadKey(ResourceKey<Level> dimension, ChunkPos centre) {
   }

   public static enum Reason {
      FINISH,
      SKIP,
      DEATH,
      DISCONNECT,
      SERVER_STOP,
      DIMENSION,
      TELEPORT,
      REPLACED,
      COMMAND,
      INVALID;
   }

   static final class Session {
      final String scene;
      final HageOverlookCutsceneData data;
      final boolean preview;
      final boolean skippable;
      final ResourceKey<Level> dimension;
      final Vec3 body;
      long startTick;
      @Nullable
      ChunkPos centre;
      @Nullable
      ScenePreload preload;
      boolean preloadLogged;
      int nextVeil;
      double nextViewAt = Double.POSITIVE_INFINITY;
      long holdStart = -1L;
      long switchTick = -1L;
      int holdSeq;
      boolean captured;
      boolean ready;

      Session(String scene, HageOverlookCutsceneData data, boolean preview, boolean skippable, ServerPlayer player, long now) {
         this.scene = scene;
         this.data = data;
         this.preview = preview;
         this.skippable = skippable;
         this.dimension = player.level().dimension();
         this.body = player.position();
         this.startTick = now;
      }

      double seconds(long now) {
         return this.holdStart >= 0L ? this.data.veils.get(this.nextVeil).at() : (now - this.startTick) / 20.0;
      }
   }
}
