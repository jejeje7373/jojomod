package com.blockclover.client.qa.scenario;

import com.blockclover.bench.FrameTimeRules;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.render.OcclusionRefresh;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.client.CameraType;
import net.minecraft.client.InactivityFpsLimit;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderFrameEvent.Pre;
import net.neoforged.neoforge.common.NeoForge;

public final class OcclusionBenchScenario implements ClientQaScenario {
   private static final List<OcclusionBenchScenario.Case> CASES = List.of(
      new OcclusionBenchScenario.Case("stand_rd16", 16, false),
      new OcclusionBenchScenario.Case("stand_rd32", 32, false),
      new OcclusionBenchScenario.Case("fly_rd16", 16, true)
   );
   private static final int REPS = 3;
   private static final float WINDOW_SECONDS = 30.0F;
   private static final double FLIGHT_SPEED = 2.0;
   private static final double FLIGHT_START_X = -650.0;
   private static final double FLIGHT_Y = 160.0;
   private static final long HITCH_NANOS = 50000000L;
   private static final int CAPACITY = 150000;
   private static boolean recording;
   private static boolean flying;
   private static final long[] FRAMES = new long[150000];
   private static int frameCount;
   private static long lastFrame;
   private static Object lastOctree;
   private static int graphRebuilds;
   private static long refreshAtStart;
   private static long startedAt;
   private final Map<String, List<double[]>> results = new LinkedHashMap<>();
   private ResourceKey<Level> savedLevel = Level.OVERWORLD;
   private Vec3 savedPos = Vec3.ZERO;
   private GameType savedMode = GameType.CREATIVE;
   private int savedRd = 12;

   @Override
   public String description() {
      return "OcclusionRefresh on vs off: frame times standing (rd 16, 32) and flying (rd 16) through Hage loaded afresh";
   }

   @Override
   public long timeoutSeconds() {
      return 1800L;
   }

   @Override
   public void build(ClientAudit.Script script) {
      Class<?> game = ClientAudit.InGame.class;
      NeoForge.EVENT_BUS.addListener(OcclusionBenchScenario::onFrame);
      NeoForge.EVENT_BUS.addListener(OcclusionBenchScenario::onTick);
      script.action("setup", game, 1.0F, (mc, s) -> {
         this.savedRd = (Integer)mc.options.renderDistance().get();
         HageQa.onServer(mc, player -> {
            this.savedLevel = player.level().dimension();
            this.savedPos = player.position();
            this.savedMode = player.gameMode();
            return null;
         });
         Options options = mc.options;
         options.enableVsync().set(false);
         options.framerateLimit().set(260);
         options.inactivityFpsLimit().set(InactivityFpsLimit.MINIMIZED);
         options.setCameraType(CameraType.FIRST_PERSON);
         if (!mc.gui.hud.isHidden()) {
            mc.gui.hud.toggle();
         }
      });
      script.command("noon", game, 1.1F, "time set noon");
      script.command("clear_weather", game, 1.2F, "weather clear");

      for (OcclusionBenchScenario.Case c : CASES) {
         this.window(script, c, true, "warmup");
      }

      for (int rep = 1; rep <= 3; rep++) {
         for (OcclusionBenchScenario.Case c : CASES) {
            boolean first = rep % 2 == 0;
            this.window(script, c, first, "rep" + rep);
            this.window(script, c, !first, "rep" + rep);
         }
      }

      script.action("summary", game, 0.5F, (mc, s) -> this.results.forEach((key, list) -> s.log(summary(key, (List<double[]>)list))));
      script.action("restore", game, 0.6F, (mc, s) -> {
         OcclusionRefresh.setEnabled(true);
         HageQa.onServer(mc, player -> {
            ServerLevel back = player.level().getServer().getLevel(this.savedLevel);
            player.setGameMode(this.savedMode);
            return player.teleportTo(back, this.savedPos.x, this.savedPos.y, this.savedPos.z, Set.of(), 0.0F, 0.0F, true);
         });
         mc.options.renderDistance().set(this.savedRd);
         mc.options.broadcastOptions();
         if (mc.gui.hud.isHidden()) {
            mc.gui.hud.toggle();
         }
      });
      script.done(game, 2.0F);
   }

