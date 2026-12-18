package com.blockclover.cutscene;

import com.blockclover.BlockClover;
import com.blockclover.encounter.FightGroups;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.worldgen.HageWorld;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ChunkLevel;
import net.minecraft.server.level.FullChunkStatus;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ChunkTrackingView.Positioned;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.TicketStorage;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent.Post;
import net.neoforged.neoforge.event.tick.ServerTickEvent.Pre;

public final class SceneCameraAudit {
   public static final Vec3 A_SPOT = new Vec3(70.5, 109.0, -86.5);
   public static final Vec3 B_SPOT = A_SPOT.add(4.0, 0.0, 0.0);
   private static final int SCENE_TICKET_LEVEL = ChunkLevel.byStatus(FullChunkStatus.FULL) - 1;
   private static final int PRELOAD_CHUNKS = SceneFootprint.order(SceneCamera.PRELOAD_RADIUS).size();
   private static final Path DIR = Path.of(System.getenv().getOrDefault("CLOVER_QA_COORD_DIR", "."));
   private static final boolean RESTART = Boolean.parseBoolean(System.getenv("CLOVER_QA_SCENE_RESTART"));
   private static final Map<String, Object> measurements = new LinkedHashMap<>();
   private static final List<String> failures = new ArrayList<>();
   private static final List<String> endings = new ArrayList<>();
   private static int phase;
   private static long start;
   private static long since;
   private static boolean finished;
   private static ServerPlayer dead;
   private static Vec3 bodyAtStart;
   private static SceneMarker loginMarker = SceneMarker.NONE;
   private static long tickStartNs;
   private static long gateAt = -1L;
   private static long pauseUntil = -1L;
   private static int ticketsAtPause = -1;
   private static double maxTickMs;
   private static final List<Double> preloadTicks = new ArrayList<>();
   private static final List<Map<String, Object>> preloads = new ArrayList<>();
   private static final List<String> slowTicks = new ArrayList<>();
   private static final List<Double> returnTicks = new ArrayList<>();
   private static final List<Double> releaseTicks = new ArrayList<>();
   private static final List<Double> afterTicks = new ArrayList<>();
   private static boolean wasAway;
   private static boolean returned;
   private static final List<ChunkPos> expectedCentres = new ArrayList<>();
   private static final List<ChunkPos> observedCentres = new ArrayList<>();
   private static long releasedAt = -1L;

   private SceneCameraAudit() {
   }

