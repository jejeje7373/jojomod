package com.blockclover.client.qa.scenario;

import com.blockclover.client.cutscene.ClientOverlookCutscene;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.cutscene.HageOverlookCutscene;
import com.blockclover.cutscene.HageOverlookCutsceneData;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.StoryClock;
import com.blockclover.worldgen.HageWorld;
import com.sun.management.GarbageCollectionNotificationInfo;
import java.io.IOException;
import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Consumer;
import javax.management.NotificationEmitter;
import javax.management.openmbean.CompositeData;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderFrameEvent.Post;
import net.neoforged.neoforge.common.NeoForge;

public final class SkullSceneCaptureScenario implements ClientQaScenario {
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final int CLIP_FPS = "film".equals(System.getProperty("blockclover.qa.variant")) ? 24 : 10;
   private static final double CLIP_STEP = 1.0 / CLIP_FPS;
   private final List<SkullSceneCaptureScenario.Still> stills = new ArrayList<>();
   private final Set<String> observed = new LinkedHashSet<>();
   private final Set<String> presented = new LinkedHashSet<>();
   private final List<String> invalidViews = new ArrayList<>();
   private int veiledFrames;
   private final Set<String> heldTransfers = new LinkedHashSet<>();
   private final Set<String> loadedTransfers = new LinkedHashSet<>();
   private final List<String> drawn = Collections.synchronizedList(new ArrayList<>());
   private Consumer<Post> listener;
   private int nextTime;
   private int nextClip;
   private long sceneStartNs;
   private double lastFrameWall;
   private static final boolean NO_CAPTURE = "nocapture".equals(System.getProperty("blockclover.qa.variant"));
   private CameraType savedCamera;
   private Vec3 home;

   static List<SkullSceneCaptureScenario.Shot> storyboard() {
      HageOverlookCutsceneData data = HageOverlookCutsceneData.scene("skull_reveal");
      List<HageOverlookCutsceneData.ShotMeta> shots = data.shots();
      List<SkullSceneCaptureScenario.Shot> result = new ArrayList<>();

      for (int i = 0; i < shots.size(); i++) {
         HageOverlookCutsceneData.ShotMeta shot = shots.get(i);
         double end = i + 1 < shots.size() ? shots.get(i + 1).start() : data.duration;
         result.add(new SkullSceneCaptureScenario.Shot(shot.id(), shot.start(), end));
      }

      return List.copyOf(result);
   }

   @Override
   public String description() {
      return "Native frames and clip of the Demon Skull scene";
   }

   @Override
   public long timeoutSeconds() {
      return 420L;
   }

