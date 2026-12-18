package com.blockclover.client.qa.scenario;

import com.blockclover.ceremony.CeremonyProgress;
import com.blockclover.ceremony.CeremonySite;
import com.blockclover.ceremony.CloverCeremony;
import com.blockclover.ceremony.GrimoirePoolRules;
import com.blockclover.client.magic.unlock.ClientUnlocks;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.ui.reveal.GrimoireRevealPaint;
import com.blockclover.client.ui.reveal.GrimoireRevealScreen;
import com.blockclover.combat.CloverLuckCombat;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverMovePickRules;
import com.blockclover.magic.CloverPages;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.magic.GrimoirePathRules;
import com.blockclover.magic.PageLocks;
import com.blockclover.magic.UnlockMarks;
import com.blockclover.network.CeremonyActionPayload;
import com.blockclover.quest.CloverQuests;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.QuestSave;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.stats.CloverStats;
import com.blockclover.stats.PlayerStats;
import java.util.List;
import java.util.Set;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.storage.PrimaryLevelData;

public final class TowerRollUnlocksScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final Class<?> REVEAL = GrimoireRevealScreen.class;
   private boolean commands;
   private CeremonyProgress ceremony;
   private CeremonyProgress extra;
   private CloverPlayerGrimoire collection;
   private PlayerStats stats;
   private UnlockMarks marks;
   private String savedStory;
   private ItemStack hand;
   private GameType gameMode;

   @Override
   public String description() {
      return "Survival operator tower handoff, all rollable starters, duplicate Luck reveal and earned page gates";
   }

   @Override
   public void build(ClientAudit.Script s) {
      this.stageFreshTower(s);
      testPool(s);
      this.restore(s);
      s.done(ANY, 0.5F);
   }

   void stageFreshTower(ClientAudit.Script s) {
      s.action("stage_survival_host", GAME, 1.0F, (mc, log) -> {
         HageQa.onServer(mc, p -> {
            PrimaryLevelData data = (PrimaryLevelData)p.level().getServer().getWorldData();
            this.commands = data.isAllowCommands();
            data.setAllowCommands(true);
            this.gameMode = p.gameMode.getGameModeForPlayer();
            this.ceremony = CloverCeremony.progress(p);
            this.extra = CloverCeremony.extraAward(p);
            this.collection = CloverPlayerGrimoire.of(p);
            this.marks = (UnlockMarks)p.getData(CloverAttachments.UNLOCK_MARKS);
            this.stats = CloverStats.stats(p);
            this.hand = p.getMainHandItem().copy();
            this.savedStory = ((QuestSave)p.getData(CloverQuests.QUEST_SAVE)).json().toString();
            CloverCeremony.qaRestore(p, CeremonyProgress.NEW);
            p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            p.removeData(CloverAttachments.BOUND_GRIMOIRES);
            p.removeData(CloverAttachments.UNLOCK_MARKS);
            QuestQa.reset(p);
            CloverStats.setLevel(p, 1);
            return null;
         });
         HageQa.teleport(mc, CeremonySite.MARK.x, CeremonySite.MARK.y, CeremonySite.MARK.z, -90.0F, 0.0F, GameType.SURVIVAL);
      });
      s.waitFor("tower_loaded", GAME, 0.0F, 60.0F, HageQa.settled(CeremonySite.MARK.x, CeremonySite.MARK.z, 2));
   }

   private static void testPool(ClientAudit.Script s) {
      luckReceipt(s, false);

      for (GrimoirePoolRules.Entry entry : GrimoirePoolRules.pool()) {
         String id = entry.id();
         s.action(
            "server_" + id,
            GAME,
            0.0F,
            (mc, log) -> HageQa.onServer(
               mc,
               p -> {
                  CloverGrimoires.Book book = CloverGrimoires.book(id);
                  CloverPlayerGrimoire.acquire(p, book);
                  CloverPlayerGrimoire.bind(p, book);
                  String first = GrimoirePathRules.steps(id).getFirst().move();
                  boolean ok = p.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER)
                     && p.gameMode.getGameModeForPlayer() == GameType.SURVIVAL
                     && CloverPages.unlocked(p, first)
                     && (first.equals(book.mode()) || book.move() != null && first.equals(book.move().id()));

                  for (int i = 0; i < book.moves().size(); i++) {
                     String move = book.moves().get(i).id();
                     if (!move.equals(first)) {
                        ok &= !CloverPages.unlocked(p, move) && CloverPages.pick(p, i) == CloverMovePickRules.Refusal.LOCKED && !CloverPages.cast(p, i);
                     }
                  }

                  if (book.mode() != null) {
                     ok &= CloverPages.unlocked(p, book.mode()) == first.equals(book.mode());
                  }

                  if (id.equals("luck")) {
                     ok &= !CloverLuckCombat.toggleFullCharge(p);
                  }

                  HageQa.result(log, id + "_only_starter", ok, first);
                  return null;
               }
            )
         );
         s.waitFor(
            "owner_" + id,
            GAME,
            0.0F,
            8.0F,
            mc -> {
               CloverGrimoires.Book book = CloverGrimoires.book(id);
               PageLocks locks = ClientUnlocks.locks(mc.player);
               if (!id.equals(locks.book())) {
                  return false;
               } else {
                  String first = GrimoirePathRules.steps(id).getFirst().move();
                  return book.moves().stream().allMatch(m -> CloverPages.unlocked(mc.player, m.id()) == m.id().equals(first))
                     && (book.mode() == null || CloverPages.unlocked(mc.player, book.mode()) == book.mode().equals(first));
               }
            }
         );
      }

      s.action("equip_magna_before_luck_duplicate", GAME, 0.0F, (mc, log) -> HageQa.onServer(mc, p -> {
         CloverPlayerGrimoire.bind(p, CloverGrimoires.book("magna"));
         return null;
      }));
      s.waitFor("magna_equipped", GAME, 0.0F, 5.0F, mc -> ClientUnlocks.locks(mc.player).book().equals("magna"));
      luckReceipt(s, true);
      s.action(
         "earned_requirements",
         GAME,
         0.0F,
         (mc, log) -> HageQa.onServer(
            mc,
            p -> {
               CloverPlayerGrimoire.bind(p, CloverGrimoires.book("luck"));
               p.setGameMode(GameType.CREATIVE);
               CloverStats.setLevel(p, 22);
               HageQa.result(
                  log,
                  "creative_level_only_still_locked",
                  !CloverPages.unlocked(p, "luck_thunder_god_gloves") && !CloverPages.unlocked(p, "luck_thunderclap_crumbling_orb"),
                  "level 22 before the first lesson"
               );
               p.setGameMode(GameType.SURVIVAL);
               QuestQa.complete(p, "prelude/m4");
               CloverStats.setLevel(p, 3);
               HageQa.result(log, "quest_only_still_locked", !CloverPages.unlocked(p, "luck_thunder_god_gloves"), "lesson at level 3");
               CloverStats.setLevel(p, 4);
               HageQa.result(log, "level_and_lesson_open_gloves", CloverPages.unlocked(p, "luck_thunder_god_gloves"), "lesson at level 4");
               CloverStats.setLevel(p, 11);
               HageQa.result(log, "blitz_waits_for_west_portal", !CloverPages.unlocked(p, "luck_lightning_blitz"), "level 11 before West Portal");
               QuestQa.complete(p, "journey/west_portal");
               HageQa.result(
                  log,
                  "blitz_opens_after_portal",
                  CloverPages.unlocked(p, "luck_lightning_blitz") && !CloverPages.unlocked(p, "luck_mana_sense_flicker"),
                  "West Portal complete"
               );
               return null;
            }
         )
      );
      s.waitFor(
         "earned_pages_synced",
         ANY,
         0.0F,
         8.0F,
         mc -> CloverPages.unlocked(mc.player, "luck_lightning_blitz") && !CloverPages.unlocked(mc.player, "luck_mana_sense_flicker")
      );
   }

   void restore(ClientAudit.Script s) {
      s.action("restore", ANY, 0.0F, (mc, log) -> HageQa.onServer(mc, p -> {
         p.teleportTo(p.level().getServer().overworld(), 0.5, -60.0, 0.5, Set.of(), 0.0F, 0.0F, true);
         CloverCeremony.qaRestore(p, this.ceremony, this.extra);
         QuestQa.load(p, this.savedStory);
         p.setItemInHand(InteractionHand.MAIN_HAND, this.hand);
         p.setData(CloverAttachments.BOUND_GRIMOIRES, this.collection);
         p.setData(CloverAttachments.UNLOCK_MARKS, this.marks);
         CloverStats.set(p, this.stats);
         p.setGameMode(this.gameMode);
         ((PrimaryLevelData)p.level().getServer().getWorldData()).setAllowCommands(this.commands);
         CloverPages.refresh(p);
         return null;
      }));
   }

   static void openReceipt(ClientAudit.Script s, String label, String bookId, boolean duplicate) {
      s.action(label + "_" + bookId + "_ceremony", GAME, 0.0F, (mc, log) -> HageQa.onServer(mc, p -> {
         CeremonyProgress reserved = CeremonyProgress.NEW.converse().reserve(GrimoirePoolRules.entry(bookId));
         if (duplicate) {
            CloverCeremony.qaRestore(p, CloverCeremony.progress(p), reserved);
         } else {
            CloverCeremony.qaRestore(p, reserved);
         }

         CloverCeremony.action(p, new CeremonyActionPayload(3, -1L));
         return null;
      }));
      s.waitFor(label + "_reveal", ANY, 0.0F, 60.0F, mc -> GrimoireRevealScreen.showing());
      s.action(label + "_show_all", REVEAL, 0.3F, (mc, log) -> ClientAudit.Script.press(mc, 32));
      s.waitFor(label + "_ready", REVEAL, 0.0F, 5.0F, mc -> GrimoireRevealScreen.allShown());
   }

   private static void luckReceipt(ClientAudit.Script s, boolean duplicate) {
      String label = duplicate ? "duplicate" : "first";
      openReceipt(s, label, "luck", duplicate);
      s.check(
         label + "_luck_requirements",
         REVEAL,
         0.0F,
         mc -> {
            GrimoireRevealPaint.Book book = GrimoireRevealScreen.shown();
            List<GrimoireRevealPaint.Move> pages = book.spells();
            return book.id().equals("luck")
               && ClientUnlocks.locks(mc.player).book().equals(duplicate ? "magna" : "luck")
               && pages.stream().filter(m -> !m.locked()).map(GrimoireRevealPaint.Move::icon).toList().equals(List.of("luck_thunder_god_boots"))
               && pages.size() == 5
               && pages.get(1).needs().getFirst().text().contains("4")
               && pages.get(2).needs().get(1).text().contains("WEST PORTAL");
         }
      );
      s.capture(label + "_luck_requirements", REVEAL, 0.3F);
      closeReceipt(s, label);
   }

   static void closeReceipt(ClientAudit.Script s, String label) {
      s.action(label + "_close", REVEAL, 0.0F, (mc, log) -> ClientAudit.Script.press(mc, 256));
      s.waitFor(label + "_closed", GAME, 0.0F, 5.0F, mc -> !GrimoireRevealScreen.showing());
   }
}
