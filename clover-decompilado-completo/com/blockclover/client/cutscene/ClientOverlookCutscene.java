package com.blockclover.client.cutscene;

import com.blockclover.BlockClover;
import com.blockclover.client.character.CharacterRenderer;
import com.blockclover.cutscene.HageOverlookCutsceneCancelPayload;
import com.blockclover.cutscene.HageOverlookCutsceneData;
import com.blockclover.cutscene.HageOverlookCutscenePayload;
import com.blockclover.cutscene.SceneReadyPayload;
import com.blockclover.worldgen.HageWorld;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.TickRateManager;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.AddClientReloadListenersEvent;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Vector3fc;
import org.jspecify.annotations.Nullable;

public final class ClientOverlookCutscene {
   private static final Identifier LAYER = BlockClover.id("hage_overlook_cutscene");
   @Nullable
   private static HageOverlookCutscenePayload state;
   @Nullable
   private static HageOverlookCutsceneData.View entryView;
   @Nullable
   private static HageOverlookCutsceneData.CameraFrame frame;
   private static double bodyOpacity;
   private static long canceledStartTick = Long.MIN_VALUE;
   private static long loadRequestedNs;
   private static double loadWaitMs;
   private static boolean firstFrameRecorded;
   private static long lastFrameNs;
   private static final List<Double> frameTimesMs = new ArrayList<>(2048);
   private static boolean away;
   @Nullable
   private static Vec3 anchor;
   private static int readySentSeq;
   private static int captureSentSeq;
   @Nullable
   private static SceneWarmup warmup;
   private static String checkedShot = "";
   private static int goodFrames;
   private static int pendingFrames;
   private static double frameSeconds;
   private static double lastElapsed;
   private static double readyAt;
   private static final List<double[]> slowFrames = new ArrayList<>();
   private static final double SLOW_FRAME_MS = 50.0;
   private static long returnVeilUntilMs;
   private static int returnQuietTicks;
   private static final long RETURN_VEIL_CAP_MS = 4000L;

   private ClientOverlookCutscene() {
   }

   public static void register(IEventBus bus) {
      SceneTransfer.register(bus);
      bus.addListener(AddClientReloadListenersEvent.class, e -> e.addListener(LAYER, (ResourceManagerReloadListener)resources -> releaseAll()));
      bus.addListener(e -> e.register(HageOverlookCutscenePayload.TYPE, (payload, ctx) -> receive(payload)));
      bus.addListener(e -> e.registerAboveAll(LAYER, OverlookCutsceneHud::draw));
      IEventBus events = NeoForge.EVENT_BUS;
      events.addListener(e -> {
         if (active() && !hage()) {
            clear();
         }

         LocalPlayer player = Minecraft.getInstance().player;
         if (active() && anchor != null && player != null) {
            player.setDeltaMovement(Vec3.ZERO);
            player.setPos(anchor);
         }
      });
      events.addListener(e -> tickScene());
      events.addListener(EventPriority.HIGHEST, e -> {
         if (active()) {
            e.setSwingHand(false);
            e.setCanceled(true);
         }
      });
      events.addListener(EventPriority.HIGHEST, e -> {
         if (active() && e.getAction() == 1 && Minecraft.getInstance().gui.screen() == null) {
            e.setCanceled(true);
         }
      });
      events.addListener(EventPriority.HIGHEST, e -> {
         if (active() && Minecraft.getInstance().gui.screen() == null) {
            e.setCanceled(true);
         }
      });
      events.addListener(EventPriority.HIGHEST, e -> {
         if (active()) {
            e.setCanceled(true);
         }
      });
      events.addListener(EventPriority.HIGHEST, e -> {
         LocalPlayer viewer = Minecraft.getInstance().player;
         if (viewer != null && viewer.getId() == ((AvatarRenderState)e.getRenderState()).id && active()) {
            if (frame == null || bodyOpacity <= 0.01) {
               e.setCanceled(true);
            } else if (bodyOpacity < 1.0) {
               ((AvatarRenderState)e.getRenderState()).setRenderData(CharacterRenderer.FADE, (float)bodyOpacity);
            }
         }
      });
      events.addListener(e -> {
         if (frame != null && active()) {
            e.setFOV((float)frame.fov());
         }
      });
      events.addListener(e -> {
         if (active() && !e.getName().equals(LAYER)) {
            e.setCanceled(true);
         }
      });
      events.addListener(e -> releaseAll());
      events.addListener(e -> {
         if (e.getLevel().isClientSide()) {
            releaseAll();
         }
      });
   }

