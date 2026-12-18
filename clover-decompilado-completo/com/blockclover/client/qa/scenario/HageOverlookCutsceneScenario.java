package com.blockclover.client.qa.scenario;

import com.blockclover.client.cutscene.ClientOverlookCutscene;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.cutscene.HageOverlookCutscene;
import com.blockclover.cutscene.HageOverlookCutsceneData;
import com.blockclover.magic.UnlockMarks;
import com.blockclover.quest.CloverQuests;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.QuestSave;
import com.blockclover.quest.QuestService;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.stats.CloverStats;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.client.event.RenderFrameEvent.Post;
import net.neoforged.neoforge.common.NeoForge;

public final class HageOverlookCutsceneScenario implements ClientQaScenario {
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final double MIN_BLOCK_CLEARANCE = 1.5;
   private static final Vec3 LANDMARK_OVERLOOK = new Vec3(70.5, 109.0, -86.5);
   private static final Vec3 LANDMARK_VILLAGE = new Vec3(0.0, 76.0, 0.0);
   private static final Vec3[] CLIMB_WAYPOINTS = new Vec3[]{
      new Vec3(28.0, 74.0, 3.0),
      new Vec3(25.0, 74.0, -6.0),
      new Vec3(25.0, 75.0, -20.0),
      new Vec3(23.0, 75.0, -34.0),
      new Vec3(30.0, 76.0, -48.0),
      new Vec3(35.0, 77.0, -62.0),
      new Vec3(40.0, 78.0, -76.0),
      new Vec3(41.0, 78.0, -78.0),
      new Vec3(45.0, 80.0, -92.0),
      new Vec3(52.0, 84.0, -106.0),
      new Vec3(66.0, 93.0, -107.0),
      new Vec3(80.0, 105.0, -112.0),
      new Vec3(87.0, 111.0, -112.0),
      new Vec3(84.0, 110.0, -103.0),
      new Vec3(79.0, 110.0, -95.0),
      new Vec3(70.5, 109.0, -86.5)
   };
   private final HageOverlookCutsceneScenario.WindowStats climbStats = new HageOverlookCutsceneScenario.WindowStats();
   private final HageOverlookCutsceneScenario.WindowStats cutsceneStats = new HageOverlookCutsceneScenario.WindowStats();
   private volatile int samplingPhase;
   private Consumer<Post> frameListener;
   private final Set<String> seenShots = new HashSet<>();
   private final Set<String> seenText = new HashSet<>();
   private final List<String> veilViolations = new ArrayList<>();
   private final List<String> cameraSyncViolations = new ArrayList<>();
   private final List<String> teleportViolations = new ArrayList<>();
   private final List<String> localBoundsViolations = new ArrayList<>();
   private final List<String> blockClipViolations = new ArrayList<>();
   private double maxEyeDistFromOrigin;
   private int sampledClearancePoints;
   private int waypointIdx;
   private long waypointLastProgressMs;
   private double waypointLastDist;
   private boolean savedAutoJump;
   private CameraType savedCamera;
   private int initialRenderDistance;
   private String savedQuests;
   private Vec3 triggerPos;
   private Vec3 replayStartPos;
   private HageOverlookCutsceneData.View qaEntryView;

   @Override
   public String description() {
      return "Benchmark hill-climb & Overlook cutscene frame times, flicker, shots, and clean restore";
   }

