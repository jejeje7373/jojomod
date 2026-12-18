package com.blockclover.client.qa.scenario;

import com.blockclover.client.magic.unlock.UnlockMoment;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestMonthScreen;
import com.blockclover.client.quest.QuestUiQa;
import com.blockclover.npc.CloverPerson;
import com.blockclover.quest.QuestView;
import com.blockclover.quest.QuestWaypointPayload;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderFrameEvent.Post;
import net.neoforged.neoforge.common.NeoForge;
import org.lwjgl.glfw.GLFW;

public final class IndicatorSmoothingScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final int W = 1920;
   private static final int H = 1080;
   private static final int GUI = 2;
   private static final int FPS = 60;
   private static final double MAX_P95 = 1.5;
   private static final double SHARE_PX = 2.0;
   private static final double MAX_SHARE_AT_LIMIT = 0.03;
   private static final long SETTLE_NS = 300000000L;
   private final List<String> rows = new ArrayList<>();
   private final List<long[]> samples = new ArrayList<>();
   private String segment;
   private int lily = -1;
   private int width;
   private int height;
   private int scale;
   private int limit;
   private boolean vsync;
   private GameType mode;
   private ResourceKey<Level> level;
   private Vec3 home;
   private Vec3 start;
   private float yaw;
   private float pitch;

   @Override
   public String description() {
      return "Quest mark and quest pin move smoothly on screen while walking and sprinting toward them";
   }

   @Override
   public void build(ClientAudit.Script s) {
      NeoForge.EVENT_BUS.addListener(Post.class, e -> this.record());
      this.rows.add("segment,frame_ns,mark_x,mark_y,guide_x,guide_y,guide_cell,old_mark_x,old_mark_y,old_guide_x,old_guide_y,player_x,player_z");
      s.waitFor("alive", ClientAudit.AnyScreen.class, 0.0F, 20.0F, mc -> {
         if (mc.gui.screen() instanceof DeathScreen && mc.player != null) {
            mc.player.respawn();
         }

         if (mc.gui.screen() instanceof QuestMonthScreen month) {
            month.onClose();
         }

         return mc.gui.screen() == null && mc.player != null && mc.player.isAlive();
      });
      s.waitFor("no_unlock_moment", GAME, 0.3F, 40.0F, mc -> {
         if (!UnlockMoment.active()) {
            return true;
         } else {
            try {
               ClientAudit.Script.tapKey(mc, 257);
               return false;
            } catch (ReflectiveOperationException var2) {
               throw new IllegalStateException(var2);
            }
         }
      });
      s.command("peaceful", GAME, 0.1F, "difficulty peaceful");
      s.command("clear_mobs", GAME, 0.1F, "kill @e[type=!minecraft:player]");
      s.command("noon", GAME, 0.1F, "time set noon");
      s.command("clear_weather", GAME, 0.1F, "weather clear");
      s.action(
         "stage_on_ground",
         GAME,
         0.2F,
         (mc, audit) -> {
            this.width = mc.getWindow().getScreenWidth();
            this.height = mc.getWindow().getScreenHeight();
            this.scale = (Integer)mc.options.guiScale().get();
            this.vsync = (Boolean)mc.options.enableVsync().get();
            this.limit = (Integer)mc.options.framerateLimit().get();
            GLFW.glfwSetWindowSize(mc.getWindow().handle(), 1920, 1080);
            mc.options.guiScale().set(2);
            mc.options.enableVsync().set(false);
            mc.options.framerateLimit().set(60);
            this.start = HageQa.onServer(mc, p -> {
               this.level = p.level().dimension();
               this.home = p.position();
               this.yaw = p.getYRot();
               this.pitch = p.getXRot();
               this.mode = p.gameMode();
               ServerLevel flat = p.level().getServer().overworld();
               flat.getChunk(1, 1);
               int ground = flat.getHeight(Types.MOTION_BLOCKING_NO_LEAVES, 16, 16);
               p.setGameMode(GameType.SURVIVAL);
               p.getFoodData().setFoodLevel(20);
               p.teleportTo(flat, 16.5, ground, 16.5, Set.of(), 0.0F, 0.0F, true);
               p.setDeltaMovement(Vec3.ZERO);
               p.fallDistance = 0.0;
               return new Vec3(16.5, ground, 16.5);
            });
            ClientAudit.Script.runCommand(
               mc,
               String.format(Locale.ROOT, "execute in minecraft:overworld positioned 16.5 %d 46.5 rotated 180 0 run clover npc spawn lily", (int)this.start.y)
            );
         }
      );
      s.waitFor("viewport_and_lily", GAME, 0.3F, 15.0F, mc -> {
         for (Entity e : mc.level.entitiesForRendering()) {
            if (e instanceof CloverPerson p && p.npcId().equals("lily")) {
               this.lily = e.getId();
            }
         }

         return this.lily >= 0 && mc.getWindow().getWidth() == 1920 && mc.getWindow().getHeight() == 1080;
      });
      s.action(
         "feed_mark_and_pin",
         GAME,
         0.1F,
         (mc, audit) -> {
            QuestUiQa.hold(true);
            QuestUiQa.probe(true);
            QuestUiQa.view(QuestUiScenario.view(null));
            QuestUiQa.waypoint(
               new QuestWaypointPayload(
                  true,
                  false,
                  mc.level.dimension().identifier().toString(),
                  "blockclover.prelude.place.stove",
                  "lily",
                  this.start.x + 7.0,
                  Double.NaN,
                  this.start.z + 52.0,
                  2.0F
               )
            );
         }
      );
      this.walk(s, "walk", false, 3.6F);
      this.walk(s, "sprint", true, 2.4F);
      this.strip(s);
      s.action("restore", GAME, 0.1F, (mc, audit) -> {
         Files.write(audit.output().resolve("indicator-frames.csv"), this.rows);
         QuestUiQa.view(QuestView.EMPTY);
         QuestUiQa.waypoint(QuestWaypointPayload.NONE);
         QuestUiQa.hold(false);
         QuestUiQa.probe(false);
         GLFW.glfwSetWindowSize(mc.getWindow().handle(), this.width, this.height);
         mc.options.guiScale().set(this.scale);
         mc.options.enableVsync().set(this.vsync);
         mc.options.framerateLimit().set(this.limit);
         HageQa.onServer(mc, p -> {
            p.setGameMode(this.mode);
            return p.teleportTo(p.level().getServer().getLevel(this.level), this.home.x, this.home.y, this.home.z, Set.of(), this.yaw, this.pitch, true);
         });
      });
      s.command("remove_lily", GAME, 0.2F, "kill @e[type=!minecraft:player]");
      s.command("normal", GAME, 0.1F, "difficulty normal");
      s.done(GAME, 0.3F);
   }

   private void walk(ClientAudit.Script s, String name, boolean sprint, float seconds) {
      this.back(s, name);
      long[] began = new long[]{0L};
      s.action(name + "_go", GAME, 0.0F, (mc, audit) -> {
         this.samples.clear();
         this.segment = name;
         began[0] = System.nanoTime();
         mc.options.keyUp.setDown(true);
         mc.options.keySprint.setDown(sprint);
      });
      s.waitFor(name + "_moving", GAME, 0.0F, seconds + 3.0F, mc -> System.nanoTime() - began[0] > seconds * 1.0E9);
      s.action(name + "_stop_and_measure", GAME, 0.0F, (mc, audit) -> {
         mc.options.keyUp.setDown(false);
         mc.options.keySprint.setDown(false);
         this.segment = null;
         this.measure(audit, name, mc.player.position().distanceTo(this.start), sprint);
      });
   }

   private void strip(ClientAudit.Script s) {
      this.back(s, "strip");
      s.action("strip_go", GAME, 0.0F, (mc, audit) -> mc.options.keyUp.setDown(true));

      for (int i = 1; i <= 4; i++) {
         s.capture("strip_" + i, GAME, 0.7F);
      }

      s.action("strip_stop", GAME, 0.1F, (mc, audit) -> mc.options.keyUp.setDown(false));
   }

   private void back(ClientAudit.Script s, String name) {
      s.action(name + "_back_to_start", GAME, 0.2F, (mc, audit) -> {
         mc.options.keyUp.setDown(false);
         mc.options.keySprint.setDown(false);
         HageQa.onServer(mc, p -> {
            p.teleportTo(p.level().getServer().overworld(), this.start.x, this.start.y, this.start.z, Set.of(), 0.0F, 4.0F, true);
            p.setDeltaMovement(Vec3.ZERO);
            p.setSprinting(false);
            return null;
         });
      });
      s.waitFor(name + "_settled_both_shown", GAME, 0.6F, 10.0F, mc -> {
         LocalPlayer p = mc.player;
         p.setYRot(0.0F);
         p.yRotO = 0.0F;
         p.setXRot(4.0F);
         p.xRotO = 4.0F;
         return p.position().distanceTo(this.start) < 0.1 && QuestUiQa.drawnMark(this.lily) != null && QuestUiQa.drawnGuide() != null;
      });
   }

   private void record() {
      Minecraft mc = Minecraft.getInstance();
      if (this.segment != null && mc.player != null) {
         int[] mark = QuestUiQa.drawnMark(this.lily);
         int[] guide = QuestUiQa.drawnGuide();
         long now = System.nanoTime();
         long none = Long.MIN_VALUE;
         long[] row = new long[]{
            now,
            mark == null ? none : mark[0],
            mark == null ? 0L : mark[1],
            guide == null ? none : guide[0],
            guide == null ? 0L : guide[1],
            guide == null ? -1L : guide[2],
            mark == null ? none : mark[2],
            mark == null ? 0L : mark[3],
            guide == null ? none : guide[3],
            guide == null ? 0L : guide[4]
         };
         this.samples.add(row);
         StringBuilder line = new StringBuilder(this.segment).append(',').append(now);

         for (int i = 1; i < row.length; i++) {
            line.append(',').append(row[i] == none ? "" : String.valueOf(row[i]));
         }

         this.rows.add(line.append(String.format(Locale.ROOT, ",%.4f,%.4f", mc.player.getX(), mc.player.getZ())).toString());
      }
   }

   private void measure(ClientAudit.Script s, String name, double travelled, boolean sprint) {
      int n = this.samples.size();
      long[] gaps = new long[Math.max(1, n - 1)];

      for (int i = 1; i < n; i++) {
         gaps[i - 1] = this.samples.get(i)[0] - this.samples.get(i - 1)[0];
      }

      long[] sorted = (long[])gaps.clone();
      Arrays.sort(sorted);
      long median = sorted[sorted.length / 2];
      boolean[] hitch = new boolean[n];
      int hitches = 0;

      for (int i = 1; i < n; i++) {
         hitch[i] = gaps[i - 1] > median * 1.5;
         if (hitch[i]) {
            hitches++;
         }
      }

      double fps = median > 0L ? 1.0E9 / median : 0.0;
      HageQa.result(
         s,
         name + "_moved",
         travelled > (sprint ? 8 : 6) && n > 60,
         String.format(Locale.ROOT, "travelled=%.2f m frames=%d medianFps=%.1f hitchFrames=%d", travelled, n, fps, hitches)
      );
      this.axis(s, name + "_mark", 1, 2, -1, hitch, median, true);
      this.axis(s, name + "_pin", 3, 4, 5, hitch, median, true);
      this.axis(s, name + "_mark_before", 6, 7, -1, hitch, median, false);
      this.axis(s, name + "_pin_before", 8, 9, 5, hitch, median, false);
   }

   private void axis(ClientAudit.Script s, String label, int xi, int yi, int celli, boolean[] hitch, long median, boolean judged) {
      int counted = 0;
      int atLimit = 0;
      int stalls = 0;
      double worst = 0.0;
      double travelX = 0.0;
      double travelY = 0.0;
      List<Double> all = new ArrayList<>();
      long first = this.samples.isEmpty() ? 0L : this.samples.get(0)[0];

      for (int i = 3; i < this.samples.size(); i++) {
         long[] z = this.samples.get(i - 3);
         long[] a = this.samples.get(i - 2);
         long[] b = this.samples.get(i - 1);
         long[] c = this.samples.get(i);
         if (a[0] - first >= 300000000L
            && z[xi] != Long.MIN_VALUE
            && a[xi] != Long.MIN_VALUE
            && b[xi] != Long.MIN_VALUE
            && c[xi] != Long.MIN_VALUE
            && (celli < 0 || z[celli] == a[celli] && a[celli] == b[celli] && b[celli] == c[celli])
            && !hitch[i]
            && !hitch[i - 1]
            && !hitch[i - 2]) {
            for (int k : new int[]{xi, yi}) {
               long d0 = a[k] - z[k];
               long d1 = b[k] - a[k];
               long d2 = c[k] - b[k];
               double second = Math.abs((double)d2 * median / (c[0] - b[0]) - (double)d1 * median / (b[0] - a[0]));
               all.add(second);
               worst = Math.max(worst, second);
               if (second >= 2.0) {
                  atLimit++;
               }

               if (d1 == 0L && Math.abs(d2) >= 2L && Long.signum(d0) == Long.signum(d2)) {
                  stalls++;
               }

               if (k == xi) {
                  travelX += Math.abs(d2);
               } else {
                  travelY += Math.abs(d2);
               }
            }

            counted++;
         }
      }

      all.sort(null);
      double p95 = all.isEmpty() ? 0.0 : all.get((int)(all.size() * 0.95));
      double mean = all.stream().mapToDouble(Double::doubleValue).average().orElse(0.0);
      double share = all.isEmpty() ? 1.0 : (double)atLimit / all.size();
      boolean ok = counted > 40 && p95 <= 1.5 && share <= 0.03 && stalls == 0;
      String detail = String.format(
         Locale.ROOT,
         "frames=%d maxD2px=%.2f p95D2px=%.2f meanD2px=%.3f shareAtOrOver%.0fpx=%.3f holdThenJump=%d travelPx=(%.0f,%.0f)",
         counted,
         worst,
         p95,
         mean,
         2.0,
         share,
         stalls,
         travelX,
         travelY
      );
      if (judged) {
         HageQa.result(s, label + "_smooth", ok, detail);
      } else {
         s.log("measure " + label + " " + detail);
      }
   }
}