   @Override
   public void build(ClientAudit.Script s) {
      HageOverlookCutsceneData data = HageOverlookCutsceneData.scene("skull_reveal");
      List<SkullSceneCaptureScenario.Shot> shots = storyboard();

      for (SkullSceneCaptureScenario.Shot shot : shots) {
         this.stills.add(new SkullSceneCaptureScenario.Still(shot.id(), shot.start() + 0.6));
         this.stills.add(new SkullSceneCaptureScenario.Still(shot.id(), shot.middle()));
         this.stills.add(new SkullSceneCaptureScenario.Still(shot.id(), shot.end() - 0.6));
      }

      s.waitFor("world_loaded", ANY, 0.0F, 120.0F, mc -> {
         if (mc.player != null && mc.player.isDeadOrDying()) {
            mc.player.respawn();
            return false;
         } else {
            RoadQuestScenario.closeChapterCards(mc);
            return mc.player != null && mc.level != null && mc.getSingleplayerServer() != null && mc.gui.screen() == null;
         }
      });
      s.command("clear_weather", ANY, 0.05F, "execute in blockclover:hage run weather clear");
      s.command("to_overlook", ANY, 0.1F, "execute in blockclover:hage run tp @a 70.5 109 -86.5 facing -120 105 -6");
      s.action("first_person", ANY, 0.1F, (mc, log) -> {
         this.savedCamera = mc.options.getCameraType();
         mc.options.setCameraType(CameraType.FIRST_PERSON);
      });
      s.command("evening", ANY, 0.1F, "execute in blockclover:hage run time set " + hour());
      s.action("evening_story", ANY, 0.1F, (mc, log) -> HageQa.onServer(mc, p -> {
         QuestQa.setStoryTime(p, StoryClock.day(p), hour());
         return null;
      }));
      s.waitFor(
         "overlook_built",
         ANY,
         1.0F,
         120.0F,
         mc -> mc.level != null && mc.player != null && mc.level.dimension() == HageWorld.LEVEL && mc.levelRenderer.hasRenderedAllSections()
      );
      s.action("settle", ANY, 6.0F, (mc, log) -> {});
      s.action("listen", ANY, 0.05F, (mc, log) -> {
         this.listener = e -> this.frame(s, data);
         NeoForge.EVENT_BUS.addListener(this.listener);
         this.watchGc();
      });
      s.action(
         "start",
         ANY,
         0.05F,
         (mc, log) -> HageQa.result(s, "scene_started", HageQa.onServer(mc, p -> HageOverlookCutscene.start(p, true, true)), "preview start")
      );
      s.waitFor("scene_active", ANY, 0.0F, 20.0F, mc -> this.sceneStartNs != 0L);
      s.waitFor("scene_done", ANY, 0.0F, 90.0F, mc -> !ClientOverlookCutscene.active());
      s.action("after_scene", ANY, 0.5F, (mc, log) -> {
         if (!NO_CAPTURE) {
            s.captureFrame(mc, "after_scene");
         }
      });
      s.action(
         "report",
         ANY,
         1.0F,
         (mc, log) -> {
            NeoForge.EVENT_BUS.unregister(this.listener);
            if (this.savedCamera != null) {
               mc.options.setCameraType(this.savedCamera);
            }

            List<String> expected = shots.stream().map(SkullSceneCaptureScenario.Shot::id).toList();
            this.drawn.add("clip fps " + CLIP_FPS);
            List<String> transfers = data.veils.stream().map(HageOverlookCutsceneData.Veil::id).toList();
            HageQa.result(s, "every_transfer_held", transfers.equals(List.copyOf(this.heldTransfers)), "expected=" + transfers + " held=" + this.heldTransfers);
            HageQa.result(s, "away_loaded", transfers.equals(List.copyOf(this.loadedTransfers)), "expected=" + transfers + " loaded=" + this.loadedTransfers);
            HageQa.result(
               s,
               "every_shot_observed",
               !expected.isEmpty() && expected.equals(List.copyOf(this.observed)),
               "expected=" + expected + " observed=" + this.observed
            );
            HageQa.result(s, "every_first_frame", expected.equals(List.copyOf(this.presented)), "first frames=" + this.presented);
            HageQa.result(s, "all_times_drawn", this.nextTime == this.stills.size(), this.nextTime + " of " + this.stills.size());
            HageQa.result(s, "all_eyes_loaded_and_clear", this.invalidViews.isEmpty(), "invalid views=" + this.invalidViews);
            HageQa.result(s, "zero_black_veil_frames", this.veiledFrames == 0, "veiled frames=" + this.veiledFrames);
            String end = String.format(Locale.ROOT, "last scene frame wall %.3f", this.lastFrameWall);
            this.drawn.add(end);
            s.log(end);
            HageQa.result(
               s, "clip_frames", this.nextClip >= (int)(data.duration / CLIP_STEP) - 1, this.nextClip + " clip frames" + (NO_CAPTURE ? " (not captured)" : "")
            );
            ClientOverlookCutscene.FrameMetrics m = ClientOverlookCutscene.metrics();
            String summary = String.format(
               Locale.ROOT,
               "frames %d avg %.1f ms p95 %.1f p99 %.1f max %.1f over50 %d (capture %s)",
               m.frameCount(),
               m.avgFrameMs(),
               m.p95FrameMs(),
               m.p99FrameMs(),
               m.maxFrameMs(),
               m.stutterFramesOver50ms(),
               !NO_CAPTURE
            );
            this.drawn.add(summary);
            s.log("skull frames: " + summary);

            for (double[] slow : ClientOverlookCutscene.slowFrames()) {
               this.drawn.add(String.format(Locale.ROOT, "slow frame at %.2f s: %.1f ms%s", slow[0], slow[1], slow[2] > 0.0 ? " (held)" : ""));
            }

            try {
               Files.writeString(s.output().resolve("skull_frames.txt"), String.join("\n", this.drawn) + "\n");
            } catch (IOException var13) {
               s.fail("frames list: " + var13);
            }
         }
      );
      s.action("replay", ANY, 0.1F, (mc, log) -> {
         this.home = mc.player.position();
         HageQa.result(s, "replay_started", HageQa.onServer(mc, p -> HageOverlookCutscene.start(p, true, true)), "second viewing");
      });
      s.waitFor(
         "replay_at_skull",
         ANY,
         0.0F,
         25.0F,
         mc -> ClientOverlookCutscene.away()
            && !ClientOverlookCutscene.holding()
            && shots.get(1).id().equals(ClientOverlookCutscene.presentedShot())
            && ClientOverlookCutscene.seconds(0.0F) >= shots.get(1).start() + 1.0
      );
      s.action("escape", ANY, 0.0F, (mc, log) -> ClientOverlookCutscene.skip());
      s.action("skip_transfer", ANY, 0.1F, (mc, log) -> {
         if (!NO_CAPTURE) {
            s.captureFrame(mc, "skip_transfer");
         }
      });
      s.waitFor(
         "replay_ended",
         ANY,
         0.0F,
         12.0F,
         mc -> !ClientOverlookCutscene.active()
            && !ClientOverlookCutscene.returnVeil()
            && mc.player != null
            && mc.level != null
            && mc.level.getChunkSource().hasChunk(mc.player.chunkPosition().x(), mc.player.chunkPosition().z())
      );
      s.action(
         "verify_replay",
         ANY,
         0.2F,
         (mc, log) -> {
            if (!NO_CAPTURE) {
               s.captureFrame(mc, "skip_home");
            }

            HageQa.result(
               s,
               "skip_restores_home",
               HageQa.onServer(mc, p -> !HageOverlookCutscene.active(p) && !p.isInvisible() && p.position().subtract(this.home).horizontalDistance() < 0.1)
                  && ClientOverlookCutscene.presentedShot().isEmpty(),
               "returned to " + mc.player.position()
            );
         }
      );
      s.done(ANY, 1.0F);
   }