   @Override
   public long timeoutSeconds() {
      return 300L;
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.waitFor("world_loaded", ANY, 0.0F, 80.0F, mc -> {
         if (mc.player != null && mc.player.isDeadOrDying()) {
            mc.player.respawn();
            return false;
         } else {
            RoadQuestScenario.closeChapterCards(mc);
            return mc.player != null && mc.level != null && mc.getSingleplayerServer() != null && mc.gui.screen() == null;
         }
      });
      s.command("daytime_overlook", ANY, 0.05F, "execute in blockclover:hage run time set 3500");
      s.command("clear_weather_overlook", ANY, 0.05F, "execute in blockclover:hage run weather clear");
      s.action("stage_april_climb_start", ANY, 0.05F, (mc, log) -> {
         this.savedCamera = mc.options.getCameraType();
         this.savedAutoJump = (Boolean)mc.options.autoJump().get();
         this.initialRenderDistance = (Integer)mc.options.renderDistance().get();
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         mc.options.autoJump().set(true);
         this.seenShots.clear();
         this.seenText.clear();
         this.veilViolations.clear();
         this.cameraSyncViolations.clear();
         this.teleportViolations.clear();
         this.localBoundsViolations.clear();
         this.blockClipViolations.clear();
         this.maxEyeDistFromOrigin = 0.0;
         this.climbStats.reset();
         this.cutsceneStats.reset();
         this.samplingPhase = 0;
         this.sampledClearancePoints = 0;
         this.waypointIdx = 1;
         this.waypointLastProgressMs = 0L;
         this.waypointLastDist = Double.MAX_VALUE;
         this.triggerPos = null;
         if (this.frameListener != null) {
            NeoForge.EVENT_BUS.unregister(this.frameListener);
         }

         this.frameListener = e -> {
            int phase = this.samplingPhase;
            if (phase == 1) {
               this.climbStats.sample(mc);
            } else if (phase == 2) {
               this.cutsceneStats.sample(mc);
            }

            if (phase != 0) {
               this.recordSample();
            }
         };
         NeoForge.EVENT_BUS.addListener(this.frameListener);
         log.log("overlook_env initialRenderDistance=" + this.initialRenderDistance + " " + detectShaderState());
         HageQa.onServer(mc, p -> {
            this.savedQuests = ((QuestSave)p.getData(CloverQuests.QUEST_SAVE)).json().toString();
            ServerLevel hage = HageQa.hage(p);
            hage.getGameRules().set(GameRules.SPAWN_MOBS, false, hage.getServer());
            p.setGameMode(GameType.SURVIVAL);
            p.resetFallDistance();
            p.setDeltaMovement(Vec3.ZERO);
            p.setHealth(p.getMaxHealth());
            p.getFoodData().setFoodLevel(20);
            p.removeData(CloverAttachments.BOUND_GRIMOIRES);
            p.removeData(CloverAttachments.PAGE_BOOKMARKS);
            p.setData(CloverAttachments.UNLOCK_MARKS, UnlockMarks.NONE);
            QuestQa.reset(p);
            CloverStats.setLevel(p, 5);
            Vec3 start = CLIMB_WAYPOINTS[0];
            p.teleportTo(hage, start.x, start.y + 0.5, start.z, Set.of(), 180.0F, 5.0F, true);
            QuestQa.month(p, "april");
            p.resetFallDistance();
            p.setDeltaMovement(Vec3.ZERO);
            p.setHealth(p.getMaxHealth());
            log.log("Staged april at climb start pos=" + p.position());
            return null;
         });
      });
      s.waitFor("settle_before_climb", ANY, 2.0F, 15.0F, mc -> {
         RoadQuestScenario.closeChapterCards(mc);
         return mc.player != null && !ClientOverlookCutscene.active() && mc.gui.screen() == null;
      });
      s.action("begin_climb_measurement", ANY, 0.02F, (mc, log) -> {
         this.climbStats.reset();
         this.samplingPhase = 1;
         log.log("climb_start pos=" + (mc.player == null ? "null" : mc.player.position()) + " rd=" + mc.options.renderDistance().get());
      });
      s.waitFor("run_up_hill_to_overlook", ANY, 0.05F, 45.0F, mc -> {
         RoadQuestScenario.closeChapterCards(mc);
         if (ClientOverlookCutscene.active()) {
            mc.options.keyUp.setDown(false);
            mc.options.keySprint.setDown(false);
            this.samplingPhase = 2;
            this.cutsceneStats.reset();
            if (this.qaEntryView == null && mc.player != null) {
               Vec3 p = mc.player.position();
               this.qaEntryView = new HageOverlookCutsceneData.View(p.add(0.0, 1.62, 0.0), new Vec3(-120.0, 105.0, -6.0), 70.0, true);
            }

            return ClientOverlookCutscene.currentFrame() != null;
         } else if (mc.player == null) {
            return false;
         } else {
            Vec3 pos = mc.player.position();

            while (this.waypointIdx < CLIMB_WAYPOINTS.length - 1 && pos.subtract(CLIMB_WAYPOINTS[this.waypointIdx]).horizontalDistance() < 4.5) {
               this.waypointIdx++;
               this.waypointLastDist = Double.MAX_VALUE;
               this.waypointLastProgressMs = System.currentTimeMillis();
            }

            Vec3 target = CLIMB_WAYPOINTS[Math.min(this.waypointIdx, CLIMB_WAYPOINTS.length - 1)];
            double dist = pos.subtract(target).horizontalDistance();
            long nowMs = System.currentTimeMillis();
            if (this.waypointLastProgressMs != 0L && !(dist < this.waypointLastDist - 0.5)) {
               if (nowMs - this.waypointLastProgressMs > 1800L) {
                  Vec3 stepTarget = target;

                  try {
                     HageQa.onServer(mc, p -> {
                        p.teleportTo(HageQa.hage(p), stepTarget.x, stepTarget.y + 0.5, stepTarget.z, Set.of(), p.getYRot(), 0.0F, true);
                        return null;
                     });
                  } catch (Exception var13) {
                  }

                  this.waypointLastDist = Double.MAX_VALUE;
                  this.waypointLastProgressMs = nowMs;
               }
            } else {
               this.waypointLastDist = dist;
               this.waypointLastProgressMs = nowMs;
            }

            double dx = target.x - pos.x;
            double dz = target.z - pos.z;
            float yaw = (float)Math.toDegrees(Math.atan2(-dx, dz));
            mc.player.setYRot(yaw);
            mc.player.setYHeadRot(yaw);
            mc.player.setXRot(0.0F);
            mc.options.keyUp.setDown(true);
            mc.options.keySprint.setDown(true);
            return false;
         }
      });
      s.action("log_climb_metrics_and_try_escape", ANY, 0.2F, (mc, log) -> {
         mc.options.keyUp.setDown(false);
         mc.options.keySprint.setDown(false);
         log.log(this.climbStats.summary("overlook_climb_perf"));
         this.triggerPos = HageQa.onServer(mc, Entity::position);
         boolean skippable = ClientOverlookCutscene.skippable();
         HageQa.result(log, "overlook_first_viewing_not_skippable", !skippable, "skippable=" + skippable);
         ClientAudit.Script.tapKey(mc, 256);
      });
      s.action(
         "verify_first_viewing_escape_blocked",
         ANY,
         0.1F,
         (mc, log) -> {
            boolean stillActive = ClientOverlookCutscene.active() && mc.gui.screen() == null;
            boolean serverActive = serverBool(mc, HageOverlookCutscene::active);
            HageQa.result(
               log, "overlook_escape_blocked", stillActive && serverActive, "clientActive=" + ClientOverlookCutscene.active() + " serverActive=" + serverActive
            );
         }
      );
      List<SkullSceneCaptureScenario.Shot> storyboard = SkullSceneCaptureScenario.storyboard();

      for (int idx = 0; idx < storyboard.size(); idx++) {
         int shotIdx = idx;
         SkullSceneCaptureScenario.Shot shot = storyboard.get(idx);
         s.waitFor(
            "wait_shot_" + shotIdx,
            ANY,
            0.05F,
            25.0F,
            mc -> !ClientOverlookCutscene.active() || !ClientOverlookCutscene.holding() && ClientOverlookCutscene.seconds(0.0F) >= shot.middle()
         );
         s.action("audit_shot_" + shotIdx, ANY, 0.02F, (mc, log) -> {
            this.checkShotState(mc, log, shot.id());
            log.captureFrame(mc, "overlook_s" + shotIdx);
            this.auditLoadedClearance(mc, shot.start(), shot.end());
         });
      }

      s.waitFor("overlook_finishes_naturally", ANY, 0.1F, 25.0F, mc -> !ClientOverlookCutscene.active() && serverBool(mc, p -> !HageOverlookCutscene.active(p)));
      s.action(
         "verify_perf_and_restore",
         ANY,
         0.1F,
         (mc, log) -> {
            this.samplingPhase = 0;
            HageOverlookCutsceneData data = played();
            HageOverlookCutsceneData.View view = this.qaEntryView != null
               ? this.qaEntryView
               : new HageOverlookCutsceneData.View(data.origin.add(0.0, 1.62, 0.0), new Vec3(-120.0, 105.0, -6.0), 70.0, true);

            for (int i = 0; i <= data.durationTicks(); i++) {
               double t = i / 20.0;
               double v = data.sample(t, view).veil();
               if (v != 0.0) {
                  this.veilViolations.add(String.format(Locale.ROOT, "t=%.2f veil=%.3f", t, v));
               }
            }

            ClientOverlookCutscene.FrameMetrics fm = ClientOverlookCutscene.metrics();
            int currentRd = (Integer)mc.options.renderDistance().get();
            log.log(this.cutsceneStats.summary("overlook_cutscene_perf"));
            log.log(
               String.format(
                  Locale.ROOT,
                  "overlook_perf %s frames=%d avgFrameMs=%.2f p95FrameMs=%.2f p99FrameMs=%.2f maxFrameMs=%.2f stutterFrames=%d loadWaitMs=%.1f rdInitial=%d currentRd=%d maxEyeRadius=%.1fb",
                  detectShaderState(),
                  fm.frameCount(),
                  fm.avgFrameMs(),
                  fm.p95FrameMs(),
                  fm.p99FrameMs(),
                  fm.maxFrameMs(),
                  fm.stutterFramesOver50ms(),
                  fm.loadWaitMs(),
                  this.initialRenderDistance,
                  currentRd,
                  this.maxEyeDistFromOrigin
               )
            );
            HageQa.result(
               log,
               "overlook_climb_zero_rd_changes",
               this.climbStats.rdChanges == 0,
               "rdChanges=" + this.climbStats.rdChanges + " rdRange=" + this.climbStats.minRd + ".." + this.climbStats.maxRd
            );
            HageQa.result(
               log,
               "overlook_cutscene_zero_rd_changes",
               this.cutsceneStats.rdChanges == 0,
               "rdChanges=" + this.cutsceneStats.rdChanges + " rdRange=" + this.cutsceneStats.minRd + ".." + this.cutsceneStats.maxRd
            );
            HageQa.result(
               log,
               "overlook_zero_black_veil_frames",
               this.veilViolations.isEmpty(),
               this.veilViolations.isEmpty()
                  ? "No black veil in the storyboard or during playback"
                  : "violations=" + this.veilViolations.stream().limit(5L).toList()
            );
            HageQa.result(
               log,
               "overlook_real_camera_placed_every_shot",
               this.cameraSyncViolations.isEmpty(),
               this.cameraSyncViolations.isEmpty() ? "vanilla mainCamera matched authored spline on every shot" : "violations=" + this.cameraSyncViolations
            );
            HageQa.result(
               log,
               "overlook_render_distance_restored",
               currentRd == this.initialRenderDistance,
               "initial=" + this.initialRenderDistance + " current=" + currentRd
            );
            HageQa.result(
               log,
               "overlook_zero_player_teleports",
               this.teleportViolations.isEmpty(),
               this.teleportViolations.isEmpty() ? "player stayed within 0.05 blocks of triggerPos across every shot" : "moved=" + this.teleportViolations
            );
            HageQa.result(
               log,
               "overlook_camera_stays_in_loaded_region",
               this.localBoundsViolations.isEmpty(),
               this.localBoundsViolations.isEmpty()
                  ? String.format(
                     Locale.ROOT,
                     "overlook shots within %.1fb of the overlook with its chunks loaded; skull and rib shots inside the preload with the eye and view centre loaded",
                     data.maxRadiusBlocks()
                  )
                  : "violations=" + this.localBoundsViolations
            );
            HageQa.result(
               log,
               "overlook_zero_block_clips",
               this.blockClipViolations.isEmpty(),
               "sampled="
                  + this.sampledClearancePoints
                  + " clips="
                  + this.blockClipViolations.size()
                  + (this.blockClipViolations.isEmpty() ? "" : " first=" + this.blockClipViolations.getFirst())
            );
            HageQa.onServer(
               mc,
               p -> {
                  double dist = this.triggerPos == null ? 999.0 : p.position().distanceTo(this.triggerPos);
                  boolean watched = QuestService.flags(p).getOrDefault("prelude.overlook.watched", false);
                  boolean shotsOk = storyboard.stream().allMatch(shotx -> this.seenShots.contains(shotx.id()));
                  boolean hyphenFree = !this.seenText.isEmpty() && this.seenText.stream().noneMatch(t -> t.contains("-") || t.contains("–") || t.contains("—"));
                  boolean visibleAgain = !p.isInvisible();
                  HageQa.result(
                     log,
                     "overlook_showcase_complete_and_restored",
                     shotsOk && hyphenFree && watched && dist < 0.1 && visibleAgain,
                     "shots="
                        + this.seenShots
                        + " texts="
                        + this.seenText.size()
                        + " hyphenFree="
                        + hyphenFree
                        + " watched="
                        + watched
                        + " dist="
                        + String.format(Locale.ROOT, "%.3f", dist)
                        + " visible="
                        + visibleAgain
                  );
                  return null;
               }
            );
         }
      );
      s.command("sunset_overlook_replay_time", ANY, 0.05F, "execute in blockclover:hage run time set 12500");
      s.action("capture_replay_start_pos", ANY, 0.02F, (mc, log) -> HageQa.onServer(mc, p -> {
         this.replayStartPos = p.position();
         return null;
      }));
      s.command("start_overlook_replay", ANY, 0.05F, "execute as @p run clover cutscene overlook");
      s.waitFor("overlook_replay_active", ANY, 0.05F, 12.0F, mc -> ClientOverlookCutscene.active() && ClientOverlookCutscene.seconds(0.0F) >= 1.5);
      s.capture("overlook_sunset_replay", ANY, 0.05F);
      s.action("skip_overlook_replay", ANY, 0.15F, (mc, log) -> {
         boolean skippable = ClientOverlookCutscene.skippable();
         HageQa.result(log, "overlook_replay_skippable", skippable, "skippable=" + skippable);
         ClientAudit.Script.tapKey(mc, 256);
      });
      s.waitFor("overlook_replay_exited", ANY, 0.05F, 12.0F, mc -> !ClientOverlookCutscene.active() && serverBool(mc, p -> !HageOverlookCutscene.active(p)));
      s.action(
         "restore_after_overlook_qa",
         ANY,
         0.1F,
         (mc, log) -> {
            this.samplingPhase = 0;
            if (this.frameListener != null) {
               NeoForge.EVENT_BUS.unregister(this.frameListener);
               this.frameListener = null;
            }

            mc.options.keyUp.setDown(false);
            mc.options.keySprint.setDown(false);
            mc.options.autoJump().set(this.savedAutoJump);
            mc.options.setCameraType(this.savedCamera);
            int finalRd = (Integer)mc.options.renderDistance().get();
            HageQa.result(
               log,
               "overlook_replay_skip_restores_render_distance",
               finalRd == this.initialRenderDistance,
               "initial=" + this.initialRenderDistance + " final=" + finalRd
            );
            HageQa.onServer(
               mc,
               p -> {
                  Vec3 ref = this.replayStartPos != null ? this.replayStartPos : this.triggerPos;
                  double dist = ref == null ? 999.0 : p.position().subtract(ref).horizontalDistance();
                  HageQa.result(
                     log,
                     "overlook_replay_skip_restores_player",
                     dist < 0.1 && p.onGround() && !p.isInvisible(),
                     "horizontal="
                        + String.format(Locale.ROOT, "%.3f", dist)
                        + " ref="
                        + ref
                        + " pos="
                        + p.position()
                        + " onGround="
                        + p.onGround()
                        + " visible="
                        + !p.isInvisible()
                  );
                  if (this.savedQuests != null) {
                     QuestQa.load(p, this.savedQuests);
                  }

                  return null;
               }
            );
         }
      );
      s.done(ANY, 0.1F);
   }

