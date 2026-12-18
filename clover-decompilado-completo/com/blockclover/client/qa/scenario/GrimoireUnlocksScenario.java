package com.blockclover.client.qa.scenario;

import com.blockclover.client.magic.ClientModes;
import com.blockclover.client.magic.unlock.ClientUnlocks;
import com.blockclover.client.magic.unlock.UnlockMoment;
import com.blockclover.client.magic.unlock.UnlockMomentQueue;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.ui.CloverStatSheetScreen;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.client.ui.battle.UnlockBarPaint;
import com.blockclover.client.ui.reveal.GrimoireRevealPaint;
import com.blockclover.client.ui.reveal.GrimoireRevealScreen;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverModeService;
import com.blockclover.magic.CloverMovePickRules;
import com.blockclover.magic.CloverPages;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.magic.UnlockMarks;
import com.blockclover.network.GrimoireRevealPayload;
import com.blockclover.quest.QuestRules;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.QuestState;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.stats.CloverMana;
import com.blockclover.stats.CloverStats;
import java.util.List;
import java.util.function.Function;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.network.PacketDistributor;

public final class GrimoireUnlocksScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final Class<?> SHEET = CloverStatSheetScreen.class;
   private static final String M4 = "prelude/m4";
   private static final String FIREBALL = "magna_exploding_fireball";
   private static final String BUCKSHOT = "magna_exploding_buckshot";
   private int level;
   private boolean m4Done;

   @Override
   public String description() {
      return "Grimoire unlocks: page 1 only, needs tag, unlock queued in a fight, NEW until cast, Asta's sword on key 1";
   }

   @Override
   public long timeoutSeconds() {
      return 180L;
   }

   private static <T> T server(Minecraft mc, Function<ServerPlayer, T> work) {
      try {
         return HageQa.onServer(mc, work);
      } catch (Exception var3) {
         throw new IllegalStateException(var3);
      }
   }

   private static QuestState story(ServerPlayer p) {
      QuestState state = QuestService.state(p);
      if (state == null) {
         throw new IllegalStateException("the story is off in this world");
      } else {
         return state;
      }
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.action("stage", GAME, 1.0F, (mc, log) -> server(mc, p -> {
         p.setGameMode(GameType.SURVIVAL);
         this.level = CloverStats.stats(p).level();
         this.m4Done = QuestRules.isDone(story(p), "prelude/m4");
         story(p).flags.remove(QuestRules.doneFlag("prelude/m4"));
         CloverStats.setLevel(p, 1);
         p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
         p.removeData(CloverAttachments.BOUND_GRIMOIRES);
         p.setData(CloverAttachments.UNLOCK_MARKS, UnlockMarks.NONE);
         CloverPlayerGrimoire.bind(p, CloverGrimoires.book("magna"));
         CloverMana.fill(p);
         p.connection.teleport(p.getX(), p.getY(), p.getZ(), p.getYRot(), 15.0F);
         return null;
      }));
      s.waitFor(
         "magna_synced",
         GAME,
         0.0F,
         5.0F,
         mc -> "magna".equals(ClientUnlocks.locks(mc.player).book())
            && !CloverPages.unlocked(mc.player, "magna_exploding_buckshot")
            && CloverPages.unlocked(mc.player, "magna_exploding_fireball")
      );
      s.action(
         "server_locks",
         GAME,
         0.0F,
         (mc, log) -> server(
            mc,
            p -> {
               HageQa.result(log, "page2_pick_refused", CloverPages.pick(p, 1) == CloverMovePickRules.Refusal.LOCKED, "pick 2");
               HageQa.result(log, "page2_cast_refused", !CloverPages.cast(p, 1), "cast 2");
               HageQa.result(
                  log,
                  "no_moment_for_the_first_page",
                  ((UnlockMarks)p.getData(CloverAttachments.UNLOCK_MARKS)).pending().isEmpty()
                     && ((UnlockMarks)p.getData(CloverAttachments.UNLOCK_MARKS)).fresh().isEmpty(),
                  ((UnlockMarks)p.getData(CloverAttachments.UNLOCK_MARKS)).toString()
               );
               return null;
            }
         )
      );
      s.waitFor("page1_casts", GAME, 0.0F, 6.0F, mc -> server(mc, p -> CloverPages.cast(p, 0)));
      s.action("battle_mode", GAME, 0.2F, (mc, log) -> ClientAudit.Script.tapKey(mc, BattleMode.KEY));
      s.waitFor("bar_open", GAME, 0.0F, 5.0F, mc -> BattleMode.bookBar() && BattleMode.bar() != null && BattleMode.bar().open() == 6);
      s.action("press_locked_key", GAME, 0.0F, (mc, log) -> KeyMapping.click(mc.options.keyHotbarSlots[1].getKey()));
      s.waitFor("needs_tag", GAME, 0.0F, 3.0F, mc -> BattleMode.needsShown() != null);
      s.check(
         "needs_rows",
         GAME,
         0.0F,
         mc -> {
            UnlockBarPaint.Needs n = BattleMode.needsShown();
            List<ClientUnlocks.Need> rows = n.rows();
            boolean ok = n.at() == 1
               && rows.size() == 2
               && !rows.get(0).done()
               && rows.get(0).note() != null
               && rows.get(0).text().contains("4")
               && !rows.get(1).done()
               && rows.get(1).text().startsWith("FINISH ");
            s.log("needs tag " + n);
            return ok;
         }
      );
      s.capture("needs_tag", GAME, 0.2F);
      s.waitFor("needs_tag_holds_4s", GAME, 3.5F, 1.0F, mc -> BattleMode.needsShown() != null);
      s.waitFor("needs_tag_goes", GAME, 0.0F, 2.0F, mc -> BattleMode.needsShown() == null);
      s.action("earn_page2", GAME, 0.0F, (mc, log) -> server(mc, p -> {
         story(p).flags.put(QuestRules.doneFlag("prelude/m4"), true);
         CloverStats.setLevel(p, 4);
         return null;
      }));
      s.waitFor(
         "unlock_arrives",
         GAME,
         0.0F,
         5.0F,
         mc -> CloverPages.unlocked(mc.player, "magna_exploding_buckshot")
            && ClientUnlocks.isNew(mc.player, "magna_exploding_buckshot")
            && UnlockMomentQueue.queue().contains("magna_exploding_buckshot")
      );
      s.check(
         "earned_while_fighting",
         GAME,
         0.2F,
         mc -> BattleMode.on() && UnlockMomentQueue.mayOpen() && "magna_exploding_buckshot".equals(UnlockMomentQueue.head())
      );
      s.waitFor("opens_in_battle", GAME, 0.0F, 8.0F, mc -> UnlockMoment.active() && BattleMode.on());
      s.waitFor("earned_presentation_finishes", GAME, 0.0F, 18.0F, mc -> !UnlockMoment.active() && UnlockMomentQueue.queue().isEmpty());
      s.check("new_mark_on_bar", GAME, 0.3F, mc -> BattleMode.bar().slots().get(1).unlock().fresh() && !BattleMode.bar().slots().get(0).unlock().fresh());
      s.capture("new_mark", GAME, 0.1F);
      s.action("leave_battle_mode", GAME, 0.0F, (mc, log) -> ClientAudit.Script.tapKey(mc, BattleMode.KEY));
      s.waitFor("first_cast_clears_new", GAME, 0.5F, 8.0F, mc -> server(mc, p -> {
         CloverMana.fill(p);
         return CloverPages.cast(p, 1);
      }) && server(mc, p -> !((UnlockMarks)p.getData(CloverAttachments.UNLOCK_MARKS)).fresh().contains("magna_exploding_buckshot")));
      s.waitFor("client_new_gone", GAME, 0.0F, 3.0F, mc -> !ClientUnlocks.isNew(mc.player, "magna_exploding_buckshot"));
      s.waitFor(
         "pending_cleared",
         GAME,
         0.0F,
         3.0F,
         mc -> server(mc, p -> ((UnlockMarks)p.getData(CloverAttachments.UNLOCK_MARKS)).pending().isEmpty()) && UnlockMomentQueue.queue().isEmpty()
      );
      grimoireTab(s, "magna");
      s.action("reveal_sent", GAME, 0.3F, (mc, log) -> server(mc, p -> {
         PacketDistributor.sendToPlayer(p, GrimoireRevealPayload.forPlayer(p, "magna", 0.1), new CustomPacketPayload[0]);
         return null;
      }));
      s.waitFor("reveal_opens", ANY, 0.0F, 5.0F, mc -> GrimoireRevealScreen.showing());
      s.action("reveal_skip", ANY, 0.5F, (mc, log) -> ClientAudit.Script.tapKey(mc, 32));
      s.waitFor("reveal_all_shown", ANY, 0.0F, 3.0F, mc -> GrimoireRevealScreen.allShown());
      s.check(
         "reveal_locked_needs",
         ANY,
         0.2F,
         mc -> {
            List<GrimoireRevealPaint.Move> spells = GrimoireRevealScreen.shown().spells();
            s.log("reveal spells " + spells);
            return spells.size() == 5
               && !spells.get(1).locked()
               && spells.get(1).needs() == null
               && spells.get(2).locked()
               && spells.get(2).needs() != null
               && spells.get(2).needs().size() == 2
               && !spells.get(2).needs().get(0).done()
               && spells.get(2).needs().get(0).text().contains("11");
         }
      );
      s.capture("reveal_locked_needs", ANY, 0.3F);
      s.action("reveal_close", ANY, 0.0F, (mc, log) -> ClientAudit.Script.tapKey(mc, 32));
      s.waitFor("reveal_closed", GAME, 0.0F, 5.0F, mc -> !GrimoireRevealScreen.showing() && mc.gui.screen() == null);
      s.action("asta_book", GAME, 1.0F, (mc, log) -> server(mc, p -> {
         CloverPlayerGrimoire.bind(p, CloverGrimoires.book("asta"));
         CloverMana.fill(p);
         return null;
      }));
      s.waitFor("asta_synced", GAME, 0.0F, 5.0F, mc -> "asta".equals(ClientUnlocks.locks(mc.player).book()));
      grimoireTab(s, "asta");
      s.action("asta_battle_mode", GAME, 0.2F, (mc, log) -> ClientAudit.Script.tapKey(mc, BattleMode.KEY));
      s.waitFor("asta_bar_open", GAME, 0.0F, 5.0F, mc -> BattleMode.bookBar() && BattleMode.bar().open() == 6);
      s.check(
         "sword_on_slot_1",
         GAME,
         0.0F,
         mc -> "asta_demon_slayer_sword".equals(BattleMode.bar().slots().get(0).icon())
            && BattleMode.bar().mode() == null
            && BattleMode.bar().slots().get(1).unlock().away()
      );
      s.action("press_2_sword_away", GAME, 0.0F, (mc, log) -> KeyMapping.click(mc.options.keyHotbarSlots[1].getKey()));
      s.check(
         "draw_first_tag", GAME, 0.3F, mc -> BattleMode.bar().tag() != null && BattleMode.bar().tag().at() == 1 && "1".equals(BattleMode.bar().tag().key())
      );
      s.capture("asta_sword_away", GAME, 0.0F);
      s.action("press_g", GAME, 0.2F, (mc, log) -> KeyMapping.click(ClientModes.SPIRIT_DIVE.getKey()));
      s.check("g_is_inert", GAME, 1.0F, mc -> server(mc, p -> !CloverModeService.in(p, "asta_demon_slayer_sword")));
      s.action("server_ignores_g", GAME, 0.0F, (mc, log) -> server(mc, p -> {
         CloverModeService.keyToggle(p, false);
         HageQa.result(log, "server_g_inert", !CloverModeService.in(p, "asta_demon_slayer_sword"), "mode key from the client");
         return null;
      }));
      s.waitFor(
         "mode_may_begin",
         GAME,
         0.0F,
         40.0F,
         mc -> server(mc, p -> !p.getCooldowns().isOnCooldown(CloverPlayerGrimoire.stack(p)) && CloverModeService.canBeginMode(p, InteractionHand.MAIN_HAND))
      );
      s.action("press_1_draws", GAME, 0.5F, (mc, log) -> KeyMapping.click(mc.options.keyHotbarSlots[0].getKey()));
      s.waitFor("sword_drawn", GAME, 0.0F, 8.0F, mc -> server(mc, p -> CloverModeService.in(p, "asta_demon_slayer_sword")));
      s.waitFor("ring_on_slot_1", GAME, 0.0F, 8.0F, mc -> BattleMode.bar().slots().get(0).unlock().ring() && !BattleMode.bar().slots().get(1).unlock().away());
      s.capture("asta_sword_drawn", GAME, 0.3F);
      s.waitFor("draw_guard_over", GAME, 0.0F, 10.0F, mc -> server(mc, p -> !p.getCooldowns().isOnCooldown(CloverPlayerGrimoire.stack(p))));
      s.action("press_1_sheathes", GAME, 1.5F, (mc, log) -> KeyMapping.click(mc.options.keyHotbarSlots[0].getKey()));
      s.waitFor("sword_away", GAME, 0.0F, 8.0F, mc -> server(mc, p -> !CloverModeService.in(p, "asta_demon_slayer_sword")));
      s.action("restore", GAME, 0.5F, (mc, log) -> {
         if (BattleMode.on()) {
            ClientAudit.Script.tapKey(mc, BattleMode.KEY);
         }

         server(mc, p -> {
            if (this.m4Done) {
               story(p).flags.put(QuestRules.doneFlag("prelude/m4"), true);
            } else {
               story(p).flags.remove(QuestRules.doneFlag("prelude/m4"));
            }

            CloverStats.setLevel(p, this.level);
            CloverPages.refresh(p);
            return null;
         });
      });
      s.done(GAME, 1.0F);
   }

   private static void grimoireTab(ClientAudit.Script s, String book) {
      s.action(book + "_stat_sheet", GAME, 0.3F, (mc, log) -> {
         CloverStatSheetScreen sheet = new CloverStatSheetScreen();
         mc.gui.setScreen(sheet);
         sheet.setTab("grimoire");
      });
      s.check(
         book + "_grimoire_tab",
         SHEET,
         0.5F,
         mc -> mc.gui.screen() instanceof CloverStatSheetScreen sheet && "grimoire".equals(sheet.tab()) && !ClientUnlocks.steps(mc.player, book).isEmpty()
      );
      s.capture(book + "_grimoire_tab", SHEET, 0.3F);
      s.action(book + "_stat_sheet_close", SHEET, 0.0F, (mc, log) -> mc.gui.setScreen(null));
      s.waitFor(book + "_stat_sheet_closed", GAME, 0.0F, 3.0F, mc -> mc.gui.screen() == null);
   }
}
