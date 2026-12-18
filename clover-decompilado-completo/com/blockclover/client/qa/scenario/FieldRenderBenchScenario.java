package com.blockclover.client.qa.scenario;

import com.blockclover.bench.FrameTimeRules;
import com.blockclover.client.bench.FrameSampler;
import com.blockclover.client.block.HageFieldModels;
import com.blockclover.client.farming.FieldArtwork;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestMonthScreen;
import com.blockclover.network.BenchStartPayload;
import com.blockclover.registry.CloverFieldCropBlock;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;
import jdk.jfr.Recording;
import net.minecraft.client.CameraType;
import net.minecraft.client.InactivityFpsLimit;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderFrameEvent.Pre;
import net.neoforged.neoforge.common.NeoForge;
import org.lwjgl.glfw.GLFW;

public final class FieldRenderBenchScenario implements ClientQaScenario {
   private static final List<FieldRenderBenchScenario.View> VIEWS = List.of(
      new FieldRenderBenchScenario.View("close", -46.5, 73.0, 155.5, -90.0F, 20.0F, false),
      new FieldRenderBenchScenario.View("across", -100.5, 82.0, 155.5, -90.0F, 16.0F, false),
      new FieldRenderBenchScenario.View("walk", -86.5, 73.0, 155.5, -90.0F, 12.0F, true)
   );
   private static final String[] LOOKS = new String[]{"normal", "far", "none", "noart"};
   private static final float SETTLE = 4.0F;
   private static final float SAMPLE = 6.0F;
   private static final double WALK_SPEED = 0.28;
   private static final long[] FRAMES = new long[30000];
   private static int frameCount;
   private static long lastFrame;
   private static boolean recording;
   private static FieldRenderBenchScenario.View walking;
   private static double walkX;
   private static long meshedAtStart;
   private static long dirtiedAtStart;
   private static long artSum;
   private static FrameSampler.Sample sample;
   private static final List<String> LINES = new ArrayList<>();
   private static Recording flightRecording;

   @Override
   public String description() {
      return "Hage field render cost: close, across and walking views under shipped, far-only, no-crop and no-prop looks";
   }

   @Override
   public long timeoutSeconds() {
      return 600L;
   }