   private void checkShotState(Minecraft mc, ClientAudit.Script log, String expectedShot) throws Exception {
      HageOverlookCutsceneData.CameraFrame frame = ClientOverlookCutscene.currentFrame();
      Vec3 camPos = mc.gameRenderer.mainCamera().position();
      double camErr = frame == null ? 999.0 : camPos.distanceTo(frame.eye());
      boolean eyeChunk = frame != null && clientHasChunk(mc, frame.eye());
      boolean overlookChunk = clientHasChunk(mc, LANDMARK_OVERLOOK);
      boolean villageChunk = clientHasChunk(mc, LANDMARK_VILLAGE);
      int loadedChunks = mc.level == null ? 0 : mc.level.getChunkSource().getLoadedChunksCount();
      int rd = (Integer)mc.options.renderDistance().get();
      double playerMove = HageQa.onServer(mc, p -> this.triggerPos == null ? 999.0 : p.position().distanceTo(this.triggerPos));
      String activeShot = frame == null ? "<none>" : frame.shot();
      double distFromPlayer = frame != null && this.triggerPos != null ? frame.eye().subtract(this.triggerPos).horizontalDistance() : -1.0;
      double distFromOrigin = frame == null ? -1.0 : frame.eye().subtract(LANDMARK_OVERLOOK).horizontalDistance();
      if (distFromOrigin > this.maxEyeDistFromOrigin) {
         this.maxEyeDistFromOrigin = distFromOrigin;
      }

      log.log(
         String.format(
            Locale.ROOT,
            "overlook_shot %s active=%s camErr=%.3f eyeDistFromPlayer=%.1fb eyeDistFromOrigin=%.1fb eyeChunk=%b overlookChunk=%b villageChunk=%b loadedChunks=%d rd=%d playerMove=%.4f veil=%.3f",
            expectedShot,
            activeShot,
            camErr,
            distFromPlayer,
            distFromOrigin,
            eyeChunk,
            overlookChunk,
            villageChunk,
            loadedChunks,
            rd,
            playerMove,
            frame == null ? -1.0 : frame.veil()
         )
      );
      String shown = ClientOverlookCutscene.presentedShot();
      if (activeShot.equals(expectedShot) && expectedShot.equals(shown) && !(camErr > 2.5)) {
         this.seenShots.add(activeShot);
      } else {
         this.cameraSyncViolations
            .add(expectedShot + "(shot=" + activeShot + ",shown=" + shown + ",camErr=" + String.format(Locale.ROOT, "%.2f", camErr) + ")");
      }

      String issue = SkullSceneCaptureScenario.eyeProblem(mc);
      if (!issue.isEmpty()) {
         this.blockClipViolations.add(expectedShot + " " + issue);
      }

      if (playerMove >= 0.1) {
         this.teleportViolations.add(expectedShot + "(moved=" + String.format(Locale.ROOT, "%.2f", playerMove) + ")");
      }

      HageOverlookCutsceneData scene = played();
      boolean skull = frame != null && "skull".equals(regionOf(scene, frame.shot()));
      boolean loaded = SkullSceneCaptureScenario.viewLoaded(mc, ClientOverlookCutscene.seconds(0.0F));
      boolean bad = !loaded
         || skull != ClientOverlookCutscene.away()
         || !eyeChunk
         || (skull ? !scene.insidePreload(frame.eye()) : distFromOrigin > scene.maxRadiusBlocks() + 0.5 || !overlookChunk || !villageChunk);
      if (bad) {
         this.localBoundsViolations
            .add(
               String.format(
                  Locale.ROOT,
                  "%s(originDist=%.1fb,eyeChunk=%b,overlookChunk=%b,villageChunk=%b,viewLoaded=%b,away=%b)",
                  expectedShot,
                  distFromOrigin,
                  eyeChunk,
                  overlookChunk,
                  villageChunk,
                  loaded,
                  ClientOverlookCutscene.away()
               )
            );
      }
   }

