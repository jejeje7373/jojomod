package com.blockclover.client.render;

import com.blockclover.BlockClover;
import com.mojang.blaze3d.pipeline.CompiledRenderPipeline;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.DeviceInfo;
import com.mojang.blaze3d.systems.GpuDevice;
import com.mojang.blaze3d.systems.RenderSystem;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RenderFrameEvent.Post;
import net.neoforged.neoforge.common.NeoForge;
import org.jspecify.annotations.Nullable;

public final class CloverPipelineHealth {
   public static final String FORCE_SOLID_PROP = "blockclover.bars.forceSolid";
   public static final String BAR_PATH_TEXTURED = "vanilla GUI_TEXTURED";
   public static final String BAR_PATH_SOLID = "vanilla gui.fill (no textures)";
   private static final Map<RenderPipeline, Boolean> RESULTS = new WeakHashMap<>();
   private static final ArrayDeque<RenderPipeline> PENDING = new ArrayDeque<>();
   private static final long WARMUP_NANOS = 2000000L;
   private static boolean resourcesReady;
   private static boolean overlayFinished;
   @Nullable
   private static volatile CloverPipelineHealth.Report lastReport;
   private static volatile boolean runtimeTextureFailure;

   private CloverPipelineHealth() {
   }

   public static void register(IEventBus modBus) {
      modBus.addListener(event -> event.addListener(BlockClover.id("pipeline_health"), (ResourceManagerReloadListener)manager -> {
         runtimeTextureFailure = false;
         resourcesReady = true;
      }));
      NeoForge.EVENT_BUS.addListener(Post.class, event -> warmAfterFrame());
   }

   public static List<RenderPipeline> deferOptional(List<RenderPipeline> pipelines) {
      resourcesReady = false;
      overlayFinished = false;
      lastReport = null;
      RESULTS.clear();
      PENDING.clear();
      ArrayList<RenderPipeline> required = new ArrayList<>(pipelines.size());

      for (RenderPipeline pipeline : pipelines) {
         if (ours(pipeline)) {
            PENDING.add(pipeline);
         } else {
            required.add(pipeline);
         }
      }

      BlockClover.LOGGER.info("Clover startup deferred {} optional pipelines until after resource reload", PENDING.size());
      return required;
   }

   private static boolean ours(RenderPipeline pipeline) {
      return "blockclover".equals(pipeline.getLocation().getNamespace());
   }

   public static boolean available(RenderPipeline pipeline) {
      if (!ours(pipeline)) {
         return true;
      } else if (!overlayFinished) {
         return false;
      } else {
         Boolean known = RESULTS.get(pipeline);
         if (known != null) {
            return known;
         } else {
            boolean ok = compileOk(RenderSystem.getDevice(), pipeline);
            RESULTS.put(pipeline, ok);
            return ok;
         }
      }
   }

   private static void warmAfterFrame() {
      if (resourcesReady && lastReport == null) {
         Minecraft mc = Minecraft.getInstance();
         if (mc.gui.overlay() == null) {
            if (!overlayFinished) {
               overlayFinished = true;
               BlockClover.LOGGER
                  .info("Clover startup resource reload complete, screen {}", mc.gui.screen() == null ? "world" : mc.gui.screen().getClass().getName());
            }

            long start = System.nanoTime();

            while (!PENDING.isEmpty()) {
               available(PENDING.removeFirst());
               if (System.nanoTime() - start >= 2000000L) {
                  return;
               }
            }

            report();
         }
      }
   }

   private static void report() {
      GpuDevice device = RenderSystem.getDevice();
      DeviceInfo info = device.getDeviceInfo();
      String backend = safe(info.backendName(), "unknown");
      String gpu = safe(info.name(), "unknown GPU");
      String vendor = safe(info.vendorName(), "unknown vendor");
      String driver = safe(info.driverInfo(), "unknown driver");
      boolean guiTexturedOk = compileOk(device, RenderPipelines.GUI_TEXTURED);
      boolean guiSolidOk = compileOk(device, RenderPipelines.GUI);
      List<RenderPipeline> modPipelines = new ArrayList<>();

      for (RenderPipeline pipeline : RenderPipelines.getStaticPipelines()) {
         if ("blockclover".equals(pipeline.getLocation().getNamespace())) {
            modPipelines.add(pipeline);
         }
      }

      modPipelines.sort(Comparator.comparing(p -> p.getLocation().toString()));
      List<String> failed = new ArrayList<>();
      if (!guiTexturedOk) {
         failed.add(RenderPipelines.GUI_TEXTURED.getLocation().toString());
      }

      if (!guiSolidOk) {
         failed.add(RenderPipelines.GUI.getLocation().toString());
      }

      for (RenderPipeline pipelinex : modPipelines) {
         if (!Boolean.TRUE.equals(RESULTS.get(pipelinex))) {
            failed.add(pipelinex.getLocation().toString());
         }
      }

      boolean solid = isForceSolid() || !guiTexturedOk || runtimeTextureFailure;
      String barPath = solid ? "vanilla gui.fill (no textures)" : "vanilla GUI_TEXTURED";
      CloverPipelineHealth.Report report = new CloverPipelineHealth.Report(
         backend, gpu, vendor, driver, modPipelines.size(), guiTexturedOk, guiSolidOk, failed, barPath
      );
      lastReport = report;
      String line = formatLogLine(report);
      if (report.allHealthy()) {
         BlockClover.LOGGER.info(line);
      } else {
         BlockClover.LOGGER.warn(line);
      }
   }

