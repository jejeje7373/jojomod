package com.blockclover.client.qa.scenario;

import com.blockclover.bench.BenchRig;
import com.blockclover.bench.FrameTimeRules;
import com.blockclover.client.bench.ClientBench;
import com.blockclover.client.bench.FrameSampler;
import com.blockclover.client.character.CharacterRenderMode;
import com.blockclover.client.character.CharacterRenderPath;
import com.blockclover.client.character.CharacterRenderer;
import com.blockclover.client.config.CloverClientConfig;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.network.BenchStartPayload;
import com.google.gson.GsonBuilder;
import com.mojang.blaze3d.systems.GpuSurface.Configuration;
import com.mojang.blaze3d.systems.GpuSurface.PresentMode;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.Map.Entry;
import java.util.function.ToDoubleFunction;
import net.minecraft.client.CameraType;
import net.minecraft.client.InactivityFpsLimit;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gamerules.GameRule;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import org.lwjgl.glfw.GLFW;

public final class PlayerRenderBenchScenario implements ClientQaScenario {
   static final String REPORT = "player-render-bench.json";
   private static final int WIDTH = 1920;
   private static final int HEIGHT = 1080;
   private static final int RENDER_DISTANCE = 8;
   private static final int FOV = 70;
   private static final int[] DISTANCES = new int[]{3, 10, 30};
   private static final double STAGE_X = 8032.5;
   private static final double STAGE_Z = -9119.5;
   private static final int STAGE_CLEAR_RADIUS = 192;
   private static final double MAX_OTHER_CPU_LOAD = 0.45;
   private static final float PREWARM_START = 9.0F;
   private static final float PREWARM_PER_PATH = 19.0F;
   private static final int SETTLE_SECONDS = 2;
   private static final float AFTER_SAMPLE = 2.5F;
   private static final float CAPTURE_AFTER = 2.0F;
   private static final String DEFAULT_MODES = "vanilla,full,full_outline,lod";
   private static final List<GameRule<Boolean>> FROZEN_RULES = List.of(
      GameRules.ADVANCE_TIME, GameRules.ADVANCE_WEATHER, GameRules.SPAWN_MOBS, GameRules.SPAWN_MONSTERS, GameRules.ENTITY_DROPS
   );
   private final List<PlayerRenderBenchScenario.Case> cases = new ArrayList<>();
   private final List<PlayerRenderBenchScenario.BenchMode> modes;
   private final List<CharacterRenderPath> paths;
   private final List<String> unknownModes = new ArrayList<>();
   private final List<String> unknownCases = new ArrayList<>();
   private final int runs;
   private final int sampleSeconds;
   private final float firstRun;
   private final Map<PlayerRenderBenchScenario.Case, Map<String, List<PlayerRenderBenchScenario.Run>>> results = new LinkedHashMap<>();
   private final Map<GameRule<Boolean>, Boolean> savedRules = new LinkedHashMap<>();
   private Integer savedRandomTickSpeed;
   private CharacterRenderMode savedMode;
   private CharacterRenderPath savedPath;
   private Map<String, Object> verifiedSettings = Map.of();
   private PlayerRenderBenchScenario.Case currentCase;
   private PlayerRenderBenchScenario.BenchMode currentMode;
   private int currentRun;
   private int unexpectedResults;

   public PlayerRenderBenchScenario() {
      List<PlayerRenderBenchScenario.Case> matrix = new ArrayList<>();
      matrix.add(new PlayerRenderBenchScenario.Case(0, 10, false));

      for (int distance : DISTANCES) {
         matrix.add(new PlayerRenderBenchScenario.Case(1, distance, false));
      }

      for (int figures : new int[]{10, 30}) {
         for (int distance : DISTANCES) {
            matrix.add(new PlayerRenderBenchScenario.Case(figures, distance, false));
            matrix.add(new PlayerRenderBenchScenario.Case(figures, distance, true));
         }
      }

      String caseSpec = System.getenv("CLOVER_BENCH_CASES");
      if (caseSpec != null && !caseSpec.isBlank()) {
         for (String id : caseSpec.split(",")) {
            String key = id.trim().toLowerCase(Locale.ROOT);
            Optional<PlayerRenderBenchScenario.Case> found = matrix.stream().filter(benchCase -> benchCase.id().equals(key)).findFirst();
            if (found.isEmpty()) {
               this.unknownCases.add(key);
            } else if (!this.cases.contains(found.get())) {
               this.cases.add(found.get());
            }
         }
      } else {
         this.cases.addAll(matrix);
      }

      String spec = System.getenv("CLOVER_BENCH_MODES");
      CharacterRenderPath startPath = CharacterRenderPath.get();
      List<PlayerRenderBenchScenario.BenchMode> chosen = new ArrayList<>();

      for (String idx : (spec != null && !spec.isBlank() ? spec : "vanilla,full,full_outline,lod").split(",")) {
         String[] parts = idx.trim().split("@", 2);
         CharacterRenderMode mode = CharacterRenderMode.parse(parts[0]);
         CharacterRenderPath path = parts.length > 1 ? CharacterRenderPath.parse(parts[1]) : startPath;
         if (mode != null && path != null) {
            PlayerRenderBenchScenario.BenchMode benchMode = new PlayerRenderBenchScenario.BenchMode(mode, mode.draws ? path : startPath);
            if (chosen.stream().noneMatch(other -> other.id().equals(benchMode.id()))) {
               chosen.add(benchMode);
            }
         } else {
            this.unknownModes.add(idx.trim());
         }
      }

      if (chosen.stream().noneMatch(benchModex -> benchModex.mode() == CharacterRenderMode.VANILLA)) {
         chosen.add(0, new PlayerRenderBenchScenario.BenchMode(CharacterRenderMode.VANILLA, startPath));
      }

      this.modes = List.copyOf(chosen);
      List<CharacterRenderPath> used = new ArrayList<>();

      for (PlayerRenderBenchScenario.BenchMode benchMode : this.modes) {
         if (benchMode.mode().draws && !used.contains(benchMode.path())) {
            used.add(benchMode.path());
         }
      }

      if (used.isEmpty()) {
         used.add(startPath);
      }

      this.paths = List.copyOf(used);
      this.runs = Math.max(1, Math.min(10, intEnv("CLOVER_BENCH_RUNS", 3)));
      this.sampleSeconds = Math.max(5, Math.min(60, intEnv("CLOVER_BENCH_SECONDS", this.modes.size() <= 2 ? 15 : 10)));
      this.firstRun = 9.0F + this.paths.size() * 19.0F + 3.0F;

      for (PlayerRenderBenchScenario.Case benchCase : this.cases) {
         Map<String, List<PlayerRenderBenchScenario.Run>> byMode = new LinkedHashMap<>();
         this.modes.forEach(modex -> byMode.put(modex.id(), new ArrayList<>()));
         this.results.put(benchCase, byMode);
      }
   }