   private static boolean clientHasChunk(Minecraft mc, Vec3 pos) {
      return mc.level == null ? false : mc.level.getChunkSource().hasChunk(Mth.floor(pos.x) >> 4, Mth.floor(pos.z) >> 4);
   }

   private static String detectShaderState() {
      String irisState;
      try {
         Class<?> apiClass = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
         Object api = apiClass.getMethod("getInstance").invoke(null);
         boolean inUse = Boolean.TRUE.equals(apiClass.getMethod("isShaderPackInUse").invoke(api));
         irisState = "iris=present shadersInUse=" + inUse;
      } catch (Throwable var5) {
         irisState = "iris=absent shadersInUse=false";
      }

      boolean dhPresent;
      try {
         Class.forName("com.seibel.distanthorizons.api.DhApi");
         dhPresent = true;
      } catch (Throwable var4) {
         dhPresent = false;
      }

      return irisState + " dh=" + dhPresent;
   }

   private void auditLoadedClearance(Minecraft mc, double fromSeconds, double toSeconds) throws Exception {
      HageOverlookCutsceneData data = played();
      HageOverlookCutsceneData.View view = this.qaEntryView != null
         ? this.qaEntryView
         : new HageOverlookCutsceneData.View(data.origin.add(0.0, 1.62, 0.0), new Vec3(-120.0, 105.0, -6.0), 70.0, true);
      HageQa.onServer(mc, p -> {
         ServerLevel level = HageQa.hage(p);

         for (double t = fromSeconds; t <= toSeconds + 1.0E-6; t += 0.25) {
            HageOverlookCutsceneData.CameraFrame f = data.sample(t, view, this.triggerPos == null ? data.origin : this.triggerPos);
            Vec3 eye = f.eye();
            int cx = Mth.floor(eye.x) >> 4;
            int cz = Mth.floor(eye.z) >> 4;
            if (level.hasChunk(cx, cz)) {
               this.sampledClearancePoints++;
               boolean authored = t >= data.entrySeconds && !f.viewRestored();
               double clearance = authored ? 1.5 : 0.25;
               String hit = findNearSolidBlock(level, eye, clearance);
               if (hit != null) {
                  this.blockClipViolations.add(String.format(Locale.ROOT, "t=%.2f(%s) eye=(%.1f,%.1f,%.1f) hit=%s", t, f.shot(), eye.x, eye.y, eye.z, hit));
               }
            }
         }

         return null;
      });
   }

