package com.blockclover.client.qa.scenario;

import com.blockclover.client.magic.unlock.UnlockMoment;
import com.blockclover.client.magic.unlock.UnlockMomentQueue;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.ui.CloverStatSheetScreen;
import com.blockclover.client.ui.hud.CloverHudLayers;
import com.blockclover.client.ui.hud.HudVitalsModel;
import com.blockclover.client.ui.paint.StatSheetLayout;
import com.blockclover.client.ui.roll.GrimoireRollScreen;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverPages;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.magic.PagePresentation;
import com.blockclover.quest.QuestService;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.rerolls.CloverRerolls;
import com.blockclover.rerolls.RerollState;
import com.blockclover.stats.CloverStats;
import com.blockclover.stats.PlayerStats;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Difficulty;

public final class AntiMagicStatSetScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final Class<?> SHEET = CloverStatSheetScreen.class;
   private static final Class<?> ROLL = GrimoireRollScreen.class;
   private static final String MAGIC = "noelle";
   private Difficulty savedDifficulty = Difficulty.NORMAL;
   private RerollState savedRerolls;
   private CloverPlayerGrimoire savedBooks;
   private PlayerStats statsBefore;

   @Override
   public String description() {
      return "Anti magic stat set: reroll onto Asta's book (held Enter ACCEPT) and bag-swap back; server, STATUS names, HUD gauge, relog";
   }

   @Override
   public long timeoutSeconds() {
      return 420L;
   }

   @Override
   public void build(ClientAudit.Script script) {
      script.waitFor("world", ANY, 0.0F, 90.0F, mc -> mc.player != null && mc.level != null);
      script.action("respawn_if_needed", ANY, 0.0F, (mc, s) -> {
         if (mc.gui.screen() instanceof DeathScreen) {
            mc.player.respawn();
         }
      });
      HageQa.allPages(script);
      script.waitFor("unlock_clear", ANY, 0.2F, 30.0F, mc -> !UnlockMoment.active() && UnlockMomentQueue.queue().isEmpty());
      script.action("difficulty_seen", GAME, 0.2F, (mc, s) -> this.savedDifficulty = mc.getSingleplayerServer().getWorldData().getDifficulty());
      script.command("peaceful", GAME, 0.5F, "difficulty peaceful");
      script.command("clear_mobs", GAME, 0.5F, "kill @e[type=!minecraft:player]");
      script.command("stage", GAME, 0.6F, "execute in minecraft:overworld run tp @a 16.5 -60 16.5 0 10");
      script.command("survival", GAME, 0.7F, "gamemode survival @a");
      script.command("clear_hand", GAME, 0.8F, "clear @a");
      script.action("setup", GAME, 1.0F, (mc, s) -> HageQa.onServer(mc, p -> {
         p.resetFallDistance();
         p.setHealth(p.getMaxHealth());
         PagePresentation.clear(p);
         CloverStats.rollIfNeeded(p);
         this.savedRerolls = CloverRerolls.of(p);
         this.savedBooks = CloverPlayerGrimoire.of(p);
         CloverRerolls.set(p, new RerollState(1, 0, 0, true, 1, List.of("noelle"), ""));
         p.setData(CloverAttachments.BOUND_GRIMOIRES, new CloverPlayerGrimoire(List.of("magna")));
         CloverPages.refresh(p);
         CloverStats.grimoireChanged(p);
         this.statsBefore = CloverStats.stats(p);
         return null;
      }));
      script.waitFor("setup_synced", GAME, 0.2F, 5.0F, mc -> equipped(mc).equals("magna") && CloverRerolls.of(mc.player).grimoire() == 1);
      this.expect(script, "magic_start", false);
      openSheet(script, "roll");
      script.action("roll_grimoire_tab", SHEET, 0.3F, (mc, s) -> sheet(mc).setTab("grimoire"));
      script.action("roll_click", SHEET, 0.6F, (mc, s) -> {
         GrimoireRerollScreenScenario.next(mc, "asta");
         click(mc, "act.roll_grimoire");
      });
      script.waitFor("roll_open", ANY, 0.0F, 5.0F, mc -> mc.gui.screen() instanceof GrimoireRollScreen);
      script.key("roll_skip", ROLL, 1.2F, 256);
      script.waitFor("roll_altar", ROLL, 0.0F, 3.0F, mc -> GrimoireRollScreen.deciding() && "asta".equals(CloverRerolls.of(mc.player).pending()));
      script.key("roll_accept", ROLL, 0.5F, 49);
      script.waitFor("roll_confirm_state", ROLL, 0.0F, 3.0F, mc -> "accept".equals(GrimoireRollScreen.confirming()));
      script.check("roll_not_yet", ROLL, 0.2F, mc -> equipped(mc).equals("magna") && !CloverStats.antiMagic(mc.player));
      script.action("roll_hold_enter", ROLL, 0.0F, (mc, s) -> GrimoireRerollScreenScenario.enter(mc, true));
      script.waitFor("roll_confirm_held", ROLL, 0.0F, 4.0F, mc -> GrimoireRollScreen.resultShown() != null);
      script.action("roll_release_enter", ROLL, 0.0F, (mc, s) -> GrimoireRerollScreenScenario.enter(mc, false));
      script.waitFor("roll_accepted", ROLL, 0.0F, 8.0F, mc -> GrimoireRollScreen.resultReady() && equipped(mc).equals("asta"));
      script.key("roll_done", ROLL, 0.3F, 256);
      script.waitFor("roll_closed", GAME, 0.0F, 5.0F, mc -> mc.gui.screen() == null && !GrimoireRollScreen.showing());
      GrimoireNewBookScenario.settle(script, "roll");
      this.expect(script, "anti", true);
      relog(script, "relog_anti");
      this.expect(script, "anti_relog", true);
      openSheet(script, "swap");
      script.action("swap_grimoire_tab", SHEET, 0.3F, (mc, s) -> sheet(mc).setTab("grimoire"));
      script.action("swap_bag_section", SHEET, 0.6F, (mc, s) -> {
         if (has(mc, "act.grim_bag")) {
            click(mc, "act.grim_bag");
         }
      });
      script.action("swap_select", SHEET, 0.9F, (mc, s) -> click(mc, "bagslot.0"));
      script.action("swap_equip", SHEET, 1.2F, (mc, s) -> click(mc, "act.bag_equip"));
      script.waitFor("swapped", SHEET, 0.0F, 5.0F, mc -> equipped(mc).equals("noelle") && CloverRerolls.of(mc.player).stored().equals(List.of("asta")));
      script.key("swap_close", SHEET, 0.3F, 256);
      script.waitFor("swap_closed", GAME, 0.0F, 5.0F, mc -> mc.gui.screen() == null);
      this.expect(script, "magic_back", false);
      relog(script, "relog_magic");
      this.expect(script, "magic_relog", false);
      script.action("restore", GAME, 0.3F, (mc, s) -> HageQa.onServer(mc, p -> {
         CloverRerolls.set(p, this.savedRerolls);
         CloverRerolls.qaNextRoll(null);
         p.setData(CloverAttachments.BOUND_GRIMOIRES, this.savedBooks);
         CloverPages.refresh(p);
         CloverStats.grimoireChanged(p);
         p.level().getServer().setDifficulty(this.savedDifficulty, true);
         return null;
      }));
      script.done(ANY, 1.0F);
   }

   private void expect(ClientAudit.Script script, String tag, boolean anti) {
      script.action(
         tag + "_server",
         GAME,
         0.4F,
         (mc, s) -> {
            String detail = HageQa.onServer(
               mc,
               p -> {
                  Map<String, Boolean> flags = QuestService.flags(p);
                  boolean story = flags.keySet().stream().anyMatch(k -> k.startsWith("grimoire.book."));
                  boolean flag = flags.getOrDefault("grimoire.anti_magic", false);
                  PlayerStats now = CloverStats.stats(p);
                  boolean kept = now.trained().equals(this.statsBefore.trained())
                     && now.level() == this.statsBefore.level()
                     && now.xp() == this.statsBefore.xp();
                  return (CloverStats.antiMagic(p) == anti && (!story || flag == anti) && kept ? "ok" : "bad")
                     + " server anti "
                     + CloverStats.antiMagic(p)
                     + ", story flag "
                     + (story ? flag : "n/a")
                     + ", trained "
                     + now.trained()
                     + " (was "
                     + this.statsBefore.trained()
                     + "), level "
                     + now.level()
                     + ", xp "
                     + now.xp();
               }
            );
            HageQa.result(s, tag + "_server", detail.startsWith("ok"), detail);
         }
      );
      script.waitFor(tag + "_hud", GAME, 0.2F, 3.0F, mc -> {
         HudVitalsModel m = CloverHudLayers.paintedVitals();
         return CloverStats.antiMagic(mc.player) == anti && m != null && m.mana().ramp().equals(anti ? "anti" : "mana");
      });
      script.action(tag + "_hud_seen", GAME, 0.1F, (mc, s) -> {
         HudVitalsModel m = CloverHudLayers.paintedVitals();
         s.log(tag + ": HUD mana meter ramp " + m.mana().ramp() + ", icon " + m.mana().icon());
      });
      script.capture(tag + "_hud", GAME, 0.3F);
      openSheet(script, tag);
      script.action(tag + "_status_tab", SHEET, 0.2F, (mc, s) -> sheet(mc).setTab("status"));
      script.check(tag + "_status_names", SHEET, 0.5F, mc -> sheet(mc).tab().equals("status") && sheet(mc).shownAnti() == anti);
      script.capture(tag + "_status", SHEET, 0.2F);
      script.key(tag + "_close", SHEET, 0.2F, 256);
      script.waitFor(tag + "_closed", GAME, 0.0F, 5.0F, mc -> mc.gui.screen() == null);
   }

   private static void relog(ClientAudit.Script script, String tag) {
      script.action(tag + "_out", GAME, 0.3F, (mc, s) -> mc.disconnectFromWorld(Component.empty()));
      script.waitFor(tag + "_title", ANY, 0.0F, 60.0F, mc -> mc.level == null && mc.getSingleplayerServer() == null);
      script.action(
         tag + "_in", ANY, 1.0F, (mc, s) -> mc.createWorldOpenFlows().openWorld(System.getProperty("blockclover.clientAuditWorld", "CloverQaFlat"), () -> {})
      );
      script.waitFor(tag + "_back_in", ANY, 0.5F, 120.0F, mc -> mc.player != null && mc.getSingleplayerServer() != null);
      script.waitFor(tag + "_in_game", GAME, 1.0F, 30.0F, mc -> mc.gui.screen() == null);
   }

   private static void openSheet(ClientAudit.Script script, String tag) {
      script.action(tag + "_tap_e", GAME, 0.3F, (mc, s) -> ClientAudit.Script.tapKey(mc, 69));
      script.waitFor(tag + "_sheet_open", SHEET, 0.0F, 5.0F, mc -> mc.gui.screen() instanceof CloverStatSheetScreen);
   }

   private static CloverStatSheetScreen sheet(Minecraft mc) {
      return (CloverStatSheetScreen)mc.gui.screen();
   }

   private static boolean has(Minecraft mc, String id) {
      return mc.gui.screen() instanceof CloverStatSheetScreen sheet && sheet.paintedRegions().stream().anyMatch(r -> r.id().equals(id));
   }

   private static String equipped(Minecraft mc) {
      CloverGrimoires.Book book = CloverPlayerGrimoire.owned(mc.player);
      return book == null ? "" : book.id();
   }

   private static void click(Minecraft mc, String id) {
      CloverStatSheetScreen sheet = sheet(mc);
      StatSheetLayout.Region r = sheet.paintedRegions()
         .stream()
         .filter(xx -> xx.id().equals(id))
         .findFirst()
         .orElseThrow(() -> new IllegalStateException("no region " + id + " on " + sheet.tab()));
      int[] d = sheet.drawn();
      double gs = mc.getWindow().getGuiScale();
      double x = (d[0] + (r.x() + r.w() / 2.0) * d[2]) / gs;
      double y = (d[1] + (r.y() + r.h() / 2.0) * d[2]) / gs;
      sheet.mouseMoved(x, y);
      sheet.mouseClicked(new MouseButtonEvent(x, y, new MouseButtonInfo(0, 0)), false);
   }
}
