package com.blockclover.client.bench;

import com.blockclover.BlockClover;
import com.blockclover.bench.FrameTimeRules;
import com.blockclover.network.BenchStartPayload;
import com.mojang.blaze3d.platform.FramerateLimitTracker;
import com.mojang.blaze3d.platform.FramerateLimitTracker.FramerateThrottleReason;
import java.util.EnumSet;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut;
import net.neoforged.neoforge.client.event.RenderFrameEvent.Post;
import net.neoforged.neoforge.client.event.RenderFrameEvent.Pre;

@EventBusSubscriber(
   modid = "blockclover",
   value = {Dist.CLIENT}
)
public final class FrameSampler {
   static final int GPU_EVERY = 8;
   private static final int CAPACITY_PER_SECOND = 10000;
   private static final long[] NONE = new long[0];
   private static FrameSampler.Phase phase = FrameSampler.Phase.IDLE;
   private static BenchStartPayload request;
   private static FrameSampler.Hooks hooks;
   private static long warmupEndsAt;
   private static long sampleEndsAt;
   private static long lastFrameAt;
   private static long[] frames = NONE;
   private static int frameCount;
   private static long[] gpuFrames = NONE;
   private static int gpuCount;
   private static GpuFrameTimer gpuTimer;
   private static String gpuNote = "";
   private static long frameIndex;
   private static int drawsAtLastFrame;
   private static long drawSum;
   private static int drawMin;
   private static int drawMax;
   private static int renderedMin;
   private static int renderedMax;
   private static int notPresented;
   private static int ticks;
   private static int throttledTicks;
   private static int cappedTicks;
   private static int unfocusedTicks;
   private static int screenTicks;
   private static CpuLoadMonitor cpuMonitor;
   private static final EnumSet<FramerateThrottleReason> THROTTLE_REASONS = EnumSet.noneOf(FramerateThrottleReason.class);

   private FrameSampler() {
   }

   public static boolean running() {
      return phase != FrameSampler.Phase.IDLE;
   }

   public static void start(BenchStartPayload payload, FrameSampler.Hooks benchHooks) {
      abort();
      request = payload;
      hooks = benchHooks;
      frames = new long[payload.sampleSeconds() * 10000];
      gpuFrames = new long[frames.length / 8 + 1];
      frameCount = 0;
      gpuCount = 0;
      frameIndex = 0L;
      drawSum = 0L;
      drawMin = Integer.MAX_VALUE;
      drawMax = 0;
      renderedMin = Integer.MAX_VALUE;
      renderedMax = 0;
      notPresented = 0;
      ticks = 0;
      throttledTicks = 0;
      cappedTicks = 0;
      unfocusedTicks = 0;
      screenTicks = 0;
      THROTTLE_REASONS.clear();

      try {
         gpuTimer = GpuFrameTimer.create();
         gpuNote = "timestamp queries on every 8th frame, RenderFrameEvent.Pre to Post";
      } catch (RuntimeException var3) {
         gpuTimer = null;
         gpuNote = "unavailable: " + var3;
      }

      cpuMonitor = new CpuLoadMonitor();
      warmupEndsAt = System.nanoTime() + payload.warmupSeconds() * 1000000000L;
      phase = FrameSampler.Phase.WARMUP;
   }

   public static void abort() {
      phase = FrameSampler.Phase.IDLE;
      closeGpuTimer();
      closeCpuMonitor();
      frames = NONE;
      gpuFrames = NONE;
      hooks = null;
      request = null;
   }

   @SubscribeEvent
   static void onFramePre(Pre event) {
      if (phase != FrameSampler.Phase.IDLE) {
         long now = System.nanoTime();
         if (phase == FrameSampler.Phase.WARMUP) {
            if (now >= warmupEndsAt) {
               if (hooks != null) {
                  hooks.sampleStarted();
               }

               now = System.nanoTime();
               phase = FrameSampler.Phase.SAMPLING;
               sampleEndsAt = now + request.sampleSeconds() * 1000000000L;
               lastFrameAt = now;
               drawsAtLastFrame = DrawCallCounter.total();
               if (cpuMonitor != null) {
                  cpuMonitor.startCounting();
               }
            }
         } else {
            int draws = DrawCallCounter.total();
            frames[frameCount++] = now - lastFrameAt;
            int frameDraws = draws - drawsAtLastFrame;
            drawSum += frameDraws;
            drawMin = Math.min(drawMin, frameDraws);
            drawMax = Math.max(drawMax, frameDraws);
            lastFrameAt = now;
            drawsAtLastFrame = draws;
            Minecraft minecraft = Minecraft.getInstance();
            int rendered = minecraft.gameRenderer.gameRenderState().levelRenderState.lastEntityRenderStateCount;
            renderedMin = Math.min(renderedMin, rendered);
            renderedMax = Math.max(renderedMax, rendered);
            if (!minecraft.windowSurface().isAcquired()) {
               notPresented++;
            }

            frameIndex++;
            if (gpuTimer != null) {
               long gpuNanos = gpuTimer.poll(frameIndex);
               if (gpuNanos > 0L && gpuCount < gpuFrames.length) {
                  gpuFrames[gpuCount++] = gpuNanos;
               }
            }

            if (now < sampleEndsAt && frameCount != frames.length) {
               if (gpuTimer != null && frameIndex % 8L == 0L) {
                  gpuTimer.begin(frameIndex);
               }
            } else {
               finish();
            }
         }
      }
   }

