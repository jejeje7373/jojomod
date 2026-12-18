package com.blockclover.client.qa.scenario;

import com.blockclover.ceremony.GrimoireRoles;
import com.blockclover.client.magic.unlock.UnlockMoment;
import com.blockclover.client.magic.unlock.UnlockMomentQueue;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.ui.CloverStatSheetScreen;
import com.blockclover.client.ui.paint.GrimoireRoleEmblems;
import com.blockclover.client.ui.paint.StatSheetLayout;
import com.blockclover.client.ui.reveal.GrimoireRevealScreen;
import com.blockclover.client.ui.roll.GrimoireRollRules;
import com.blockclover.client.ui.roll.GrimoireRollScreen;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverPages;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.magic.PagePresentation;
import com.blockclover.network.GrimoireRevealPayload;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.rerolls.CloverRerolls;
import com.blockclover.rerolls.RerollState;
import com.blockclover.stats.CloverStats;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.locale.Language;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.Difficulty;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

public final class GrimoireRolesScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final Class<?> SHEET = CloverStatSheetScreen.class;
   private static final Class<?> ROLL = GrimoireRollScreen.class;
   private static final Class<?> REVEAL = GrimoireRevealScreen.class;
   private static final int[][] SIZES = new int[][]{{2560, 1369}, {1920, 1080}, {854, 480}};
   private RerollState savedRerolls;
   private CloverPlayerGrimoire savedBooks;
   private Difficulty savedDifficulty;
   private int savedWidth;
   private int savedHeight;

   @Override
   public String description() {
      return "Grimoire roles: tower card, reroll result and plates (held accept/deny), E menu band, page and tooltip";
   }

   @Override
   public long timeoutSeconds() {
      return 720L;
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
      script.action("setup", GAME, 1.0F, (mc, s) -> {
         this.savedWidth = mc.getWindow().getScreenWidth();
         this.savedHeight = mc.getWindow().getScreenHeight();
         HageQa.onServer(mc, p -> {
            p.resetFallDistance();
            p.setHealth(p.getMaxHealth());
            PagePresentation.clear(p);
            CloverStats.rollIfNeeded(p);
            this.savedRerolls = CloverRerolls.of(p);
            this.savedBooks = CloverPlayerGrimoire.of(p);
            CloverRerolls.set(p, new RerollState(20, 0, 0, false, 0, List.of(), ""));
            return null;
         });
      });
      script.action(
         "words_match_lang",
         GAME,
         0.1F,
         (mc, s) -> {
            Language lang = Language.getInstance();
            StringBuilder bad = new StringBuilder();

            for (String bookx : GrimoireRoles.books()) {
               GrimoireRoles.Role r = GrimoireRoles.of(bookx);
               GrimoireRoleEmblems.Words w = GrimoireRoleEmblems.words(bookx);

               for (String[] kv : new String[][]{{r.nameKey(), w.name()}, {r.kindKey(), w.word()}, {r.lineKey(), w.line()}}) {
                  if (!lang.has(kv[0]) || !lang.getOrDefault(kv[0]).equals(kv[1])) {
                     bad.append(kv[0]).append(' ');
                  }
               }
            }

            HageQa.result(
               s,
               "chip_words_are_lang",
               bad.isEmpty() && GrimoireRoleEmblems.words("no_such_book") == null,
               bad.isEmpty() ? GrimoireRoles.books().size() + " books" : "missing or different: " + bad
            );
         }
      );

      for (int[] size : SIZES) {
         String z = size[0] + "x" + size[1];
         window(script, z, size);
         bind(script, z + "_magna", "magna");

         for (String book : List.of("sekke", "mars")) {
            reveal(script, z, book);
         }

         roll(script, z, "sekke", true);
         roll(script, z, "mars", false);
         script.key(z + "_roll_done", ROLL, 0.3F, 256);
         script.waitFor(z + "_roll_closed", GAME, 0.0F, 5.0F, mc -> mc.gui.screen() == null && !GrimoireRollScreen.showing());
         GrimoireNewBookScenario.settle(script, z + "_roll");
         menu(script, z, "sekke");
         bind(script, z + "_mars", "mars");
         menu(script, z, "mars");
      }

      script.action("restore", GAME, 0.3F, (mc, s) -> {
         GLFW.glfwSetWindowSize(mc.getWindow().handle(), this.savedWidth, this.savedHeight);
         HageQa.onServer(mc, p -> {
            CloverRerolls.set(p, this.savedRerolls);
            CloverRerolls.qaNextRoll(null);
            p.setData(CloverAttachments.BOUND_GRIMOIRES, this.savedBooks);
            CloverPages.refresh(p);
            p.level().getServer().setDifficulty(this.savedDifficulty, true);
            return null;
         });
      });
      script.done(ANY, 1.0F);
   }

   private static void window(ClientAudit.Script script, String z, int[] size) {
      script.action(z + "_window", GAME, 0.2F, (mc, s) -> GLFW.glfwSetWindowSize(mc.getWindow().handle(), size[0], size[1]));
      script.waitFor(z + "_sized", GAME, 0.2F, 5.0F, mc -> mc.getWindow().getWidth() == size[0] && mc.getWindow().getHeight() == size[1]);
   }

   private static void bind(ClientAudit.Script script, String tag, String book) {
      script.action(tag + "_bind", GAME, 0.2F, (mc, s) -> HageQa.onServer(mc, p -> {
         p.setData(CloverAttachments.BOUND_GRIMOIRES, new CloverPlayerGrimoire(List.of(book)));
         CloverPages.refresh(p);
         return null;
      }));
      script.waitFor(tag + "_synced", GAME, 0.2F, 5.0F, mc -> equipped(mc).equals(book));
   }

   private static void reveal(ClientAudit.Script script, String z, String book) {
      String tag = z + "_reveal_" + book;
      script.action(tag + "_sent", GAME, 0.0F, (mc, s) -> HageQa.onServer(mc, p -> {
         PacketDistributor.sendToPlayer(p, GrimoireRevealPayload.forPlayer(p, book, 0.25), new CustomPacketPayload[0]);
         return null;
      }));
      script.waitFor(tag + "_opens", ANY, 0.0F, 5.0F, mc -> GrimoireRevealScreen.showing());
      script.action(tag + "_skip", REVEAL, 0.5F, (mc, s) -> mc.gui.screen().mouseClicked(new MouseButtonEvent(5.0, 5.0, new MouseButtonInfo(0, 0)), false));
      script.waitFor(tag + "_all_shown", REVEAL, 0.3F, 5.0F, mc -> GrimoireRevealScreen.allShown());
      script.check(
         tag + "_role_panel",
         REVEAL,
         0.2F,
         mc -> GrimoireRevealScreen.shown() != null && GrimoireRevealScreen.shown().id().equals(book) && GrimoireRoleEmblems.words(book) != null
      );
      script.capture(tag, REVEAL, 0.6F);
      script.key(tag + "_close", REVEAL, 0.2F, 256);
      script.waitFor(tag + "_closed", ANY, 0.0F, 3.0F, mc -> !GrimoireRevealScreen.due() && mc.gui.screen() == null);
   }

   private static void roll(ClientAudit.Script script, String z, String book, boolean accept) {
      String tag = z + "_roll_" + book;
      if (accept) {
         openSheet(script, tag);
         SheetInputQa.number(script, tag + "_grimoire_key", 0.4F, "grimoire");
         script.waitFor(tag + "_grimoire_tab", SHEET, 0.3F, 5.0F, mc -> sheet(mc).tab().equals("grimoire") && has(mc, "act.roll_grimoire"));
         script.action(tag + "_click_reroll", SHEET, 0.3F, (mc, s) -> {
            GrimoireRerollScreenScenario.next(mc, book);
            click(mc, "act.roll_grimoire");
         });
      } else {
         script.action(tag + "_press_r", ROLL, 0.3F, (mc, s) -> {
            GrimoireRerollScreenScenario.next(mc, book);
            ClientAudit.Script.press(mc, 82);
         });
      }

      script.waitFor(
         tag + "_ceremony",
         ANY,
         0.0F,
         5.0F,
         mc -> mc.gui.screen() instanceof GrimoireRollScreen && GrimoireRollScreen.resultShown() == null && CloverRerolls.of(mc.player).pending().equals(book)
      );
      script.waitFor(tag + "_result_tag_up", ROLL, 0.0F, 30.0F, mc -> {
         GrimoireRollRules.Plan plan = GrimoireRollScreen.plan();
         if (plan != null && !(GrimoireRollScreen.seconds() < Math.min(plan.revealAt() + 0.9, plan.decisionAt() - 0.15))) {
            GrimoireRollScreen.hold(true);
            return true;
         } else {
            return false;
         }
      });
      script.capture(tag + "_result", ROLL, 0.4F);
      script.action(tag + "_clock_on", ROLL, 0.1F, (mc, s) -> GrimoireRollScreen.hold(false));
      script.waitFor(tag + "_altar", ROLL, 0.0F, 30.0F, mc -> GrimoireRollScreen.deciding());
      script.capture(tag + "_plate", ROLL, 0.8F);
      script.action(tag + "_ask", ROLL, 0.2F, (mc, s) -> {
         GrimoireRollScreen.sent();
         ClientAudit.Script.press(mc, accept ? 49 : 51);
      });
      script.waitFor(tag + "_asking", ROLL, 0.2F, 3.0F, mc -> (accept ? "accept" : "deny").equals(GrimoireRollScreen.confirming()));
      script.action(tag + "_hold_enter", ROLL, 0.2F, (mc, s) -> GrimoireRerollScreenScenario.enter(mc, true));
      script.waitFor(tag + "_decided", ROLL, 0.0F, 8.0F, mc -> GrimoireRollScreen.resultReady() && CloverRerolls.of(mc.player).pending().isEmpty());
      script.action(tag + "_release_enter", ROLL, 0.0F, (mc, s) -> GrimoireRerollScreenScenario.enter(mc, false));
      script.check(
         tag + "_result_plate",
         ROLL,
         0.8F,
         mc -> (accept ? "accept" : "deny").equals(GrimoireRollScreen.resultShown())
            && equipped(mc).equals(accept ? book : "sekke")
            && GrimoireRoleEmblems.words(book) != null
      );
      script.capture(tag + (accept ? "_after_accept" : "_after_deny"), ROLL, 0.2F);
   }

   private static void menu(ClientAudit.Script script, String z, String book) {
      String tag = z + "_emenu_" + book;
      openSheet(script, tag);
      SheetInputQa.number(script, tag + "_grimoire_key", 0.4F, "grimoire");
      script.waitFor(tag + "_pages", SHEET, 0.2F, 5.0F, mc -> {
         if (has(mc, "act.grim_pages") && !has(mc, "effect.0.0")) {
            click(mc, "act.grim_pages");
         }

         return sheet(mc).tab().equals("grimoire") && has(mc, "info.role");
      });
      script.capture(tag, SHEET, 0.4F);
      script.action(tag + "_hover_role", SHEET, 0.1F, (mc, s) -> {
         double[] p = at(mc, "info.role");
         sheet(mc).mouseMoved(p[0], p[1]);
      });
      script.capture(tag + "_tip", SHEET, 0.5F);
      script.key(tag + "_close", SHEET, 0.2F, 256);
      script.waitFor(tag + "_closed", GAME, 0.0F, 5.0F, mc -> mc.gui.screen() == null);
   }

   private static void openSheet(ClientAudit.Script script, String tag) {
      script.action(tag + "_tap_e", GAME, 0.3F, (mc, s) -> ClientAudit.Script.tapKey(mc, 69));
      script.waitFor(tag + "_sheet_open", SHEET, 0.0F, 5.0F, mc -> mc.gui.screen() instanceof CloverStatSheetScreen);
   }

   private static String equipped(Minecraft mc) {
      CloverGrimoires.Book book = CloverPlayerGrimoire.owned(mc.player);
      return book == null ? "" : book.id();
   }

   private static CloverStatSheetScreen sheet(Minecraft mc) {
      return (CloverStatSheetScreen)mc.gui.screen();
   }

   private static boolean has(Minecraft mc, String id) {
      return mc.gui.screen() instanceof CloverStatSheetScreen sheet && sheet.paintedRegions().stream().anyMatch(r -> r.id().equals(id));
   }

   private static double[] at(Minecraft mc, String id) {
      CloverStatSheetScreen sheet = sheet(mc);
      StatSheetLayout.Region r = sheet.paintedRegions()
         .stream()
         .filter(x -> x.id().equals(id))
         .findFirst()
         .orElseThrow(() -> new IllegalStateException("no region " + id + " on " + sheet.tab()));
      int[] d = sheet.drawn();
      double gs = mc.getWindow().getGuiScale();
      return new double[]{(d[0] + (r.x() + r.w() / 2.0) * d[2]) / gs, (d[1] + (r.y() + r.h() / 2.0) * d[2]) / gs};
   }

   private static void click(Minecraft mc, String id) {
      double[] p = at(mc, id);
      sheet(mc).mouseMoved(p[0], p[1]);
      sheet(mc).mouseClicked(new MouseButtonEvent(p[0], p[1], new MouseButtonInfo(0, 0)), false);
   }
}
