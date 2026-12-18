package com.blockclover.client.qa.scenario;

import com.blockclover.appearance.CloverAppearance;
import com.blockclover.appearance.CloverAppearances;
import com.blockclover.appearance.PlayerPortraitKey;
import com.blockclover.client.appearance.ClientAppearances;
import com.blockclover.client.appearance.ClientPlayerPortraits;
import com.blockclover.client.config.CloverClientConfig;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.stats.SocialNameplates;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.client.ui.hud.TabListLayer;
import com.blockclover.client.ui.hud.TabListOverlapRules;
import com.blockclover.client.ui.hud.TabListRules;
import com.blockclover.client.ui.relic.RelicChoiceScreen;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.network.AppearanceSyncPayload;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.stats.PlayerStats;
import com.mojang.authlib.GameProfile;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import net.minecraft.client.CameraType;
import net.minecraft.client.InactivityFpsLimit;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity.RemovalReason;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.InputEvent.MouseScrollingEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.joml.Vector2i;
import org.lwjgl.glfw.GLFW;

public final class PlateCrowdScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final int FIRST_ID = 1720000;
   private static final int FIRST_MOVER = 5;
   private static final int OVERFLOW = 600;
   private final List<RemotePlayer> crowd = new ArrayList<>();
   private final List<PlayerInfo> rows = new ArrayList<>();
   private CameraType camera;
   private InactivityFpsLimit idle;
   private int fps;
   private int fov;
   private int width;
   private int height;
   private boolean vsync;
   private boolean hidden;
   private boolean held;
   private boolean flying;
   private CloverPlayerGrimoire original;
   private boolean battle;
   private ResourceKey<Level> dimension;
   private Vec3 home;
   private GameType mode;
   private float yaw;
   private float pitch;
   private int tick;
   private int frames;
   private int changeFrame;
   private int targetRows;
   private int completeFrames;
   private long changeTime;
   private long completeMillis;
   private PlateCrowdScenario.Window window;

   @Override
   public String description() {
      return "Moving nameplates, frame timings and a live Tab roster across the hundredth join";
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.waitFor("world", ClientAudit.AnyScreen.class, 0.0F, 30.0F, mc -> {
         if (mc.gui.screen() instanceof RelicChoiceScreen choice) {
            choice.onClose();
         }

         return mc.player != null && (mc.gui.screen() == null || !mc.player.isAlive());
      });
      s.action("flat", GAME, 0.3F, this::prepare);
      s.waitFor(
         "settled",
         GAME,
         0.5F,
         30.0F,
         mc -> mc.level.dimension() == Level.OVERWORLD
            && Math.abs(mc.player.getX() - 964.5) < 1.0
            && mc.player.onGround()
            && mc.level.hasChunkAt(mc.player.blockPosition().south(38))
            && mc.getWindow().getWidth() == 1920
            && mc.getWindow().getHeight() == 1080
      );
      s.command("daylight", GAME, 0.0F, "time set noon");
      s.action("crowd", GAME, 0.3F, this::populate);
      s.waitFor("warm", GAME, 4.0F, 12.0F, mc -> this.frames >= 40);

      for (String key : List.of("on_first", "off", "on_second")) {
         boolean skip = key.equals("off");
         s.action("begin_" + key, GAME, 0.0F, (mc, a) -> {
            SocialNameplates.qaMeasure(true, skip);
            this.window = new PlateCrowdScenario.Window();
         });
         s.waitFor("sample_" + key, GAME, 0.0F, 12.0F, mc -> this.window.elapsed());
         s.action("report_" + key, GAME, 0.0F, (mc, a) -> {
            this.window.report(a, key, skip);
            this.window = null;
         });
      }

      for (int i = 0; i < 4; i++) {
         s.capture("crowd_motion_" + i, GAME, 0.2F * i);
      }

      for (int total : new int[]{99, 100, 101, 121, 194, 300, 600}) {
         s.action("list_" + total, GAME, 0.0F, (mc, a) -> this.list(mc, total));
         s.waitFor("refresh_" + total, GAME, 0.0F, 4.0F, mc -> this.completeFrames > 0);
         s.action(
            "observe_" + total,
            GAME,
            0.0F,
            (mc, a) -> {
               TabListLayer.ShownState shown = TabListLayer.shownState();
               a.log("Tab first complete " + total + " frames=" + this.completeFrames + " ms=" + this.completeMillis + " " + shown);
               HageQa.result(
                  a,
                  "all_" + total,
                  this.completeFrames == 1 && fits(shown, total, 1920, 1080) && shown.page() == 0 && (total == 600 ? shown.pages() > 1 : shown.pages() == 1),
                  String.valueOf(shown)
               );
            }
         );
         if (total >= 100 && total != 101) {
            s.capture("tab_" + total, GAME, 0.65F);
         }
      }

      s.action("list_600_last", GAME, 0.0F, (mc, a) -> {
         TabListLayer.ShownState shown = TabListLayer.shownState();
         if (shown != null) {
            TabListLayer.setQaPage(shown.pages() - 1);
         }
      });
      s.waitFor("large_last_drawn", GAME, 0.2F, 4.0F, mc -> {
         TabListLayer.ShownState shown = TabListLayer.shownState();
         return fits(shown, 600, 1920, 1080) && shown.page() == shown.pages() - 1;
      });
      s.capture("tab_600_last", GAME, 1.1F);
      s.action("scores_300", GAME, 0.0F, (mc, a) -> stageScores());
      s.waitFor("scores_drawn", GAME, 0.3F, 4.0F, mc -> {
         TabListLayer.ShownState shown = TabListLayer.shownState();
         return fits(shown, 300, 1920, 1080) && shown.pages() == 1;
      });
      s.capture("tab_300_scores", GAME, 0.6F);
      s.action("restore_live", GAME, 0.0F, (mc, a) -> {
         a.log("Tab 300 scores " + TabListLayer.shownState());
         TabListLayer.clearQa();
      });
      s.action("small", GAME, 0.0F, (mc, a) -> GLFW.glfwSetWindowSize(mc.getWindow().handle(), 854, 480));
      s.waitFor("small_ready", GAME, 0.3F, 8.0F, mc -> mc.getWindow().getWidth() == 854 && mc.getWindow().getHeight() == 480);
      s.action("first_page", GAME, 0.2F, (mc, a) -> TabListLayer.setQaPage(0));
      s.capture("tab_854_600_first", GAME, 0.6F);
      s.action("battle_book", GAME, 0.0F, (mc, a) -> {
         this.battle = BattleMode.on();
         this.original = CloverPlayerGrimoire.of(mc.player);
         mc.player.setData(CloverAttachments.BOUND_GRIMOIRES, new CloverPlayerGrimoire(List.of("magna")));
         if (!this.battle) {
            ClientAudit.Script.tapKey(mc, BattleMode.KEY);
         }
      });
      s.waitFor("battle_mode_ready", GAME, 0.3F, 4.0F, mc -> BattleMode.on() && BattleMode.bookBar());
      s.action("scroll_down", GAME, 0.0F, (mc, a) -> {
         MouseScrollingEvent event = new MouseScrollingEvent(0.0, -1.0, new Vector2i(0, -1), false, false, false, 0.0, 0.0);
         NeoForge.EVENT_BUS.post(event);
         a.log("scroll canceled=" + event.isCanceled() + " battle=" + BattleMode.on() + " book=" + BattleMode.bookBar());
      });
      s.action("wheel_report", GAME, 0.2F, (mc, a) -> {
         TabListLayer.ShownState shown = TabListLayer.shownState();
         HageQa.result(a, "battle_wheel_page", fits(shown, 600, 854, 480) && shown.pages() > 1 && shown.page() == 1, String.valueOf(shown));
         a.log("Tab battle wheel page=" + (shown == null ? "none" : shown.page() + " of " + shown.pages()));
         if (!this.battle && BattleMode.on()) {
            ClientAudit.Script.tapKey(mc, BattleMode.KEY);
         }

         mc.player.setData(CloverAttachments.BOUND_GRIMOIRES, this.original);
         this.original = null;
      });
      s.action("last_page", GAME, 0.0F, (mc, a) -> {
         TabListLayer.ShownState shown = TabListLayer.shownState();
         if (shown != null) {
            TabListLayer.setQaPage(shown.pages() - 1);
         }
      });
      s.waitFor("last_drawn", GAME, 0.2F, 4.0F, mc -> {
         TabListLayer.ShownState shown = TabListLayer.shownState();
         return fits(shown, 600, 854, 480) && shown.page() == shown.pages() - 1;
      });
      s.action("last_report", GAME, 0.0F, (mc, a) -> a.log("Tab small last " + TabListLayer.shownState()));
      s.capture("tab_854_600_last", GAME, 0.5F);

      for (int totalx : new int[]{194, 300}) {
         s.action("small_list_" + totalx, GAME, 0.0F, (mc, a) -> this.list(mc, total));
         s.waitFor("small_refresh_" + totalx, GAME, 0.0F, 4.0F, mc -> this.completeFrames > 0);
         s.action(
            "small_check_" + totalx,
            GAME,
            0.0F,
            (mc, a) -> {
               TabListLayer.ShownState shown = TabListLayer.shownState();
               HageQa.result(
                  a,
                  "all_854_" + total,
                  this.completeFrames == 1 && fits(shown, total, 854, 480) && shown.page() == 0 && (total == 300 || shown.pages() == 1),
                  String.valueOf(shown)
               );
            }
         );
         s.capture("tab_854_" + totalx, GAME, 0.6F);
      }

      s.action("restore_121", GAME, 0.0F, (mc, a) -> this.list(mc, 121));
      s.waitFor("shrink_121", GAME, 0.0F, 4.0F, mc -> this.completeFrames > 0);
      s.action("shrunk_121", GAME, 0.0F, (mc, a) -> {
         TabListLayer.ShownState shown = TabListLayer.shownState();
         HageQa.result(a, "all_854_121", this.completeFrames == 1 && fits(shown, 121, 854, 480) && shown.pages() == 1, String.valueOf(shown));
      });
      s.capture("tab_854_121", GAME, 0.5F);
      s.action("labels_off", GAME, 0.0F, (mc, a) -> {
         CloverClientConfig.previewStatusLabels(false);
         this.list(mc, 101);
      });
      s.waitFor("vanilla_limit_passed", GAME, 0.1F, 4.0F, mc -> this.completeFrames > 0);
      s.action(
         "check_plain",
         GAME,
         0.0F,
         (mc, a) -> {
            TabListLayer.ShownState shown = TabListLayer.shownState();
            HageQa.result(
               a,
               "all_plain_101",
               !CloverClientConfig.statusLabels() && this.completeFrames == 1 && shown != null && shown.players() == 101 && shown.placed() == 101,
               String.valueOf(shown)
            );
         }
      );
      s.capture("tab_854_plain_101", GAME, 0.45F);
      s.done(GAME, 0.6F);
   }

   private static boolean fits(TabListLayer.ShownState shown, int total, int width, int height) {
      if (shown != null && shown.open() && shown.players() == total && shown.placed() == total) {
         TabListOverlapRules.RectPx bounds = shown.boundsPx();
         return bounds.left() >= 0
            && bounds.top() >= 0
            && bounds.right() <= width
            && bounds.bottom() <= height
            && shown.rowHeight() >= 10
            && shown.page() >= 0
            && shown.page() < shown.pages()
            && (shown.pages() == 1 ? shown.drawn() == total : shown.drawn() > 0 && shown.drawn() < total);
      } else {
         return false;
      }
   }

   private void prepare(Minecraft mc, ClientAudit.Script a) throws Exception {
      Options o = mc.options;
      this.camera = o.getCameraType();
      this.fps = (Integer)o.framerateLimit().get();
      this.fov = (Integer)o.fov().get();
      this.vsync = (Boolean)o.enableVsync().get();
      this.idle = (InactivityFpsLimit)o.inactivityFpsLimit().get();
      this.held = o.keyPlayerList.isDown();
      this.hidden = mc.gui.hud.isHidden();
      this.width = mc.getWindow().getWidth();
      this.height = mc.getWindow().getHeight();
      if (this.hidden) {
         mc.gui.hud.toggle();
      }

      CloverClientConfig.previewStatusLabels(true);
      o.keyPlayerList.setDown(false);
      o.setCameraType(CameraType.FIRST_PERSON);
      o.fov().set(70);
      o.enableVsync().set(false);
      o.framerateLimit().set(260);
      o.inactivityFpsLimit().set(InactivityFpsLimit.MINIMIZED);
      GLFW.glfwSetWindowSize(mc.getWindow().handle(), 1920, 1080);
      HageQa.onServer(mc, p -> {
         this.home = p.position();
         this.dimension = p.level().dimension();
         this.mode = p.gameMode();
         this.flying = p.getAbilities().flying;
         this.yaw = p.getYRot();
         this.pitch = p.getXRot();
         ServerLevel flat = p.level().getServer().overworld();
         int y = flat.getChunk(60, 60).getHeight(Types.MOTION_BLOCKING, 964, 964) + 1;
         p.setGameMode(GameType.CREATIVE);
         p.getAbilities().flying = false;
         p.onUpdateAbilities();
         p.setDeltaMovement(Vec3.ZERO);
         p.teleportTo(flat, 964.5, y, 964.5, Set.of(), 0.0F, 0.0F, true);
         return null;
      });
   }

   private void populate(Minecraft mc, ClientAudit.Script a) throws ReflectiveOperationException {
      a.log(
         "Camera "
            + mc.player.position()
            + " "
            + mc.level.dimension()
            + " grounded="
            + mc.player.onGround()
            + " flying="
            + mc.player.getAbilities().flying
            + " far chunks="
            + mc.level.hasChunkAt(mc.player.blockPosition().south(38))
            + " size="
            + mc.getWindow().getWidth()
            + "x"
            + mc.getWindow().getHeight()
      );
      Method sync = ClientAppearances.class.getDeclaredMethod("onSync", AppearanceSyncPayload.class, IPayloadContext.class);
      sync.setAccessible(true);
      List<String> classes = List.of("commoner", "noble", "royal", "peasant");

      for (int i = 0; i < 126; i++) {
         GameProfile profile = new GameProfile(new UUID(847L, i + 1), String.format(Locale.ROOT, "Knight_%03d", i + 1));
         RemotePlayer player = new RemotePlayer(mc.level, profile);
         int id = 1720000 + i;
         if (mc.level.getEntity(id) != null) {
            throw new IllegalStateException("Occupied actor id " + id);
         }

         player.setId(id);
         int row = i / 12;
         int col = i % 12;
         double z = i >= 122 ? -12.0 : (i >= 120 ? 75.0 : 9.0 + row * 2.8);
         double x = (col - 5.5 + (row % 3 - 1) * 0.3) * 0.166 * Math.abs(z);
         player.snapTo(mc.player.getX() + x, mc.player.getY(), mc.player.getZ() + z, 180.0F, 0.0F);
         player.setYHeadRot(180.0F);
         player.setYBodyRot(180.0F);
         player.setOnGround(true);
         mc.level.addEntity(player);
         this.crowd.add(player);
         player.setData(CloverAttachments.PLAYER_STATS, PlayerStats.UNROLLED.withRoll("human", classes.get(i % 4)));
         player.setData(CloverAttachments.STATUS_LABEL, classes.get(i % 4));
         CloverAppearance look = CloverAppearances.rolled(240 + i);
         sync.invoke(null, new AppearanceSyncPayload(profile.id(), look), null);
         ClientPlayerPortraits.put(profile.id(), PlayerPortraitKey.of(look, "human", profile.id(), ClientAppearances.squad(profile.id())));
      }

      a.log(
         "126 remote avatars, 120 in view, 2 far and 4 behind. 1920x1080, FOV 70, cap="
            + mc.options.framerateLimit().get()
            + " vsync="
            + mc.options.enableVsync().get()
      );
      SocialNameplates.qaMeasure(true, false);
      NeoForge.EVENT_BUS.addListener(e -> this.move(mc));
      NeoForge.EVENT_BUS.addListener(e -> {
         if (!this.crowd.isEmpty()) {
            this.frames++;
            if (this.window != null) {
               this.window.sample();
            }

            if (this.targetRows > 0 && this.completeFrames == 0) {
               TabListLayer.ShownState shown = TabListLayer.shownState();
               if (shown != null && shown.players() == this.targetRows && shown.placed() == this.targetRows) {
                  this.completeFrames = this.frames - this.changeFrame;
                  this.completeMillis = (System.nanoTime() - this.changeTime) / 1000000L;
               }
            }
         }
      });
   }

   private void move(Minecraft mc) {
      if (!this.crowd.isEmpty() && mc.player != null) {
         double x = Math.abs(this.tick++ % 80 - 40) * 0.25 - 5.0;

         for (int i = 0; i < 2; i++) {
            RemotePlayer player = this.crowd.get(5 + i);
            player.setPos(mc.player.getX() + (i == 0 ? x : -x), player.getY(), mc.player.getZ() + 7.0 + i);
         }
      }
   }

   private static void stageScores() {
      ArrayList<TabListLayer.QaEntry> entries = new ArrayList<>();

      for (int i = 1; i <= 300; i++) {
         String name = String.format(Locale.ROOT, "Knight_%03d", i);
         if (i == 43 || i == 44 || i == 100 || i == 200) {
            name = name + "_WWW";
         }

         TabListRules.PlayerRow row = new TabListRules.PlayerRow(
            name, new UUID(847L, i), name, "commoner", "silver_eagles", 42, false, false, false, false, "1001"
         );
         entries.add(new TabListLayer.QaEntry(row, null));
      }

      TabListLayer.stageQa(entries, "Clover Kingdom: Rebirth", List.of(), List.of(), false, 4, true);
   }

   private void list(Minecraft mc, int total) {
      Collection<PlayerInfo> listed = mc.getConnection().getListedOnlinePlayers();

      while (listed.size() > total && !this.rows.isEmpty()) {
         listed.remove(this.rows.removeLast());
      }

      while (listed.size() < total) {
         int index = this.rows.size();
         GameProfile profile = index < this.crowd.size()
            ? this.crowd.get(index).getGameProfile()
            : new GameProfile(new UUID(847L, index + 1), "Knight_" + (index + 1));
         PlayerInfo row = new PlayerInfo(profile, false);
         listed.add(row);
         this.rows.add(row);
      }

      mc.options.keyPlayerList.setDown(true);
      this.targetRows = total;
      this.completeFrames = 0;
      this.completeMillis = 0L;
      this.changeTime = System.nanoTime();
      this.changeFrame = this.frames;
   }

   @Override
   public void cleanup(Minecraft mc) {
      this.window = null;
      SocialNameplates.qaMeasure(false, false);
      if (this.camera != null) {
         if (this.original != null && mc.player != null) {
            mc.player.setData(CloverAttachments.BOUND_GRIMOIRES, this.original);
         }

         TabListLayer.clearQa();
         if (mc.getConnection() != null) {
            mc.getConnection().getListedOnlinePlayers().removeAll(this.rows);
         }

         for (RemotePlayer player : this.crowd) {
            if (mc.level != null && mc.level.getEntity(player.getId()) == player) {
               mc.level.removeEntity(player.getId(), RemovalReason.DISCARDED);
            }
         }

         this.crowd.clear();
         ClientPlayerPortraits.clear();
         Options o = mc.options;
         o.keyPlayerList.setDown(this.held);
         o.setCameraType(this.camera);
         o.enableVsync().set(this.vsync);
         o.framerateLimit().set(this.fps);
         o.inactivityFpsLimit().set(this.idle);
         o.fov().set(this.fov);
         CloverClientConfig.previewStatusLabels(null);
         if (this.hidden != mc.gui.hud.isHidden()) {
            mc.gui.hud.toggle();
         }

         GLFW.glfwSetWindowSize(mc.getWindow().handle(), this.width, this.height);
         if (this.home != null && mc.getSingleplayerServer() != null) {
            try {
               HageQa.onServer(
                  mc,
                  p -> {
                     p.setGameMode(this.mode);
                     p.getAbilities().flying = this.flying;
                     p.onUpdateAbilities();
                     return p.teleportTo(
                        p.level().getServer().getLevel(this.dimension), this.home.x, this.home.y, this.home.z, Set.of(), this.yaw, this.pitch, true
                     );
                  }
               );
            } catch (Exception var4) {
               throw new IllegalStateException(var4);
            }
         }
      }
   }

   private static final class Window {
      private final long start = System.nanoTime() + 500000000L;
      private final double[] frame = new double[8192];
      private final double[] cost = new double[8192];
      private long previous;
      private int n;
      private int offset;
      private int maxDrawn;
      private int minDrawn = Integer.MAX_VALUE;
      private float error;
      private float horizontal;
      private final int[] previousLift = new int[]{-1, -1};
      private int movingSamples;
      private int maxMovingLift;
      private int maxMovingStep;
      private final int[] clearanceSteps = new int[8192];

      boolean elapsed() {
         return System.nanoTime() - this.start >= 4000000000L;
      }

      void sample() {
         long now = System.nanoTime();
         if (now >= this.start && this.n < this.frame.length) {
            if (this.previous != 0L) {
               this.frame[this.n] = (now - this.previous) / 1000000.0;
               this.cost[this.n] = SocialNameplates.qaNanos() / 1000000.0;
               this.offset = Math.max(this.offset, SocialNameplates.qaMaxOffset());
               this.error = Math.max(this.error, SocialNameplates.qaError());
               this.horizontal = Math.max(this.horizontal, SocialNameplates.qaHorizontalError());
               this.clearanceSteps[this.n] = SocialNameplates.qaClearanceStep();
               this.minDrawn = Math.min(this.minDrawn, SocialNameplates.qaDrawn());
               this.maxDrawn = Math.max(this.maxDrawn, SocialNameplates.qaDrawn());

               for (SocialNameplates.ShownPlate plate : SocialNameplates.shownPlates()) {
                  int index = plate.entityId() - 1720000 - 5;
                  if (index >= 0 && index < this.previousLift.length) {
                     this.movingSamples++;
                     int lift = plate.clearancePx();
                     this.maxMovingLift = Math.max(this.maxMovingLift, lift);
                     if (this.previousLift[index] >= 0) {
                        this.maxMovingStep = Math.max(this.maxMovingStep, Math.abs(lift - this.previousLift[index]));
                     }

                     this.previousLift[index] = lift;
                  }
               }

               this.n++;
            }

            this.previous = now;
         }
      }

      void report(ClientAudit.Script audit, String key, boolean skip) {
         if (this.n < 2) {
            audit.fail("No benchmark frames " + key);
         } else {
            Arrays.sort(this.frame, 0, this.n);
            Arrays.sort(this.cost, 0, this.n);
            Arrays.sort(this.clearanceSteps, 0, this.n);
            int p95 = (int)(0.95 * this.n);
            double fps = this.n * 1000 / Arrays.stream(this.frame, 0, this.n).sum();
            audit.log(
               String.format(
                  Locale.ROOT,
                  "%s frames=%d fps=%.2f frame_ms median=%.3f p95=%.3f plate_ms median=%.4f p95=%.4f max_drawn=%d max_shift_px=%d max_error_px=%.3f max_horizontal_px=%.3f max_clearance_step_px=%d p95_clearance_step_px=%d min_drawn=%d",
                  key,
                  this.n,
                  fps,
                  this.frame[this.n / 2],
                  this.frame[p95],
                  this.cost[this.n / 2],
                  this.cost[p95],
                  this.maxDrawn,
                  this.offset,
                  this.error,
                  this.horizontal,
                  this.clearanceSteps[this.n - 1],
                  this.clearanceSteps[p95],
                  this.minDrawn
               )
            );
            if (!skip) {
               audit.log(
                  key
                     + " moving plates="
                     + this.movingSamples
                     + "/"
                     + 2 * this.n
                     + " max_extra_lift_px="
                     + this.maxMovingLift
                     + " max_lift_step_px="
                     + this.maxMovingStep
               );
               if (this.movingSamples != 2 * this.n) {
                  audit.fail("Missing a crossing player in " + key);
               }
            }

            if (!skip && (this.minDrawn < 100 || this.maxDrawn > 120)) {
               audit.fail("Unexpected on-screen plates in " + key + ": " + this.minDrawn + ".." + this.maxDrawn);
            }

            if (!skip && this.horizontal > 0.51F) {
               audit.fail("Horizontal drift in " + key + ": " + this.horizontal);
            }

            if (skip && this.maxDrawn != 0) {
               audit.fail("Plates rendered during control");
            }
         }
      }
   }
}