   @Override
   public void build(ClientAudit.Script script) {
      Class<?> game = ClientAudit.InGame.class;
      NeoForge.EVENT_BUS.addListener(FieldRenderBenchScenario::onFrame);
      NeoForge.EVENT_BUS.addListener(FieldRenderBenchScenario::onTick);
      int[] clear = new int[]{0};
      script.waitFor("screens_closed", ClientAudit.AnyScreen.class, 0.5F, 15.0F, mc -> {
         if (mc.gui.screen() instanceof QuestMonthScreen month) {
            month.onClose();
         }

         clear[0] = mc.gui.screen() == null ? clear[0] + 1 : 0;
         return clear[0] >= 40;
      });
      script.action("setup", game, 1.0F, (mc, s) -> {
         Options options = mc.options;
         options.enableVsync().set(false);
         options.framerateLimit().set(260);
         options.inactivityFpsLimit().set(InactivityFpsLimit.MINIMIZED);
         options.renderDistance().set(16);
         options.broadcastOptions();
         options.setCameraType(CameraType.FIRST_PERSON);
         if (!mc.gui.hud.isHidden()) {
            mc.gui.hud.toggle();
         }

         GLFW.glfwSetWindowSize(mc.getWindow().handle(), 1920, 1080);
         FieldRenderBenchScenario.View vx = VIEWS.getFirst();
         HageQa.teleport(mc, vx.x, vx.y, vx.z, vx.yaw, vx.pitch, GameType.SPECTATOR);
      });
      float t = 1.0F;
      float var10;
      script.command("noon", game, var10 = t + 0.5F, "time set noon");
      script.command("still", game, t = var10 + 0.2F, "gamerule advance_time false");
      float var12;
      script.command("clear_weather", game, var12 = t + 0.2F, "weather clear");
      script.action("census", game, t = var12 + 12.0F, (mc, s) -> {
         String line = census(mc) + String.format(Locale.ROOT, "; framebuffer %dx%d", mc.getWindow().getWidth(), mc.getWindow().getHeight());
         s.log(line);
         LINES.add(line);
      });

      for (int vi = 0; vi < VIEWS.size(); vi++) {
         FieldRenderBenchScenario.View v = VIEWS.get(vi);

         for (int li = 0; li < LOOKS.length; li++) {
            String look = LOOKS[(li + vi + 1) % LOOKS.length];
            String id = v.name + "_" + look;
            float var14;
            script.action("go_" + id, game, var14 = t + 0.2F, (mc, s) -> {
               FieldArtwork.qaHidden = look.equals("noart");

               HageFieldModels.qaMode(switch (look) {
                  case "far" -> HageFieldModels.QaMode.FAR;
                  case "none" -> HageFieldModels.QaMode.NONE;
                  default -> HageFieldModels.QaMode.NORMAL;
               });
               HageQa.teleport(mc, v.x, v.y, v.z, v.yaw, v.pitch, GameType.SPECTATOR);
            });
            float var15;
            script.action("sample_" + id, game, var15 = var14 + 4.0F, (mc, s) -> {
               begin(v);
               profile(id);
            });
            script.action("end_" + id, game, t = var15 + 6.5F, (mc, s) -> {
               String line = "bench " + id + ": " + end();
               keepProfile();
               s.log(line);
               LINES.add(line);
            });
            if (!v.walk && (look.equals("normal") || look.equals("none"))) {
               script.capture("field_" + id, game, t += 0.3F);
            }
         }
      }

      float var16;
      script.action("restore", game, var16 = t + 0.5F, (mc, s) -> {
         HageFieldModels.qaMode(HageFieldModels.QaMode.NORMAL);
         FieldArtwork.qaHidden = false;
         if (mc.gui.hud.isHidden()) {
            mc.gui.hud.toggle();
         }

         keep(s);
      });
      script.command("time_back", game, t = var16 + 0.2F, "gamerule advance_time true");
      script.done(game, t + 1.0F);
   }

   private static void keep(ClientAudit.Script s) throws IOException {
      String out = System.getenv("CLOVER_FIELD_BENCH_OUT");
      if (out != null && !out.isBlank()) {
         Path dir = Path.of(out);
         Files.createDirectories(dir);
         Files.write(dir.resolve("bench.txt"), LINES);
         Path shots = Path.of(System.getProperty("blockclover.clientAuditOutput", "client-qa-audit"), "screenshots");

         try (Stream<Path> files = Files.list(shots)) {
            for (Path f : files.filter(fx -> fx.getFileName().toString().startsWith("field_")).toList()) {
               Files.copy(f, dir.resolve(f.getFileName()), StandardCopyOption.REPLACE_EXISTING);
            }
         }

         s.log("kept the bench in " + dir);
      }
   }

   private static void profile(String id) throws IOException {
      String out = System.getenv("CLOVER_FIELD_BENCH_OUT");
      if (out != null && "true".equalsIgnoreCase(System.getenv("CLOVER_BENCH_JFR"))) {
         Files.createDirectories(Path.of(out));
         flightRecording = new Recording();
         flightRecording.enable("jdk.ExecutionSample").withPeriod(Duration.ofMillis(1L));
         flightRecording.enable("jdk.NativeMethodSample").withPeriod(Duration.ofMillis(1L));
         flightRecording.setDestination(Path.of(out, id + ".jfr"));
         flightRecording.start();
      }
   }

   private static void keepProfile() {
      if (flightRecording != null) {
         flightRecording.stop();
         flightRecording.close();
      }

      flightRecording = null;
   }

