package com.blockclover.client.bench;

import com.blockclover.BlockClover;
import com.blockclover.bench.FrameTimeRules;
import com.blockclover.client.character.CharacterRenderMode;
import com.blockclover.client.character.CharacterRenderPath;
import com.blockclover.client.character.CharacterRenderer;
import com.blockclover.network.BenchStartPayload;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.mojang.blaze3d.platform.GLX;
import com.mojang.blaze3d.systems.DeviceInfo;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.systems.GpuSurface.Configuration;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.function.Consumer;
import net.minecraft.SharedConstants;
import net.minecraft.client.GraphicsPreset;
import net.minecraft.client.InactivityFpsLimit;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.entity.ClientMannequin;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.entity.Entity;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent;
import org.jspecify.annotations.Nullable;

@EventBusSubscriber(
   modid = "blockclover",
   value = {Dist.CLIENT}
)
public final class ClientBench {
   private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
   private static final DateTimeFormatter FILE_TIME = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-SSS", Locale.ROOT);
   private static ClientBench.Result last;
   private static int completed;
   @Nullable
   private static Consumer<ClientBench.Result> listener;

   private ClientBench() {
   }

   public static String variantId(String mode, String path) {
      CharacterRenderMode parsed = CharacterRenderMode.parse(mode);
      return parsed != null && parsed.draws ? mode + "@" + path : mode;
   }

   @SubscribeEvent
   static void registerPayloads(RegisterClientPayloadHandlersEvent event) {
      event.register(BenchStartPayload.TYPE, (payload, context) -> start(payload));
   }

   public static void start(BenchStartPayload payload) {
      FrameSampler.start(payload, new ClientBench.Probe());
   }

   public static ClientBench.Result last() {
      return last;
   }

   public static void listen(@Nullable Consumer<ClientBench.Result> resultListener) {
      listener = resultListener;
   }

   public static int completed() {
      return completed;
   }

   public static String label() {
      String label = System.getenv("CLOVER_BENCH_LABEL");
      return label != null && !label.isBlank() ? label.trim() : "unlabelled";
   }