   private static int intEnv(String name, int fallback) {
      String value = System.getenv(name);

      try {
         return value != null && !value.isBlank() ? Integer.parseInt(value.trim()) : fallback;
      } catch (NumberFormatException var4) {
         return fallback;
      }
   }

   @Override
   public String description() {
      return "Player render bench: N mannequins at 3/10/30 blocks, shared and varied looks, every render mode interleaved, 3 runs, in player-render-bench.json";
   }

   private float visitSeconds() {
      return 5 + this.sampleSeconds + 2.5F + (this.modes.size() - 1) * (2 + this.sampleSeconds + 2.5F) + 0.5F;
   }

   @Override
   public long timeoutSeconds() {
      return (long)(this.firstRun + this.cases.size() * this.runs * this.visitSeconds() + 120.0F);
   }

   @Override
   public void build(ClientAudit.Script script) {
      Class<?> game = ClientAudit.InGame.class;
      script.action("fixed_settings", game, 1.0F, this::applySettings);
      script.action("freeze_world", game, 1.2F, this::freezeWorld);
      script.command("noon", game, 1.3F, "time set noon");
      script.command("clear_weather", game, 1.3F, "weather clear");
      script.command("clear_old_figures", game, 1.5F, "clover bench clear");
      script.command("stage_teleport", game, 2.0F, "execute in minecraft:overworld run tp @a 8032.5 -60 -9119.5 0 0");
      script.action("window_size", game, 3.0F, PlayerRenderBenchScenario::correctWindowScale);
      script.action("stage_ground", game, 4.0F, PlayerRenderBenchScenario::standOnStage);
      script.action("stage_camera", game, 5.0F, (mc, s) -> {
         CloverClientConfig.previewFraming(CloverClientConfig.savedFraming());
         mc.options.setCameraType(CameraType.FIRST_PERSON);
      });
      script.action("clear_stage", game, 6.5F, PlayerRenderBenchScenario::clearStage);
      script.action("stage_empty", game, 7.5F, PlayerRenderBenchScenario::stageEmpty);
      script.action("verify_settings", game, 8.0F, (mc, s) -> this.verifiedSettings = verifySettings(mc, s, "start"));
      script.action("verify_camera", game, 8.0F, PlayerRenderBenchScenario::verifyCamera);
      script.action("log_environment", game, 8.1F, this::logEnvironment);
      float p = 9.0F;

      for (CharacterRenderPath path : this.paths) {
         String at = this.paths.size() > 1 ? "_" + path.id() : "";
         script.action("prewarm_full_varied" + at, game, p, (mc, s) -> this.prewarm(mc, s, "full", path, 30, 3, true));
         script.action("prewarm_lod_varied_10" + at, game, p + 5.0F, (mc, s) -> this.prewarm(mc, s, "lod", path, 30, 10, true));
         script.action("prewarm_lod_varied_30" + at, game, p + 9.0F, (mc, s) -> this.prewarm(mc, s, "lod", path, 30, 30, true));
         script.action("prewarm_full_same" + at, game, p + 13.0F, (mc, s) -> this.prewarm(mc, s, "full", path, 1, 3, false));
         script.action("prewarm_lod_same_10" + at, game, p + 15.0F, (mc, s) -> this.prewarm(mc, s, "lod", path, 1, 10, false));
         script.action("prewarm_lod_same_30" + at, game, p + 17.0F, (mc, s) -> this.prewarm(mc, s, "lod", path, 1, 30, false));
         p += 19.0F;
      }

      script.action("prewarm_done", game, p, (mc, s) -> s.log("prewarm: renderer " + CharacterRenderer.stats()));
      script.command("prewarm_clear", game, p + 0.5F, "clover bench clear");
      float t = this.firstRun;

      for (int run = 1; run <= this.runs; run++) {
         for (PlayerRenderBenchScenario.Case benchCase : this.cases) {
            List<PlayerRenderBenchScenario.BenchMode> order = rotated(this.modes, run - 1);

            for (int i = 0; i < order.size(); i++) {
               PlayerRenderBenchScenario.BenchMode mode = order.get(i);
               int runNumber = run;
               String name = benchCase.id() + "_" + mode.id() + "_run" + run;
               float warmup;
               if (i == 0) {
                  warmup = 5.0F;
                  script.action(
                     "spawn_" + name,
                     game,
                     t,
                     (mc, s) -> {
                        this.begin(benchCase, mode, runNumber);
                        ClientAudit.Script.runCommand(
                           mc,
                           "execute as @p at @s run clover bench players "
                              + benchCase.figures()
                              + " "
                              + benchCase.distance()
                              + " "
                              + this.sampleSeconds
                              + (benchCase.varied() ? " varied" : " same")
                        );
                     }
                  );
               } else {
                  warmup = 2.0F;
                  script.action("switch_" + name, game, t, (mc, s) -> {
                     this.begin(benchCase, mode, runNumber);
                     ClientBench.start(new BenchStartPayload(benchCase.figures(), benchCase.distance(), 2, this.sampleSeconds, benchCase.varied()));
                  });
               }

               if (run == 1 && (benchCase.figures() == 30 || benchCase.figures() <= 1 && benchCase.distance() == 3 || benchCase.figures() == 0)) {
                  script.capture("bench_" + benchCase.id() + "_" + mode.id(), game, t + warmup + this.sampleSeconds + 2.0F);
               }

               t += warmup + this.sampleSeconds + 2.5F;
            }

            script.command("clear_" + benchCase.id() + "_run" + run, game, t, "clover bench clear");
            t += 0.5F;
         }
      }

      script.action("verify_settings_end", game, t, (mc, s) -> verifySettings(mc, s, "end"));
      script.action("write_report", game, t + 0.1F, this::writeReport);
      script.check("every_case_and_mode_sampled", game, t + 0.2F, mc -> this.everyCaseSampled());
      script.check("exactly_the_figures_rendered", game, t + 0.2F, mc -> this.figuresRendered());
      script.check("never_throttled_or_capped", game, t + 0.2F, mc -> this.neverThrottled());
      script.check("case_0_plausible", game, t + 0.2F, mc -> this.caseZeroPlausible());
      script.check("modes_held", game, t + 0.2F, mc -> this.modesHeld());
      script.check("renderer_matches_mode", game, t + 0.2F, mc -> this.rendererMatchesMode());
      script.check("lod_tier_per_distance", game, t + 0.2F, mc -> this.lodTierPerDistance());
      script.check("no_unexpected_results", game, t + 0.2F, mc -> this.unexpectedResults == 0);
      script.action("restore_world", game, t + 0.5F, this::restoreWorld);
      script.done(game, t + 1.5F);
   }