   private static void receive(HageOverlookCutscenePayload payload) {
      if (!payload.active()) {
         if (away || holding() && SceneTransfer.captured()) {
            beginReturnVeil();
         }

         clear();
      } else {
         boolean fresh = state == null || !state.active() || payload.holdSeq() == 0 && payload.holdAt() < 0.0 && state.startTick() != payload.startTick();
         if (fresh) {
            entryView = null;
            frame = null;
            loadRequestedNs = System.nanoTime();
            loadWaitMs = 0.0;
            firstFrameRecorded = false;
            lastFrameNs = 0L;
            frameTimesMs.clear();
            canceledStartTick = Long.MIN_VALUE;
            away = false;
            readySentSeq = 0;
            captureSentSeq = 0;
            warmup = null;
            checkedShot = "";
            goodFrames = 0;
            readyAt = 0.0;
            lastElapsed = 0.0;
            frameSeconds = 0.0;
            returnVeilUntilMs = 0L;
            SceneTransfer.close();
            FarSceneRenderer.prepare();
            slowFrames.clear();
            Minecraft mc = Minecraft.getInstance();
            anchor = mc.player == null ? null : mc.player.position();
         }

         if (payload.holdAt() < 0.0 && warmup != null) {
            if (!warmup.ready()) {
               BlockClover.LOGGER.info("Scene camera: hold released before the client was ready ({})", warmup.summary());
            }

            warmup = null;
         }

         if (payload.holdAt() >= 0.0 && (state == null || state.holdSeq() != payload.holdSeq())) {
            warmup = null;

            for (HageOverlookCutsceneData.Veil veil : data(payload).veils) {
               if (Math.abs(veil.at() - payload.holdAt()) < 1.0E-6) {
                  away = veil.toScene();
               }
            }
         }

         state = payload;
      }
   }

   private static HageOverlookCutsceneData data(HageOverlookCutscenePayload payload) {
      return payload.scene().isEmpty() ? HageOverlookCutsceneData.get() : HageOverlookCutsceneData.scene(payload.scene());
   }

   public static boolean holding() {
      return state != null && state.active() && state.holdAt() >= 0.0;
   }

   public static boolean away() {
      return away;
   }

   @Nullable
   static Vec3 trackingCentre(int distance) {
      return state == null ? null : data(state).trackingCentre(frameSeconds, distance);
   }

   public static boolean returnVeil() {
      return returnVeilUntilMs != 0L && Util.getMillis() < returnVeilUntilMs;
   }

   private static void beginReturnVeil() {
      away = false;
      returnQuietTicks = 0;
      returnVeilUntilMs = Util.getMillis() + 4000L;
   }

   private static void tickScene() {
      Minecraft mc = Minecraft.getInstance();
      if (returnVeilUntilMs != 0L) {
         if (!returnVeil() || mc.player == null) {
            returnVeilUntilMs = 0L;
         } else if (homeBuilt(mc) && ++returnQuietTicks >= 5) {
            returnVeilUntilMs = 0L;
         }
      }

      if (holding() && state != null && mc.getConnection() != null) {
         if (captureSentSeq != state.holdSeq() && SceneTransfer.captured()) {
            captureSentSeq = state.holdSeq();
            ClientPacketDistributor.sendToServer(new SceneReadyPayload(captureSentSeq, false), new CustomPacketPayload[0]);
         }

         if (readySentSeq != state.holdSeq() && warmup != null && warmup.ready()) {
            readySentSeq = state.holdSeq();
            BlockClover.LOGGER.info("Scene camera: client ready for transfer {} ({})", readySentSeq, warmup.summary());
            ClientPacketDistributor.sendToServer(new SceneReadyPayload(readySentSeq, true), new CustomPacketPayload[0]);
         }
      }
   }

   private static boolean homeBuilt(Minecraft mc) {
      Camera camera = mc.gameRenderer.mainCamera();
      Vector3fc fwd = camera.forwardVector();
      Vec3 eye = mc.player.getEyePosition();
      SceneWarmup.Pose pose = new SceneWarmup.Pose(eye, eye.add(fwd.x(), fwd.y(), fwd.z()), ((Integer)mc.options.fov().get()).intValue(), "");
      return SceneWarmup.built(mc, pose, Mth.floor(eye.x) >> 4, Mth.floor(eye.z) >> 4);
   }

   private static boolean hage() {
      Minecraft mc = Minecraft.getInstance();
      return mc.level != null && mc.level.dimension() == HageWorld.LEVEL && mc.player != null && mc.player.isAlive() && !mc.player.isSpectator();
   }

   private static long clockTick() {
      ClientLevel level = Minecraft.getInstance().level;
      return level == null ? 0L : level.getGameTime();
   }