   public static void register() {
      NeoForge.EVENT_BUS.addListener(ServerStartedEvent.class, e -> {
         MinecraftServer server = e.getServer();

         for (ServerLevel level : List.of(server.overworld(), hage(server))) {
            level.getGameRules().set(GameRules.SPAWN_MOBS, false, server);
            level.getGameRules().set(GameRules.IMMEDIATE_RESPAWN, true, server);
         }

         server.setDifficulty(Difficulty.NORMAL, true);
         start = server.overworld().getGameTime();
         since = start;
         if (RESTART) {
            phase = 100;
         }

         signal(RESTART ? "server_restarted" : "server_ready.txt");
      });
      NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, e -> {
         if (e.getEntity() instanceof ServerPlayer p && p.getPlainTextName().equals("CloverQaA")) {
            loginMarker = (SceneMarker)p.getData(CloverAttachments.SCENE_MARKER);
         }
      });
      SceneCamera.onEnd((player, scene, reason, preview) -> endings.add(player.getPlainTextName() + ":" + reason));
      NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, Pre.class, e -> tickStartNs = System.nanoTime());
      NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, Post.class, e -> {
         if (!finished) {
            int tickPhase = phase;

            try {
               tick(e.getServer());
            } catch (RuntimeException var4) {
               failures.add("phase " + phase + ": " + var4);
               finish(e.getServer(), true);
               return;
            }

            double ms = (System.nanoTime() - tickStartNs) / 1000000.0;
            if (phase > 1) {
               maxTickMs = Math.max(maxTickMs, ms);
            }

            if (phase > 1 && ms > 50.0) {
               slowTicks.add("phase " + phase + ": " + String.format("%.1f", ms));
            }

            samplePreload(player(e.getServer(), "A"), ms);
            sampleEnd(e.getServer(), tickPhase, ms);
         }
      });
   }

   private static void tick(MinecraftServer server) {
      ServerLevel hage = hage(server);
      long now = server.overworld().getGameTime();
      if (now - start > 96000L) {
         throw new IllegalStateException("Timed out");
      } else {
         ServerPlayer a = player(server, "A");
         ServerPlayer b = player(server, "B");
         switch (phase) {
            case 0:
               if (a == null || a.tickCount < 20) {
                  return;
               }

               signal("launch_b.txt");
               break;
            case 1:
               if (a == null || b == null || a.tickCount < 40 || b.tickCount < 40) {
                  return;
               }

               prepare(a, hage, A_SPOT);
               prepare(b, hage, B_SPOT);
               break;
            case 2:
               if (now - since < 40L) {
                  return;
               }

               check("baseline_views", views(a, b), view(a, b) == FightGroups.PlayerView.FULL && view(b, a) == FightGroups.PlayerView.FULL);
               if (!a.connection.hasClientLoaded()) {
                  return;
               }

               float before = a.getHealth();
               mobHit(a, hage);
               check("baseline_vulnerable", a.getHealth() + " of " + before, a.getHealth() < before);
               a.setHealth(a.getMaxHealth());
               a.setData(CloverAttachments.STAT_COMBAT_UNTIL, 0L);
               ids(a, b);
               signal("staged");
               break;
            case 3:
               if (!acked("staged", "A", "B")) {
                  return;
               }

               if (gateAt < 0L) {
                  gateAt = now;
                  bodyAtStart = a.position();
                  a.setData(CloverAttachments.STAT_COMBAT_UNTIL, now + 60L);
                  boolean accepted = HageOverlookCutscene.start(a, false, false);
                  check(
                     "combat_gate_waits",
                     accepted + " active " + SceneCamera.active(a) + " pending " + SceneCamera.pending(a),
                     accepted && !SceneCamera.active(a) && SceneCamera.pending(a)
                  );
                  return;
               }

               if (!SceneCamera.active(a)) {
                  if (now - gateAt > 200L) {
                     throw new IllegalStateException("scene never started after the fight");
                  }

                  return;
               }

               check("combat_gate_started_after_fight", now - gateAt + " ticks", now - gateAt >= 60L && !SceneCamera.pending(a));
               check("play_started", true, HageOverlookCutscene.active(a));
               check("play_first_viewing_unskippable", HageOverlookCutscene.cancel(a), HageOverlookCutscene.active(a));
               check(
                  "play_marker_unfinished",
                  a.getData(CloverAttachments.SCENE_MARKER),
                  ((SceneMarker)a.getData(CloverAttachments.SCENE_MARKER)).equals(new SceneMarker("skull_reveal", "prelude/apr_water#skull", false))
               );
               check(
                  "play_hidden_both_ways",
                  views(a, b),
                  view(a, b) == FightGroups.PlayerView.HIDDEN
                     && view(b, a) == FightGroups.PlayerView.HIDDEN
                     && !FightGroups.canTrack(b, a)
                     && !FightGroups.canTrack(a, b)
               );
               check("play_centre_at_body_before_veil", centre(a), centre(a).equals(a.chunkPosition()));
               HageOverlookCutsceneData data = HageOverlookCutsceneData.scene("skull_reveal");
               int distance = Math.min(a.requestedViewDistance(), server.getPlayerList().getViewDistance());

               for (HageOverlookCutsceneData.Veil transfer : data.veils) {
                  expectedCentres.add(
                     transfer.toScene() ? ChunkPos.containing(BlockPos.containing(data.trackingCentre(transfer.at(), distance))) : a.chunkPosition()
                  );
               }

               signal("play");
               break;
            case 4:
               if (!away(a)) {
                  if (now - since > 400L) {
                     throw new IllegalStateException("chunk view never moved: " + centre(a));
                  }

                  return;
               }

               measurements.put("play_away_after_ticks", now - since);
               float health = a.getHealth();
               a.invulnerableTime = 0;
               mobHit(a, hage);
               check("play_invulnerable", a.getHealth() + " of " + health, a.getHealth() == health);
               check("play_body_unchanged", a.position(), a.position().equals(bodyAtStart));
               check("play_game_mode_unchanged", a.gameMode(), a.gameMode() == GameType.SURVIVAL);
               check("play_ticket_held", tickets(hage), tickets(hage) > 0);
               int level = ((TicketStorage)hage.getDataStorage().computeIfAbsent(TicketStorage.TYPE)).getTicketLevelAt(centre(a).pack(), false);
               check("play_view_sendable", "level " + level, level <= ChunkLevel.byStatus(FullChunkStatus.BLOCK_TICKING));
               check("play_hidden_while_away", views(a, b), view(a, b) == FightGroups.PlayerView.HIDDEN && view(b, a) == FightGroups.PlayerView.HIDDEN);
               signal("away");
               break;
            case 5:
               if (acked("away", "A", "B") && !SceneCamera.active(a) && tickets(hage) <= 0) {
                  if (releasedAt < 0L) {
                     releasedAt = now;
                  }

                  if (now - releasedAt < 200L) {
                     return;
                  }

                  measurements.put("end_return_veil", tickStats(returnTicks));
                  measurements.put("end_release", tickStats(releaseTicks));
                  measurements.put("end_after_release", tickStats(afterTicks));
                  check("play_transfer_centres", "expected " + expectedCentres + " observed " + observedCentres, observedCentres.equals(expectedCentres));
                  restored("finish", a, b, hage, "FINISH");
                  check(
                     "finish_marker_finished", a.getData(CloverAttachments.SCENE_MARKER), ((SceneMarker)a.getData(CloverAttachments.SCENE_MARKER)).finished()
                  );
                  signal("finished");
                  break;
               }

               if (now - since > 1800L) {
                  throw new IllegalStateException("scene never finished or released");
               }

               return;
            case 6:
               if (!acked("finished", "A", "B")) {
                  return;
               }

               check("replay_started_skippable", HageOverlookCutscene.start(a, false, true), SceneCamera.skippable(a));
               signal("replay");
               break;
            case 7:
               if (SceneCamera.active(a)) {
                  if (now - since > 800L) {
                     throw new IllegalStateException("replay never skipped");
                  }

                  return;
               }

               restored("skip", a, b, hage, "SKIP");
               signal("skipped");
               break;
            case 8:
               if (!acked("skipped", "A", "B")) {
                  return;
               }

               startAndWaitAway(a);
               break;
            case 9:
               if (!awayNow(a, now)) {
                  return;
               }

               dead = a;
               a.setHealth(0.0F);
               a.die(a.damageSources().generic());
               break;
            case 10:
               if (a != null && a != dead && a.isAlive() && a.tickCount >= 20) {
                  check("death_ended", lastEnding(), lastEnding().equals("CloverQaA:DEATH") && !SceneCamera.active(a));
                  check("death_new_body_not_hidden", FightGroups.playerView(b, a), FightGroups.playerView(b, a) == FightGroups.PlayerView.FULL);
                  check("death_centre_at_body", centre(a), centre(a).equals(a.chunkPosition()));
                  check("death_ticket_released", tickets(hage), ticketsFree(hage));
                  prepare(a, hage, A_SPOT);
                  break;
               }

               if (now - since > 600L) {
                  throw new IllegalStateException("A did not respawn");
               }

               return;
            case 11:
               if (now - since < 20L) {
                  return;
               }

               ids(a, b);
               signal("respawned");
               break;
            case 12:
               if (!acked("respawned", "A", "B")) {
                  return;
               }

               startAndWaitAway(a);
               a.setData(CloverAttachments.STAT_COMBAT_UNTIL, now + 30L);
               pauseUntil = now + 30L;
               ticketsAtPause = tickets(hage);
               break;
            case 13:
               if (pauseUntil > 0L && now >= pauseUntil - 2L) {
                  check("combat_pauses_preload", ticketsAtPause + " -> " + tickets(hage), tickets(hage) == ticketsAtPause);
                  pauseUntil = -1L;
               }

               if (pauseUntil > 0L || !awayNow(a, now)) {
                  return;
               }

               bodyAtStart = a.position();
               signal("disconnect_now");
               break;
            case 14:
               if (a != null) {
                  return;
               }

               check("disconnect_ended", lastEnding(), lastEnding().equals("CloverQaA:DISCONNECT"));
               check("disconnect_ticket_released", tickets(hage), ticketsFree(hage));
               signal("rejoin");
               break;
            case 15:
               if (!rejoined(a, b, hage, "disconnect")) {
                  return;
               }

               signal("rejoined");
               break;
            case 16:
               if (!acked("rejoined", "A", "B")) {
                  return;
               }

               startAndWaitAway(a);
               break;
            case 17:
               if (!awayNow(a, now)) {
                  return;
               }

               bodyAtStart = a.position();
               a.connection.disconnect(Component.literal("Scene camera QA kick"));
               break;
            case 18:
               if (a != null) {
                  return;
               }

               check("kick_ended", lastEnding(), lastEnding().equals("CloverQaA:DISCONNECT"));
               check("kick_ticket_released", tickets(hage), ticketsFree(hage));
               signal("rejoin2");
               break;
            case 19:
               if (!rejoined(a, b, hage, "kick")) {
                  return;
               }

               signal("rejoined2");
               break;
            case 20:
               if (!acked("rejoined2", "A", "B")) {
                  return;
               }

               startAndWaitAway(a);
               break;
            case 21:
               if (!awayNow(a, now)) {
                  return;
               }

               a.teleportTo(server.overworld(), 0.5, 120.0, 0.5, Set.of(), 0.0F, 0.0F, true);
               break;
            case 22:
               if (now - since < 10L) {
                  return;
               }

               check("dimension_ended", lastEnding(), lastEnding().equals("CloverQaA:DIMENSION") && !SceneCamera.active(a));
               check("dimension_centre_at_body", centre(a), centre(a).equals(a.chunkPosition()));
               check("dimension_ticket_released", tickets(hage), ticketsFree(hage));
               prepare(a, hage, A_SPOT);
               break;
            case 23:
               if (now - since < 20L) {
                  return;
               }

               signal("dimension");
               break;
            case 24:
               if (!acked("dimension", "A", "B")) {
                  return;
               }

               startAndWaitAway(a);
               break;
            case 25:
               if (!awayNow(a, now)) {
                  return;
               }

               a.teleportTo(hage, A_SPOT.x - 24.0, A_SPOT.y + 6.0, A_SPOT.z, Set.of(), 0.0F, 0.0F, true);
               break;
            case 26:
               if (now - since < 10L) {
                  return;
               }

               check("teleport_ended", lastEnding(), lastEnding().equals("CloverQaA:TELEPORT") && !SceneCamera.active(a));
               check("teleport_centre_at_new_body", centre(a), centre(a).equals(a.chunkPosition()));
               prepare(a, hage, A_SPOT);
               break;
            case 27:
               if (now - since < 20L) {
                  return;
               }

               signal("teleported");
               break;
            case 28:
               if (!acked("teleported", "A", "B")) {
                  return;
               }

               startAndWaitAway(a);
               break;
            case 29:
               if (!awayNow(a, now)) {
                  return;
               }

               check("party_b_started", SceneCamera.start(b, "skull_reveal", true, true, ""), SceneCamera.active(b));
               check("party_both_hidden", views(a, b), view(a, b) == FightGroups.PlayerView.HIDDEN && view(b, a) == FightGroups.PlayerView.HIDDEN);
               check("party_one_shared_ticket", tickets(hage), tickets(hage) > 0 && tickets(hage) <= PRELOAD_CHUNKS);
               SceneCamera.end(b, SceneCamera.Reason.COMMAND);
               check(
                  "party_b_end_keeps_a",
                  SceneCamera.active(a) + " away " + away(a) + " tickets " + tickets(hage),
                  SceneCamera.active(a) && away(a) && tickets(hage) > 0
               );
               check("party_b_restored", centre(b), centre(b).equals(b.chunkPosition()) && !SceneCamera.active(b));
               SceneCamera.start(a, "skull_reveal", true, true, "");
               check("party_replaced", lastEnding(), lastEnding().equals("CloverQaA:REPLACED") && SceneCamera.active(a));
               signal("party");
               break;
            case 30:
               if (!acked("party", "A", "B")) {
                  return;
               }

               SceneCamera.end(a, SceneCamera.Reason.COMMAND);
               check(
                  "party_end_restored",
                  centre(a) + " views " + views(a, b),
                  centre(a).equals(a.chunkPosition())
                     && view(a, b) == FightGroups.PlayerView.FULL
                     && view(b, a) == FightGroups.PlayerView.FULL
                     && ticketsFree(hage)
               );
               signal("b_done");
               break;
            case 31:
               if (!acked("b_done", "A", "B")) {
                  return;
               }

               startAndWaitAway(a);
               break;
            case 32:
               if (!awayNow(a, now)) {
                  return;
               }

               bodyAtStart = a.position();
               signal("crash_now");
               break;
            case 33:
               if (a != null) {
                  if (now - since > 1800L) {
                     throw new IllegalStateException("A was not killed");
                  }

                  return;
               }

               check("crash_ended", lastEnding(), lastEnding().equals("CloverQaA:DISCONNECT"));
               check("crash_ticket_released", tickets(hage), ticketsFree(hage));
               break;
            case 34:
               if (!rejoined(a, null, hage, "crash")) {
                  if (now - since > 40000L) {
                     throw new IllegalStateException("A did not come back after the crash");
                  }

                  return;
               }

               signal("crash_rejoined");
               break;
            case 35:
               if (!acked("crash_rejoined", "A2")) {
                  return;
               }

               startAndWaitAway(a);
               break;
            case 36:
               if (!awayNow(a, now)) {
                  return;
               }

               write("stop_body.txt", a.getX() + "," + a.getY() + "," + a.getZ());
               measurements.put("max_tick_ms_run1", String.format("%.1f", maxTickMs));
               measurements.put("preload_radius", SceneCamera.PRELOAD_RADIUS);
               measurements.put("preload_chunks", PRELOAD_CHUNKS);
               measurements.put("preloads", List.copyOf(preloads));
               measurements.put("ticks_over_50ms_run1", List.copyOf(slowTicks));
               measurements.put("endings", List.copyOf(endings));
               signal("server_stopping");
               finish(server, false);
               return;
            case 37:
            case 38:
            case 39:
            case 40:
            case 41:
            case 42:
            case 43:
            case 44:
            case 45:
            case 46:
            case 47:
            case 48:
            case 49:
            case 50:
            case 51:
            case 52:
            case 53:
            case 54:
            case 55:
            case 56:
            case 57:
            case 58:
            case 59:
            case 60:
            case 61:
            case 62:
            case 63:
            case 64:
            case 65:
            case 66:
            case 67:
            case 68:
            case 69:
            case 70:
            case 71:
            case 72:
            case 73:
            case 74:
            case 75:
            case 76:
            case 77:
            case 78:
            case 79:
            case 80:
            case 81:
            case 82:
            case 83:
            case 84:
            case 85:
            case 86:
            case 87:
            case 88:
            case 89:
            case 90:
            case 91:
            case 92:
            case 93:
            case 94:
            case 95:
            case 96:
            case 97:
            case 98:
            case 99:
            default:
               throw new IllegalStateException("Unexpected phase " + phase);
            case 100:
               if (a != null && a.tickCount >= 80 && a.connection.hasClientLoaded()) {
                  check(
                     "restart_login_marker_unfinished",
                     loginMarker,
                     !loginMarker.isNone() && !loginMarker.finished() && loginMarker.scene().equals("skull_reveal")
                  );
                  check("restart_marker_cleaned", a.getData(CloverAttachments.SCENE_MARKER), ((SceneMarker)a.getData(CloverAttachments.SCENE_MARKER)).isNone());
                  check("restart_no_session", SceneCamera.active(a), !SceneCamera.active(a));
                  check("restart_body_where_it_stood", a.position() + " vs " + read("stop_body.txt"), sameBody(a, read("stop_body.txt")));
                  check("restart_centre_at_body", centre(a), centre(a).equals(a.chunkPosition()));
                  check("restart_survival", a.gameMode(), a.gameMode() == GameType.SURVIVAL);
                  check("restart_ticket_none", tickets(hage), tickets(hage) == 0);
                  float health = a.getHealth();
                  a.invulnerableTime = 0;
                  mobHit(a, hage);
                  check("restart_vulnerable_again", a.getHealth() + " of " + health, a.getHealth() < health);
                  a.setHealth(a.getMaxHealth());
                  signal("complete");
                  break;
               }

               if (now - since > 6000L) {
                  throw new IllegalStateException("A did not rejoin after the restart");
               }

               return;
            case 101:
               if (a != null && now - since < 1200L) {
                  return;
               }

               finish(server, true);
               return;
         }

         BlockClover.LOGGER.info("Scene camera QA phase {} done at {}; failures {}", new Object[]{phase, now, failures});
         phase++;
         since = now;
      }
   }

   private static void startAndWaitAway(ServerPlayer a) {
      if (!HageOverlookCutscene.start(a, false, true)) {
         throw new IllegalStateException("scene did not start in phase " + phase);
      }
   }

   private static boolean awayNow(ServerPlayer a, long now) {
      if (a != null && away(a)) {
         return true;
      } else if (now - since > 400L) {
         throw new IllegalStateException("chunk view never moved in phase " + phase);
      } else {
         return false;
      }
   }

   private static void restored(String name, ServerPlayer a, ServerPlayer b, ServerLevel hage, String reason) {
      check(name + "_reason", lastEnding(), lastEnding().equals("CloverQaA:" + reason));
      check(name + "_centre_home", centre(a) + " body " + a.chunkPosition(), centre(a).equals(a.chunkPosition()));
      check(name + "_body_unchanged", a.position(), bodyAtStart == null || a.position().equals(bodyAtStart));
      check(name + "_survival", a.gameMode(), a.gameMode() == GameType.SURVIVAL);
      check(name + "_views_full", views(a, b), view(a, b) == FightGroups.PlayerView.FULL && view(b, a) == FightGroups.PlayerView.FULL);
      check(name + "_ticket_released", tickets(hage), ticketsFree(hage));
   }

   private static boolean rejoined(ServerPlayer a, ServerPlayer b, ServerLevel hage, String name) {
      if (a != null && a.tickCount >= 40) {
         check(name + "_login_marker_unfinished", loginMarker, !loginMarker.isNone() && !loginMarker.finished());
         check(name + "_marker_cleaned", a.getData(CloverAttachments.SCENE_MARKER), ((SceneMarker)a.getData(CloverAttachments.SCENE_MARKER)).isNone());
         check(name + "_no_session", SceneCamera.active(a), !SceneCamera.active(a));
         check(name + "_body_where_it_stood", a.position() + " vs " + bodyAtStart, a.position().distanceTo(bodyAtStart) < 0.001);
         check(name + "_centre_at_body", centre(a), centre(a).equals(a.chunkPosition()));
         check(name + "_survival", a.gameMode(), a.gameMode() == GameType.SURVIVAL);
         if (b != null) {
            check(name + "_views_full", views(a, b), view(a, b) == FightGroups.PlayerView.FULL && view(b, a) == FightGroups.PlayerView.FULL);
         }

         loginMarker = SceneMarker.NONE;
         ids(a, b);
         return true;
      } else {
         return false;
      }
   }

   private static boolean away(ServerPlayer a) {
      ChunkPos target = SceneCamera.viewCentre(a);
      return target != null && !target.equals(a.chunkPosition()) && target.equals(centre(a));
   }

   private static ChunkPos centre(ServerPlayer p) {
      return p.getChunkTrackingView() instanceof Positioned view ? view.center() : new ChunkPos(Integer.MIN_VALUE, 0);
   }

   private static int tickets(ServerLevel hage) {
      HageOverlookCutsceneData data = HageOverlookCutsceneData.scene("skull_reveal");
      ChunkPos c = ChunkPos.containing(BlockPos.containing(data.viewCentre));
      TicketStorage storage = (TicketStorage)hage.getDataStorage().computeIfAbsent(TicketStorage.TYPE);
      int r = SceneCamera.PRELOAD_RADIUS;
      int n = 0;

      for (int dx = -r - 13; dx <= r; dx++) {
         for (int dz = -r; dz <= r + 4; dz++) {
            n += (int)storage.getTickets(new ChunkPos(c.x() + dx, c.z() + dz).pack())
               .stream()
               .filter(t -> t.getType() == SceneCamera.SCENE_TICKET.get() && t.getTicketLevel() == SCENE_TICKET_LEVEL)
               .count();
         }
      }

      return n;
   }

   private static boolean ticketsFree(ServerLevel hage) {
      return tickets(hage) == 0 || SceneCamera.preloadUsers() == 0;
   }

   private static void sampleEnd(MinecraftServer server, int tickPhase, double ms) {
      ServerPlayer a = player(server, "A");
      if (tickPhase == 5 && a != null) {
         ChunkPos actual = centre(a);
         if (observedCentres.size() < expectedCentres.size() && actual.equals(expectedCentres.get(observedCentres.size()))) {
            observedCentres.add(actual);
         }

         if (wasAway && actual.equals(a.chunkPosition())) {
            returned = true;
         }

         if (away(a)) {
            wasAway = true;
         }

         if (returned) {
            (SceneCamera.active(a) ? returnTicks : (releasedAt < 0L ? releaseTicks : afterTicks)).add(ms);
         }
      }
   }

   private static Map<String, Object> tickStats(List<Double> ticks) {
      Map<String, Object> row = new LinkedHashMap<>();
      List<Double> sorted = ticks.stream().sorted().toList();
      row.put("ticks", sorted.size());
      if (sorted.isEmpty()) {
         return row;
      } else {
         row.put("worst_tick_ms", String.format("%.1f", sorted.getLast()));
         row.put("p95_tick_ms", String.format("%.1f", sorted.get((int)Math.ceil(0.95 * sorted.size()) - 1)));
         row.put("ticks_over_50ms", sorted.stream().filter(t -> t > 50.0).count());
         return row;
      }
   }

   private static void samplePreload(ServerPlayer a, double ms) {
      double preload = a == null ? -1.0 : SceneCamera.preloadMs(a);
      boolean loading = a != null && SceneCamera.active(a) && preload < 0.0;
      if (loading || preload >= 0.0 && !preloadTicks.isEmpty()) {
         preloadTicks.add(ms);
      }

      if (!loading && !preloadTicks.isEmpty()) {
         if (preload >= 0.0) {
            List<Double> sorted = preloadTicks.stream().sorted().toList();
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("phase", phase);
            row.put("kind", preloads.isEmpty() ? "cold" : "warm");
            row.put("preload_ms", String.format("%.1f", preload));
            row.put("ticks", sorted.size());
            row.put("worst_tick_ms", String.format("%.1f", sorted.getLast()));
            row.put("p95_tick_ms", String.format("%.1f", sorted.get((int)Math.ceil(0.95 * sorted.size()) - 1)));
            row.put("ticks_over_50ms", sorted.stream().filter(t -> t > 50.0).count());
            preloads.add(row);
            BlockClover.LOGGER.info("Scene camera QA preload {}", row);
         }

         preloadTicks.clear();
      }
   }

   private static String lastEnding() {
      return endings.isEmpty() ? "" : endings.getLast();
   }

   private static boolean sameBody(ServerPlayer a, String saved) {
      String[] p = saved.split(",");
      return a.position().distanceTo(new Vec3(Double.parseDouble(p[0]), Double.parseDouble(p[1]), Double.parseDouble(p[2]))) < 0.001;
   }

   private static ServerLevel hage(MinecraftServer server) {
      return Objects.requireNonNull(server.getLevel(HageWorld.LEVEL), "Hage level");
   }

   private static ServerPlayer player(MinecraftServer server, String role) {
      return server.getPlayerList().getPlayerByName("CloverQa" + role);
   }

   private static FightGroups.PlayerView view(ServerPlayer viewer, ServerPlayer subject) {
      return FightGroups.playerView(viewer, subject);
   }

   private static String views(ServerPlayer a, ServerPlayer b) {
      return a != null && b != null ? "A sees B " + view(a, b) + ", B sees A " + view(b, a) : "-";
   }

   private static void prepare(ServerPlayer p, ServerLevel hage, Vec3 spot) {
      p.setGameMode(GameType.SURVIVAL);
      p.setHealth(p.getMaxHealth());
      p.getFoodData().setFoodLevel(20);
      BlockPos feet = BlockPos.containing(spot);
      hage.getChunk(feet);

      for (int i = 0; i < 24 && (!free(hage, feet) || !free(hage, feet.above())); i++) {
         feet = feet.above();
      }

      for (int i = 0; i < 24 && free(hage, feet.below()); i++) {
         feet = feet.below();
      }

      p.teleportTo(hage, spot.x, feet.getY(), spot.z, Set.of(), 90.0F, 0.0F, true);
   }

   private static void mobHit(ServerPlayer p, ServerLevel level) {
      p.invulnerableTime = 0;
      p.hurtServer(level, p.damageSources().fellOutOfWorld(), 6.0F);
   }

   private static boolean free(ServerLevel level, BlockPos pos) {
      return level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
   }

   private static void ids(ServerPlayer a, ServerPlayer b) {
      if (a != null) {
         write("A.id", Integer.toString(a.getId()));
      }

      if (b != null) {
         write("B.id", Integer.toString(b.getId()));
      }
   }

   private static boolean acked(String signal, String... roles) {
      if (Files.exists(DIR.resolve("client_failure.txt"))) {
         throw new IllegalStateException("A client failed at " + signal);
      } else {
         for (String role : roles) {
            if (!Files.exists(DIR.resolve(signal + "." + role))) {
               return false;
            }
         }

         return true;
      }
   }

   private static void check(String name, Object observed, boolean passed) {
      measurements.put(name, String.valueOf(observed));
      if (!passed) {
         failures.add(name + " observed " + observed);
      }
   }

   private static void signal(String name) {
      write(name, "ok");
   }

   private static void write(String name, String value) {
      try {
         Files.writeString(DIR.resolve(name), value);
      } catch (IOException var3) {
         throw new UncheckedIOException(var3);
      }
   }

   private static String read(String name) {
      try {
         return Files.readString(DIR.resolve(name)).trim();
      } catch (IOException var2) {
         throw new UncheckedIOException(var2);
      }
   }

   private static void finish(MinecraftServer server, boolean last) {
      finished = true;
      Map<String, Object> report = new LinkedHashMap<>();
      boolean passed = failures.isEmpty() && (last ? phase >= 101 : phase >= 36);
      report.put("status", passed ? "passed" : "failed");
      report.put("run", RESTART ? 2 : 1);
      report.put("dedicated", server.isDedicatedServer());
      report.put("phase", phase);
      report.put("measurements", measurements);
      report.put("failures", failures);
      if (!failures.isEmpty()) {
         write("failure.txt", failures.toString());
      }

      String json = new GsonBuilder().setPrettyPrinting().create().toJson(report);

      try {
         Files.writeString(Path.of(System.getProperty("blockclover.serverAuditOutput", "server-audit.json")), json);
         Files.writeString(DIR.resolve(RESTART ? "server-run2.json" : "server-run1.json"), json);
      } catch (IOException var9) {
         throw new UncheckedIOException(var9);
      } finally {
         if (last || !passed) {
            signal("complete");
         }

         server.halt(false);
      }
   }
}
