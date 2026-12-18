package com.blockclover.client.qa.scenario;

import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.ui.CloverStatSheetScreen;
import com.blockclover.client.ui.paint.StatSheetLayout;
import com.blockclover.client.ui.tutorial.ClientStatTutorial;
import com.blockclover.stats.CloverStats;
import com.blockclover.stats.LevelRules;
import com.blockclover.stats.Stat;
import com.blockclover.stats.StatPoints;
import com.blockclover.stats.StatTutorial;
import com.blockclover.stats.StatTutorialRules;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

public final class StatTutorialScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final Class<?> SHEET = CloverStatSheetScreen.class;
   private static final Stat CHOICE = Stat.values()[1];
   private int savedWidth;
   private int savedHeight;

   @Override
   public String description() {
      return "Stat tutorial: first real level-up opens the sheet at a safe moment, guided spend of one Training Point, done after relog";
   }

   @Override
   public long timeoutSeconds() {
      return 300L;
   }

   private static CloverStatSheetScreen sheet(Minecraft mc) {
      return (CloverStatSheetScreen)mc.gui.screen();
   }

   private static StatTutorialRules.Step step(Minecraft mc) {
      CloverStatSheetScreen s = sheet(mc);
      return s.tutorial().step(s.tutorialView());
   }

   private static void click(Minecraft mc, String id) {
      CloverStatSheetScreen screen = sheet(mc);
      StatSheetLayout.Region target = screen.paintedRegions().stream().filter(r -> r.id().equals(id)).findFirst().orElseThrow();
      int[] origin = screen.drawn();
      double scale = mc.getWindow().getGuiScale();
      double x = (origin[0] + (target.x() + target.w() / 2.0) * origin[2]) / scale;
      double y = (origin[1] + (target.y() + target.h() / 2.0) * origin[2]) / scale;
      screen.mouseMoved(x, y);
      screen.mouseClicked(new MouseButtonEvent(x, y, new MouseButtonInfo(0, 0)), false);
   }

   @Override
   public void build(ClientAudit.Script script) {
      script.waitFor("world", ANY, 0.0F, 90.0F, mc -> mc.player != null && mc.level != null);
      script.action("respawn_if_needed", ANY, 0.0F, (mc, s) -> {
         if (mc.gui.screen() instanceof DeathScreen) {
            mc.player.respawn();
         }
      });
      script.command("peaceful", GAME, 0.5F, "difficulty peaceful");
      script.command("clear_mobs", GAME, 0.5F, "kill @e[type=!minecraft:player]");
      script.command("stage", GAME, 0.6F, "execute in minecraft:overworld run tp @a 16.5 -60 16.5 0 10");
      script.command("noon", GAME, 0.6F, "time set noon");
      script.command("survival", GAME, 0.7F, "gamemode survival @a");
      script.command("race", GAME, 0.7F, "clover stats race @a human commoner");
      script.action("window_and_fresh_player", GAME, 0.9F, (mc, s) -> {
         this.savedWidth = mc.getWindow().getScreenWidth();
         this.savedHeight = mc.getWindow().getScreenHeight();
         GLFW.glfwSetWindowSize(mc.getWindow().handle(), 1920, 1080);
         HageQa.onServer(mc, p -> {
            CloverStats.setLevel(p, 1);
            CloverStats.resetPoints(p);
            StatTutorial.reset(p, 0);
            return null;
         });
      });
      script.waitFor(
         "fresh_synced",
         GAME,
         1.0F,
         10.0F,
         mc -> mc.getWindow().getWidth() == 1920
            && CloverStats.stats(mc.player).level() == 1
            && CloverStats.stats(mc.player).spent() == 0
            && ClientStatTutorial.state() == 0
      );
      script.check("nothing_opens_before_a_level_up", GAME, 2.5F, mc -> mc.gui.screen() == null && ClientStatTutorial.opens() == 0);
      script.action("earn_first_level", GAME, 2.6F, (mc, s) -> HageQa.onServer(mc, p -> CloverStats.addXp(p, LevelRules.xpToNext(CloverStats.table(), 1))));
      script.waitFor("sheet_opens_by_itself", SHEET, 0.0F, 10.0F, mc -> ClientStatTutorial.opens() == 1);
      script.check(
         "level_2_pending", SHEET, 0.3F, mc -> CloverStats.stats(mc.player).level() == 2 && ClientStatTutorial.state() == 1 && ClientStatTutorial.active()
      );
      script.check("opens_on_pick_stat", SHEET, 0.4F, mc -> step(mc) == StatTutorialRules.Step.PICK_STAT);
      script.capture("01_opened_pick_stat", SHEET, 0.6F);
      script.action("esc_dismiss", SHEET, 0.8F, (mc, s) -> ClientAudit.Script.press(mc, 256));
      script.check("reminder_after_dismiss", GAME, 0.3F, mc -> ClientStatTutorial.reminding() && ClientStatTutorial.active());
      script.capture("02_reminder", GAME, 0.5F);
      script.check("no_reopen_after_dismiss", GAME, 3.0F, mc -> mc.gui.screen() == null && ClientStatTutorial.opens() == 1);
      script.action("press_e", GAME, 3.1F, (mc, s) -> ClientAudit.Script.tapKey(mc, mc.options.keyInventory));
      script.waitFor("e_opens_guided_sheet", SHEET, 0.0F, 5.0F, mc -> step(mc) == StatTutorialRules.Step.PICK_STAT);
      script.action("go_to_race_tab", SHEET, 0.3F, (mc, s) -> sheet(mc).setTab("race"));
      script.check("step_open_status", SHEET, 0.6F, mc -> step(mc) == StatTutorialRules.Step.OPEN_STATUS);
      script.capture("03_step_open_status", SHEET, 0.8F);
      script.action("click_status_tab", SHEET, 1.0F, (mc, s) -> click(mc, "tab.status"));
      script.check("step_pick_stat", SHEET, 1.3F, mc -> sheet(mc).tab().equals("status") && step(mc) == StatTutorialRules.Step.PICK_STAT);
      script.capture("04_step_pick_stat", SHEET, 1.5F);
      script.action("click_plus", SHEET, 1.7F, (mc, s) -> click(mc, "plus." + CHOICE.id()));
      script.check("step_confirm_with_preview", SHEET, 2.0F, mc -> step(mc) == StatTutorialRules.Step.CONFIRM && sheet(mc).tutorialView().pending() == 1);
      script.capture("05_step_confirm_preview", SHEET, 2.2F);
      script.action("click_confirm", SHEET, 2.4F, (mc, s) -> click(mc, "confirm"));
      script.waitFor(
         "point_saved_and_done",
         SHEET,
         2.5F,
         5.0F,
         mc -> ClientStatTutorial.state() == 2 && CloverStats.stats(mc.player).trained().equals(StatPoints.ZERO.with(CHOICE, 1))
      );
      script.check("done_card_shows", SHEET, 0.3F, mc -> sheet(mc).tutorial().showing() && step(mc) == null && Boolean.TRUE.equals(sheet(mc).saved()));
      script.capture("06_done", SHEET, 0.5F);
      script.action("server_done", SHEET, 0.7F, (mc, s) -> {
         if (!HageQa.onServer(mc, p -> StatTutorial.state(p) == 2 && CloverStats.stats(p).trained().equals(StatPoints.ZERO.with(CHOICE, 1)))) {
            s.fail("server_done");
         }
      });
      script.action("close_sheet", SHEET, 1.0F, (mc, s) -> ClientAudit.Script.press(mc, 256));
      script.check("no_reminder_when_done", GAME, 0.5F, mc -> !ClientStatTutorial.reminding() || !ClientStatTutorial.active());
      script.action("relog_out", GAME, 1.0F, (mc, s) -> mc.disconnectFromWorld(Component.empty()));
      script.waitFor("title", ANY, 0.0F, 60.0F, mc -> mc.level == null && mc.getSingleplayerServer() == null);
      script.action(
         "relog_in", ANY, 1.0F, (mc, s) -> mc.createWorldOpenFlows().openWorld(System.getProperty("blockclover.clientAuditWorld", "CloverQaFlat"), () -> {})
      );
      script.waitFor("back_in", GAME, 0.5F, 120.0F, mc -> mc.player != null && mc.getSingleplayerServer() != null);
      script.check(
         "relog_state_done",
         GAME,
         2.0F,
         mc -> ClientStatTutorial.state() == 2 && CloverStats.stats(mc.player).trained().equals(StatPoints.ZERO.with(CHOICE, 1))
      );
      script.check("relog_no_auto_open", GAME, 5.0F, mc -> mc.gui.screen() == null && ClientStatTutorial.opens() == 1);
      script.action("relog_press_e", GAME, 5.1F, (mc, s) -> ClientAudit.Script.tapKey(mc, mc.options.keyInventory));
      script.check("relog_sheet_not_guided", SHEET, 0.6F, mc -> step(mc) == null && !sheet(mc).tutorial().showing());
      script.capture("07_after_relog", SHEET, 0.8F);
      script.action("close_after_relog", SHEET, 1.0F, (mc, s) -> ClientAudit.Script.press(mc, 256));
      script.action("restore_window", GAME, 0.5F, (mc, s) -> GLFW.glfwSetWindowSize(mc.getWindow().handle(), this.savedWidth, this.savedHeight));
      script.done(GAME, 1.0F);
   }
}