   public static boolean active() {
      if (state == null || !state.active() || state.startTick() == canceledStartTick || !hage()) {
         return false;
      } else if (state.holdAt() >= 0.0) {
         return true;
      } else {
         long elapsed = clockTick() - state.startTick();
         return elapsed >= -20L && elapsed < data(state).durationTicks() + 100;
      }
   }

   public static boolean skippable() {
      return active() && state != null && state.skippable();
   }

   public static double seconds(float partial) {
      if (active() && state != null) {
         if (state.holdAt() >= 0.0) {
            return state.holdAt();
         } else if (frame != null && data(state).usesGlides()) {
            return frameSeconds;
         } else {
            double raw = ((double)(clockTick() - state.startTick()) + partial) / 20.0;
            return data(state).playbackTime(raw, state.holdSeq());
         }
      } else {
         return 0.0;
      }
   }

   @Nullable
   public static HageOverlookCutsceneData.CameraFrame currentFrame() {
      return active() ? frame : null;
   }

   public static String shot() {
      return active() && frame != null ? frame.shot() : "";
   }

   public static String region() {
      if (active() && frame != null && state != null) {
         for (HageOverlookCutsceneData.ShotMeta meta : data(state).shots()) {
            if (meta.id().equals(frame.shot())) {
               return meta.region();
            }
         }

         return "";
      } else {
         return "";
      }
   }

   @Nullable
   public static HageOverlookCutsceneData.CameraFrame camera(Camera vanilla, float partial) {
      Minecraft mc = Minecraft.getInstance();
      if (active() && state != null && vanilla.entity() == mc.player) {
         if (entryView == null) {
            Vec3 eye = vanilla.position();
            Vector3fc fwd = vanilla.forwardVector();
            Vec3 at = eye.add(fwd.x(), fwd.y(), fwd.z());
            double fov = vanilla.getFov() > 1.0F ? vanilla.getFov() : ((Integer)mc.options.fov().get()).intValue();
            entryView = new HageOverlookCutsceneData.View(eye, at, fov, vanilla.isDetached());
         }

         long nowNs = System.nanoTime();
         HageOverlookCutsceneData data = data(state);
         double seconds;
         if (data.usesGlides() && !holding() && mc.level != null) {
            TickRateManager rate = mc.level.tickRateManager();
            double elapsed = lastFrameNs != 0L && !mc.isPaused() && !rate.isFrozen() ? (nowNs - lastFrameNs) * 1.0E-9 * (rate.tickrate() / 20.0) : 0.0;
            double raw = ((double)(clockTick() - state.startTick()) + partial) / 20.0;
            seconds = data.glideTime(raw, state.holdSeq(), frameSeconds, elapsed, lastElapsed);
            lastElapsed = elapsed;
         } else {
            seconds = seconds(partial);
         }

         if (!firstFrameRecorded) {
            firstFrameRecorded = true;
            loadWaitMs = loadRequestedNs != 0L ? (nowNs - loadRequestedNs) / 1000000.0 : 0.0;
         } else if (lastFrameNs != 0L) {
            double ms = (nowNs - lastFrameNs) / 1000000.0;
            frameTimesMs.add(ms);
            if (ms > 50.0) {
               slowFrames.add(new double[]{seconds, ms, holding() ? 1.0 : 0.0});
            }
         }

         lastFrameNs = nowNs;
         Vec3 feet = anchor != null ? anchor : mc.player.position();
         if (holding() && captureSentSeq != state.holdSeq()) {
            seconds = Math.nextDown(state.holdAt());
         }

         frame = data.sample(seconds, entryView, feet);
         frameSeconds = seconds;
         if (holding() && captureSentSeq == state.holdSeq()) {
            if (warmup == null) {
               Vec3 centre = away && data.viewCentre != null ? data.viewCentre : (anchor != null ? anchor : mc.player.position());
               warmup = new SceneWarmup(data, entryView, state.holdAt(), centre);
            }

            SceneWarmup.Pose pose = warmup.frame(mc);
            frame = new HageOverlookCutsceneData.CameraFrame(
               pose.shot(), frame.stageAnchor(), pose.eye(), pose.at(), pose.fov(), 0.0, false, frame.title(), frame.caption()
            );
         }

         bodyOpacity = frame.viewRestored()
            ? 1.0
            : (
               data(state).shotAt(seconds).player()
                  ? Math.max(0.0, HageOverlookCutsceneData.playerOpacity(frame.eye(), feet.add(0.0, mc.player.getEyeHeight(), 0.0)))
                  : 0.0
            );
         return frame;
      } else {
         frame = null;
         bodyOpacity = 0.0;
         return null;
      }
   }