   private static <T> List<T> rotated(List<T> list, int by) {
      List<T> out = new ArrayList<>(list.size());

      for (int i = 0; i < list.size(); i++) {
         out.add(list.get((i + by) % list.size()));
      }

      return out;
   }

   private void begin(PlayerRenderBenchScenario.Case benchCase, PlayerRenderBenchScenario.BenchMode mode, int run) {
      CharacterRenderMode.set(mode.mode());
      CharacterRenderPath.set(mode.path());
      this.currentCase = benchCase;
      this.currentMode = mode;
      this.currentRun = run;
   }

   private void applySettings(Minecraft mc, ClientAudit.Script s) {
      this.savedMode = CharacterRenderMode.get();
      this.savedPath = CharacterRenderPath.get();
      ClientBench.listen(result -> this.collect(s, result));
      if (!this.unknownModes.isEmpty()) {
         s.fail("unknown render modes in CLOVER_BENCH_MODES: " + this.unknownModes);
      }

      if (!this.unknownCases.isEmpty() || this.cases.isEmpty()) {
         s.fail("unknown or no cases in CLOVER_BENCH_CASES: " + this.unknownCases);
      }

      Options options = mc.options;
      options.enableVsync().set(false);
      options.framerateLimit().set(260);
      options.inactivityFpsLimit().set(InactivityFpsLimit.MINIMIZED);
      options.renderDistance().set(8);
      options.fov().set(70);
      options.setCameraType(CameraType.FIRST_PERSON);
      if (!mc.gui.hud.isHidden()) {
         mc.gui.hud.toggle();
      }

      GLFW.glfwSetWindowSize(mc.getWindow().handle(), 1920, 1080);
      s.log("settings applied; window asked for 1920x1080");
   }

   private void logEnvironment(Minecraft mc, ClientAudit.Script s) {
      s.log("environment: " + ClientBench.environment());
      List<String> flags = new ArrayList<>();

      for (PlayerRenderBenchScenario.BenchMode benchMode : this.modes) {
         CharacterRenderMode mode = benchMode.mode();
         flags.add(
            benchMode.id()
               + "(draws "
               + mode.draws
               + ", outline "
               + mode.outline
               + ", lod "
               + mode.lod
               + ", packed "
               + benchMode.path().packed
               + ", batched depth "
               + benchMode.path().batchedDepth
               + ")"
         );
      }

      s.log(
         "modes: "
            + flags
            + ", start-up mode "
            + this.savedMode.id()
            + "@"
            + this.savedPath.id()
            + ", "
            + this.sampleSeconds
            + " s samples, "
            + this.cases.size()
            + " cases "
            + this.cases.stream().map(PlayerRenderBenchScenario.Case::id).toList()
            + ", "
            + this.runs
            + " runs, "
            + String.format(Locale.ROOT, "%.0f", this.cases.size() * this.runs * this.visitSeconds() / 60.0)
            + " minutes of runs, jfr "
            + System.getenv("CLOVER_BENCH_JFR")
      );
      String placeholders = System.getenv("CLOVER_BENCH_PLACEHOLDER_MODES");
      if (placeholders != null && !placeholders.isBlank()) {
         s.log("placeholder modes in this build (they draw like another mode): " + placeholders);
      }
   }

   private void prewarm(Minecraft mc, ClientAudit.Script s, String modeId, CharacterRenderPath path, int figures, int distance, boolean varied) {
      CharacterRenderMode mode = CharacterRenderMode.parse(modeId);
      if (mode != null && !this.modes.stream().noneMatch(benchMode -> benchMode.mode() == mode)) {
         CharacterRenderMode.set(mode);
         CharacterRenderPath.set(path);
         IntegratedServer server = mc.getSingleplayerServer();
         UUID id = mc.player.getUUID();
         server.execute(() -> {
            ServerPlayer player = server.getPlayerList().getPlayer(id);
            if (player != null) {
               BenchRig.Placed placed = BenchRig.spawn(player, figures, distance, varied);
               s.log("prewarm " + modeId + "@" + path.id() + ": " + placed.spawned() + " figures at " + distance + ", " + placed.looks() + " looks");
            }
         });
      }
   }

