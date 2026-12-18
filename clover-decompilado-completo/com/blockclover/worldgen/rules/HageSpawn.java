package com.blockclover.worldgen.rules;

import com.blockclover.BlockClover;
import com.blockclover.quest.QuestData;
import com.blockclover.quest.QuestLoader;
import com.blockclover.quest.QuestRules;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.QuestState;
import com.blockclover.quest.site.SiteGround;
import com.blockclover.quest.site.SparDeaths;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.release.ReleaseGate;
import com.blockclover.stats.CloverRaceRoll;
import com.blockclover.stats.CloverStats;
import com.blockclover.stats.PlayerStats;
import com.blockclover.worldgen.HageWorld;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.server.level.ServerPlayer.RespawnConfig;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerRespawnPositionEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerRespawnEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import org.jspecify.annotations.Nullable;

@EventBusSubscriber(
   modid = "blockclover"
)
public final class HageSpawn {
   private static final boolean QA_CLIENT = CloverRaceRoll.QA_BYPASS;
   private static final boolean FLAT_RESPAWN = QA_CLIENT
      && !Set.of("story_checkpoints", "respawn_hitch", "hage_season_trial").contains(System.getProperty("blockclover.clientAuditScenario", ""));
   private static final Vec3 ORIGINAL_DOORS = new Vec3(196.5, 107.0, -200.5);
   private static boolean warnedMissing;

   private HageSpawn() {
   }

   public static Vec3 position() {
      return new Vec3(HageWorld.SPAWN_X + 0.5, HageWorld.SPAWN_Y, HageWorld.SPAWN_Z + 0.5);
   }

   private static boolean fresh(ServerPlayer player) {
      PlayerStats stats = CloverStats.stats(player);
      return !CloverStats.rollDone(player) && stats.level() == 1 && stats.xp() == 0L && stats.grimoire().equals("none");
   }

   private static Vec3 towerDoors() {
      QuestLoader.Site site = QuestLoader.sites().get("tower_doors");
      return site == null ? ORIGINAL_DOORS : new Vec3(Mth.floor(site.x()) + 0.5, site.y(), Mth.floor(site.z()) + 0.5);
   }

   @Nullable
   private static Vec3 doorsIfLoaded(ServerLevel hage) {
      Vec3 target = towerDoors();
      return !loaded(hage, target) ? null : SiteGround.near(hage, target, 3);
   }

   @SubscribeEvent
   static void onServerStarted(ServerStartedEvent event) {
      ServerLevel hage = hage(event.getServer());
      if (hage != null) {
         Vec3 target = towerDoors();
         if (!loaded(hage, target)) {
            hage.getChunkSource().addTicketWithRadius(TicketType.PLAYER_SPAWN, ChunkPos.containing(BlockPos.containing(target)), 1);
         }
      }
   }

   @Nullable
   private static ServerLevel hage(@Nullable MinecraftServer server) {
      ServerLevel level = server == null ? null : server.getLevel(HageWorld.LEVEL);
      if (level == null && !warnedMissing) {
         warnedMissing = true;
         BlockClover.LOGGER.warn("Hage dimension {} is not loaded; players keep vanilla's spawn", HageWorld.LEVEL.identifier());
      }

      return level;
   }

   @SubscribeEvent
   static void onLogin(PlayerLoggedInEvent event) {
      if (event.getEntity() instanceof ServerPlayer player) {
         if (!flatRespawn(player) && player.hasData(CloverAttachments.HAGE_RESPAWN_PENDING)) {
            finishPending(player);
         } else if (!QA_CLIENT && !(Boolean)player.getData(CloverAttachments.HAGE_PLACED)) {
            boolean fresh = fresh(player);
            if (fresh || player.level().dimension() != HageWorld.LEVEL) {
               ServerLevel hage = hage(player.level().getServer());
               if (hage == null) {
                  return;
               }

               if (fresh && !loaded(hage, towerDoors())) {
                  player.setData(CloverAttachments.HAGE_RESPAWN_PENDING, true);
                  finishPending(player);
                  return;
               }

               Vec3 doors = fresh ? doorsIfLoaded(hage) : null;
               Vec3 pos = doors == null ? position() : doors;
               if (!player.teleportTo(hage, pos.x, pos.y, pos.z, Set.of(), -90.0F, -24.0F, true)) {
                  return;
               }
            }

            player.setData(CloverAttachments.HAGE_PLACED, true);
         }
      }
   }

   public static Vec3 landmark(ServerPlayer player) {
      Vec3 spar = SparDeaths.respawnNear(player.getUUID());
      if (spar != null && player.level() == hage(player.level().getServer()) && ReleaseGate.allows(player, spar.x, spar.z)) {
         return spar;
      } else {
         QuestState story = QuestService.state(player);
         QuestData data = QuestLoader.data();
         if (story != null && story.started && data != null) {
            String place = QuestRules.respawnPlace(data, story);
            QuestLoader.Site site = place == null ? null : QuestLoader.sites().get(place);
            if (site != null && ReleaseGate.allows(player, site.x(), site.z())) {
               return new Vec3(Mth.floor(site.x()) + 0.5, site.y(), Mth.floor(site.z()) + 0.5);
            }
         }

         return !fresh(player) && (story == null || !story.started || QuestRules.isDone(story, "prelude/m6") || QuestRules.isDone(story, "prelude/m1"))
            ? position()
            : towerDoors();
      }
   }

