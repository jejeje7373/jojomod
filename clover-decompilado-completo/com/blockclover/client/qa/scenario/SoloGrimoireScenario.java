package com.blockclover.client.qa.scenario;

import com.blockclover.client.economy.ClientShop;
import com.blockclover.client.magic.unlock.ClientUnlocks;
import com.blockclover.client.magic.unlock.UnlockMoment;
import com.blockclover.client.magic.unlock.UnlockMomentQueue;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestMonthScreen;
import com.blockclover.client.skill.ClientSkills;
import com.blockclover.client.ui.CloverStatSheetScreen;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.client.ui.battle.MoveBarPaint;
import com.blockclover.client.ui.paint.GrimoireBagData;
import com.blockclover.client.ui.paint.StatSheetLayout;
import com.blockclover.client.ui.relic.RelicChoiceScreen;
import com.blockclover.client.ui.roll.GrimoireRollScreen;
import com.blockclover.client.ui.skilltree.SkillTreeScreen;
import com.blockclover.economy.ShopService;
import com.blockclover.economy.Wallet;
import com.blockclover.economy.WalletState;
import com.blockclover.magic.CloverGrimoireItem;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverPages;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.magic.MovePicks;
import com.blockclover.magic.UnlockMarks;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.rerolls.CloverRerolls;
import com.blockclover.rerolls.RerollState;
import com.blockclover.skill.CloverSkills;
import com.blockclover.skill.SkillSave;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;