   private static void correctWindowScale(Minecraft mc, ClientAudit.Script s) {
      int width = mc.getWindow().getWidth();
      int height = mc.getWindow().getHeight();
      int[] windowWidth = new int[1];
      int[] windowHeight = new int[1];
      GLFW.glfwGetWindowSize(mc.getWindow().handle(), windowWidth, windowHeight);
      s.log("framebuffer " + width + "x" + height + ", window " + windowWidth[0] + "x" + windowHeight[0]);
      if ((width != 1920 || height != 1080) && width > 0 && height > 0) {
         int askWidth = Math.round(1920.0F * windowWidth[0] / width);
         int askHeight = Math.round(1080.0F * windowHeight[0] / height);
         GLFW.glfwSetWindowSize(mc.getWindow().handle(), askWidth, askHeight);
         s.log("window scaled by the desktop; asked for " + askWidth + "x" + askHeight);
      }
   }

   private void freezeWorld(Minecraft mc, ClientAudit.Script s) {
      IntegratedServer server = mc.getSingleplayerServer();
      server.execute(() -> {
         GameRules rules = server.getGameRules();

         for (GameRule<Boolean> rule : FROZEN_RULES) {
            this.savedRules.put(rule, (Boolean)rules.get(rule));
            rules.set(rule, false, server);
         }

         this.savedRandomTickSpeed = (Integer)rules.get(GameRules.RANDOM_TICK_SPEED);
         rules.set(GameRules.RANDOM_TICK_SPEED, 0, server);
         s.log("game rules frozen; saved " + this.savedRules + ", random_tick_speed " + this.savedRandomTickSpeed);
      });
   }

   private void restoreWorld(Minecraft mc, ClientAudit.Script s) {
      CloverClientConfig.clearFramingPreview();
      ClientBench.listen(null);
      if (this.savedMode != null) {
         CharacterRenderMode.set(this.savedMode);
      }

      if (this.savedPath != null) {
         CharacterRenderPath.set(this.savedPath);
      }

      IntegratedServer server = mc.getSingleplayerServer();
      server.execute(() -> {
         GameRules rules = server.getGameRules();
         this.savedRules.forEach((rule, value) -> rules.set(rule, value, server));
         if (this.savedRandomTickSpeed != null) {
            rules.set(GameRules.RANDOM_TICK_SPEED, this.savedRandomTickSpeed, server);
         }

         BenchRig.clearAll(server);
         s.log("game rules and render mode restored");
      });
   }

   private static void standOnStage(Minecraft mc, ClientAudit.Script s) {
      IntegratedServer server = mc.getSingleplayerServer();
      UUID id = mc.player.getUUID();
      server.execute(() -> {
         ServerPlayer player = server.getPlayerList().getPlayer(id);
         if (player != null && player.level().dimension() == Level.OVERWORLD) {
            ServerLevel level = player.level();
            int blockX = Mth.floor(8032.5);
            int blockZ = Mth.floor(-9119.5);
            if (!level.hasChunk(blockX >> 4, blockZ >> 4)) {
               s.fail("stage: the stage chunk is not loaded");
            } else {
               int ground = level.getHeight(Types.MOTION_BLOCKING_NO_LEAVES, blockX, blockZ);
               player.getAbilities().flying = false;
               player.onUpdateAbilities();
               player.teleportTo(level, 8032.5, ground, -9119.5, Set.of(), 0.0F, 0.0F, false);
               s.log("stage: overworld 8032.5 " + ground + " -9119.5, facing +Z, pitch 0");
            }
         } else {
            s.fail("stage: the QA player is not in the overworld");
         }
      });
   }

   private static void clearStage(Minecraft mc, ClientAudit.Script s) {
      IntegratedServer server = mc.getSingleplayerServer();
      UUID id = mc.player.getUUID();
      server.execute(() -> {
         ServerPlayer player = server.getPlayerList().getPlayer(id);
         if (player == null) {
            s.fail("clear_stage: no server player");
         } else {
            List<Entity> loose = player.level().getEntities((Entity)null, player.getBoundingBox().inflate(192.0), entityx -> !(entityx instanceof Player));
            Map<String, Integer> byType = new TreeMap<>();

            for (Entity entity : loose) {
               byType.merge(EntityType.getKey(entity.getType()).toString(), 1, Integer::sum);
               entity.discard();
            }

            s.log("stage: removed " + loose.size() + " loose entities " + byType);
         }
      });
   }

   private static void stageEmpty(Minecraft mc, ClientAudit.Script s) {
      Map<String, Integer> others = new TreeMap<>();

      for (Entity entity : mc.level.entitiesForRendering()) {
         if (entity != mc.player && entity.distanceToSqr(mc.player) < 36864.0) {
            others.merge(EntityType.getKey(entity.getType()).toString(), 1, Integer::sum);
         }
      }

      require(s, "start", "stage empty", others.isEmpty(), others.toString());
   }