   @SubscribeEvent
   static void onFramePost(Post event) {
      if (phase == FrameSampler.Phase.SAMPLING && gpuTimer != null) {
         gpuTimer.end();
      }
   }

   @SubscribeEvent
   static void onClientTick(net.neoforged.neoforge.client.event.ClientTickEvent.Post event) {
      if (phase != FrameSampler.Phase.IDLE) {
         Minecraft minecraft = Minecraft.getInstance();
         if (minecraft.level == null) {
            abort();
         } else {
            FramerateLimitTracker tracker = minecraft.getFramerateLimitTracker();
            tracker.onInputReceived();
            if (phase == FrameSampler.Phase.SAMPLING) {
               ticks++;
               FramerateThrottleReason reason = tracker.getThrottleReason();
               if (reason != FramerateThrottleReason.NONE) {
                  throttledTicks++;
                  THROTTLE_REASONS.add(reason);
               }

               if (tracker.getFramerateLimit() < 260) {
                  cappedTicks++;
               }

               if (!minecraft.getWindow().isFocused()) {
                  unfocusedTicks++;
               }

               if (minecraft.gui.screen() != null) {
                  screenTicks++;
               }
            }
         }
      }
   }

   @SubscribeEvent
   static void onLoggingOut(LoggingOut event) {
      abort();
   }

   private static void finish() {
      phase = FrameSampler.Phase.IDLE;
      closeGpuTimer();
      double systemLoad = cpuMonitor != null ? cpuMonitor.systemLoad() : -1.0;
      double processLoad = cpuMonitor != null ? cpuMonitor.processLoad() : -1.0;
      closeCpuMonitor();
      BenchStartPayload done = request;
      FrameSampler.Sample sample = new FrameSampler.Sample(
         done.figures(),
         done.distance(),
         done.variedLooks(),
         done.warmupSeconds(),
         done.sampleSeconds(),
         FrameTimeRules.summarize(frames, frameCount),
         frameCount == frames.length,
         frameCount > 0 ? (double)drawSum / frameCount : 0.0,
         frameCount > 0 ? drawMin : 0,
         drawMax,
         FrameTimeRules.summarize(gpuFrames, gpuCount),
         gpuNote,
         frameCount > 0 ? renderedMin : 0,
         renderedMax,
         notPresented,
         ticks,
         throttledTicks,
         THROTTLE_REASONS.toString(),
         cappedTicks,
         unfocusedTicks,
         screenTicks,
         systemLoad,
         processLoad
      );
      FrameSampler.Hooks callback = hooks;
      long[] measured = frames;
      frames = NONE;
      gpuFrames = NONE;
      hooks = null;
      request = null;
      if (callback != null) {
         callback.frameTimes(measured, frameCount);
         callback.done(sample);
      }
   }

   private static void closeCpuMonitor() {
      if (cpuMonitor != null) {
         cpuMonitor.close();
         cpuMonitor = null;
      }
   }

   private static void closeGpuTimer() {
      if (gpuTimer != null) {
         try {
            gpuTimer.close();
         } catch (RuntimeException var1) {
            BlockClover.LOGGER.warn("Bench: could not close the GPU timer", var1);
         }

         gpuTimer = null;
      }
   }

   public interface Hooks {
      void sampleStarted();

      default void frameTimes(long[] nanos, int count) {
      }

      void done(FrameSampler.Sample var1);
   }

   private static enum Phase {
      IDLE,
      WARMUP,
      SAMPLING;
   }

   public record Sample(
      int figures,
      int distance,
      boolean variedLooks,
      int warmupSeconds,
      int sampleSeconds,
      FrameTimeRules.Summary frames,
      boolean capacityReached,
      double drawCallsAvg,
      int drawCallsMin,
      int drawCallsMax,
      FrameTimeRules.Summary gpu,
      String gpuNote,
      int renderedEntitiesMin,
      int renderedEntitiesMax,
      int framesNotPresented,
      int ticks,
      int throttledTicks,
      String throttleReasons,
      int cappedTicks,
      int unfocusedTicks,
      int screenOpenTicks,
      double systemCpuLoad,
      double processCpuLoad
   ) {
   }
}