   private static boolean loaded(ServerLevel hage, Vec3 at) {
      return hage.hasChunk(Mth.floor(at.x) >> 4, Mth.floor(at.z) >> 4);
   }

   private static boolean flatRespawn(ServerPlayer player) {
      return FLAT_RESPAWN && ReleaseGate.bypass(player);
   }

   private static boolean canLeaveHage(ServerPlayer player) {
      if ((Boolean)player.getData(CloverAttachments.HAGE_PLACED) && !ReleaseGate.bypass(player)) {
         QuestState story = QuestService.state(player);
         return story == null || !story.started;
      } else {
         return true;
      }
   }

   private static boolean openHome(ServerPlayer player) {
      RespawnConfig home = player.getRespawnConfig();
      if (home == null) {
         return false;
      } else if (home.respawnData().dimension() != HageWorld.LEVEL) {
         return canLeaveHage(player);
      } else {
         BlockPos pos = home.respawnData().globalPos().pos();
         return ReleaseGate.allows(player, pos.getX() + 0.5, pos.getZ() + 0.5);
      }
   }

   @SubscribeEvent
   static void onDeath(LivingDeathEvent event) {
      if (event.getEntity() instanceof ServerPlayer player && !flatRespawn(player) && !openHome(player)) {
         ServerLevel hage = hage(player.level().getServer());
         if (hage != null) {
            Vec3 at = landmark(player);
            if (!loaded(hage, at)) {
               hage.getChunkSource().addTicketWithRadius(TicketType.PLAYER_SPAWN, ChunkPos.containing(BlockPos.containing(at)), 1);
            }
         }
      }
   }

   @SubscribeEvent
   static void onRespawnPosition(PlayerRespawnPositionEvent event) {
      if (!event.isFromEndFight() && event.getEntity() instanceof ServerPlayer player && !flatRespawn(player)) {
         player.removeData(CloverAttachments.HAGE_RESPAWN_PENDING);
         TeleportTransition vanilla = event.getOriginalTeleportTransition();
         boolean missingBlock = vanilla.missingRespawnBlock();
         boolean openLanding = vanilla.newLevel().dimension() == HageWorld.LEVEL
            ? ReleaseGate.allows(player, vanilla.position().x, vanilla.position().z)
            : canLeaveHage(player);
         if (missingBlock || !openLanding || !openHome(player)) {
            ServerLevel hage = hage(player.level().getServer());
            if (hage != null) {
               Vec3 at = landmark(player);
               if (!openLanding) {
                  event.setTeleportTransition(
                     new TeleportTransition(hage, position(), Vec3.ZERO, -90.0F, -24.0F, missingBlock, false, Set.of(), TeleportTransition.DO_NOTHING)
                  );
               }

               if (!loaded(hage, at)) {
                  player.setData(CloverAttachments.HAGE_RESPAWN_PENDING, true);
               } else {
                  Vec3 safe = SiteGround.near(hage, at, 6);
                  if (safe != null && ReleaseGate.allows(player, safe.x, safe.z)) {
                     event.setTeleportTransition(
                        new TeleportTransition(hage, safe, Vec3.ZERO, -90.0F, -24.0F, missingBlock, false, Set.of(), TeleportTransition.DO_NOTHING)
                     );
                  }
               }
            }
         }
      }
   }

   @SubscribeEvent
   static void onRespawn(PlayerRespawnEvent event) {
      if (event.getEntity() instanceof ServerPlayer player && !flatRespawn(player) && player.hasData(CloverAttachments.HAGE_RESPAWN_PENDING)) {
         finishPending(player);
      }
   }

   private static void finishPending(ServerPlayer player) {
      MinecraftServer server = player.level().getServer();
      ServerLevel hage = hage(server);
      if (hage == null) {
         player.removeData(CloverAttachments.HAGE_RESPAWN_PENDING);
      } else {
         Vec3 at = landmark(player);
         ChunkPos chunk = ChunkPos.containing(BlockPos.containing(at));
         hage.getChunkSource().addTicketAndLoadWithRadius(TicketType.PLAYER_SPAWN, chunk, 1).whenCompleteAsync((ignored, error) -> {
            if (server.getPlayerList().getPlayer(player.getUUID()) == player && player.isAlive() && player.hasData(CloverAttachments.HAGE_RESPAWN_PENDING)) {
               if (!ReleaseGate.allows(player, at.x, at.z) && !at.equals(landmark(player))) {
                  finishPending(player);
               } else {
                  player.removeData(CloverAttachments.HAGE_RESPAWN_PENDING);
                  if (error != null) {
                     BlockClover.LOGGER.warn("Could not load Hage respawn landmark {}", at, error);
                  } else {
                     Vec3 safe = SiteGround.near(hage, at, 6);
                     if (safe != null && ReleaseGate.allows(player, safe.x, safe.z)) {
                        player.teleportTo(hage, safe.x, safe.y, safe.z, Set.of(), -90.0F, -24.0F, true);
                        player.setData(CloverAttachments.HAGE_PLACED, true);
                     }
                  }
               }
            }
         }, server);
      }
   }
}