   private static Map<Integer, Integer> drawnTiers() {
      Map<Integer, Integer> tiers = new TreeMap<>();
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.level == null) {
         return tiers;
      } else {
         for (Entity entity : minecraft.level.entitiesForRendering()) {
            if (entity instanceof Avatar && entity != minecraft.player) {
               tiers.merge(CharacterRenderer.drawnTier(entity.getId()), 1, Integer::sum);
            }
         }

         return tiers;
      }
   }

   private static void finished(FrameSampler.Sample sample, ClientBench.Renderer renderer) {
      Minecraft minecraft = Minecraft.getInstance();
      Map<String, Object> settings = settings(minecraft);
      Map<String, Object> environment = environment();
      String name = String.format(
         Locale.ROOT,
         "bench-%s-n%d-d%d-%s-%s.json",
         LocalDateTime.now().format(FILE_TIME),
         sample.figures(),
         sample.distance(),
         sample.variedLooks() ? "varied" : "same",
         renderer.variant().replace('@', '-')
      );
      Path file = minecraft.gameDirectory.toPath().resolve("clover-bench").resolve(name);
      Map<String, Object> json = new LinkedHashMap<>();
      json.put("label", label());
      json.put("time", LocalDateTime.now().toString());
      json.putAll(sampleJson(sample));
      json.put("renderer", rendererJson(renderer, sample));
      json.put("settings", settings);
      json.put("environment", environment);
      String text = GSON.toJson(json);
      Util.ioPool().execute(() -> {
         try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, text);
         } catch (Exception var3x) {
            BlockClover.LOGGER.error("Bench: could not write {}", file, var3x);
         }
      });
      last = new ClientBench.Result(sample, renderer, settings, environment, file);
      completed++;
      if (listener != null) {
         listener.accept(last);
      }

      BlockClover.LOGGER
         .info(
            "Bench ({}): {} figures at {} blocks: {} FPS average, {} FPS 1% low, p99 {} ms, {} frames -> {}",
            new Object[]{
               renderer.variant(),
               sample.figures(),
               sample.distance(),
               fmt(sample.frames().avgFps()),
               fmt(sample.frames().low1Fps()),
               fmtMs(sample.frames().p99Ms()),
               sample.frames().frames(),
               file
            }
         );
      chat(minecraft, sample, renderer, settings, name);
   }

   private static void chat(Minecraft minecraft, FrameSampler.Sample sample, ClientBench.Renderer renderer, Map<String, Object> settings, String fileName) {
      if (minecraft.player != null) {
         FrameTimeRules.Summary frames = sample.frames();
         if (frames.frames() == 0) {
            minecraft.player.sendSystemMessage(Component.translatable("blockclover.bench.failed"));
         } else {
            minecraft.player
               .sendSystemMessage(
                  Component.translatable(
                     "blockclover.bench.result",
                     new Object[]{
                        renderer.variant(),
                        sample.figures(),
                        sample.distance(),
                        fmt(frames.avgFps()),
                        fmt(frames.low1Fps()),
                        fmtMs(frames.medianMs()),
                        fmtMs(frames.p99Ms()),
                        frames.frames()
                     }
                  )
               );
            minecraft.player
               .sendSystemMessage(
                  Component.translatable(
                     "blockclover.bench.result.detail",
                     new Object[]{
                        fmt(sample.drawCallsAvg()),
                        sample.gpu().frames() > 0 ? fmtMs(sample.gpu().medianMs()) : "-",
                        sample.renderedEntitiesMax(),
                        String.valueOf(environment().get("backend"))
                     }
                  )
               );
            if (sample.throttledTicks() > 0) {
               minecraft.player.sendSystemMessage(Component.translatable("blockclover.bench.result.throttled", new Object[]{sample.throttleReasons()}));
            }

            if (Boolean.TRUE.equals(settings.get("vsync")) || sample.cappedTicks() > 0) {
               minecraft.player
                  .sendSystemMessage(Component.translatable("blockclover.bench.result.capped", new Object[]{String.valueOf(settings.get("max_framerate"))}));
            }

            minecraft.player.sendSystemMessage(Component.translatable("blockclover.bench.result.saved", new Object[]{"clover-bench/" + fileName}));
         }
      }
   }

   public static Map<String, Object> sampleJson(FrameSampler.Sample sample) {
      FrameTimeRules.Summary frames = sample.frames();
      Map<String, Object> json = new LinkedHashMap<>();
      json.put("figures", sample.figures());
      json.put("distance_blocks", sample.distance());
      json.put("looks", sample.variedLooks() ? "varied" : "same");
      json.put("warmup_seconds", sample.warmupSeconds());
      json.put("sample_seconds", sample.sampleSeconds());
      json.put("frames", frames.frames());
      json.put("seconds_sampled", round(frames.seconds(), 3));
      json.put("avg_fps", round(frames.avgFps(), 1));
      json.put("one_percent_low_fps", round(frames.low1Fps(), 1));
      json.put("avg_frame_ms", round(frames.avgMs(), 3));
      json.put("median_frame_ms", round(frames.medianMs(), 3));
      json.put("p99_frame_ms", round(frames.p99Ms(), 3));
      json.put("min_frame_ms", round(frames.minMs(), 3));
      json.put("max_frame_ms", round(frames.maxMs(), 3));
      json.put("capacity_reached", sample.capacityReached());
      Map<String, Object> draws = new LinkedHashMap<>();
      draws.put("avg", round(sample.drawCallsAvg(), 1));
      draws.put("min", sample.drawCallsMin());
      draws.put("max", sample.drawCallsMax());
      json.put("draw_calls_per_frame", draws);
      Map<String, Object> gpu = new LinkedHashMap<>();
      gpu.put("frames_timed", sample.gpu().frames());
      gpu.put("avg_ms", round(sample.gpu().avgMs(), 3));
      gpu.put("median_ms", round(sample.gpu().medianMs(), 3));
      gpu.put("p99_ms", round(sample.gpu().p99Ms(), 3));
      gpu.put("note", sample.gpuNote());
      json.put("gpu_frame_ms", gpu);
      Map<String, Object> rendered = new LinkedHashMap<>();
      rendered.put("min", sample.renderedEntitiesMin());
      rendered.put("max", sample.renderedEntitiesMax());
      json.put("rendered_entities", rendered);
      json.put("frames_not_presented", sample.framesNotPresented());
      Map<String, Object> throttle = new LinkedHashMap<>();
      throttle.put("ticks", sample.ticks());
      throttle.put("throttled_ticks", sample.throttledTicks());
      throttle.put("reasons", sample.throttleReasons());
      throttle.put("capped_ticks", sample.cappedTicks());
      throttle.put("unfocused_ticks", sample.unfocusedTicks());
      throttle.put("screen_open_ticks", sample.screenOpenTicks());
      json.put("throttle", throttle);
      Map<String, Object> cpu = new LinkedHashMap<>();
      cpu.put("system_load", round(sample.systemCpuLoad(), 3));
      cpu.put("process_load", round(sample.processCpuLoad(), 3));
      cpu.put("note", "averages of one reading a second, 0..1 of all cores; system minus process is other work on the machine");
      json.put("cpu", cpu);
      return json;
   }

   public static Map<String, Object> rendererJson(ClientBench.Renderer renderer, FrameSampler.Sample sample) {
      Map<String, Object> json = new LinkedHashMap<>();
      json.put("mode", renderer.mode());
      json.put("path", renderer.path());
      json.put("variant", renderer.variant());
      json.put("mode_held", renderer.modeHeld());
      json.put("body_submits", renderer.bodySubmits());
      json.put("body_submits_per_frame", sample.frames().frames() > 0 ? round((double)renderer.bodySubmits() / sample.frames().frames(), 2) : 0.0);
      json.put("arm_submits", renderer.armSubmits());
      json.put("failures", renderer.failures());
      json.put("ready_looks", renderer.readyLooks());
      json.put("models", renderer.models());
      json.put("gpu_textures", renderer.gpuTextures());
      json.put("gpu_texture_bytes", renderer.gpuBytes());
      json.put("packed_textures", renderer.packedTextures());
      json.put("packed_texture_bytes", renderer.packedBytes());
      json.put("batched_depth_draws_per_frame", sample.frames().frames() > 0 ? round((double)renderer.batchedDepthDraws() / sample.frames().frames(), 2) : 0.0);
      json.put("drawn_tiers", renderer.drawnTiers().toString());
      json.put("tier_changes", renderer.tierChanges());
      json.put("switch_distances", renderer.switchDistances());
      return json;
   }

   public static Map<String, Object> settings(Minecraft minecraft) {
      Options options = minecraft.options;
      Map<String, Object> settings = new LinkedHashMap<>();
      settings.put("window_width", minecraft.getWindow().getWidth());
      settings.put("window_height", minecraft.getWindow().getHeight());
      Optional<Configuration> surface = minecraft.windowSurface().currentConfiguration();
      settings.put("surface", surface.<String>map(config -> config.width() + "x" + config.height() + " " + config.presentMode()).orElse("none"));
      settings.put("vsync", options.enableVsync().get());
      int maxFps = (Integer)options.framerateLimit().get();
      settings.put("max_framerate", maxFps >= 260 ? "unlimited" : String.valueOf(maxFps));
      int limit = minecraft.getFramerateLimitTracker().getFramerateLimit();
      settings.put("framerate_limit_now", limit >= 260 ? "unlimited" : String.valueOf(limit));
      settings.put("throttle_now", minecraft.getFramerateLimitTracker().getThrottleReason().name());
      settings.put("inactivity_fps_limit", ((InactivityFpsLimit)options.inactivityFpsLimit().get()).getSerializedName());
      settings.put("render_distance", options.getEffectiveRenderDistance());
      settings.put("fov", options.fov().get());
      settings.put("graphics_preset", ((GraphicsPreset)options.graphicsPreset().get()).getSerializedName());
      settings.put("entity_shadows", options.entityShadows().get());
      settings.put("entity_distance_scaling", options.entityDistanceScaling().get());
      settings.put("gui_hidden", minecraft.gui.hud.isHidden());
      settings.put("camera", options.getCameraType().name());
      settings.put("window_focused", minecraft.getWindow().isFocused());
      return settings;
   }

   public static Map<String, Object> environment() {
      Map<String, Object> environment = new LinkedHashMap<>();
      DeviceInfo device = RenderSystem.getDevice().getDeviceInfo();
      environment.put("backend", device.backendName());
      environment.put("gpu", device.name());
      environment.put("gpu_vendor", device.vendorName());
      environment.put("driver", device.driverInfo());
      environment.put("cpu", GLX._getCpuInfo());
      environment.put("java", System.getProperty("java.version"));
      environment.put("minecraft", SharedConstants.getCurrentVersion().name());
      environment.put(
         "mod_version", ModList.get().getModContainerById("blockclover").map(container -> container.getModInfo().getVersion().toString()).orElse("unknown")
      );
      environment.put("figure_entity", "minecraft:mannequin (drawn by AvatarRenderer, like players; our renderer draws them in its modes)");
      environment.put("figure_skin", ClientMannequin.DEFAULT_SKIN.body().texturePath().toString());
      environment.put("figure_model", ClientMannequin.DEFAULT_SKIN.model().name());
      return environment;
   }

   static String fmt(double value) {
      return String.format(Locale.ROOT, "%.1f", value);
   }

   static String fmtMs(double value) {
      return String.format(Locale.ROOT, "%.2f", value);
   }

   static double round(double value, int places) {
      double scale = Math.pow(10.0, places);
      return Math.round(value * scale) / scale;
   }

   private static final class Probe implements FrameSampler.Hooks {
      private CharacterRenderMode mode;
      private CharacterRenderPath path;
      private CharacterRenderer.Stats before;
      private long tierChangesBefore;
      private String switchDistances = "";

      @Override
      public void sampleStarted() {
         this.mode = CharacterRenderMode.get();
         this.path = CharacterRenderPath.get();
         this.before = CharacterRenderer.stats();
         this.tierChangesBefore = CharacterRenderer.tierChanges();
         this.switchDistances = Arrays.toString(CharacterRenderer.switchDistances());
         if (BenchJfr.enabled()) {
            BenchJfr.start();
         }
      }

      @Override
      public void done(FrameSampler.Sample sample) {
         CharacterRenderer.Stats after = CharacterRenderer.stats();
         CharacterRenderMode now = CharacterRenderMode.get();
         CharacterRenderPath nowPath = CharacterRenderPath.get();
         Map<Integer, Integer> tiers = ClientBench.drawnTiers();
         long tierChanges = CharacterRenderer.tierChanges() - this.tierChangesBefore;
         ClientBench.Renderer renderer = this.before == null
            ? new ClientBench.Renderer(
               now.id(),
               nowPath.id(),
               false,
               0L,
               0L,
               0L,
               after.readyLooks(),
               after.models(),
               after.gpuTextures(),
               after.gpuBytes(),
               tiers,
               0L,
               "",
               after.packedTextures(),
               after.packedBytes(),
               0L
            )
            : new ClientBench.Renderer(
               this.mode.id(),
               this.path.id(),
               this.mode == now && this.path == nowPath,
               after.bodySubmits() - this.before.bodySubmits(),
               after.armSubmits() - this.before.armSubmits(),
               after.failures() - this.before.failures(),
               after.readyLooks(),
               after.models(),
               after.gpuTextures(),
               after.gpuBytes(),
               tiers,
               tierChanges,
               this.switchDistances,
               after.packedTextures(),
               after.packedBytes(),
               after.batchedDepthDraws() - this.before.batchedDepthDraws()
            );
         if (BenchJfr.enabled()) {
            BenchJfr.finish(
               String.format(
                  Locale.ROOT,
                  "%s-n%d-d%d-%s-%s",
                  LocalDateTime.now().format(ClientBench.FILE_TIME),
                  sample.figures(),
                  sample.distance(),
                  sample.variedLooks() ? "varied" : "same",
                  renderer.variant()
               )
            );
         }

         ClientBench.finished(sample, renderer);
      }
   }

   public record Renderer(
      String mode,
      String path,
      boolean modeHeld,
      long bodySubmits,
      long armSubmits,
      long failures,
      int readyLooks,
      int models,
      int gpuTextures,
      long gpuBytes,
      Map<Integer, Integer> drawnTiers,
      long tierChanges,
      String switchDistances,
      int packedTextures,
      long packedBytes,
      long batchedDepthDraws
   ) {
      public String variant() {
         return ClientBench.variantId(this.mode, this.path);
      }
   }

   public record Result(FrameSampler.Sample sample, ClientBench.Renderer renderer, Map<String, Object> settings, Map<String, Object> environment, Path file) {
   }
}
