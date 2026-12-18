package com.blockclover.client.qa;

import com.blockclover.BlockClover;
import com.blockclover.client.qa.scenario.CastM1Scenario;
import com.blockclover.client.qa.scenario.RelicCinderKilnRunScenario;
import com.blockclover.client.qa.scenario.RelicHollowBelfryRunScenario;
import com.blockclover.client.quest.QuestMonthScreen;
import com.google.gson.GsonBuilder;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Predicate;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.BackupConfirmScreen;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.BackupConfirmScreen.Listener;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.LevelSettings.DifficultySettings;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPreset;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent.Post;
import net.neoforged.neoforge.client.event.ScreenEvent.KeyPressed.Pre;
import net.neoforged.neoforge.client.gui.LoadingErrorScreen;
import net.neoforged.neoforge.common.NeoForge;
import org.lwjgl.glfw.GLFW;

@EventBusSubscriber(
   modid = "blockclover",
   value = {Dist.CLIENT}
)
public final class ClientAudit {
   private static final boolean ENABLED = Boolean.getBoolean("blockclover.clientAudit");
   private static final boolean BACKGROUND = Boolean.getBoolean("blockclover.clientAuditBackground");
   private static final boolean CREATE_WORLD = Boolean.getBoolean("blockclover.clientAuditCreateWorld");
   private static final boolean FRESH_SURVIVAL = Boolean.getBoolean("blockclover.clientAuditFreshSurvival");
   private static final String WORLD = System.getProperty("blockclover.clientAuditWorld", "CloverQaFlat");
   private static final float STALL_SECONDS = 60.0F;
   private static final long WORLD_SECONDS = 240L;
   private static final Object UNSEEN = new Object();
   private static ClientAudit.Script active;
   private static boolean hidden;

   private ClientAudit() {
   }

   @SubscribeEvent
   public static void tick(Post event) {
      if (ENABLED) {
         Minecraft minecraft = Minecraft.getInstance();
         if (BACKGROUND && !hidden && minecraft.getWindow() != null) {
            GLFW.glfwHideWindow(minecraft.getWindow().handle());
            hidden = true;
         }

         minecraft.options.pauseOnLostFocus = false;
         if (!continuePastLoadingWarnings(minecraft)) {
            if (active == null) {
               active = new ClientAudit.Script(System.getProperty("blockclover.clientAuditScenario", "smoke"));
            }

            try {
               active.tick(minecraft);
            } catch (Throwable var3) {
               active.finish(minecraft, var3);
            }
         }
      }
   }

   private static boolean continuePastLoadingWarnings(Minecraft minecraft) {
      if (minecraft.gui.screen() instanceof LoadingErrorScreen loading) {
         try {
            Field errors = LoadingErrorScreen.class.getDeclaredField("modLoadErrors");
            Field next = LoadingErrorScreen.class.getDeclaredField("nextScreenTask");
            errors.setAccessible(true);
            next.setAccessible(true);
            if (((List)errors.get(loading)).isEmpty()) {
               BlockClover.LOGGER.info("Client QA: continuing past mod-loading warnings");
               ((Runnable)next.get(loading)).run();
               return true;
            }
         } catch (ReflectiveOperationException var4) {
         }

         return false;
      } else {
         return false;
      }
   }

   @FunctionalInterface
   public interface Action {
      void run(Minecraft var1, ClientAudit.Script var2) throws Exception;
   }

   public static final class AnyScreen {
      private AnyScreen() {
      }
   }

   public static final class InGame {
      private InGame() {
      }
   }

   public static final class InLevel {
      private InLevel() {
      }
   }