   private void watchGc() {
      for (GarbageCollectorMXBean gc : ManagementFactory.getGarbageCollectorMXBeans()) {
         if (gc instanceof NotificationEmitter emitter) {
            emitter.addNotificationListener(
               (n, h) -> {
                  if (ClientOverlookCutscene.active()) {
                     GarbageCollectionNotificationInfo info = GarbageCollectionNotificationInfo.from((CompositeData)n.getUserData());
                     if (info.getGcInfo().getDuration() >= 20L) {
                        this.drawn
                           .add(
                              String.format(
                                 Locale.ROOT,
                                 "gc at %.2f s: %s %s %d ms",
                                 ClientOverlookCutscene.seconds(0.0F),
                                 info.getGcName(),
                                 info.getGcCause(),
                                 info.getGcInfo().getDuration()
                              )
                           );
                     }
                  }
               },
               n -> "com.sun.management.gc.notification".equals(n.getType()),
               null
            );
         }
      }
   }

   private static int hour() {
      return Integer.getInteger("blockclover.qa.skullTime", 8500);
   }

   static ChunkPos viewCentre(Minecraft mc, double seconds) {
      HageOverlookCutsceneData data = HageOverlookCutsceneData.scene("skull_reveal");
      return ChunkPos.containing(BlockPos.containing(data.trackingCentre(seconds, mc.options.getEffectiveRenderDistance())));
   }

   static boolean viewLoaded(Minecraft mc, double seconds) {
      if (mc.level != null && mc.player != null) {
         ChunkPos centre = ClientOverlookCutscene.away() ? viewCentre(mc, seconds) : mc.player.chunkPosition();
         return mc.level.getChunkSource().hasChunk(centre.x(), centre.z());
      } else {
         return false;
      }
   }

   static String eyeProblem(Minecraft mc) {
      BlockPos pos = BlockPos.containing(mc.gameRenderer.mainCamera().position());
      if (mc.level == null || !mc.level.getChunkSource().hasChunk(pos.getX() >> 4, pos.getZ() >> 4)) {
         return "unloaded at " + pos;
      } else if (!mc.level.getChunkSource().getLightEngine().lightOnInColumn(SectionPos.getZeroNode(pos.getX() >> 4, pos.getZ() >> 4))) {
         return "lighting not ready at " + pos;
      } else {
         BlockState state = mc.level.getBlockState(pos);
         return state.isAir() ? "" : "inside " + state + " at " + pos;
      }
   }

   private static String diagnose(Minecraft mc) {
      Vec3 cam = mc.gameRenderer.mainCamera().position();
      ChunkPos chunk = ChunkPos.containing(BlockPos.containing(cam));
      BlockPos focus = BlockPos.containing(ClientOverlookCutscene.currentFrame().at());
      return String.format(
         Locale.ROOT,
         "camera %.1f %.1f %.1f chunk %s focus %s compiled %s player chunk %s",
         cam.x,
         cam.y,
         cam.z,
         chunk,
         focus,
         mc.levelRenderer.isSectionCompiledAndVisible(focus),
         mc.player.chunkPosition()
      );
   }