   private void window(ClientAudit.Script script, OcclusionBenchScenario.Case c, boolean refresh, String tag) {
      Class<?> game = ClientAudit.InGame.class;
      String id = c.name() + "_" + (refresh ? "on" : "off") + "_" + tag;
      script.action("away_" + id, game, 0.2F, (mc, s) -> s.log("away " + id + ": " + HageQa.onServer(mc, player -> {
         ServerLevel overworld = player.level().getServer().getLevel(Level.OVERWORLD);
         boolean ok = player.teleportTo(overworld, this.savedPos.x, this.savedPos.y, this.savedPos.z, Set.of(), 0.0F, 0.0F, true);
         return "teleport " + ok + ", server in " + player.level().dimension().identifier() + " at " + player.blockPosition();
      })));
      script.waitFor("left_" + id, game, 0.3F, 60.0F, inOverworldFor(40));
      script.action("go_" + id, game, 0.1F, (mc, s) -> {
         mc.options.renderDistance().set(c.rd());
         mc.options.broadcastOptions();
         OcclusionRefresh.setEnabled(refresh);
         if (c.fly()) {
            HageQa.teleport(mc, -650.0, 160.0, 0.5, -90.0F, 15.0F, GameType.SPECTATOR);
         } else {
            HageQa.teleport(mc, 42.0, 75.0, 205.0, -166.29F, 0.68F, GameType.SPECTATOR);
         }

         flying = c.fly();
         begin();
      });
      script.action(
         "end_" + id,
         game,
         30.1F,
         (mc, s) -> {
            recording = false;
            flying = false;
            double[] row = stats();
            String where = !c.fly()
               ? ""
               : String.format(Locale.ROOT, " (flew to x %.0f, server x %.0f)", mc.player.getX(), HageQa.onServer(mc, player -> player.getX()));
            s.log(String.format(Locale.ROOT, "bench %s: %s%s", id, row(row), where));
            if (!tag.equals("warmup")) {
               this.results.computeIfAbsent(c.name() + "_" + (refresh ? "on" : "off"), k -> new ArrayList<>()).add(row);
            }
         }
      );
   }

   private static Predicate<Minecraft> inOverworldFor(int ticks) {
      int[] streak = new int[]{0};
      return mc -> {
         streak[0] = mc.level != null && mc.level.dimension() == Level.OVERWORLD ? streak[0] + 1 : 0;
         return streak[0] >= ticks;
      };
   }

   private static void begin() {
      frameCount = 0;
      graphRebuilds = 0;
      lastFrame = 0L;
      lastOctree = null;
      refreshAtStart = OcclusionRefresh.requested();
      startedAt = System.nanoTime();
      recording = true;
   }

   private static void onFrame(Pre event) {
      if (recording) {
         long now = System.nanoTime();
         if (lastFrame != 0L && frameCount < 150000) {
            FRAMES[frameCount++] = now - lastFrame;
         }

         lastFrame = now;
         Minecraft mc = Minecraft.getInstance();
         if (mc.level != null && mc.levelRenderer.viewArea() != null) {
            Object octree = mc.levelRenderer.sectionOcclusionGraph().getOctree();
            if (lastOctree != null && octree != lastOctree) {
               graphRebuilds++;
            }

            lastOctree = octree;
         }
      }
   }

   private static void onTick(net.neoforged.neoforge.client.event.ClientTickEvent.Pre event) {
      Minecraft mc = Minecraft.getInstance();
      if (recording) {
         mc.getFramerateLimitTracker().onInputReceived();
      }

      if (flying && mc.player != null && mc.player.isSpectator()) {
         mc.player.setPos(mc.player.getX() + 2.0, 160.0, 0.5);
         mc.player.setDeltaMovement(Vec3.ZERO);
      }
   }

   private static double[] stats() {
      double seconds = (System.nanoTime() - startedAt) / 1.0E9;
      if (frameCount == 0) {
         return new double[10];
      } else {
         FrameTimeRules.Summary sum = FrameTimeRules.summarize(FRAMES, frameCount);
         long[] sorted = Arrays.copyOf(FRAMES, frameCount);
         Arrays.sort(sorted);
         int hitches = 0;

         for (int i = 0; i < frameCount; i++) {
            if (FRAMES[i] > 50000000L) {
               hitches++;
            }
         }

         return new double[]{
            frameCount,
            sum.avgFps(),
            sum.medianMs(),
            FrameTimeRules.percentile(sorted, frameCount, 95.0) / 1000000.0,
            sum.p99Ms(),
            sum.maxMs(),
            sum.low1Fps(),
            hitches,
            graphRebuilds / seconds,
            (OcclusionRefresh.requested() - refreshAtStart) / seconds
         };
      }
   }

   private static String row(double[] r) {
      return String.format(
         Locale.ROOT,
         "frames %.0f, avg %.1f fps, median %.2f ms, p95 %.2f ms, p99 %.2f ms, max %.1f ms, 1%% low %.1f fps, >50 ms %.0f, full rebuilds %.2f/s (refresh asked %.2f/s)",
         r[0],
         r[1],
         r[2],
         r[3],
         r[4],
         r[5],
         r[6],
         r[7],
         r[8],
         r[9]
      );
   }

   private static String summary(String key, List<double[]> rows) {
      double[] med = new double[10];

      for (int k = 0; k < med.length; k++) {
         double[] col = new double[rows.size()];

         for (int i = 0; i < col.length; i++) {
            col[i] = rows.get(i)[k];
         }

         Arrays.sort(col);
         med[k] = col.length % 2 == 1 ? col[col.length / 2] : (col[col.length / 2 - 1] + col[col.length / 2]) / 2.0;
      }

      return "bench median of " + rows.size() + " " + key + ": " + row(med);
   }

   private record Case(String name, int rd, boolean fly) {
   }
}