   private static Map<String, Object> verifySettings(Minecraft mc, ClientAudit.Script s, String when) {
      Map<String, Object> settings = ClientBench.settings(mc);
      Options options = mc.options;
      require(
         s,
         when,
         "window 1920x1080",
         mc.getWindow().getWidth() == 1920 && mc.getWindow().getHeight() == 1080,
         mc.getWindow().getWidth() + "x" + mc.getWindow().getHeight()
      );
      Optional<Configuration> surface = mc.windowSurface().currentConfiguration();
      require(
         s,
         when,
         "surface 1920x1080 without vsync",
         surface.isPresent()
            && surface.get().width() == 1920
            && surface.get().height() == 1080
            && (surface.get().presentMode() == PresentMode.IMMEDIATE || surface.get().presentMode() == PresentMode.MAILBOX),
         String.valueOf(settings.get("surface"))
      );
      require(s, when, "vsync off", !(Boolean)options.enableVsync().get(), "");
      require(
         s,
         when,
         "max framerate unlimited",
         (Integer)options.framerateLimit().get() >= 260 && mc.getFramerateLimitTracker().getFramerateLimit() >= 260,
         String.valueOf(settings.get("framerate_limit_now"))
      );
      require(
         s,
         when,
         "idle frame cap off",
         options.inactivityFpsLimit().get() == InactivityFpsLimit.MINIMIZED && !mc.getWindow().isIconified(),
         String.valueOf(settings.get("throttle_now"))
      );
      require(s, when, "render distance 8", options.getEffectiveRenderDistance() == 8, String.valueOf(options.getEffectiveRenderDistance()));
      require(s, when, "fov 70", (Integer)options.fov().get() == 70, String.valueOf(options.fov().get()));
      require(s, when, "HUD hidden (F1)", mc.gui.hud.isHidden(), "");
      require(s, when, "first person", options.getCameraType() == CameraType.FIRST_PERSON, options.getCameraType().name());
      s.log("settings at " + when + ": " + settings);
      return settings;
   }

   private static void verifyCamera(Minecraft mc, ClientAudit.Script s) {
      LocalPlayer player = mc.player;
      boolean onStage = Math.abs(player.getX() - 8032.5) < 0.01 && Math.abs(player.getZ() - -9119.5) < 0.01;
      boolean facing = Math.abs(Mth.wrapDegrees(player.getYRot())) < 0.01F && Math.abs(player.getXRot()) < 0.01F;
      require(
         s,
         "start",
         "camera on the ground at the stage, facing +Z",
         onStage && facing && player.onGround() && !player.getAbilities().flying,
         String.format(
            Locale.ROOT,
            "pos %.2f %.2f %.2f, yaw %.2f, pitch %.2f, onGround %s",
            player.getX(),
            player.getY(),
            player.getZ(),
            player.getYRot(),
            player.getXRot(),
            player.onGround()
         )
      );
   }

   private static void require(ClientAudit.Script s, String when, String what, boolean ok, String seen) {
      if (ok) {
         s.log("check " + what + " (" + when + ") ok" + (seen.isEmpty() ? "" : ": " + seen));
      } else {
         s.fail(what + " (" + when + ")" + (seen.isEmpty() ? "" : ": " + seen));
      }
   }

   private void collect(ClientAudit.Script s, ClientBench.Result result) {
      FrameSampler.Sample sample = result.sample();
      PlayerRenderBenchScenario.Case benchCase = this.currentCase;
      if (benchCase != null
         && sample.figures() == benchCase.figures()
         && sample.distance() == benchCase.distance()
         && sample.variedLooks() == benchCase.varied()
         && result.renderer().variant().equals(this.currentMode.id())) {
         this.results.get(benchCase).get(this.currentMode.id()).add(new PlayerRenderBenchScenario.Run(this.currentRun, result));
         ClientBench.Renderer renderer = result.renderer();
         s.log(
            String.format(
               Locale.ROOT,
               "bench %s %s run %d: %.1f FPS avg, %.1f FPS 1%% low, median %.3f ms, p99 %.3f ms, %d frames, entities %d-%d, draws %.1f, gpu %.3f ms, body submits %.2f/frame, tiers %s (changes %d), looks %d, gpu tex %d KiB, cpu system %.2f process %.2f%s",
               benchCase.id(),
               renderer.variant(),
               this.currentRun,
               sample.frames().avgFps(),
               sample.frames().low1Fps(),
               sample.frames().medianMs(),
               sample.frames().p99Ms(),
               sample.frames().frames(),
               sample.renderedEntitiesMin(),
               sample.renderedEntitiesMax(),
               sample.drawCallsAvg(),
               sample.gpu().medianMs(),
               bodySubmitsPerFrame(result),
               renderer.drawnTiers(),
               renderer.tierChanges(),
               renderer.readyLooks(),
               renderer.gpuBytes() / 1024L,
               sample.systemCpuLoad(),
               sample.processCpuLoad(),
               busy(sample) ? " BUSY" : ""
            )
         );
      } else {
         this.unexpectedResults++;
         s.log("unexpected bench result: " + sample.figures() + " at " + sample.distance() + ", mode " + result.renderer().variant());
      }
   }

   private static double bodySubmitsPerFrame(ClientBench.Result result) {
      int frames = result.sample().frames().frames();
      return frames > 0 ? (double)result.renderer().bodySubmits() / frames : 0.0;
   }

   private static boolean busy(FrameSampler.Sample sample) {
      return sample.systemCpuLoad() >= 0.0 && sample.systemCpuLoad() - sample.processCpuLoad() > 0.45;
   }

   private List<PlayerRenderBenchScenario.Run> allRuns() {
      return this.results.values().stream().flatMap(byMode -> byMode.values().stream()).flatMap(Collection::stream).toList();
   }

   private boolean everyCaseSampled() {
      return this.results
         .values()
         .stream()
         .flatMap(byMode -> byMode.values().stream())
         .allMatch(list -> list.size() == this.runs && list.stream().allMatch(run -> run.result().sample().frames().frames() > 0));
   }

   private boolean figuresRendered() {
      return this.allRuns()
         .stream()
         .allMatch(
            run -> run.result().sample().renderedEntitiesMin() == run.result().sample().figures()
               && run.result().sample().renderedEntitiesMax() == run.result().sample().figures()
         );
   }

   private boolean neverThrottled() {
      return this.allRuns().stream().allMatch(run -> run.result().sample().throttledTicks() == 0 && run.result().sample().cappedTicks() == 0);
   }