   private static String findNearSolidBlock(ServerLevel level, Vec3 eye, double radius) {
      int minX = Mth.floor(eye.x - radius);
      int maxX = Mth.floor(eye.x + radius);
      int minY = Mth.floor(eye.y - radius);
      int maxY = Mth.floor(eye.y + radius);
      int minZ = Mth.floor(eye.z - radius);
      int maxZ = Mth.floor(eye.z + radius);
      double r2 = radius * radius;
      MutableBlockPos pos = new MutableBlockPos();

      for (int x = minX; x <= maxX; x++) {
         for (int z = minZ; z <= maxZ; z++) {
            if (level.hasChunk(x >> 4, z >> 4)) {
               for (int y = minY; y <= maxY; y++) {
                  pos.set(x, y, z);
                  BlockState state = level.getBlockState(pos);
                  if (!state.isAir()) {
                     VoxelShape shape = state.getCollisionShape(level, pos);
                     if (!shape.isEmpty()) {
                        AABB bounds = shape.bounds().move(x, y, z);
                        double dx = Math.max(bounds.minX - eye.x, Math.max(0.0, eye.x - bounds.maxX));
                        double dy = Math.max(bounds.minY - eye.y, Math.max(0.0, eye.y - bounds.maxY));
                        double dz = Math.max(bounds.minZ - eye.z, Math.max(0.0, eye.z - bounds.maxZ));
                        double dist2 = dx * dx + dy * dy + dz * dz;
                        if (dist2 < r2) {
                           return BuiltInRegistries.BLOCK.getKey(state.getBlock())
                              + "@"
                              + pos.toShortString()
                              + "(d="
                              + String.format(Locale.ROOT, "%.2f", Math.sqrt(dist2))
                              + ")";
                        }
                     }
                  }
               }
            }
         }
      }

      return null;
   }