   private static String census(Minecraft mc) throws Exception {
      return HageQa.onServer(
         mc,
         player -> {
            ServerLevel level = HageQa.hage(player);
            FieldRenderBenchScenario.View close = VIEWS.getFirst();
            int near = 0;
            int mid = 0;
            int all = 0;
            int missing = 0;
            int[] ages = new int[8];
            MutableBlockPos pos = new MutableBlockPos();

            for (int cx = -18; cx <= 5; cx++) {
               for (int cz = -10; cz <= 12; cz++) {
                  if (!level.hasChunk(cx, cz)) {
                     missing++;
                  } else {
                     for (int x = cx << 4; x < (cx << 4) + 16; x++) {
                        for (int z = cz << 4; z < (cz << 4) + 16; z++) {
                           for (int y = 64; y < 86; y++) {
                              BlockState state = level.getBlockState(pos.set(x, y, z));
                              if (state.getBlock() instanceof CloverFieldCropBlock) {
                                 all++;
                                 ages[state.getValue(CloverFieldCropBlock.AGE)]++;
                                 double d = Math.hypot(x + 0.5 - close.x, z + 0.5 - close.z);
                                 if (d <= 10.0) {
                                    near++;
                                 }

                                 if (d <= 48.0) {
                                    mid++;
                                 }
                              }
                           }
                        }
                     }
                  }
               }
            }

            return String.format(
               Locale.ROOT,
               "crop census: %d crop blocks in the valley box (%d within 10, %d within 48 of the close view), ages %s, %d chunks not loaded",
               all,
               near,
               mid,
               Arrays.toString(ages),
               missing
            );
         }
      );
   }

   private static void begin(FieldRenderBenchScenario.View v) {
      frameCount = 0;
      lastFrame = 0L;
      artSum = 0L;
      meshedAtStart = HageFieldModels.qaMeshedCrops();
      dirtiedAtStart = HageFieldModels.qaDirtiedSections();
      walking = v.walk ? v : null;
      walkX = v.x;
      sample = null;
      FrameSampler.start(new BenchStartPayload(0, 0, 0, 6, false), new FrameSampler.Hooks() {
         @Override
         public void sampleStarted() {
         }

         @Override
         public void done(FrameSampler.Sample done) {
            FieldRenderBenchScenario.sample = done;
         }
      });
      recording = true;
   }

   private static String end() {
      recording = false;
      walking = null;
      if (frameCount == 0) {
         return "no frames";
      } else {
         FrameTimeRules.Summary sum = FrameTimeRules.summarize(FRAMES, frameCount);
         int over33 = 0;
         int over50 = 0;

         for (int i = 0; i < frameCount; i++) {
            if (FRAMES[i] > 33000000L) {
               over33++;
            }

            if (FRAMES[i] > 50000000L) {
               over50++;
            }
         }

         String gpu = sample == null
            ? "gpu n/a"
            : String.format(
               Locale.ROOT,
               "gpu median %.2f ms p99 %.2f ms (%d), draws %.0f",
               sample.gpu().medianMs(),
               sample.gpu().p99Ms(),
               sample.gpu().frames(),
               sample.drawCallsAvg()
            );
         return String.format(
            Locale.ROOT,
            "frames %d, avg %.1f fps, median %.2f ms, p99 %.2f ms, max %.1f ms, >33 ms %d, >50 ms %d, %s, props %.1f, crops meshed %d, crop sections re-meshed %d",
            frameCount,
            sum.avgFps(),
            sum.medianMs(),
            sum.p99Ms(),
            sum.maxMs(),
            over33,
            over50,
            gpu,
            (double)artSum / frameCount,
            HageFieldModels.qaMeshedCrops() - meshedAtStart,
            HageFieldModels.qaDirtiedSections() - dirtiedAtStart
         );
      }
   }

   private static void onFrame(Pre event) {
      if (recording) {
         long now = System.nanoTime();
         if (lastFrame != 0L && frameCount < FRAMES.length) {
            FRAMES[frameCount++] = now - lastFrame;
            artSum = artSum + FieldArtwork.draws();
         }

         lastFrame = now;
      }
   }

   private static void onTick(net.neoforged.neoforge.client.event.ClientTickEvent.Pre event) {
      Minecraft mc = Minecraft.getInstance();
      if (recording) {
         mc.getFramerateLimitTracker().onInputReceived();
      }

      FieldRenderBenchScenario.View v = walking;
      if (v != null && mc.player != null && mc.player.isSpectator()) {
         walkX += 0.28;
         mc.player.setPos(walkX, v.y, v.z);
         mc.player.setDeltaMovement(Vec3.ZERO);
      }
   }

   private record View(String name, double x, double y, double z, float yaw, float pitch, boolean walk) {
   }
}