   static double outgoingOpacity(Minecraft mc) {
      if (!holding() && frame != null && state != null && mc.player != null) {
         HageOverlookCutsceneData scene = data(state);
         if (!checkedShot.equals(frame.shot())) {
            checkedShot = frame.shot();
            goodFrames = 0;
            pendingFrames = 0;
            readyAt = 0.0;
         }

         if (!SceneWarmup.eyeClear(mc, frame.eye())) {
            goodFrames = 0;
            return 1.0;
         } else {
            if (goodFrames < 2 && SceneTransfer.captured()) {
               Vec3 centre = away && scene.viewCentre != null ? scene.viewCentre : mc.player.position();
               SceneWarmup.Pose pose = new SceneWarmup.Pose(frame.eye(), frame.at(), frame.fov(), frame.shot());
               if (!SceneWarmup.built(mc, pose, Mth.floor(centre.x) >> 4, Mth.floor(centre.z) >> 4)) {
                  if (++pendingFrames == 8) {
                     BlockClover.LOGGER.info("Scene camera: {} waiting for {}", frame.shot(), SceneWarmup.lastMiss());
                  }

                  goodFrames = 0;
                  return 1.0;
               }

               if (++goodFrames < 2) {
                  readyAt = frameSeconds;
                  return 1.0;
               }
            }

            return scene.dissolveAt(frameSeconds, readyAt);
         }
      } else {
         return 1.0;
      }
   }

   public static String presentedShot() {
      return SceneTransfer.presentedShot();
   }

   static float exposure() {
      return state != null && frame != null ? data(state).exposure(frame.shot()) : 1.0F;
   }

   public static List<double[]> slowFrames() {
      return List.copyOf(slowFrames);
   }

   public static Vec3 probePosition(Vec3 camera) {
      LocalPlayer player = Minecraft.getInstance().player;
      return anchor != null && player != null && active() ? anchor.add(0.0, player.getEyeHeight(), 0.0) : camera;
   }

   public static boolean drawsBody() {
      return frame != null && !frame.viewRestored() && bodyOpacity > 0.01;
   }

   static double overlayFadeOut() {
      return state == null ? -1.0 : data(state).overlayFadeOutSeconds;
   }

   public static ClientOverlookCutscene.FrameMetrics metrics() {
      int count = frameTimesMs.size();
      if (count == 0) {
         return new ClientOverlookCutscene.FrameMetrics(0, 0.0, 0.0, 0.0, 0.0, 0, loadWaitMs);
      } else {
         double[] sorted = new double[count];
         double sum = 0.0;
         int stutters = 0;

         for (int i = 0; i < count; i++) {
            double v = frameTimesMs.get(i);
            sorted[i] = v;
            sum += v;
            if (v > 50.0) {
               stutters++;
            }
         }

         Arrays.sort(sorted);
         double avg = sum / count;
         double p95 = sorted[Math.min(count - 1, (int)Math.floor(count * 0.95))];
         double p99 = sorted[Math.min(count - 1, (int)Math.floor(count * 0.99))];
         double max = sorted[count - 1];
         return new ClientOverlookCutscene.FrameMetrics(count, avg, p95, p99, max, stutters, loadWaitMs);
      }
   }

   public static boolean key(int action, KeyEvent key) {
      Minecraft mc = Minecraft.getInstance();
      if (active() && mc.gui.screen() == null && action != 0) {
         if (key.key() == 256 && action == 1) {
            if (skippable()) {
               skip();
            }

            return true;
         } else {
            return key.key() != 291 && key.key() != 300;
         }
      } else {
         return false;
      }
   }

   public static void skip() {
      if (state != null && state.skippable()) {
         Minecraft mc = Minecraft.getInstance();
         canceledStartTick = state.startTick();
         if (away || holding() && SceneTransfer.captured()) {
            beginReturnVeil();
         }

         if (mc.getConnection() != null) {
            ClientPacketDistributor.sendToServer(HageOverlookCutsceneCancelPayload.INSTANCE, new CustomPacketPayload[0]);
         }

         clearStateOnly();
      }
   }

   private static void clearStateOnly() {
      state = null;
      entryView = null;
      frame = null;
      loadRequestedNs = 0L;
      firstFrameRecorded = false;
      lastFrameNs = 0L;
   }

   private static void clear() {
      clearStateOnly();
      canceledStartTick = Long.MIN_VALUE;
   }

   private static void releaseAll() {
      SceneTransfer.close();
      clear();
      away = false;
      warmup = null;
      returnVeilUntilMs = 0L;
      frameTimesMs.clear();
      loadWaitMs = 0.0;
   }

   public record FrameMetrics(
      int frameCount, double avgFrameMs, double p95FrameMs, double p99FrameMs, double maxFrameMs, int stutterFramesOver50ms, double loadWaitMs
   ) {
   }
}