   private boolean caseZeroPlausible() {
      PlayerRenderBenchScenario.Case empty = this.cases.stream().filter(benchCase -> benchCase.figures() == 0).findFirst().orElse(null);
      if (empty == null) {
         return this.allRuns().stream().allMatch(run -> run.result().sample().frames().avgFps() > 75.0);
      } else {
         List<PlayerRenderBenchScenario.Run> runsOfEmpty = this.results.get(empty).get(CharacterRenderMode.VANILLA.id());
         return !runsOfEmpty.isEmpty() && runsOfEmpty.stream().allMatch(run -> run.result().sample().frames().avgFps() > 75.0);
      }
   }

   private boolean modesHeld() {
      return this.allRuns().stream().allMatch(run -> run.result().renderer().modeHeld());
   }

   private boolean rendererMatchesMode() {
      boolean ok = true;

      for (Entry<PlayerRenderBenchScenario.Case, Map<String, List<PlayerRenderBenchScenario.Run>>> entry : this.results.entrySet()) {
         int figures = entry.getKey().figures();

         for (Entry<String, List<PlayerRenderBenchScenario.Run>> byMode : entry.getValue().entrySet()) {
            CharacterRenderMode mode = CharacterRenderMode.parse(byMode.getKey().split("@", 2)[0]);

            for (PlayerRenderBenchScenario.Run run : byMode.getValue()) {
               double perFrame = bodySubmitsPerFrame(run.result());
               if (mode != null && mode.draws ? perFrame < 0.95 * figures : run.result().renderer().bodySubmits() != 0L) {
                  ok = false;
               }
            }
         }
      }

      return ok;
   }

   private boolean lodTierPerDistance() {
      boolean ok = true;

      for (PlayerRenderBenchScenario.Case benchCase : this.cases) {
         if (benchCase.figures() == 1) {
            int expected = benchCase.distance() < 5 ? 0 : (benchCase.distance() < 20 ? 1 : 2);

            for (PlayerRenderBenchScenario.BenchMode benchMode : this.modes) {
               CharacterRenderMode mode = benchMode.mode();
               if (mode.draws) {
                  int want = mode.lod ? expected : 0;

                  for (PlayerRenderBenchScenario.Run run : this.results.get(benchCase).get(benchMode.id())) {
                     if (!run.result().renderer().drawnTiers().equals(Map.of(want, 1))) {
                        ok = false;
                     }
                  }
               }
            }
         }
      }

      return ok;
   }