   public static final class Script {
      private final String scenarioName;
      private final Path output = Path.of(System.getProperty("blockclover.clientAuditOutput", "client-qa-audit"));
      private final List<ClientAudit.Step> steps = new ArrayList<>();
      private final Map<String, String> screenshots = new LinkedHashMap<>();
      private final List<String> log = new CopyOnWriteArrayList<>();
      private final List<String> failures = new CopyOnWriteArrayList<>();
      private final long launched = System.nanoTime();
      private ClientQaScenario scenario;
      private long timeoutSeconds;
      private long stepsStarted;
      private boolean worldReady;
      private boolean worldRequested;
      private long titleSeenAt = -1L;
      private int index;
      private Object seen = ClientAudit.UNSEEN;
      private long seenAt;
      private long advancedAt;
      private int pendingCaptures;
      private boolean finished;
      private boolean keepMonthCards;

      private Script(String scenarioName) {
         this.scenarioName = scenarioName;
      }

      public void capture(String name, Class<?> screen, float at) {
         this.steps.add(this.captureStep(name, screen, at, false));
      }

      public void optionalCapture(String name, Class<?> screen, float at) {
         this.steps.add(this.captureStep(name, screen, at, true));
      }

      public void key(String name, Class<?> screen, float at, int glfwKey) {
         this.steps.add(new ClientAudit.Step(name, screen, at, false, (mc, script) -> press(mc, glfwKey)));
      }

      public void command(String name, Class<?> screen, float at, String command) {
         this.steps.add(new ClientAudit.Step(name, screen, at, false, (mc, script) -> runCommand(mc, command)));
      }

      public void check(String name, Class<?> screen, float at, Predicate<Minecraft> condition) {
         this.steps.add(new ClientAudit.Step(name, screen, at, false, (mc, script) -> {
            boolean ok;
            try {
               ok = condition.test(mc);
            } catch (RuntimeException var7) {
               this.fail(name + " threw " + var7);
               return;
            }

            if (!ok) {
               this.fail(name);
            }

            this.log("check " + name + (ok ? " ok" : " FAILED"));
         }));
      }

      public void action(String name, Class<?> screen, float at, ClientAudit.Action action) {
         this.steps.add(new ClientAudit.Step(name, screen, at, false, action));
      }

      public void waitFor(String name, Class<?> screen, float at, float maxSeconds, Predicate<Minecraft> condition) {
         this.steps.add(new ClientAudit.Step(name, screen, at, false, (mc, script) -> {}, condition, maxSeconds));
      }

      public void waitForTicks(String name, Class<?> screen, float at, int maxTicks, float wallSeconds, Predicate<Minecraft> condition) {
         long[] start = new long[]{Long.MIN_VALUE};
         this.waitFor(name, screen, at, wallSeconds, mc -> {
            long now = mc.level == null ? start[0] : mc.level.getGameTime();
            if (start[0] == Long.MIN_VALUE) {
               start[0] = now;
            }

            if (condition.test(mc)) {
               return true;
            } else if (now - start[0] < maxTicks) {
               return false;
            } else {
               this.fail(name + " not reached within " + maxTicks + " game ticks");
               return true;
            }
         });
      }

      public void done(Class<?> screen, float at) {
         this.steps.add(new ClientAudit.Step("done", screen, at, false, (mc, script) -> this.finish(mc, null)));
      }

      public void fail(String message) {
         this.failures.add(message);
         this.log("FAIL " + message);
      }

      public void log(String line) {
         this.log.add(line);
      }

      public Path output() {
         return this.output;
      }