   private static boolean compileOk(GpuDevice device, RenderPipeline pipeline) {
      try {
         BlockClover.LOGGER
            .debug("Compiling {} (vertex {}, fragment {})", new Object[]{pipeline.getLocation(), pipeline.getVertexShader(), pipeline.getFragmentShader()});
         CompiledRenderPipeline compiled = device.precompilePipeline(pipeline);
         if (compiled != null && compiled.isValid()) {
            return true;
         }

         BlockClover.LOGGER
            .error(
               "Clover shader unavailable on {}. Pipeline {}, vertex {}, fragment {}. See the preceding compiler or linker diagnostic. No retry until reload.",
               new Object[]{device.getDeviceInfo().driverInfo(), pipeline.getLocation(), pipeline.getVertexShader(), pipeline.getFragmentShader()}
            );
      } catch (RuntimeException var3) {
         BlockClover.LOGGER
            .error(
               "Clover shader failed on {}. Pipeline {}, vertex {}, fragment {}. No retry until reload.",
               new Object[]{device.getDeviceInfo().driverInfo(), pipeline.getLocation(), pipeline.getVertexShader(), pipeline.getFragmentShader(), var3}
            );
      }

      return false;
   }

   public static void markTexturePathFailed(String source, Throwable cause) {
      if (!runtimeTextureFailure) {
         runtimeTextureFailure = true;
         BlockClover.LOGGER
            .warn(
               "Health bars: {} failed on GPU texture path ({}: {}); falling back to {}",
               new Object[]{source, cause.getClass().getSimpleName(), Objects.toString(cause.getMessage(), "no message"), "vanilla gui.fill (no textures)"}
            );
      }
   }

   public static boolean preferSolidBars() {
      if (!isForceSolid() && !runtimeTextureFailure) {
         CloverPipelineHealth.Report report = lastReport;
         return report != null && !report.guiTexturedOk();
      } else {
         return true;
      }
   }

   @Nullable
   public static CloverPipelineHealth.Report lastReport() {
      return lastReport;
   }

   static boolean isForceSolid() {
      return Boolean.getBoolean("blockclover.bars.forceSolid");
   }

   public static String formatLogLine(CloverPipelineHealth.Report report) {
      String device = report.backend() + " / " + report.gpu() + " (" + report.vendor() + ", " + report.driver() + ")";
      if (report.allHealthy()) {
         return "GPU pipeline check: " + device + " — " + report.checked() + " Clover Kingdom: Rebirth pipeline(s) OK; health bars using " + report.barPath();
      } else {
         String action = report.guiTexturedOk() ? "using " : "falling back to ";
         return "GPU pipeline check: "
            + device
            + " — "
            + report.failedPipelines().size()
            + " pipeline(s) failed to compile (checked "
            + report.checked()
            + " Clover Kingdom: Rebirth + 2 vanilla GUI) ["
            + String.join(", ", report.failedPipelines())
            + "]; health bars "
            + action
            + report.barPath();
      }
   }

   private static String safe(@Nullable String value, String fallback) {
      return value != null && !value.isBlank() ? value.trim() : fallback;
   }

   public record Report(
      String backend,
      String gpu,
      String vendor,
      String driver,
      int checked,
      boolean guiTexturedOk,
      boolean guiSolidOk,
      List<String> failedPipelines,
      String barPath
   ) {
      public Report(
         String backend,
         String gpu,
         String vendor,
         String driver,
         int checked,
         boolean guiTexturedOk,
         boolean guiSolidOk,
         List<String> failedPipelines,
         String barPath
      ) {
         failedPipelines = List.copyOf(failedPipelines);
         this.backend = backend;
         this.gpu = gpu;
         this.vendor = vendor;
         this.driver = driver;
         this.checked = checked;
         this.guiTexturedOk = guiTexturedOk;
         this.guiSolidOk = guiSolidOk;
         this.failedPipelines = failedPipelines;
         this.barPath = barPath;
      }

      public boolean allHealthy() {
         return this.guiTexturedOk && this.guiSolidOk && this.failedPipelines.isEmpty();
      }
   }
}