   private static HageOverlookCutsceneData played() {
      return HageOverlookCutsceneData.scene("skull_reveal");
   }

   private static String regionOf(HageOverlookCutsceneData data, String shot) {
      for (HageOverlookCutsceneData.ShotMeta meta : data.shots()) {
         if (meta.id().equals(shot)) {
            return meta.region();
         }
      }

      return "overlook";
   }

   private void recordSample() {
      HageOverlookCutsceneData.CameraFrame frame = ClientOverlookCutscene.currentFrame();
      if (frame != null) {
         double distFromOrigin = frame.eye().subtract(LANDMARK_OVERLOOK).horizontalDistance();
         if (distFromOrigin > this.maxEyeDistFromOrigin) {
            this.maxEyeDistFromOrigin = distFromOrigin;
         }

         if (frame.veil() != 0.0) {
            this.veilViolations
               .add(String.format(Locale.ROOT, "live t=%.2f shot=%s veil=%.3f", ClientOverlookCutscene.seconds(0.0F), frame.shot(), frame.veil()));
         }

         if (frame.title() != null) {
            this.seenText.add(I18n.get(frame.title().mainKey(), new Object[0]));
            this.seenText.add(I18n.get(frame.title().subKey(), new Object[0]));
         }

         if (frame.caption() != null) {
            this.seenText.add(I18n.get(frame.caption().key(), new Object[0]));
         }
      }
   }