public final class SoloGrimoireScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final Class<?> SHEET = CloverStatSheetScreen.class;
   private static final String PICK = "act.choose_grimoire";
   private static final RerollState STOCK = new RerollState(2, 1, 1, true, 2, List.of("luck", ""), "");
   private SoloGrimoireScenario.Saved saved;

   @Override
   public String description() {
      return "Private world, choose from eleven books via E, check skills and battle bar twice with no spending";
   }

   @Override
   public void build(ClientAudit.Script script) {
      script.waitFor(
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
               && !UnlockMoment.active()
               && UnlockMomentQueue.queue().isEmpty();
         }
      );
      script.action(
         "tower_book_and_nonempty_bag",
         GAME,
         0.0F,
         (mc, log) -> HageQa.onServer(
            mc,
            p -> {
               MinecraftServer server = p.level().getServer();
               if (CloverRerolls.privateWorld(server) && server.isSingleplayerOwner(p.nameAndId())) {
                  this.saved = new SoloGrimoireScenario.Saved(
                     CloverPlayerGrimoire.of(p),
                     CloverRerolls.of(p),
                     Wallet.state(p),
                     CloverSkills.saveOf(p),
                     (UnlockMarks)p.getData(CloverAttachments.UNLOCK_MARKS),
                     (MovePicks)p.getData(CloverAttachments.MOVE_PICKS),
                     p.getMainHandItem().copy(),
                     p.gameMode(),
                     p.isInvulnerable(),
                     CloverSkills.runtimeOverride()
                  );
                  if (p.isSpectator()) {
                     p.setGameMode(GameType.SURVIVAL);
                  }

                  p.setInvulnerable(true);
                  if (this.saved.held().getItem() instanceof CloverGrimoireItem) {
                     p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                  }

                  CloverSkills.setRuntimeOverride(true);
                  p.setData(CloverAttachments.REROLLS, STOCK);
                  p.setData(CloverAttachments.UNLOCK_MARKS, UnlockMarks.NONE);
                  p.setData(CloverAttachments.BOUND_GRIMOIRES, new CloverPlayerGrimoire(List.of("sekke")));
                  CloverPages.refresh(p);
                  CloverSkills.syncOwner(p, List.of(), "");
                  ShopService.sendState(p);
                  return null;
               } else {
                  throw new IllegalStateException("Requires a private integrated world");
               }
            }
         )
      );
      script.waitFor("private_host_synced", GAME, 0.0F, 10.0F, mc -> this.synced(mc, "sekke"));
      this.select(script, "inventory", "magna");
      this.select(script, "grimoire", "heath");
      script.action("restore", GAME, 0.2F, (mc, log) -> this.restore(mc));
      script.done(GAME, 0.3F);
   }

   private void select(ClientAudit.Script script, String tab, String book) {
      GrimoireBagScenario.openSheet(script, book);
      SheetInputQa.number(script, book + "_tab", 0.3F, tab);
      boolean inventory = tab.equals("inventory");
      if (!inventory) {
         script.waitFor(book + "_bag_button", SHEET, 0.0F, 5.0F, mc -> GrimoireBagScenario.has(mc, "act.grim_bag"));
         script.action(book + "_bag", SHEET, 0.2F, (mc, log) -> GrimoireBagScenario.click(mc, "act.grim_bag"));
      }

      script.waitFor(
         book + "_private_controls",
         SHEET,
         0.2F,
         5.0F,
         mc -> GrimoireBagScenario.has(mc, "act.choose_grimoire")
            && noGrimoireRoll(mc)
            && (
               inventory
                  ? GrimoireBagScenario.has(mc, "store.race_reroll")
                     && GrimoireBagScenario.has(mc, "store.status_reroll")
                     && GrimoireBagScenario.has(mc, "act.roll_race")
                     && GrimoireBagScenario.has(mc, "act.roll_status")
                  : GrimoireBagScenario.has(mc, "bagslot.0") && GrimoireBagScenario.has(mc, "store.slot")
            )
      );
      script.capture(book + "_from_" + tab, SHEET, 0.4F);
      script.action(book + "_open_picker", SHEET, 0.5F, (mc, log) -> GrimoireBagScenario.click(mc, "act.choose_grimoire"));
      script.waitFor(book + "_picker_ready", SHEET, 0.0F, 5.0F, mc -> GrimoireBagScenario.has(mc, "choose." + book));
      script.action(
         book + "_all_choices",
         SHEET,
         0.1F,
         (mc, log) -> {
            Set<String> expected = GrimoireBagData.tiers().stream().flatMap(t -> t.books().stream()).collect(Collectors.toSet());
            List<String> choices = sheet(mc)
               .paintedRegions()
               .stream()
               .map(StatSheetLayout.Region::id)
               .filter(id -> id.startsWith("choose."))
               .map(id -> id.substring("choose.".length()))
               .toList();
            HageQa.result(
               log,
               book + "_eleven_no_roll",
               expected.size() == 11 && choices.size() == 11 && choices.containsAll(expected) && noGrimoireRoll(mc),
               choices.toString()
            );
            sheet(mc).mouseMoved(-1.0, -1.0);
         }
      );
      script.capture(book + "_picker", SHEET, 0.3F);
      script.action(book + "_click", SHEET, 0.4F, (mc, log) -> GrimoireBagScenario.click(mc, "choose." + book));
      script.waitFor(
         book + "_equipped",
         SHEET,
         0.0F,
         8.0F,
         mc -> sheet(mc).tab().equals(tab) && !GrimoireBagScenario.has(mc, "choose." + book) && this.synced(mc, book) && noGrimoireRoll(mc)
      );
      script.action(
         book + "_authoritative",
         SHEET,
         0.1F,
         (mc, log) -> HageQa.onServer(
            mc,
            p -> {
               HageQa.result(
                  log,
                  book + "_equipped_free",
                  CloverPlayerGrimoire.is(p, book)
                     && book.equals(CloverSkills.equippedBookId(p))
                     && STOCK.equals(CloverRerolls.of(p))
                     && this.saved.wallet().equals(Wallet.state(p)),
                  "active=" + CloverSkills.equippedBookId(p) + " rolls and bag=" + CloverRerolls.of(p) + " balance=" + Wallet.state(p).premium()
               );
               return null;
            }
         )
      );
      if (inventory) {
         SheetInputQa.number(script, book + "_grimoire_tab", 0.2F, "grimoire");
      }

      script.waitFor(
         book + "_page_controls",
         SHEET,
         0.0F,
         5.0F,
         mc -> GrimoireBagScenario.has(mc, "act.skill_tree") && book.equals(sheet(mc).drawnBook()) && noGrimoireRoll(mc)
      );
      script.action(book + "_open_skills", SHEET, 0.2F, (mc, log) -> GrimoireBagScenario.click(mc, "act.skill_tree"));
      script.waitFor(
         book + "_skill_tree",
         SkillTreeScreen.class,
         0.0F,
         6.0F,
         mc -> mc.gui.screen() instanceof SkillTreeScreen tree
            && book.equals(tree.openBookId())
            && tree.regions().stream().anyMatch(r -> r.id().startsWith("node."))
      );
      script.capture(book + "_skills", SkillTreeScreen.class, 0.3F);
      script.key(book + "_exit_tree", SkillTreeScreen.class, 0.5F, 256);
      script.waitFor(book + "_back", SHEET, 0.0F, 5.0F, mc -> GrimoireBagScenario.has(mc, "tab.grimoire"));
      GrimoireBagScenario.closeSheet(script, book, 0.2F);
      script.action(book + "_battle", GAME, 0.2F, (mc, log) -> {
         if (!BattleMode.on()) {
            ClientAudit.Script.tapKey(mc, BattleMode.KEY);
         }
      });
      script.waitFor(
         book + "_bar_painted",
         GAME,
         0.0F,
         8.0F,
         mc -> BattleMode.on()
            && BattleMode.drawnOpening() == 6.0
            && BattleMode.bar() != null
            && book.equals(BattleMode.bar().look().id())
            && BattleMode.bar().slots().size() == 9
            && firstMove(book).equals(BattleMode.bar().slots().getFirst().icon())
            && BattleMode.bar().slots().getFirst().tint() != MoveBarPaint.Tint.LOCKED
      );
      script.action(
         book + "_slot_one",
         GAME,
         0.1F,
         (mc, log) -> HageQa.result(log, book + "_bar", this.synced(mc, book), BattleMode.bar().look().id() + " " + BattleMode.bar().slots().getFirst().icon())
      );
      script.capture(book + "_bar", GAME, 0.4F);
      script.action(book + "_leave_battle", GAME, 0.6F, (mc, log) -> ClientAudit.Script.tapKey(mc, BattleMode.KEY));
      script.waitFor(book + "_normal_mode", GAME, 0.0F, 5.0F, mc -> !BattleMode.on());
   }

   private static String firstMove(String book) {
      return CloverGrimoires.book(book).moves().getFirst().id();
   }

   private static CloverStatSheetScreen sheet(Minecraft mc) {
      return (CloverStatSheetScreen)mc.gui.screen();
   }

   private static boolean noGrimoireRoll(Minecraft mc) {
      return !GrimoireRollScreen.showing()
         && !GrimoireBagScenario.has(mc, "act.roll_grimoire")
         && !GrimoireBagScenario.has(mc, "store.grimoire_reroll")
         && sheet(mc).paintedRegions().stream().noneMatch(r -> r.id().startsWith("grimtier."));
   }

   private boolean synced(Minecraft mc, String book) {
      return ClientSkills.enabled()
         && book.equals(ClientSkills.equippedBook())
         && CloverPlayerGrimoire.is(mc.player, book)
         && book.equals(ClientUnlocks.locks(mc.player).book())
         && STOCK.equals(CloverRerolls.of(mc.player))
         && ClientShop.state() != null
         && this.saved.wallet().equals(ClientShop.state().wallet());
   }

   private void restore(Minecraft mc) throws Exception {
      HageQa.onServer(mc, p -> {
         CloverSkills.setRuntimeOverride(this.saved.skillsOverride());
         p.setData(CloverSkills.SKILL_SAVE, this.saved.skills());
         p.setData(CloverAttachments.BOUND_GRIMOIRES, this.saved.books());
         p.setData(CloverAttachments.REROLLS, this.saved.rolls());
         p.setData(CloverAttachments.UNLOCK_MARKS, this.saved.marks());
         p.setData(CloverAttachments.MOVE_PICKS, this.saved.picks());
         if (this.saved.held().getItem() instanceof CloverGrimoireItem) {
            p.setItemInHand(InteractionHand.MAIN_HAND, this.saved.held());
         }

         if (p.gameMode() != this.saved.mode()) {
            p.setGameMode(this.saved.mode());
         }

         p.setInvulnerable(this.saved.invulnerable());
         CloverPages.refresh(p);
         CloverSkills.syncOwner(p, List.of(), "");
         ShopService.sendState(p);
         return null;
      });
      this.saved = null;
   }

   @Override
   public void cleanup(Minecraft mc) {
      if (this.saved != null && mc.getSingleplayerServer() != null) {
         try {
            this.restore(mc);
         } catch (Exception var3) {
            throw new IllegalStateException("Could not restore the QA player's books", var3);
         }
      }
   }

   private record Saved(
      CloverPlayerGrimoire books,
      RerollState rolls,
      WalletState wallet,
      SkillSave skills,
      UnlockMarks marks,
      MovePicks picks,
      ItemStack held,
      GameType mode,
      boolean invulnerable,
      Boolean skillsOverride
   ) {
   }
}
