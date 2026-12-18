package com.blockclover.client.bench;

import com.blockclover.BlockClover;
import com.blockclover.bench.ClientPacingRules;
import com.blockclover.client.block.HageFieldModels;
import com.blockclover.client.character.CharacterRenderer;
import com.blockclover.client.ui.CloverUiTexture;
import com.sun.management.GarbageCollectionNotificationInfo;
import java.io.IOException;
import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;
import javax.management.NotificationEmitter;
import javax.management.NotificationListener;
import javax.management.openmbean.CompositeData;
import jdk.jfr.Recording;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent.Post;
import net.neoforged.neoforge.event.tick.ServerTickEvent.Pre;
import org.jspecify.annotations.Nullable;

@EventBusSubscriber(
   modid = "blockclover",
   value = {Dist.CLIENT}
)
public final class ClientPacingSampler {
   private static final boolean BENCH_ENABLED = Boolean.getBoolean("blockclover.clientAudit");
   private static final boolean JFR_ENABLED = Boolean.getBoolean("blockclover.fpsBenchJfr");
   private static final boolean EARLY_TRACE = Boolean.getBoolean("blockclover.fpsFirstUseTrace");
   private static final int GPU_EVERY = 4;
   private static final int MAX_FRAMES = 60000;
   private static final int MAX_SERVER_TICKS = 4000;
   private static final int MAX_EARLY_FRAMES = 1500;
   private static volatile boolean active;
   private static String windowName = "";
   private static int windowTargetFps;
   private static long[] wallNanos = new long[0];
   private static long[] renderCpuNanos = new long[0];
   private static long[] presentWaitNanos = new long[0];
   private static long[] gpuNanos = new long[0];
   private static int frameCount;
   private static int gpuCount;
   private static long frameSeq;
   private static long lastPreNs;
   private static long currentPreNs;
   private static long lastPostNs;
   private static boolean hasPrevPre;
   private static boolean hasPrevPost;
   private static int lastDrawTotal;
   private static long drawSum;
   private static int drawMax;
   private static long entitySum;
   private static int entityMax;
   private static int chunkBusyFrames;
   private static long startCropDirtied;
   private static int startUiUploads;
   private static long startOutlinePasses;
   private static long startOutlineBatchedDraws;
   @Nullable
   private static GpuFrameTimer gpuTimer;
   private static String gpuNote = "";
   @Nullable
   private static CpuLoadMonitor cpuMonitor;
   @Nullable
   private static Recording jfrRecording;
   private static final long[] serverTickNanos = new long[4000];
   private static final AtomicInteger serverTickCount = new AtomicInteger();
   private static long serverTickStartNs;
   private static boolean serverListenersRegistered;
   private static final Consumer<Pre> SERVER_PRE = e -> {
      if (active) {
         serverTickStartNs = System.nanoTime();
      }
   };
   private static final Consumer<Post> SERVER_POST = e -> {
      if (active && serverTickStartNs != 0L) {
         long dur = System.nanoTime() - serverTickStartNs;
         int idx = serverTickCount.getAndIncrement();
         if (idx < 4000) {
            serverTickNanos[idx] = dur;
         }

         serverTickStartNs = 0L;
      }
   };
   private static boolean gcListenerRegistered;
   private static final AtomicInteger gcPauseCount = new AtomicInteger();
   private static final AtomicLong gcTotalMs = new AtomicLong();
   private static final AtomicLong gcMaxMs = new AtomicLong();
   private static final Map<String, Integer> gcByName = new LinkedHashMap<>();
   private static final Object GC_LOCK = new Object();
   private static volatile boolean burstActive;
   private static String burstName = "";
   private static int burstTargetFrames;
   private static int burstFrames;
   private static long burstLastPreNs;
   private static long burstCurrentPreNs;
   private static long burstMaxWallNs;
   private static long burstMaxCpuNs;
   private static long burstSumWallNs;
   private static int burstStartUiUploads;
   @Nullable
   private static ClientPacingSampler.BurstResult lastBurst;
   private static boolean earlyDone;
   private static boolean earlyStarted;
   private static int earlyCount;
   private static final long[] earlyWallNs = EARLY_TRACE ? new long[1500] : new long[0];
   private static final long[] earlyCpuNs = EARLY_TRACE ? new long[1500] : new long[0];
   private static long earlyLastPreNs;
   private static long earlyCurrentPreNs;
   private static long earlyFirstWorldWallNs;
   private static long earlyFirstWorldCpuNs;
   private static boolean earlyCapturedFirstWorld;