   private static boolean serverBool(Minecraft mc, Function<ServerPlayer, Boolean> fn) {
      try {
         return Boolean.TRUE.equals(HageQa.onServer(mc, fn));
      } catch (Exception var3) {
         throw new IllegalStateException(var3);
      }
   }

   private static final class WindowStats {
      final List<Double> frameMs = new ArrayList<>(4096);
      long lastNs;
      int rdChanges;
      int lastRd = -1;
      int minRd = Integer.MAX_VALUE;
      int maxRd = Integer.MIN_VALUE;
      int minChunks = Integer.MAX_VALUE;
      int maxChunks = Integer.MIN_VALUE;

      void reset() {
         this.frameMs.clear();
         this.lastNs = 0L;
         this.rdChanges = 0;
         this.lastRd = -1;
         this.minRd = Integer.MAX_VALUE;
         this.maxRd = Integer.MIN_VALUE;
         this.minChunks = Integer.MAX_VALUE;
         this.maxChunks = Integer.MIN_VALUE;
      }

      void sample(Minecraft mc) {
         long now = System.nanoTime();
         if (this.lastNs != 0L) {
            this.frameMs.add((now - this.lastNs) / 1000000.0);
         }

         this.lastNs = now;
         if (mc.options != null) {
            int rd = (Integer)mc.options.renderDistance().get();
            if (this.lastRd >= 0 && rd != this.lastRd) {
               this.rdChanges++;
            }

            this.lastRd = rd;
            this.minRd = Math.min(this.minRd, rd);
            this.maxRd = Math.max(this.maxRd, rd);
         }

         if (mc.level != null) {
            int c = mc.level.getChunkSource().getLoadedChunksCount();
            this.minChunks = Math.min(this.minChunks, c);
            this.maxChunks = Math.max(this.maxChunks, c);
         }
      }

