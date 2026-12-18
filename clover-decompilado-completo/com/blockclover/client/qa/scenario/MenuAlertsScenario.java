package com.blockclover.client.qa.scenario;

import com.blockclover.client.appearance.ClientAppearances;
import com.blockclover.client.economy.ClientShop;
import com.blockclover.client.magic.unlock.ClientUnlocks;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestMonthScreen;
import com.blockclover.client.skill.ClientSkills;
import com.blockclover.client.ui.CloverStatSheetScreen;
import com.blockclover.client.ui.customize.CustomizeScreen;
import com.blockclover.client.ui.paint.StatSheetLayout;
import com.blockclover.client.ui.relic.RelicChoiceScreen;
import com.blockclover.magic.CloverGrimoireItem;
import com.blockclover.magic.CloverPages;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.magic.MovePicks;
import com.blockclover.magic.UnlockMarks;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.skill.CloverSkills;
import com.blockclover.skill.SkillSave;
import com.blockclover.stats.CloverStats;
import com.blockclover.stats.PlayerStats;
import com.blockclover.stats.StatPoints;
import com.blockclover.stats.StatTutorial;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.glfw.GLFW;

public final class MenuAlertsScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final Class<?> SHEET = CloverStatSheetScreen.class;
   private static final Class<?> EDIT = CustomizeScreen.class;
   private MenuAlertsScenario.Saved saved;
   private int small;
   private int initialGold;
   private boolean shimmer;

   @Override
   public String description() {
      return "Gold Outfits actions on both pages and pulsing red alerts for training and skill points";
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.waitFor(
         "arrival",
         ClientAudit.AnyScreen.class,
         0.0F,
         35.0F,
         mc -> {
            Screen screen = mc.gui.screen();
            if (screen instanceof DeathScreen && mc.player != null) {
               mc.player.respawn();
            }

            if (screen instanceof RelicChoiceScreen || screen instanceof QuestMonthScreen) {
               screen.onClose();
            }

            return screen == null
               && mc.player != null
               && mc.player.isAlive()
               && mc.player.tickCount >= 20
               && ClientAppearances.stored(mc.player.getUUID()) != null;
         }
      );
      s.action(
         "one_training_point_and_equipped_book",
         GAME,
         0.0F,
         (mc, log) -> {
            GLFW.glfwSetWindowSize(mc.getWindow().handle(), 1920, 1080);
            ClientShop.setVisitedDayOverride(Long.MIN_VALUE);
            HageQa.onServer(
               mc,
               p -> {
                  this.saved = new MenuAlertsScenario.Saved(
                     CloverStats.stats(p),
                     StatTutorial.state(p),
                     CloverPlayerGrimoire.of(p),
                     (UnlockMarks)p.getData(CloverAttachments.UNLOCK_MARKS),
                     (MovePicks)p.getData(CloverAttachments.MOVE_PICKS),
                     CloverSkills.saveOf(p),
                     CloverSkills.runtimeOverride(),
                     p.getMainHandItem().copy()
                  );
                  if (this.saved.hand().getItem() instanceof CloverGrimoireItem) {
                     p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                  }

                  StatTutorial.reset(p, 2);
                  PlayerStats stats = this.saved.stats().withProgress(10, 0L).withTrained(StatPoints.ZERO);
                  int allocated = stats.unspent(CloverStats.table()) - 1;
                  int each = allocated / 3;
                  CloverStats.set(p, stats.withTrained(new StatPoints(each, each, allocated - 2 * each)));
                  CloverSkills.setRuntimeOverride(true);
                  p.setData(CloverSkills.SKILL_SAVE, SkillSave.EMPTY);
                  p.setData(CloverAttachments.UNLOCK_MARKS, UnlockMarks.NONE);
                  p.setData(CloverAttachments.BOUND_GRIMOIRES, new CloverPlayerGrimoire(List.of("magna")));
                  CloverPages.refresh(p);
                  CloverSkills.syncOwner(p, List.of(), "");
                  return null;
               }
            );
         }
      );
      s.waitFor(
         "synced",
         GAME,
         0.0F,
         10.0F,
         mc -> CloverStats.stats(mc.player).unspent(CloverStats.table()) == 1
            && ClientSkills.pointsUnspent() > 0
            && ClientUnlocks.locks(mc.player).book().equals("magna")
      );
      GrimoireBagScenario.openSheet(s, "alerts");
      s.waitFor("small_alert", SHEET, 0.0F, 5.0F, mc -> {
         CloverStatSheetScreen sheet = sheet(mc);
         if (GrimoireBagScenario.has(mc, "tab.stages") && sheet.outfitsFresh() && GrimoireBagScenario.has(mc, "outfits")) {
            this.small = redHeight(sheet, "tab.status");
            if (this.small >= 5 && this.small <= 8) {
               this.initialGold = gold(sheet);
               s.captureFrame(mc, "menu_small");
               return true;
            } else {
               return false;
            }
         } else {
            return false;
         }
      });
      s.waitFor(
         "large_alert",
         SHEET,
         0.7F,
         5.0F,
         mc -> {
            CloverStatSheetScreen sheet = sheet(mc);
            int now = gold(sheet);
            this.shimmer = this.shimmer | now != this.initialGold;
            int large = redHeight(sheet, "tab.status");
            if (large >= this.small + 2 && large >= 10 && this.shimmer) {
               s.captureFrame(mc, "menu_large");
               HageQa.result(
                  s,
                  "pulse_and_shimmer",
                  this.initialGold > 30 && now > 30 && redHeight(sheet, "tab.grimoire") > 0,
                  "Status red height " + this.small + " to " + large + " texels, Outfits gold area " + this.initialGold + " to " + now
               );
               return true;
            } else {
               return false;
            }
         }
      );
      s.key("stage_last_point", SHEET, 0.1F, 262);
      s.waitFor(
         "only_skill_alert_remains",
         SHEET,
         0.3F,
         5.0F,
         mc -> sheet(mc).pending().sum() == 1 && redHeight(sheet(mc), "tab.status") == 0 && redHeight(sheet(mc), "tab.grimoire") > 0
      );
      s.key("undo", SHEET, 0.0F, 259);
      s.waitFor("training_alert_returns", SHEET, 0.2F, 5.0F, mc -> redHeight(sheet(mc), "tab.status") > 0);
      s.action("grimoire", SHEET, 0.0F, (mc, log) -> GrimoireBagScenario.click(mc, "tab.grimoire"));
      s.waitFor("tree_alert", SHEET, 0.3F, 5.0F, mc -> GrimoireBagScenario.has(mc, "act.skill_tree") && redHeight(sheet(mc), "act.skill_tree") > 0);
      s.capture("grimoire", SHEET, 0.2F);
      s.action("edit", SHEET, 0.3F, (mc, log) -> GrimoireBagScenario.click(mc, "edit"));
      s.waitFor(
         "edit_ready",
         EDIT,
         0.2F,
         15.0F,
         mc -> mc.gui.screen() instanceof CustomizeScreen screen
            && screen.drawn()
            && screen.view().regions().stream().anyMatch(r -> r.id().equals("tab.outfits"))
      );
      s.capture("edit_a", EDIT, 0.1F);
      s.capture("edit_b", EDIT, 0.9F);
      s.action("open_outfits", EDIT, 1.0F, (mc, log) -> CustomizeScenario.click(mc, "tab.outfits"));
      s.waitFor(
         "shelf_visited",
         EDIT,
         0.3F,
         10.0F,
         mc -> mc.gui.screen() instanceof CustomizeScreen screen && screen.view().inShop() && !ClientShop.isOutfitsFreshToday()
      );
      s.key("back", EDIT, 0.0F, 256);
      s.waitFor("visited_button", SHEET, 0.3F, 5.0F, mc -> GrimoireBagScenario.has(mc, "outfits") && !sheet(mc).outfitsFresh() && gold(sheet(mc)) > 30);
      s.capture("menu_visited", SHEET, 0.1F);
      GrimoireBagScenario.closeSheet(s, "alerts", 0.2F);
      s.action("restore", GAME, 0.0F, (mc, log) -> this.cleanup(mc));
      s.done(GAME, 0.3F);
   }

   private static CloverStatSheetScreen sheet(Minecraft mc) {
      return (CloverStatSheetScreen)mc.gui.screen();
   }

   private static StatSheetLayout.Region region(CloverStatSheetScreen sheet, String id) {
      return sheet.paintedRegions().stream().filter(r -> r.id().equals(id)).findFirst().orElseThrow();
   }

   private static int redHeight(CloverStatSheetScreen sheet, String id) {
      StatSheetLayout.Region r = region(sheet, id);
      int first = 20;
      int last = -20;

      for (int y = -8; y <= 9; y++) {
         for (int x = -11; x <= 2; x++) {
            int c = sheet.texel(r.x() + r.w() + x, r.y() + y);
            if ((c >> 16 & 0xFF) >= 190 && (c >> 8 & 0xFF) < 110 && (c & 0xFF) < 105) {
               first = Math.min(y, first);
               last = y;
               break;
            }
         }
      }

      return Math.max(0, last - first + 1);
   }

   private static int gold(CloverStatSheetScreen sheet) {
      StatSheetLayout.Region r = region(sheet, "outfits");
      int count = 0;

      for (int y = r.y() + 2; y < r.y() + r.h() - 2; y++) {
         for (int x = r.x() + 2; x < r.x() + r.w() - 2; x++) {
            int c = sheet.texel(x, y);
            if ((c >> 16 & 0xFF) > 220 && (c >> 8 & 0xFF) >= 155 && (c & 0xFF) < 110) {
               count++;
            }
         }
      }

      return count;
   }

   @Override
   public void cleanup(Minecraft mc) {
      ClientShop.setVisitedDayOverride(null);
      if (this.saved != null && mc.getSingleplayerServer() != null) {
         try {
            HageQa.onServer(mc, p -> {
               CloverSkills.setRuntimeOverride(this.saved.override());
               p.setData(CloverSkills.SKILL_SAVE, this.saved.skills());
               p.setData(CloverAttachments.BOUND_GRIMOIRES, this.saved.books());
               p.setData(CloverAttachments.UNLOCK_MARKS, this.saved.marks());
               p.setData(CloverAttachments.MOVE_PICKS, this.saved.picks());
               if (this.saved.hand().getItem() instanceof CloverGrimoireItem) {
                  p.setItemInHand(InteractionHand.MAIN_HAND, this.saved.hand());
               }

               CloverStats.set(p, this.saved.stats());
               StatTutorial.reset(p, this.saved.tutorial());
               CloverPages.refresh(p);
               CloverSkills.syncOwner(p, List.of(), "");
               return null;
            });
            this.saved = null;
         } catch (Exception var3) {
            throw new IllegalStateException("Failed to restore the QA player", var3);
         }
      }
   }

   private record Saved(
      PlayerStats stats, int tutorial, CloverPlayerGrimoire books, UnlockMarks marks, MovePicks picks, SkillSave skills, Boolean override, ItemStack hand
   ) {
   }
}
