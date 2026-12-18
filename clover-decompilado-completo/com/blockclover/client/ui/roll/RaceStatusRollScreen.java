package com.blockclover.client.ui.roll;

import com.blockclover.client.ceremony.ClientCeremony;
import com.blockclover.client.cutscene.ClientRevchiCutscene;
import com.blockclover.client.magic.unlock.UnlockMoment;
import com.blockclover.client.quest.QuestHud;
import com.blockclover.client.ui.CloverStatSheetScreen;
import com.blockclover.client.ui.CloverTexelFrame;
import com.blockclover.client.ui.CloverUiTexture;
import com.blockclover.client.ui.paint.CloverTexelSurface;
import com.blockclover.client.ui.paint.StatSheetLayout;
import com.blockclover.client.ui.raceroll.RaceRollScreenRules;
import com.blockclover.client.ui.raceroll.RaceRollSoundRules;
import com.blockclover.client.ui.sound.StatSheetSounds;
import com.blockclover.stats.CloverStats;
import com.mojang.blaze3d.platform.cursor.CursorTypes;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut;
import net.neoforged.neoforge.client.event.ClientTickEvent.Post;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent.Pre;
import net.neoforged.neoforge.common.NeoForge;
import org.jspecify.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

public final class RaceStatusRollScreen extends Screen {
   private static final String K = "blockclover.screen.race_status_roll.";
   private static final List<Integer> KEYS = List.of(257, 335, 32, 256);
   private static final double FRAME = 0.016666666666666666;
   private static final double MAX_STEP = 0.1;
   private static final double ANSWER_AT = 0.2;
   private static final double PANEL_AT = 0.45;
   private static final double REST = 2.0;
   private static final CloverUiTexture WINDOW = new CloverUiTexture("race_status_roll");
   @Nullable
   private static RaceStatusRollScreen.Due due;
   @Nullable
   private static RaceStatusRollScreen open;
   private static String askedRace = "";
   private static String askedCls = "";
   private static int opened;
   private static final List<double[]> FRAMES = new ArrayList<>();
   private static boolean hold;
   private final RaceStatusRollScreen.Due roll;
   private final RaceStatusRollPaint.Wheel wheel;
   private final RaceRollScreenRules.Plan plan;
   private final RaceRollSoundRules.Spin spin;
   private final Set<Integer> held = new HashSet<>();
   @Nullable
   private CloverTexelSurface surface;
   private List<GrimoireRollPaint.Region> regions = List.of();
   @Nullable
   private String hover;
   private long last = -1L;
   private double rt;
   private double t;
   private double painted = -1.0;
   private boolean begun;

   private RaceStatusRollScreen(RaceStatusRollScreen.Due roll, RaceStatusRollPaint.Wheel wheel) {
      super(Component.translatable("blockclover.screen.race_status_roll.title"));
      this.roll = roll;
      this.wheel = wheel;
      this.plan = RaceRollSoundRules.planRoll(wheel.arcs(), wheel.indexOf(roll.result()), 0.0, 0.2, ThreadLocalRandom.current()::nextDouble);
      this.spin = new RaceRollSoundRules.Spin(wheel.arcs());
      this.rt = roll.animated() ? 0.0 : this.plan.settle() + 2.0;
      opened++;
      FRAMES.clear();
   }