      String summary(String tag) {
         int n = this.frameMs.size();
         if (n == 0) {
            return tag + " frames=0";
         } else {
            double[] sorted = new double[n];
            double sum = 0.0;
            int over33 = 0;
            int over50 = 0;
            int over100 = 0;

            for (int i = 0; i < n; i++) {
               double v = this.frameMs.get(i);
               sorted[i] = v;
               sum += v;
               if (v > 33.3) {
                  over33++;
               }

               if (v > 50.0) {
                  over50++;
               }

               if (v > 100.0) {
                  over100++;
               }
            }

            Arrays.sort(sorted);
            double avg = sum / n;
            double med = sorted[n / 2];
            double p95 = sorted[Math.min(n - 1, (int)Math.floor(n * 0.95))];
            double p99 = sorted[Math.min(n - 1, (int)Math.floor(n * 0.99))];
            double max = sorted[n - 1];
            return String.format(
               Locale.ROOT,
               "%s frames=%d avg=%.2fms med=%.2fms p95=%.2fms p99=%.2fms max=%.2fms over33ms=%d over50ms=%d over100ms=%d rdChanges=%d rdRange=%d..%d chunksRange=%d..%d",
               tag,
               n,
               avg,
               med,
               p95,
               p99,
               max,
               over33,
               over50,
               over100,
               this.rdChanges,
               this.minRd == Integer.MAX_VALUE ? -1 : this.minRd,
               this.maxRd == Integer.MIN_VALUE ? -1 : this.maxRd,
               this.minChunks == Integer.MAX_VALUE ? -1 : this.minChunks,
               this.maxChunks == Integer.MIN_VALUE ? -1 : this.maxChunks
            );
         }
      }
   }
}