      public static void runCommand(Minecraft mc, String command) {
         IntegratedServer server = mc.getSingleplayerServer();
         if (server == null) {
            throw new IllegalStateException("No integrated server for command: " + command);
         } else {
            server.execute(() -> server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), command));
         }
      }

      public static void press(Minecraft mc, int key) {
         Screen screen = mc.gui.screen();
         if (screen == null) {
            throw new IllegalStateException("press: no screen open (use tapKey for keys into the world)");
         } else {
            KeyEvent event = new KeyEvent(key, 0, 0);
            if (!((Pre)NeoForge.EVENT_BUS.post(new Pre(screen, event))).isCanceled()) {
               screen.keyPressed(event);
            }

            Screen now = mc.gui.screen();
            if (now != null) {
               now.keyReleased(event);
            }
         }
      }

      public static void tapKey(Minecraft mc, int key) throws ReflectiveOperationException {
         keyEvent(mc, key, true);
         keyEvent(mc, key, false);
      }

      public static void tapKey(Minecraft mc, KeyMapping mapping) throws ReflectiveOperationException {
         tapKey(mc, mapping.getKey().getValue());
      }

      public static void keyEvent(Minecraft mc, int key, boolean down) throws ReflectiveOperationException {
         Method keyPress = KeyboardHandler.class.getDeclaredMethod("keyPress", long.class, int.class, KeyEvent.class);
         keyPress.setAccessible(true);
         keyPress.invoke(mc.keyboardHandler, mc.getWindow().handle(), down ? 1 : 0, new KeyEvent(key, 0, 0));
      }

      private ClientAudit.Step captureStep(String name, Class<?> screen, float at, boolean optional) {
         return new ClientAudit.Step(name, screen, at, optional, (mc, script) -> this.captureFrame(mc, name));
      }

      public void captureFrame(Minecraft mc, String name) {
         this.pendingCaptures++;
         Screenshot.grab(this.output.toFile(), name + ".png", mc.gameRenderer.mainRenderTarget(), 1, message -> mc.execute(() -> {
            this.screenshots.put(name, this.output.resolve("screenshots").resolve(name + ".png").toString());
            this.pendingCaptures--;
         }));
      }

      private void start() throws Exception {
         Files.createDirectories(this.output.resolve("screenshots"));
         this.scenario = (ClientQaScenario)(this.scenarioName.startsWith("cast_m1_")
            ? new CastM1Scenario(this.scenarioName.substring("cast_m1_".length()))
            : (
               "relic_cinder_kiln_run".equals(this.scenarioName)
                  ? new RelicCinderKilnRunScenario()
                  : ("relic_hollow_belfry_run".equals(this.scenarioName) ? new RelicHollowBelfryRunScenario() : ClientQaScenarios.create(this.scenarioName))
            ));
         this.timeoutSeconds = this.scenario.timeoutSeconds();
         this.scenario.build(this);
         this.keepMonthCards = this.steps.stream().anyMatch(step -> step.screen() == QuestMonthScreen.class);
         this.log("scenario " + this.scenarioName + ": " + this.steps.size() + " steps");
         if (!this.scenario.needsWorld()) {
            this.worldReady = true;
            this.stepsStarted = this.advancedAt = System.nanoTime();
         }

         this.progress();
      }

      private void tick(Minecraft mc) throws Exception {
         if (!this.finished) {
            if (this.scenario == null) {
               this.start();
            }

            long now = System.nanoTime();
            if (!this.worldReady) {
               this.enterWorld(mc, now);
            } else if (now - this.stepsStarted > this.timeoutSeconds * 1000000000L) {
               this.progress();
               throw new IllegalStateException("Scenario timed out after " + this.timeoutSeconds + " s waiting for " + this.describe(this.index));
            } else {
               if (this.index < this.steps.size()) {
                  float limit = Math.max(60.0F, this.steps.get(this.index).at() + this.steps.get(this.index).hold() + 30.0F);
                  if (now - this.advancedAt > (long)(limit * 1.0E9F)) {
                     this.progress();
                     throw new IllegalStateException("No progress for " + Math.round(limit) + " s waiting for " + this.describe(this.index));
                  }
               }

               if (this.pendingCaptures <= 0) {
                  if (this.index >= this.steps.size()) {
                     this.finish(mc, null);
                  } else {
                     Screen screen = mc.gui.screen();
                     if (screen != this.seen) {
                        this.seen = screen;
                        this.seenAt = now;
                        this.log("screen " + (screen == null ? "none" : screen.getClass().getSimpleName()));
                        this.progress();
                     }

                     ClientAudit.Step step = this.steps.get(this.index);
                     if (screen instanceof QuestMonthScreen month && !this.keepMonthCards && step.screen() == ClientAudit.InGame.class) {
                        this.log("put away incidental month card before " + step.name());
                        month.onClose();
                     } else if (screen instanceof DeathScreen
                        && step.screen() == ClientAudit.InGame.class
                        && mc.player != null
                        && !mc.player.isAlive()
                        && now - this.seenAt > 1000000000L) {
                        this.log("respawned from a death screen before " + step.name());
                        mc.player.respawn();
                        this.seenAt = now;
                     } else {
                        Class<?> ahead = this.nextRequiredScreen();
                        if (step.optional() && current(mc, screen, step.screen()) != step.screen() && ahead != null && current(mc, screen, ahead) == ahead) {
                           this.log("skipped " + step.name());
                           this.index++;
                           this.advancedAt = now;
                        } else if (current(mc, screen, step.screen()) == step.screen()) {
                           float t = (float)(now - this.seenAt) / 1.0E9F;
                           if (!(t < step.at())) {
                              if (step.until() != null) {
                                 boolean reached;
                                 try {
                                    reached = step.until().test(mc);
                                 } catch (RuntimeException var10) {
                                    this.fail(step.name() + " threw " + var10);
                                    reached = true;
                                 }

                                 if (!reached && t < step.at() + step.hold()) {
                                    return;
                                 }

                                 if (!reached) {
                                    this.fail(step.name() + " not reached within " + Math.round(step.hold()) + " s");
                                 }

                                 this.seenAt = now;
                              }

                              this.log(String.format(Locale.ROOT, "%.2fs %s", t, step.name()));
                              this.index++;
                              this.advancedAt = now;
                              step.action().run(mc, this);
                              this.progress();
                           }
                        }
                     }
                  }
               }
            }
         }
      }

      private void enterWorld(Minecraft mc, long now) {
         if (mc.level != null && mc.player != null) {
            this.worldReady = true;
            this.stepsStarted = this.advancedAt = now;
            this.log(String.format(Locale.ROOT, "in world %s after %.1f s", ClientAudit.WORLD, (float)(now - this.launched) / 1.0E9F));
            this.progress();
         } else if (now - this.launched > 240000000000L) {
            Screen open = mc.gui.screen();
            throw new IllegalStateException(
               "The QA world "
                  + ClientAudit.WORLD
                  + " did not load within 240 s (screen "
                  + (open == null ? "none" : open.getClass().getName() + " \"" + open.getTitle().getString() + "\"")
                  + ")"
            );
         } else {
            Screen screen = mc.gui.screen();
            if (screen instanceof BackupConfirmScreen backup && !this.worldRequested) {
               this.worldRequested = true;
               this.log("joining past the experimental-settings warning without a backup: " + backup.getTitle().getString());

               try {
                  Field proceed = BackupConfirmScreen.class.getDeclaredField("onProceed");
                  proceed.setAccessible(true);
                  ((Listener)proceed.get(backup)).proceed(false, false);
               } catch (ReflectiveOperationException var7) {
                  throw new IllegalStateException("could not answer the backup screen", var7);
               }
            } else if (ClientAudit.CREATE_WORLD
               && !this.worldRequested
               && mc.gui.overlay() == null
               && screen != null
               && !(screen instanceof LoadingErrorScreen)) {
               if (this.titleSeenAt < 0L) {
                  this.titleSeenAt = now;
               } else if (now - this.titleSeenAt >= 2000000000L) {
                  this.worldRequested = true;
                  this.log("creating QA world " + ClientAudit.WORLD + (ClientAudit.FRESH_SURVIVAL ? " (fresh survival, non-op)" : ""));
                  LevelSettings settings = ClientAudit.FRESH_SURVIVAL
                     ? new LevelSettings(ClientAudit.WORLD, GameType.SURVIVAL, DifficultySettings.DEFAULT, false, WorldDataConfiguration.DEFAULT)
                     : new LevelSettings("Block Clover QA (flat)", GameType.CREATIVE, DifficultySettings.DEFAULT, true, WorldDataConfiguration.DEFAULT);
                  mc.createWorldOpenFlows()
                     .createFreshLevel(
                        ClientAudit.WORLD,
                        settings,
                        WorldOptions.defaultWithRandomSeed(),
                        registries -> ((WorldPreset)registries.lookupOrThrow(Registries.WORLD_PRESET).getOrThrow(WorldPresets.FLAT).value())
                           .createWorldDimensions(),
                        screen
                     );
               }
            }
         }
      }

      private static Class<?> current(Minecraft mc, Screen screen, Class<?> wanted) {
         if (wanted == ClientAudit.AnyScreen.class) {
            return ClientAudit.AnyScreen.class;
         } else if (wanted == ClientAudit.InLevel.class && mc.level != null && mc.player != null && mc.player.isAlive()) {
            return ClientAudit.InLevel.class;
         } else if (screen == null) {
            return mc.level != null ? ClientAudit.InGame.class : null;
         } else {
            return screen.getClass();
         }
      }

      private Class<?> nextRequiredScreen() {
         for (int later = this.index + 1; later < this.steps.size(); later++) {
            if (!this.steps.get(later).optional()) {
               return this.steps.get(later).screen();
            }
         }

         return null;
      }

      private String describe(int at) {
         return at >= this.steps.size()
            ? "the end of the scenario"
            : "step " + this.steps.get(at).name() + " on " + this.steps.get(at).screen().getSimpleName();
      }

      private void progress() {
         Map<String, Object> report = new LinkedHashMap<>();
         report.put("scenario", this.scenarioName);
         report.put("steps_completed", this.index);
         report.put("steps_total", this.steps.size());
         report.put("next", this.describe(this.index));
         report.put("failures", new ArrayList<>(this.failures));
         report.put("log", new ArrayList<>(this.log));
         this.write("client-audit.progress.json", report);
      }

      private void finish(Minecraft mc, Throwable failure) {
         if (!this.finished) {
            this.finished = true;
            if (this.scenario != null) {
               try {
                  this.scenario.cleanup(mc);
               } catch (Throwable var5) {
                  BlockClover.LOGGER.error("Client QA cleanup failed for {}", this.scenarioName, var5);
               }
            }

            boolean passed = failure == null && this.failures.isEmpty();
            Map<String, Object> report = new LinkedHashMap<>();
            report.put("status", passed ? "passed" : "failed");
            report.put("scenario", this.scenarioName);
            if (this.scenario != null) {
               report.put("description", this.scenario.description());
            }

            report.put("steps_completed", this.index);
            report.put("steps_total", this.steps.size());
            report.put("seconds", Math.round((System.nanoTime() - this.launched) / 1.0E9));
            report.put("failures", new ArrayList<>(this.failures));
            if (failure != null) {
               report.put("failure", failure.toString());
               BlockClover.LOGGER.error("Client QA failed", failure);
            }

            report.put("screenshots", this.screenshots);
            report.put("log", new ArrayList<>(this.log));
            this.write("client-audit.json", report);
            BlockClover.LOGGER.info("Client QA {}: {}", this.scenarioName, passed ? "passed" : "failed");
            mc.stop();
         }
      }

      private void write(String file, Map<String, Object> report) {
         try {
            Files.createDirectories(this.output);
            Files.writeString(this.output.resolve(file), new GsonBuilder().setPrettyPrinting().create().toJson(report));
         } catch (Exception var4) {
            BlockClover.LOGGER.error("Client QA could not write {}", file, var4);
         }
      }
   }

   private record Step(String name, Class<?> screen, float at, boolean optional, ClientAudit.Action action, Predicate<Minecraft> until, float hold) {
      Step(String name, Class<?> screen, float at, boolean optional, ClientAudit.Action action) {
         this(name, screen, at, optional, action, null, 0.0F);
      }
   }
}
