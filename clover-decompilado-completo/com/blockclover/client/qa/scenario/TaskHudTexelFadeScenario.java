package com.blockclover.client.qa.scenario;

import com.blockclover.client.camera.CloverTaskCamera;
import com.blockclover.client.farming.ClientFarming;
import com.blockclover.client.farming.KitchenInput;
import com.blockclover.client.loot.LootRevealScreen;
import com.blockclover.client.magic.unlock.UnlockMoment;
import com.blockclover.client.magic.unlock.UnlockMomentQueue;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestClientModel;
import com.blockclover.client.quest.QuestHud;
import com.blockclover.client.quest.QuestMonthScreen;
import com.blockclover.client.ui.CloverTexelFrame;
import com.blockclover.farming.kitchen.KitchenParts;
import com.blockclover.quest.CloverQuests;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.QuestSave;
import com.mojang.blaze3d.platform.Window;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.util.Util;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameType;
import org.lwjgl.glfw.GLFW;

public final class TaskHudTexelFadeScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final int[][] WINDOWS = new int[][]{{1920, 1080}, {2560, 1440}, {854, 480}};
   private static final int[] SCALES = new int[]{2, 3, 4};
   private final List<TaskHudTexelFadeScenario.Sample> samples = new ArrayList<>();
   private final Map<String, TaskHudTexelFadeScenario.Sample> last = new HashMap<>();
   private final Map<String, int[]> rects = new HashMap<>();
   private boolean recording;
   private int width;
   private int height;
   private int scale;
   private boolean hudHidden;
   private String story;
   private Difficulty difficulty = Difficulty.NORMAL;

   @Override
   public String description() {
      return "Farm card and stove board at GUI scales 2/3/4 with HUD and menu grids and fades both ways";
   }

   @Override
   public long timeoutSeconds() {
      return 360L;
   }

   @Override
   public void cleanup(Minecraft mc) {
      ClientFarming.observePanels(null);
      mc.options.keyShift.setDown(false);
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.waitFor("world", ANY, 0.0F, 90.0F, mc -> mc.player != null && mc.level != null);
      s.action("respawn_if_needed", ANY, 0.0F, (mc, log) -> {
         if (mc.gui.screen() instanceof DeathScreen) {
            mc.player.respawn();
         }
      });
      HageQa.allPages(s);
      s.waitFor("unlock_clear", ANY, 0.2F, 30.0F, mc -> !UnlockMoment.active() && UnlockMomentQueue.queue().isEmpty());
      s.waitFor("no_screen", ANY, 0.2F, 20.0F, mc -> {
         if (mc.gui.screen() instanceof QuestMonthScreen month) {
            month.onClose();
         }

         return mc.gui.screen() == null && mc.player != null && mc.player.isAlive();
      });
      s.action("difficulty_seen", GAME, 0.1F, (mc, log) -> this.difficulty = mc.getSingleplayerServer().getWorldData().getDifficulty());
      s.command("peaceful", GAME, 0.1F, "difficulty peaceful");
      s.action("stove_stand", GAME, 0.1F, (mc, log) -> {
         this.width = mc.getWindow().getScreenWidth();
         this.height = mc.getWindow().getScreenHeight();
         this.scale = (Integer)mc.options.guiScale().get();
         this.hudHidden = mc.gui.hud.isHidden();
         if (this.hudHidden) {
            mc.gui.hud.toggle();
         }

         HageQa.onServer(mc, p -> {
            this.story = ((QuestSave)p.getData(CloverQuests.QUEST_SAVE)).json().toString();
            QuestQa.reset(p);
            QuestQa.complete(p, "prelude/m1");
            QuestQa.start(p, "prelude/m2");
            p.setHealth(p.getMaxHealth());
            return null;
         });
         QuestClientModel.track("prelude/m2");
         HageQa.teleport(mc, KitchenParts.STAND.x, KitchenParts.STAND.y, KitchenParts.STAND.z, 180.0F, 12.0F, GameType.SURVIVAL);
         ClientFarming.observePanels((panel, x, y, w, h, t, alpha, ms) -> {
            TaskHudTexelFadeScenario.Sample sample = new TaskHudTexelFadeScenario.Sample(panel, x, y, w, h, t, alpha, ms);
            this.last.put(panel, sample);
            if (this.recording) {
               this.samples.add(sample);
            }
         });
      });
      s.command("noon", GAME, 0.2F, "execute in blockclover:hage run time set noon");
      s.waitFor("stove_loaded", GAME, 0.5F, 85.0F, HageQa.settled(KitchenParts.STAND.x, KitchenParts.STAND.z, 2));
      this.sizes(s, "card");
      s.action("gui3_for_fade", GAME, 0.1F, (mc, log) -> this.view(mc, 1920, 1080, 3));
      s.waitFor("gui3_card_settled", GAME, 0.2F, 10.0F, mc -> fits(mc, 1920, 1080, 3) && this.full("card"));
      int[] warm = new int[]{0};
      s.waitFor("warm_aim_at_stove", GAME, 0.2F, 15.0F, mc -> CloverTaskCamera.state()[0] < 0.001 && StoveCameraScenario.aimAt(mc, KitchenBot.STOVE, warm));
      s.action("warm_use_stove", GAME, 0.05F, (mc, log) -> KeyMapping.click(mc.options.keyUse.getKey()));
      s.waitFor("warm_board_open", ANY, 0.1F, 10.0F, mc -> {
         if (mc.gui.screen() instanceof LootRevealScreen popup) {
            popup.onClose();
            KeyMapping.click(mc.options.keyUse.getKey());
         }

         return mc.gui.screen() == null && KitchenInput.list();
      });
      s.waitFor("warm_settle", ANY, 1.5F, 6.0F, mc -> {
         if (mc.gui.screen() instanceof LootRevealScreen popup) {
            popup.onClose();
         }

         mc.options.keyShift.setDown(true);
         return mc.gui.screen() == null && !KitchenInput.list();
      });
      s.action("warm_release", GAME, 0.0F, (mc, log) -> mc.options.keyShift.setDown(false));
      s.waitFor("warm_card_back", GAME, 0.2F, 10.0F, mc -> this.full("card"));
      int[] stable = new int[]{0};
      s.waitFor("aim_at_stove", GAME, 0.2F, 15.0F, mc -> CloverTaskCamera.state()[0] < 0.001 && StoveCameraScenario.aimAt(mc, KitchenBot.STOVE, stable));
      s.action("record_open", GAME, 0.05F, (mc, log) -> this.record());
      s.action("use_stove", GAME, 0.05F, (mc, log) -> KeyMapping.click(mc.options.keyUse.getKey()));
      s.waitFor("board_open", ANY, 0.1F, 8.0F, mc -> {
         if (mc.gui.screen() instanceof LootRevealScreen popup) {
            popup.onClose();
            KeyMapping.click(mc.options.keyUse.getKey());
         }

         return mc.gui.screen() == null && KitchenInput.list() && this.full("board") && this.gone("card");
      });
      s.action("check_open_fade", GAME, 0.1F, (mc, log) -> {
         this.ramp(s, "open_board_fades_in", "board", true);
         this.ramp(s, "open_card_fades_out", "card", false);
         this.recording = false;
      });
      this.sizes(s, "board");
      s.action("gui3_for_close", GAME, 0.1F, (mc, log) -> this.view(mc, 1920, 1080, 3));
      s.waitFor("gui3_board_settled", GAME, 0.2F, 10.0F, mc -> fits(mc, 1920, 1080, 3) && this.full("board"));
      s.action("record_close", GAME, 0.05F, (mc, log) -> {
         this.record();
         mc.options.keyShift.setDown(true);
      });
      s.waitFor("list_closed", GAME, 0.0F, 6.0F, mc -> !KitchenInput.list());
      s.action("release_sneak", GAME, 0.0F, (mc, log) -> mc.options.keyShift.setDown(false));
      s.waitFor("card_back", GAME, 0.1F, 8.0F, mc -> this.full("card") && this.gone("board"));
      s.action("check_close_fade", GAME, 0.1F, (mc, log) -> {
         this.ramp(s, "close_board_fades_out", "board", false);
         this.ramp(s, "close_card_fades_in", "card", true);
         this.recording = false;
      });
      s.capture("card_back_gui3_1920", GAME, 0.1F);
      s.action("restore", GAME, 0.1F, (mc, log) -> {
         ClientFarming.observePanels(null);
         mc.options.keyShift.setDown(false);
         mc.options.guiScale().set(this.scale);
         mc.resizeGui();
         GLFW.glfwSetWindowSize(mc.getWindow().handle(), this.width, this.height);
         if (this.hudHidden != mc.gui.hud.isHidden()) {
            mc.gui.hud.toggle();
         }

         HageQa.onServer(mc, p -> {
            QuestQa.load(p, this.story);
            p.level().getServer().setDifficulty(this.difficulty, true);
            return null;
         });
      });
      s.done(GAME, 0.3F);
   }

   private void sizes(ClientAudit.Script s, String panel) {
      for (int[] win : WINDOWS) {
         String size = win[0] + "x" + win[1];

         for (int gui : SCALES) {
            String tag = panel + "_" + size + "_gui" + gui;
            s.action(tag + "_set", GAME, 0.05F, (mc, log) -> this.view(mc, win[0], win[1], gui));
            s.waitFor(tag + "_shown", GAME, 0.3F, 10.0F, mc -> fits(mc, win[0], win[1], gui) && this.full(panel) && QuestHud.trackerBottom() > 0);
            s.action(
               tag + "_measure",
               GAME,
               0.05F,
               (mc, log) -> {
                  Window w = mc.getWindow();
                  TaskHudTexelFadeScenario.Sample p = this.last.get(panel);
                  int tracker = QuestHud.frame().t();
                  int expected = panel.equals("board") ? CloverTexelFrame.menu(w).t() : tracker;
                  boolean visible = p.x() >= 0 && p.y() >= 0 && p.x() + p.w() <= w.getWidth() && p.y() + p.h() <= w.getHeight();
                  int[] rect = new int[]{p.x(), p.y(), p.w(), p.h()};
                  int[] first = this.rects.putIfAbsent(panel + size, rect);
                  boolean same = first == null || Arrays.equals(first, rect);
                  HageQa.result(
                     s,
                     tag + "_fixed_texel",
                     same && visible && p.t() == expected && tracker == CloverTexelFrame.texel(w),
                     "rect "
                        + Arrays.toString(rect)
                        + (first == null ? "" : " vs " + Arrays.toString(first))
                        + ", texel "
                        + p.t()
                        + " (expected "
                        + expected
                        + ", tracker "
                        + tracker
                        + "), actual GUI scale "
                        + w.getGuiScale()
                        + ", tracker bottom "
                        + QuestHud.trackerBottom()
                        + " GUI px"
                  );
               }
            );
            s.capture(tag, GAME, 0.05F);
         }
      }
   }

   private void view(Minecraft mc, int w, int h, int gui) {
      GLFW.glfwSetWindowSize(mc.getWindow().handle(), w, h);
      mc.options.guiScale().set(gui);
      mc.resizeGui();
      this.last.clear();
   }

   private static boolean fits(Minecraft mc, int w, int h, int gui) {
      Window win = mc.getWindow();
      return win.getWidth() == w && win.getHeight() == h && win.getGuiScale() == Math.min(gui, Math.min(w / 320, h / 240));
   }

   private boolean full(String panel) {
      TaskHudTexelFadeScenario.Sample p = this.last.get(panel);
      return p != null && p.alpha() >= 1.0;
   }

   private boolean gone(String panel) {
      TaskHudTexelFadeScenario.Sample p = this.last.get(panel);
      return p == null || Util.getMillis() - p.ms() > 100L;
   }

   private void record() {
      this.samples.clear();
      this.recording = true;
   }

   private void ramp(ClientAudit.Script s, String name, String panel, boolean rising) {
      List<TaskHudTexelFadeScenario.Sample> all = this.samples.stream().filter(qx -> qx.panel().equals(panel)).toList();
      int from = 0;
      int to = all.size() - 1;
      if (rising) {
         for (int i = 0; i < all.size(); i++) {
            if (all.get(i).alpha() >= 1.0) {
               to = i;
               break;
            }
         }
      } else {
         for (int ix = 0; ix < all.size(); ix++) {
            if (all.get(ix).alpha() >= 1.0) {
               from = ix;
            }
         }
      }

      List<TaskHudTexelFadeScenario.Sample> run = all.isEmpty() ? all : all.subList(from, to + 1);
      double seconds = rising ? 0.22 : 0.4;
      StringBuilder trace = new StringBuilder();
      boolean ok = run.size() >= 4;
      long worstGap = 0L;
      double worstJump = 0.0;

      for (int ixx = 0; ixx < run.size(); ixx++) {
         TaskHudTexelFadeScenario.Sample q = run.get(ixx);
         trace.append(String.format(Locale.ROOT, " %d:%.3f", q.ms() - run.get(0).ms(), q.alpha()));
         if (ixx != 0) {
            double d = q.alpha() - run.get(ixx - 1).alpha();
            long gap = q.ms() - run.get(ixx - 1).ms();
            worstGap = Math.max(worstGap, gap);
            double allowed = Math.min(0.1, gap / 1000.0) / seconds + 1.0E-6;
            worstJump = Math.max(worstJump, Math.abs(d) - allowed);
            ok &= rising ? d >= -1.0E-9 : d <= 1.0E-9;
            ok &= Math.abs(d) <= allowed;
         }
      }

      double edge = Math.min(0.1, 2L * worstGap / 1000.0) / seconds + 1.0E-6;
      if (!run.isEmpty()) {
         ok &= (rising ? run.get(0) : run.get(run.size() - 1)).alpha() <= edge;
      }

      double took = run.size() < 2 ? -1.0 : (run.get(run.size() - 1).ms() - run.get(0).ms()) / 1000.0;
      ok &= took >= seconds - 2L * worstGap / 1000.0 - 0.01 && (worstGap > 100L || took <= seconds + 0.02);
      HageQa.result(
         s,
         name,
         ok,
         String.format(
            Locale.ROOT,
            "%d frames, ramp %.3f s (expected %.2f), worst frame %d ms, over-rate %.4f;%s",
            run.size(),
            took,
            seconds,
            worstGap,
            Math.max(0.0, worstJump),
            trace
         )
      );
   }

   private record Sample(String panel, int x, int y, int w, int h, int t, double alpha, long ms) {
   }
}