   public static void register() {
      NeoForge.EVENT_BUS.addListener(Post.class, e -> show());
      NeoForge.EVENT_BUS.addListener(Pre.class, e -> {
         if (showing()) {
            e.setCanceled(true);
         }
      });
      NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, RenderHandEvent.class, e -> {
         if (showing()) {
            e.setCanceled(true);
         }
      });
      NeoForge.EVENT_BUS.addListener(LoggingOut.class, e -> {
         due = null;
         open = null;
         askedRace = "";
         askedCls = "";
         release();
      });
   }

   public static void asked(String race, String cls) {
      askedRace = race;
      askedCls = cls;
   }

   public static boolean rolled(boolean status, String race, String cls, @Nullable String tab, String notice) {
      String wasRace = askedRace.isEmpty() ? race : askedRace;
      String wasCls = askedCls.isEmpty() ? cls : askedCls;
      askedRace = "";
      askedCls = "";
      if (due == null && wheel(status, race).indexOf(status ? cls : race) >= 0) {
         due = new RaceStatusRollScreen.Due(
            status,
            race,
            status ? cls : race,
            I18n.get(status ? "blockclover.class." + wasCls : "blockclover.race." + wasRace, new Object[0]),
            !QuestHud.reducedMotion(),
            tab,
            notice
         );
         return true;
      } else {
         return false;
      }
   }

   private static RaceStatusRollPaint.Wheel wheel(boolean status, String race) {
      return RaceStatusRollPaint.wheel(
         CloverStats.table(),
         race,
         status,
         id -> I18n.get("blockclover.race." + id, new Object[0]),
         id -> I18n.get("blockclover.class." + id, new Object[0]),
         id -> I18n.get("blockclover.screen.stats.rarity." + id, new Object[0])
      );
   }

   public static boolean showing() {
      return open != null && Minecraft.getInstance().gui.screen() == open;
   }

   private static void show() {
      Minecraft mc = Minecraft.getInstance();
      LocalPlayer player = mc.player;
      if (due != null
         && player != null
         && player.isAlive()
         && mc.gui.screen() == null
         && !ClientCeremony.active()
         && !ClientRevchiCutscene.active()
         && !QuestHud.talking()
         && !UnlockMoment.active()) {
         if (open == null) {
            open = new RaceStatusRollScreen(due, wheel(due.status(), due.race()));
         }

         mc.gui.setScreen(open);
      }
   }

   private boolean panelUp() {
      return this.rt >= this.plan.settle() + 0.45;
   }

   private void proceed() {
      StatSheetSounds.play("click");
      due = null;
      open = null;
      if (this.roll.tab() != null) {
         CloverStatSheetScreen.back(this.roll.tab(), this.roll.notice());
      } else {
         this.minecraft.gui.setScreen(null);
      }
   }

   private void listen() {
      if (!this.begun) {
         this.begun = true;
         if (this.roll.animated()) {
            GrimoireRollScreen.cue("roller_start", 1.0, 1.0);
         } else {
            StatSheetSounds.play("reroll");
         }
      }

      if (this.roll.animated()) {
         switch (this.spin.frame(this.rt, s -> RaceRollScreenRules.spinAngle(this.plan, s), this.plan.settle())) {
            case TICK:
               this.tick("roller_tick");
               break;
            case EDGE:
               this.tick("roller_edge");
               break;
            case LAND:
               GrimoireRollScreen.cue("roller_" + (this.roll.status() ? "class_" : "race_") + this.roll.result(), 1.0, 1.0);
            case NONE:
         }
      }
   }

   private void tick(String action) {
      double speed = Math.min(1.0, (RaceRollScreenRules.spinAngle(this.plan, this.rt) - RaceRollScreenRules.spinAngle(this.plan, this.rt - 0.02)) / 0.02 / 2.4);
      ThreadLocalRandom r = ThreadLocalRandom.current();
      GrimoireRollScreen.cue(action, RaceRollSoundRules.pitch(speed, r.nextDouble()), RaceRollSoundRules.volume(speed, r.nextDouble()));
   }

   public void added() {
      super.added();
      this.held.clear();
      long window = Minecraft.getInstance().getWindow().handle();
      KEYS.stream().filter(key -> GLFW.glfwGetKey(window, key) == 1).forEach(this.held::add);
   }

   public void onClose() {
   }

   public void removed() {
      release();
      this.surface = null;
      this.last = -1L;
   }

   private static void release() {
      WINDOW.retire();
      RaceStatusRollPaint.release();
   }

   public boolean isPauseScreen() {
      return false;
   }

   public static int opened() {
      return opened;
   }

   public static double seconds() {
      return open == null ? -1.0 : open.rt;
   }

   @Nullable
   public static RaceRollScreenRules.Plan plan() {
      return open == null ? null : open.plan;
   }

   public static String result() {
      return open == null ? "" : open.roll.result();
   }

   public static String frame() {
      RaceStatusRollScreen s = open;
      return s == null
         ? ""
         : (s.roll.status() ? "status" : "race")
            + "|"
            + s.roll.race()
            + "|"
            + s.roll.result()
            + "|"
            + s.roll.prevName()
            + "|"
            + s.rt
            + "|"
            + s.t
            + "|{\"from\":"
            + s.plan.from()
            + ",\"tc\":"
            + s.plan.tc()
            + ",\"aC\":"
            + s.plan.aC()
            + ",\"D\":"
            + s.plan.D()
            + ",\"Td\":"
            + s.plan.Td()
            + ",\"settle\":"
            + s.plan.settle()
            + "}";
   }

   @Nullable
   public static GrimoireRollPaint.Region button() {
      return open != null && open.panelUp() ? open.regions.stream().findFirst().orElse(null) : null;
   }

   public static boolean landed() {
      return showing() && open.panelUp();
   }

   public static List<double[]> frames() {
      return List.copyOf(FRAMES);
   }

   public static void hold(boolean on) {
      hold = on;
   }

   public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partial) {
   }

   public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partial) {
      long now = Util.getNanos();
      double step = this.last < 0L ? 0.0 : Math.min(0.1, (now - this.last) / 1.0E9);
      double gap = this.last < 0L ? 0.0 : (now - this.last) / 1000000.0;
      this.last = now;
      if (!hold) {
         this.rt += step;
         this.t += step;
      }

      this.listen();
      CloverTexelFrame f = CloverTexelFrame.menu(this.minecraft.getWindow());
      int cols = Math.ceilDiv(f.width(), f.t());
      int rows = Math.ceilDiv(f.height(), f.t());
      boolean lost = WINDOW.id() == null;
      if (this.surface == null || this.surface.w != cols || this.surface.h != rows) {
         this.surface = new CloverTexelSurface(cols, rows);
         lost = true;
      }

      if (lost || this.t - this.painted >= 0.016666666666666666 || hold && this.painted != this.t) {
         this.painted = this.t;
         this.regions = RaceStatusRollPaint.paint(
            this.surface,
            this.wheel,
            StatSheetLayout.pal(),
            (key, args) -> I18n.get("blockclover.screen.race_status_roll." + key, args),
            new RaceStatusRollPaint.Options(this.plan, 0.0, this.roll.result(), this.roll.prevName(), this.rt, this.t, this.hover)
         );
         WINDOW.upload(this.surface);
         if (this.rt < this.plan.settle() + 0.45) {
            FRAMES.add(new double[]{(Util.getNanos() - now) / 1000000.0, gap});
         }
      }

      g.fill(0, 0, this.width, this.height, -16054009);
      f.push(g.pose(), 0, 0);
      WINDOW.draw(g, 0, 0);
      g.pose().popMatrix();
      if (this.hover != null) {
         g.requestCursor(CursorTypes.POINTING_HAND);
      }
   }

   @Nullable
   private String regionAt(double mouseX, double mouseY) {
      CloverTexelFrame f = CloverTexelFrame.menu(this.minecraft.getWindow());
      int x = f.mouseTexel(mouseX, 0);
      int y = f.mouseTexel(mouseY, 0);
      return this.regions
         .stream()
         .filter(r -> x >= r.x() && y >= r.y() && x < r.x() + r.w() && y < r.y() + r.h())
         .map(GrimoireRollPaint.Region::id)
         .findFirst()
         .orElse(null);
   }

   public void mouseMoved(double mouseX, double mouseY) {
      this.hover = this.panelUp() ? this.regionAt(mouseX, mouseY) : null;
   }

   public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
      if (event.button() == 0 && !doubleClick && this.panelUp() && this.regionAt(event.x(), event.y()) != null) {
         this.proceed();
      }

      return true;
   }

   public boolean keyPressed(KeyEvent event) {
      int key = event.key();
      if (!KEYS.contains(key)) {
         return false;
      } else {
         if (this.held.add(key) && this.panelUp() && open == this) {
            this.proceed();
         }

         return true;
      }
   }

   public boolean keyReleased(KeyEvent event) {
      this.held.remove(event.key());
      return super.keyReleased(event);
   }

   private record Due(boolean status, String race, String result, String prevName, boolean animated, @Nullable String tab, String notice) {
   }
}