   private void writeReport(Minecraft mc, ClientAudit.Script s) throws Exception {
      Map<String, Object> report = new LinkedHashMap<>();
      report.put("scenario", "player_render_bench");
      report.put("label", ClientBench.label());
      report.put("time", LocalDateTime.now().toString());
      Map<String, Object> method = new LinkedHashMap<>();
      method.put("modes", this.modes.stream().map(PlayerRenderBenchScenario.BenchMode::id).toList());
      method.put("cases", this.cases.stream().map(PlayerRenderBenchScenario.Case::id).toList());
      method.put("jfr", String.valueOf(System.getenv("CLOVER_BENCH_JFR")));
      method.put("placeholder_modes", String.valueOf(System.getenv("CLOVER_BENCH_PLACEHOLDER_MODES")));
      method.put("mode_order", "every mode back to back on the same figures in each visit; the order rotates by one each run");
      method.put("first_mode_warmup_seconds", 5);
      method.put("settle_after_switch_seconds", 2);
      method.put("sample_seconds", this.sampleSeconds);
      method.put("runs_per_case", this.runs);
      method.put("case_order", "interleaved: run 1 of every case, then run 2, then run 3");
      method.put("frame", "time between consecutive RenderFrameEvent.Pre (whole loop: render, present, limiter)");
      method.put("avg_fps", "frames / summed frame time");
      method.put("one_percent_low_fps", "frames / summed time of the slowest ceil(1%) of frames");
      method.put("p99_frame_ms", "nearest-rank 99th percentile frame time");
      method.put("case_median", "median of the 3 runs");
      method.put("spread_percent", "(max - min) / median of the 3 runs");
      method.put("delta_vs_vanilla", "median over the 3 runs of (mode - vanilla) / vanilla, each run paired with vanilla in the same visit");
      method.put("busy_window", "other processes (system minus this process CPU load) above 0.45 of all cores");
      method.put("looks", "same: every figure the default look; varied: figure i wears CloverAppearances.rolled(i), set with setLook");
      method.put("drawn_tiers", "per sample, the LOD tier every figure was last drawn with at the window's end (-1: not ours)");
      method.put(
         "layout", "rows of 8 figures 0.86 blocks apart, rows 1.0 block apart, first row at the distance along the view, every figure facing the camera"
      );
      method.put("stage", "CloverQaFlat overworld (8032.5, ground, -9119.5), facing +Z, pitch 0, first person, HUD hidden");
      report.put("method", method);
      report.put("settings", this.verifiedSettings);
      report.put("environment", ClientBench.environment());
      int busyWindows = (int)this.allRuns().stream().filter(run -> busy(run.result().sample())).count();
      report.put("busy_windows", busyWindows + " of " + this.allRuns().size());
      List<Map<String, Object>> caseReports = new ArrayList<>();
      Map<String, List<String>> tables = new LinkedHashMap<>();
      this.modes.forEach(modex -> tables.put(modex.id(), new ArrayList<>()));
      List<String> deltaTable = new ArrayList<>();
      List<String> pathTable = new ArrayList<>();

      for (PlayerRenderBenchScenario.Case benchCase : this.cases) {
         Map<String, Object> entry = new LinkedHashMap<>();
         entry.put("id", benchCase.id());
         entry.put("figures", benchCase.figures());
         entry.put("distance_blocks", benchCase.figures() == 0 ? null : benchCase.distance());
         entry.put("looks", benchCase.varied() ? "varied" : "same");
         Map<String, Object> modeReports = new LinkedHashMap<>();

         for (PlayerRenderBenchScenario.BenchMode mode : this.modes) {
            List<PlayerRenderBenchScenario.Run> modeRuns = this.results.get(benchCase).get(mode.id());
            modeReports.put(mode.id(), modeReport(modeRuns));
            FrameTimeRules.Spread fps = spread(modeRuns, run -> run.result().sample().frames().avgFps());
            tables.get(mode.id())
               .add(
                  String.format(
                     Locale.ROOT,
                     "%-14s avg %7.1f FPS, 1%% low %6.1f FPS, avg frame %6.3f ms, p99 %6.3f ms, draws %6.1f, gpu %6.3f ms, spread %4.1f%%, busy %d/%d",
                     benchCase.id(),
                     fps.median(),
                     spread(modeRuns, run -> run.result().sample().frames().low1Fps()).median(),
                     spread(modeRuns, run -> run.result().sample().frames().avgMs()).median(),
                     spread(modeRuns, run -> run.result().sample().frames().p99Ms()).median(),
                     spread(modeRuns, run -> run.result().sample().drawCallsAvg()).median(),
                     spread(modeRuns, run -> run.result().sample().gpu().medianMs()).median(),
                     fps.spreadPercent(),
                     modeRuns.stream().filter(run -> busy(run.result().sample())).count(),
                     modeRuns.size()
                  )
               );
         }

         entry.put("modes", modeReports);
         Map<String, Object> pathDeltas = new LinkedHashMap<>();

         for (PlayerRenderBenchScenario.BenchMode later : this.modes) {
            PlayerRenderBenchScenario.BenchMode base = this.modes.stream().filter(other -> other.mode() == later.mode()).findFirst().orElse(later);
            if (base != later && later.mode().draws) {
               Map<String, Object> delta = pairedPathDelta(this.results.get(benchCase).get(base.id()), this.results.get(benchCase).get(later.id()));
               pathDeltas.put(later.id() + " vs " + base.id(), delta);
               pathTable.add(
                  String.format(
                     Locale.ROOT,
                     "%-14s %-18s vs %-18s frame %+7.3f ms (%+5.1f%%), draws %+6.1f, gpu %+6.3f ms, busy %s",
                     benchCase.id(),
                     later.id(),
                     base.id(),
                     (Double)delta.get("avg_frame_ms"),
                     (Double)delta.get("avg_frame_percent"),
                     (Double)delta.get("draw_calls"),
                     (Double)delta.get("gpu_ms"),
                     delta.get("busy_pairs")
                  )
               );
            }
         }

         if (!pathDeltas.isEmpty()) {
            entry.put("delta_between_paths", pathDeltas);
         }

         Map<String, Object> deltas = new LinkedHashMap<>();

         for (PlayerRenderBenchScenario.BenchMode mode : this.modes) {
            if (mode.mode() != CharacterRenderMode.VANILLA) {
               Map<String, Object> delta = pairedDelta(
                  this.results.get(benchCase).get(CharacterRenderMode.VANILLA.id()), this.results.get(benchCase).get(mode.id())
               );
               deltas.put(mode.id(), delta);
               deltaTable.add(
                  String.format(
                     Locale.ROOT,
                     "%-14s %-12s avg %+6.1f%%, 1%% low %+6.1f%%, p99 %+6.3f ms",
                     benchCase.id(),
                     mode.id(),
                     (Double)delta.get("avg_fps_percent"),
                     (Double)delta.get("one_percent_low_percent"),
                     (Double)delta.get("p99_ms")
                  )
               );
            }
         }

         entry.put("delta_vs_vanilla", deltas);
         caseReports.add(entry);
      }

      report.put("cases", caseReports);
      report.put("tables", tables);
      report.put("delta_table", deltaTable);
      report.put("path_table", pathTable);
      Path file = s.output().resolve("player-render-bench.json");
      Files.writeString(file, new GsonBuilder().setPrettyPrinting().serializeNulls().create().toJson(report));
      tables.forEach((modex, lines) -> lines.forEach(line -> s.log("bench " + modex + " " + line)));
      deltaTable.forEach(line -> s.log("delta " + line));
      pathTable.forEach(line -> s.log("path " + line));
      s.log("busy windows: " + busyWindows + " of " + this.allRuns().size());
      s.log("report: " + file);
   }

   private static Map<String, Object> modeReport(List<PlayerRenderBenchScenario.Run> runs) {
      Map<String, Object> out = new LinkedHashMap<>();
      List<Map<String, Object>> runReports = new ArrayList<>();

      for (PlayerRenderBenchScenario.Run run : runs) {
         Map<String, Object> json = new LinkedHashMap<>();
         json.put("run", run.run());
         json.put("busy", busy(run.result().sample()));
         json.putAll(ClientBench.sampleJson(run.result().sample()));
         json.put("renderer", ClientBench.rendererJson(run.result().renderer(), run.result().sample()));
         runReports.add(json);
      }

      out.put("runs", runReports);
      FrameTimeRules.Spread fps = spread(runs, run -> run.result().sample().frames().avgFps());
      FrameTimeRules.Spread low = spread(runs, run -> run.result().sample().frames().low1Fps());
      FrameTimeRules.Spread p99 = spread(runs, run -> run.result().sample().frames().p99Ms());
      Map<String, Object> medians = new LinkedHashMap<>();
      medians.put("avg_fps", round(fps.median(), 1));
      medians.put("one_percent_low_fps", round(low.median(), 1));
      medians.put("p99_frame_ms", round(p99.median(), 3));
      medians.put("median_frame_ms", round(spread(runs, run -> run.result().sample().frames().medianMs()).median(), 3));
      medians.put("draw_calls_per_frame", round(spread(runs, run -> run.result().sample().drawCallsAvg()).median(), 1));
      medians.put("gpu_median_ms", round(spread(runs, run -> run.result().sample().gpu().medianMs()).median(), 3));
      medians.put("body_submits_per_frame", round(spread(runs, run -> bodySubmitsPerFrame(run.result())).median(), 2));
      medians.put("system_cpu_load", round(spread(runs, run -> run.result().sample().systemCpuLoad()).median(), 3));
      out.put("median", medians);
      Map<String, Object> spreads = new LinkedHashMap<>();
      spreads.put("avg_fps", round(fps.spreadPercent(), 1));
      spreads.put("one_percent_low_fps", round(low.spreadPercent(), 1));
      spreads.put("p99_frame_ms", round(p99.spreadPercent(), 1));
      out.put("spread_percent", spreads);
      out.put("range_avg_fps", List.of(round(fps.min(), 1), round(fps.max(), 1)));
      out.put("busy_windows", runs.stream().filter(run -> busy(run.result().sample())).count());
      out.put("ready_looks_max", runs.stream().mapToInt(run -> run.result().renderer().readyLooks()).max().orElse(0));
      out.put("gpu_texture_bytes_max", runs.stream().mapToLong(run -> run.result().renderer().gpuBytes()).max().orElse(0L));
      out.put("drawn_tiers", runs.stream().map(run -> run.result().renderer().drawnTiers().toString()).toList());
      out.put("tier_changes", runs.stream().mapToLong(run -> run.result().renderer().tierChanges()).sum());
      return out;
   }