   private void still(ClientAudit.Script s, Minecraft mc, String name, String expected, double t, double wall) {
      String actual = ClientOverlookCutscene.shot();
      String issue = eyeProblem(mc);
      if (!actual.equals(expected)) {
         this.invalidViews.add(name + " expected " + expected + " got " + actual);
      }

      if (!issue.isEmpty()) {
         this.invalidViews.add(name + " " + issue);
      }

      if (!NO_CAPTURE) {
         s.captureFrame(mc, name);
      }

      String line = String.format(Locale.ROOT, "%s drawn at %.3f wall %.3f eye %s", name, t, wall, issue.isEmpty() ? "loaded and clear" : issue);
      this.drawn.add(line);
      if (name.startsWith("first_")) {
         s.log(line);
      }

      this.drawn.add("  " + diagnose(mc));
   }

   private void frame(ClientAudit.Script s, HageOverlookCutsceneData data) {
      if (ClientOverlookCutscene.active()) {
         Minecraft mc = Minecraft.getInstance();
         long now = System.nanoTime();
         if (this.sceneStartNs == 0L) {
            this.sceneStartNs = now;
         }

         double t = ClientOverlookCutscene.seconds(mc.getDeltaTracker().getGameTimeDeltaPartialTick(false));
         double wall = (now - this.sceneStartNs) / 1.0E9;
         this.lastFrameWall = wall;
         HageOverlookCutsceneData.CameraFrame camera = ClientOverlookCutscene.currentFrame();
         if (camera != null && camera.veil() != 0.0) {
            this.veiledFrames++;
         }

         String shown = ClientOverlookCutscene.presentedShot();
         if (ClientOverlookCutscene.holding()) {
            for (HageOverlookCutsceneData.Veil transfer : data.veils) {
               if (Math.abs(t - transfer.at()) < 1.0E-6 && this.heldTransfers.add(transfer.id())) {
                  this.drawn.add("held " + transfer.id() + " at " + t);
               }
            }
         } else if (this.loadedTransfers.size() < data.veils.size()) {
            HageOverlookCutsceneData.Veil transferx = data.veils.get(this.loadedTransfers.size());
            if (t >= transferx.at()
               && shown.equals(data.shotAt(transferx.at()).id())
               && transferx.toScene() == ClientOverlookCutscene.away()
               && viewLoaded(mc, transferx.at())) {
               this.loadedTransfers.add(transferx.id());
               this.drawn
                  .add(
                     "loaded " + transferx.id() + " at " + t + " centre " + (transferx.toScene() ? viewCentre(mc, transferx.at()) : mc.player.chunkPosition())
                  );
            }
         }

         if (camera != null && !ClientOverlookCutscene.holding() && shown.equals(camera.shot()) && this.invalidViews.size() < 10) {
            String problem = eyeProblem(mc);
            if (!problem.isEmpty()) {
               this.invalidViews.add(shown + " at " + t + " " + problem);
            }
         }

         if (camera != null && !shown.isEmpty() && this.presented.add(shown)) {
            this.still(s, mc, "first_" + shown, shown, t, wall);
         }

         if (camera != null && !ClientOverlookCutscene.holding() && this.nextTime < this.stills.size() && t >= this.stills.get(this.nextTime).at()) {
            SkullSceneCaptureScenario.Still sample = this.stills.get(this.nextTime++);
            String name = String.format(Locale.ROOT, "game_t%05.2f_%s", sample.at(), sample.id());
            this.still(s, mc, name, sample.id(), t, wall);
            if (!sample.id().equals(shown)) {
               this.invalidViews.add(name + " showed " + shown);
            }

            this.observed.add(shown);
         }

         if (wall >= this.nextClip * CLIP_STEP) {
            int last = (int)Math.floor(wall / CLIP_STEP + 1.0E-6);
            String first = String.format(Locale.ROOT, "clip_%04d", this.nextClip);
            if (!NO_CAPTURE) {
               s.captureFrame(mc, first);
            }

            if (last > this.nextClip || ClientOverlookCutscene.holding()) {
               this.drawn
                  .add(
                     String.format(
                        Locale.ROOT,
                        "%s scene %.2f s%s%s",
                        first,
                        t,
                        ClientOverlookCutscene.holding() ? " held" : "",
                        last > this.nextClip ? " covers to " + last : ""
                     )
                  );
            }

            this.nextClip = last + 1;
         }
      }
   }

   record Shot(String id, double start, double end) {
      double middle() {
         return (this.start + this.end) * 0.5;
      }
   }

   private record Still(String id, double at) {
   }
}