   private ClientPacingSampler() {
   }

   private static void ensureListeners() {
      if (!serverListenersRegistered) {
         serverListenersRegistered = true;
         NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, Pre.class, SERVER_PRE);
         NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, Post.class, SERVER_POST);
      }

      if (!gcListenerRegistered) {
         gcListenerRegistered = true;
         NotificationListener listener = (notification, handback) -> {
            if ("com.sun.management.gc.notification".equals(notification.getType())) {
               if (active || burstActive) {
                  GarbageCollectionNotificationInfo info = GarbageCollectionNotificationInfo.from((CompositeData)notification.getUserData());
                  long durMs = info.getGcInfo().getDuration();
                  String action = info.getGcAction();
                  if (action == null || !action.toLowerCase(Locale.ROOT).contains("concurrent")) {
                     gcPauseCount.incrementAndGet();
                     gcTotalMs.addAndGet(durMs);
                     gcMaxMs.accumulateAndGet(durMs, Math::max);
                     synchronized (GC_LOCK) {
                        gcByName.merge(info.getGcName(), 1, Integer::sum);
                     }
                  }
               }
            }
         };

         for (GarbageCollectorMXBean bean : ManagementFactory.getGarbageCollectorMXBeans()) {
            if (bean instanceof NotificationEmitter emitter) {
               emitter.addNotificationListener(listener, null, null);
            }
         }
      }
   }

   public static void startWindow(String name, int targetFps, @Nullable Path jfrDir) {
      stopQuietly();
      ensureListeners();
      windowName = name;
      windowTargetFps = targetFps;
      wallNanos = new long[60000];
      renderCpuNanos = new long[60000];
      presentWaitNanos = new long[60000];
      gpuNanos = new long[15016];
      frameCount = 0;
      gpuCount = 0;
      frameSeq = 0L;
      hasPrevPre = false;
      hasPrevPost = false;
      drawSum = 0L;
      drawMax = 0;
      entitySum = 0L;
      entityMax = 0;
      chunkBusyFrames = 0;
      serverTickCount.set(0);
      serverTickStartNs = 0L;
      gcPauseCount.set(0);
      gcTotalMs.set(0L);
      gcMaxMs.set(0L);
      synchronized (GC_LOCK) {
         gcByName.clear();
      }

      startCropDirtied = HageFieldModels.qaDirtiedSections();
      startUiUploads = CloverUiTexture.totalUploads();
      CharacterRenderer.Stats cs = CharacterRenderer.stats();
      startOutlinePasses = cs.outlinePasses();
      startOutlineBatchedDraws = cs.batchedDepthDraws();

      try {
         gpuTimer = GpuFrameTimer.create();
         gpuNote = "timestamp every 4 frames";
      } catch (RuntimeException var5) {
         gpuTimer = null;
         gpuNote = "unavailable: " + var5.getMessage();
      }

      cpuMonitor = new CpuLoadMonitor();
      cpuMonitor.startCounting();
      if (JFR_ENABLED && jfrDir != null) {
         startJfr(jfrDir, name);
      }

      active = true;
   }

   public static ClientPacingSampler.WindowResult stopWindow() {
      active = false;
      stopJfr();
      double sysCpu = cpuMonitor != null ? cpuMonitor.systemLoad() : -1.0;
      double procCpu = cpuMonitor != null ? cpuMonitor.processLoad() : -1.0;
      if (cpuMonitor != null) {
         cpuMonitor.close();
         cpuMonitor = null;
      }

      if (gpuTimer != null) {
         try {
            gpuTimer.close();
         } catch (RuntimeException var19) {
         }

         gpuTimer = null;
      }

      int frames = frameCount;
      int srvCount = Math.min(serverTickCount.get(), 4000);
      ClientPacingRules.Distribution wall = ClientPacingRules.summarize(wallNanos, frames);
      ClientPacingRules.Distribution cpu = ClientPacingRules.summarize(renderCpuNanos, frames);
      ClientPacingRules.Distribution present = ClientPacingRules.summarize(presentWaitNanos, frames);
      ClientPacingRules.Distribution gpu = ClientPacingRules.summarize(gpuNanos, gpuCount);
      ClientPacingRules.Distribution srv = ClientPacingRules.summarize(serverTickNanos, srvCount);
      double hitchMs = ClientPacingRules.hitchThresholdMs(windowTargetFps);
      List<Double> slowest = new ArrayList<>();
      if (frames > 0) {
         long[] copy = Arrays.copyOf(wallNanos, frames);
         Arrays.sort(copy);
         int n = Math.min(5, frames);

         for (int i = frames - 1; i >= frames - n; i--) {
            slowest.add(Math.round(copy[i] / 10000.0) / 100.0);
         }
      }

      CharacterRenderer.Stats cs = CharacterRenderer.stats();
      Map<String, Integer> gcMap;
      synchronized (GC_LOCK) {
         gcMap = new LinkedHashMap<>(gcByName);
      }

      ClientPacingSampler.WindowResult res = new ClientPacingSampler.WindowResult(
         windowName,
         windowTargetFps,
         hitchMs,
         wall,
         cpu,
         present,
         gpu,
         gpuNote,
         srv,
         ClientPacingRules.countOverMs(serverTickNanos, srvCount, 25.0),
         ClientPacingRules.countOverMs(serverTickNanos, srvCount, 50.0),
         ClientPacingRules.countOverMs(wallNanos, frames, hitchMs),
         ClientPacingRules.countOverMs(wallNanos, frames, 12.5),
         ClientPacingRules.countOverMs(wallNanos, frames, 16.0),
         ClientPacingRules.countOverMs(wallNanos, frames, 25.0),
         ClientPacingRules.countOverMs(wallNanos, frames, 33.333),
         ClientPacingRules.countOverMs(wallNanos, frames, 50.0),
         gcPauseCount.get(),
         gcTotalMs.get(),
         gcMaxMs.get(),
         gcMap,
         frames > 0 ? (double)drawSum / frames : 0.0,
         drawMax,
         frames > 0 ? (double)entitySum / frames : 0.0,
         entityMax,
         chunkBusyFrames,
         HageFieldModels.qaDirtiedSections() - startCropDirtied,
         CloverUiTexture.totalUploads() - startUiUploads,
         cs.outlinePasses() - startOutlinePasses,
         cs.batchedDepthDraws() - startOutlineBatchedDraws,
         sysCpu,
         procCpu,
         slowest
      );
      wallNanos = new long[0];
      renderCpuNanos = new long[0];
      presentWaitNanos = new long[0];
      gpuNanos = new long[0];
      return res;
   }

   public static void startBurst(String name, int frames) {
      ensureListeners();
      burstName = name;
      burstTargetFrames = Math.max(1, frames);
      burstFrames = 0;
      burstLastPreNs = 0L;
      burstCurrentPreNs = 0L;
      burstMaxWallNs = 0L;
      burstMaxCpuNs = 0L;
      burstSumWallNs = 0L;
      burstStartUiUploads = CloverUiTexture.totalUploads();
      gcPauseCount.set(0);
      gcTotalMs.set(0L);
      gcMaxMs.set(0L);
      lastBurst = null;
      burstActive = true;
   }

   public static boolean burstDone() {
      return !burstActive && lastBurst != null;
   }

   @Nullable
   public static ClientPacingSampler.BurstResult lastBurst() {
      return lastBurst;
   }

   public static ClientPacingSampler.EarlyEntryTrace earlyEntryTrace() {
      earlyDone = true;
      int n = earlyCount;
      long maxW = 0L;
      long maxC = 0L;
      int maxIdx = -1;

      for (int i = 0; i < n; i++) {
         if (earlyWallNs[i] > maxW) {
            maxW = earlyWallNs[i];
            maxIdx = i;
         }

         if (earlyCpuNs[i] > maxC) {
            maxC = earlyCpuNs[i];
         }
      }

      List<Double> top5 = new ArrayList<>();
      if (n > 0) {
         long[] copy = Arrays.copyOf(earlyWallNs, n);
         Arrays.sort(copy);

         for (int i = n - 1; i >= Math.max(0, n - 5); i--) {
            top5.add(Math.round(copy[i] / 10000.0) / 100.0);
         }
      }

      return new ClientPacingSampler.EarlyEntryTrace(
         n, maxW / 1000000.0, maxC / 1000000.0, maxIdx, earlyFirstWorldWallNs / 1000000.0, earlyFirstWorldCpuNs / 1000000.0, top5
      );
   }

   public static void stopQuietly() {
      active = false;
      burstActive = false;
      stopJfr();
      if (cpuMonitor != null) {
         cpuMonitor.close();
         cpuMonitor = null;
      }

      if (gpuTimer != null) {
         try {
            gpuTimer.close();
         } catch (RuntimeException var1) {
         }

         gpuTimer = null;
      }
   }

   private static void startJfr(Path dir, String name) {
      try {
         Files.createDirectories(dir);
         Recording rec = new Recording();
         rec.setName("fps-" + name);
         rec.enable("jdk.ExecutionSample").withPeriod(Duration.ofMillis(1L));
         rec.enable("jdk.NativeMethodSample").withPeriod(Duration.ofMillis(1L));
         rec.enable("jdk.ObjectAllocationSample").with("throttle", "1000/s");
         rec.enable("jdk.ThreadPark").withThreshold(Duration.ofNanos(50000L)).withStackTrace();
         rec.enable("jdk.JavaMonitorEnter").withThreshold(Duration.ofNanos(50000L)).withStackTrace();
         rec.enable("jdk.GarbageCollection");
         rec.setDestination(dir.resolve(name.replaceAll("[^A-Za-z0-9_.-]", "_") + ".jfr"));
         rec.start();
         jfrRecording = rec;
      } catch (RuntimeException | IOException var3) {
         BlockClover.LOGGER.warn("FPS bench JFR failed to start for {}", name, var3);
         jfrRecording = null;
      }
   }

   private static void stopJfr() {
      Recording rec = jfrRecording;
      jfrRecording = null;
      if (rec != null) {
         try {
            rec.stop();
         } catch (RuntimeException var5) {
         } finally {
            rec.close();
         }
      }
   }

   @SubscribeEvent(
      priority = EventPriority.HIGHEST
   )
   static void onFramePre(net.neoforged.neoforge.client.event.RenderFrameEvent.Pre event) {
      if (BENCH_ENABLED) {
         long now = System.nanoTime();
         if (EARLY_TRACE && !earlyDone) {
            Minecraft mc = Minecraft.getInstance();
            if (!earlyStarted && mc.level != null) {
               earlyStarted = true;
               earlyLastPreNs = now;
            }

            if (earlyStarted && earlyCount < earlyWallNs.length) {
               if (earlyLastPreNs != 0L && earlyCount > 0) {
                  earlyWallNs[earlyCount - 1] = now - earlyLastPreNs;
                  if (!earlyCapturedFirstWorld && earlyCount == 1) {
                     earlyFirstWorldWallNs = earlyWallNs[0];
                     earlyCapturedFirstWorld = true;
                  }
               }

               earlyLastPreNs = now;
               earlyCurrentPreNs = now;
            }
         }

         if (burstActive) {
            if (burstLastPreNs != 0L) {
               long wall = now - burstLastPreNs;
               burstSumWallNs += wall;
               if (wall > burstMaxWallNs) {
                  burstMaxWallNs = wall;
               }

               burstFrames++;
               if (burstFrames >= burstTargetFrames) {
                  burstActive = false;
                  lastBurst = new ClientPacingSampler.BurstResult(
                     burstName,
                     burstFrames,
                     burstMaxWallNs / 1000000.0,
                     burstMaxCpuNs / 1000000.0,
                     burstSumWallNs / 1000000.0 / burstFrames,
                     gcPauseCount.get(),
                     gcMaxMs.get(),
                     CloverUiTexture.totalUploads() - burstStartUiUploads
                  );
               }
            }

            burstLastPreNs = now;
            burstCurrentPreNs = now;
         }

         if (active) {
            if (hasPrevPre && frameCount < wallNanos.length) {
               wallNanos[frameCount] = now - lastPreNs;
               if (hasPrevPost) {
                  presentWaitNanos[frameCount] = Math.max(0L, now - lastPostNs);
               }

               int drawTotal = DrawCallCounter.total();
               int frameDraws = drawTotal - lastDrawTotal;
               drawSum += frameDraws;
               if (frameDraws > drawMax) {
                  drawMax = frameDraws;
               }

               lastDrawTotal = drawTotal;
               Minecraft mcx = Minecraft.getInstance();
               int ent = mcx.gameRenderer.gameRenderState().levelRenderState.lastEntityRenderStateCount;
               entitySum += ent;
               if (ent > entityMax) {
                  entityMax = ent;
               }

               if (!mcx.levelRenderer.hasRenderedAllSections()) {
                  chunkBusyFrames++;
               }

               frameCount++;
            } else if (!hasPrevPre) {
               lastDrawTotal = DrawCallCounter.total();
               hasPrevPre = true;
            }

            lastPreNs = now;
            currentPreNs = now;
            frameSeq++;
            if (gpuTimer != null) {
               long gpu = gpuTimer.poll(frameSeq);
               if (gpu > 0L && gpuCount < gpuNanos.length) {
                  gpuNanos[gpuCount++] = gpu;
               }

               if (frameSeq % 4L == 0L) {
                  gpuTimer.begin(frameSeq);
               }
            }
         }
      }
   }

   @SubscribeEvent(
      priority = EventPriority.LOWEST
   )
   static void onFramePost(net.neoforged.neoforge.client.event.RenderFrameEvent.Post event) {
      if (BENCH_ENABLED) {
         long now = System.nanoTime();
         if (EARLY_TRACE && earlyStarted && !earlyDone && earlyCurrentPreNs != 0L && earlyCount < earlyCpuNs.length) {
            long cpu = now - earlyCurrentPreNs;
            earlyCpuNs[earlyCount] = cpu;
            if (earlyCount == 0) {
               earlyFirstWorldCpuNs = cpu;
            }

            earlyCount++;
            if (earlyCount >= earlyCpuNs.length) {
               earlyDone = true;
            }
         }

         if (burstActive && burstCurrentPreNs != 0L) {
            long cpux = now - burstCurrentPreNs;
            if (cpux > burstMaxCpuNs) {
               burstMaxCpuNs = cpux;
            }
         }

         if (active) {
            if (gpuTimer != null) {
               gpuTimer.end();
            }

            if (frameCount < renderCpuNanos.length && currentPreNs != 0L) {
               renderCpuNanos[frameCount] = now - currentPreNs;
            }

            lastPostNs = now;
            hasPrevPost = true;
         }
      }
   }

   @SubscribeEvent
   static void onClientTick(net.neoforged.neoforge.client.event.ClientTickEvent.Post event) {
      if (BENCH_ENABLED && (active || burstActive)) {
         Minecraft.getInstance().getFramerateLimitTracker().onInputReceived();
      }
   }

   public record BurstResult(String name, int frames, double maxFrameMs, double maxRenderCpuMs, double avgFrameMs, int gcPauses, long gcMaxMs, int uiUploads) {
   }

   public record EarlyEntryTrace(
      int totalFrames, double maxFrameMs, double maxRenderCpuMs, int maxFrameIndex, double firstWorldFrameMs, double firstWorldRenderCpuMs, List<Double> top5Ms
   ) {
   }

   public record WindowResult(
      String name,
      int targetFps,
      double hitchThresholdMs,
      ClientPacingRules.Distribution wall,
      ClientPacingRules.Distribution renderCpu,
      ClientPacingRules.Distribution presentWait,
      ClientPacingRules.Distribution gpu,
      String gpuNote,
      ClientPacingRules.Distribution serverTick,
      int serverOver25ms,
      int serverOver50ms,
      int hitches15x,
      int over125ms,
      int over16ms,
      int over25ms,
      int over33ms,
      int over50ms,
      int gcPauseCount,
      long gcTotalMs,
      long gcMaxMs,
      Map<String, Integer> gcByName,
      double drawCallsAvg,
      int drawCallsMax,
      double renderedEntitiesAvg,
      int renderedEntitiesMax,
      int chunkBusyFrames,
      long cropSectionsDirtied,
      int uiTextureUploads,
      long outlinePasses,
      long outlineBatchedDraws,
      double systemCpuLoad,
      double processCpuLoad,
      List<Double> topSlowFramesMs
   ) {
   }
}