   private static Map<String, Object> pairedDelta(List<PlayerRenderBenchScenario.Run> vanilla, List<PlayerRenderBenchScenario.Run> mode) {
      List<Double> fps = new ArrayList<>();
      List<Double> low = new ArrayList<>();
      List<Double> p99 = new ArrayList<>();

      for (PlayerRenderBenchScenario.Run run : mode) {
         for (PlayerRenderBenchScenario.Run base : vanilla) {
            if (base.run() == run.run()) {
               FrameTimeRules.Summary a = base.result().sample().frames();
               FrameTimeRules.Summary b = run.result().sample().frames();
               fps.add(a.avgFps() > 0.0 ? (b.avgFps() - a.avgFps()) / a.avgFps() * 100.0 : 0.0);
               low.add(a.low1Fps() > 0.0 ? (b.low1Fps() - a.low1Fps()) / a.low1Fps() * 100.0 : 0.0);
               p99.add(b.p99Ms() - a.p99Ms());
            }
         }
      }

      Map<String, Object> out = new LinkedHashMap<>();
      out.put("avg_fps_percent", round(FrameTimeRules.spread(fps.stream().mapToDouble(Double::doubleValue).toArray()).median(), 1));
      out.put("one_percent_low_percent", round(FrameTimeRules.spread(low.stream().mapToDouble(Double::doubleValue).toArray()).median(), 1));
      out.put("p99_ms", round(FrameTimeRules.spread(p99.stream().mapToDouble(Double::doubleValue).toArray()).median(), 3));
      out.put("avg_fps_percent_per_run", fps.stream().map(value -> round(value, 1)).toList());
      out.put("pairs", fps.size());
      return out;
   }

   private static Map<String, Object> pairedPathDelta(List<PlayerRenderBenchScenario.Run> base, List<PlayerRenderBenchScenario.Run> later) {
      List<Double> frameMs = new ArrayList<>();
      List<Double> framePercent = new ArrayList<>();
      List<Double> draws = new ArrayList<>();
      List<Double> gpu = new ArrayList<>();
      int busyPairs = 0;

      for (PlayerRenderBenchScenario.Run run : later) {
         for (PlayerRenderBenchScenario.Run against : base) {
            if (against.run() == run.run()) {
               FrameTimeRules.Summary a = against.result().sample().frames();
               FrameTimeRules.Summary b = run.result().sample().frames();
               frameMs.add(b.avgMs() - a.avgMs());
               framePercent.add(a.avgMs() > 0.0 ? (b.avgMs() - a.avgMs()) / a.avgMs() * 100.0 : 0.0);
               draws.add(run.result().sample().drawCallsAvg() - against.result().sample().drawCallsAvg());
               gpu.add(run.result().sample().gpu().medianMs() - against.result().sample().gpu().medianMs());
               if (busy(run.result().sample()) || busy(against.result().sample())) {
                  busyPairs++;
               }
            }
         }
      }

      Map<String, Object> out = new LinkedHashMap<>();
      out.put("avg_frame_ms", round(median(frameMs), 4));
      out.put("avg_frame_percent", round(median(framePercent), 1));
      out.put("draw_calls", round(median(draws), 1));
      out.put("gpu_ms", round(median(gpu), 4));
      out.put("avg_frame_ms_per_run", frameMs.stream().map(value -> round(value, 4)).toList());
      out.put("pairs", frameMs.size());
      out.put("busy_pairs", busyPairs + "/" + frameMs.size());
      return out;
   }

   private static double median(List<Double> values) {
      return FrameTimeRules.spread(values.stream().mapToDouble(Double::doubleValue).toArray()).median();
   }

   private static FrameTimeRules.Spread spread(List<PlayerRenderBenchScenario.Run> runs, ToDoubleFunction<PlayerRenderBenchScenario.Run> value) {
      return FrameTimeRules.spread(runs.stream().mapToDouble(value).toArray());
   }

   private static double round(double value, int places) {
      double scale = Math.pow(10.0, places);
      return Math.round(value * scale) / scale;
   }

   private record BenchMode(CharacterRenderMode mode, CharacterRenderPath path) {
      String id() {
         return ClientBench.variantId(this.mode.id(), this.path.id());
      }
   }

   private record Case(int figures, int distance, boolean varied) {
      String id() {
         return this.figures == 0 ? "n0" : "n" + this.figures + "_d" + this.distance + (this.varied ? "_varied" : "");
      }
   }

   private record Run(int run, ClientBench.Result result) {
   }
}
