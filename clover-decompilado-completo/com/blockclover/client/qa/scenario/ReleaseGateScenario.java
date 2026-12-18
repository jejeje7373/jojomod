package com.blockclover.client.qa.scenario;

import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestClientModel;
import com.blockclover.client.quest.QuestHud;
import com.blockclover.client.quest.QuestJournalScreen;
import com.blockclover.client.quest.QuestUiQa;
import com.blockclover.client.release.ClientReleaseGate;
import com.blockclover.client.ui.relic.RelicChoiceScreen;
import com.blockclover.config.CloverServerConfig;
import com.blockclover.farming.CloverFarming;
import com.blockclover.farming.FarmBasket;
import com.blockclover.quest.CloverQuests;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.QuestRules;
import com.blockclover.quest.QuestSave;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.QuestState;
import com.blockclover.quest.QuestView;
import com.blockclover.release.ReleaseGate;
import com.blockclover.stats.CloverStats;
import java.util.List;
import java.util.function.Function;
import net.minecraft.client.Minecraft;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;

public final class ReleaseGateScenario implements ClientQaScenario, QuestClientModel.Listener {
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final String SENDOFF = "prelude/sep_sendoff";
   private static final String FOREST = "journey/forest_kin";
   private static final String NOTICE = "blockclover.release.road";
   private static final List<String> GIFTS = List.of("orsi_bread", "lily_charm", "asta_wrap", "yuno_feather");
   private String original;
   private int notices;
   private long paid;

   @Override
   public String description() {
      return "Hage release boundary, farewells, map, rollback and live road release";
   }

   @Override
   public long timeoutSeconds() {
      return 480L;
   }

   @Override
   public void notice(QuestState.Notice notice) {
      if ("blockclover.release.road".equals(notice.key())) {
         this.notices++;
      }
   }

   @Override
   public void build(ClientAudit.Script s) {
      PreludeBot bot = new PreludeBot(s);
      bot.only = "prelude/sep_sendoff";
      s.waitFor(
         "development_bypass_synced",
         ANY,
         0.0F,
         85.0F,
         mc -> {
            if (mc.player != null && mc.player.isDeadOrDying()) {
               mc.player.respawn();
               return false;
            } else {
               RoadQuestScenario.closeChapterCards(mc);
               return mc.getSingleplayerServer() != null
                  && mc.player != null
                  && mc.gui.screen() == null
                  && ClientReleaseGate.bypass()
                  && server(mc, ReleaseGate::bypass);
            }
         }
      );
      s.action("switch_to_traveler_after_the_trial", ANY, 0.0F, (mc, log) -> {
         QuestClientModel.listen(this);
         server(mc, p -> {
            this.original = CloverServerConfig.releaseStage();
            CloverServerConfig.qaReleaseStage("hage");
            ReleaseGate.qaAsTraveler(true);
            p.setData(CloverQuests.QUEST_SAVE, QuestSave.EMPTY);
            QuestQa.load(p, null);
            HageQa.pastTower(p);
            p.setGameMode(GameType.SURVIVAL);
            CloverStats.setRace(p, "human", "commoner");
            CloverStats.setLevel(p, 9);
            QuestQa.month(p, "september");
            QuestQa.complete(p, "prelude/sep_inspect");
            QuestQa.complete(p, "prelude/sep_final_trial");
            if (!QuestRules.isActive(QuestService.state(p), "prelude/sep_sendoff")) {
               QuestQa.start(p, "prelude/sep_sendoff");
            }

            QuestQa.goTo(p, "church");
            QuestQa.setStoryTime(p, QuestService.state(p).day, 4000);
            CloverFarming.setTradedBasket(p, FarmBasket.EMPTY.withAdded("tato_tempura", 1).basket());
            CloverFarming.basketChanged(p);
            p.getFoodData().setFoodLevel(12);
            return null;
         });
      });
      s.waitFor(
         "hage_open_after_the_trial",
         ANY,
         0.5F,
         20.0F,
         mc -> {
            if (mc.gui.screen() instanceof RelicChoiceScreen door) {
               door.onClose();
            }

            RoadQuestScenario.closeChapterCards(mc);
            return mc.gui.screen() == null
               && ClientReleaseGate.current() == 1
               && !ClientReleaseGate.allows(847.0, 105.0)
               && server(mc, p -> QuestRules.isActive(QuestService.state(p), "prelude/sep_sendoff"));
         }
      );
      s.action(
         "confirm_supper_entry",
         ANY,
         0.1F,
         (mc, log) -> log.log(
            "Stage " + ClientReleaseGate.current() + ", server " + server(mc, ReleaseGate::current) + ", initial waypoint " + QuestClientModel.waypoint()
         )
      );
      s.waitFor("play_supper_goodbyes_and_east_gate", ANY, 0.1F, 180.0F, mc -> {
         try {
            return bot.play(mc, "prelude/sep_sendoff");
         } catch (Exception var3) {
            throw new IllegalStateException(var3);
         }
      });
      s.waitFor("read_tracker_after_the_last_card", ANY, 0.4F, 30.0F, mc -> {
         RoadQuestScenario.closeChapterCards(mc);
         return mc.gui.screen() == null && held() && QuestUiQa.trackerShown();
      });
      s.waitFor("visible_release_notice", GAME, 0.0F, 4.0F, mc -> QuestHud.hasLiveToastKind("release_gate"));
      s.action(
         "sendoff_once_no_leak",
         GAME,
         0.25F,
         (mc, log) -> {
            this.paid = server(mc, p -> QuestService.state(p).xpEarned);
            HageQa.result(
               s,
               "farewells_and_receipts",
               server(mc, p -> this.finished(p) && !QuestService.state(p).quests.containsKey("journey/forest_kin"))
                  && bot.staged().stream().noneMatch(it -> it.contains("PASSED BY HAND")),
               "staging " + bot.staged() + ", gifts " + QuestUiQa.keepsakesReceived() + ", XP " + this.paid
            );
            HageQa.result(
               s,
               "notice_tracker_no_marker",
               this.notices > 0
                  && !QuestUiQa.guideShown()
                  && QuestClientModel.view().tracker().place().isEmpty()
                  && QuestClientModel.view().journalWait() != null
                  && QuestClientModel.view().journalWait().place().isEmpty()
                  && "blockclover.release.road".equals(QuestClientModel.view().journalWait().text()),
               "notice count " + this.notices + ", tracker " + QuestUiQa.trackerLines() + ", waypoint " + QuestClientModel.waypoint()
            );
         }
      );
      s.capture("east_gate_release_tracker", GAME, 0.25F);
      s.action("open_journal", GAME, 0.1F, (mc, log) -> ClientAudit.Script.tapKey(mc, 74));
      s.capture("journal_at_release", QuestJournalScreen.class, 0.45F);
      s.action("close_journal", QuestJournalScreen.class, 0.1F, (mc, log) -> mc.gui.screen().onClose());
      s.waitFor("farewell_notice_ends", GAME, 0.1F, 9.0F, mc -> !QuestHud.hasLiveToastKind("release_gate"));
      s.action("count_new_edge_notice", GAME, 1.25F, (mc, log) -> this.notices = 0);
      ReleaseBoundaryChecks.append(s);
      s.action(
         "edge_notices_throttled",
         GAME,
         0.0F,
         (mc, log) -> HageQa.result(s, "edge_notice", this.notices > 0 && this.notices < 5, "new notices " + this.notices)
      );
      ReleaseMapChecks.append(s);
      change(s, "release_road", "road");
      s.waitFor("automatic_road_quest_and_waypoint", GAME, 0.1F, 25.0F, mc -> road(mc) && !QuestHud.hasLiveToastKind("release_gate"));
      ReleaseMapChecks.opened(s);
      s.action("start_at_open_east_gate", GAME, 0.0F, (mc, log) -> HageQa.teleport(mc, 765.5, 77.0, 86.5, -90.0F, 0.0F, GameType.SURVIVAL));
      s.waitFor("ready_at_gate", GAME, 0.4F, 20.0F, mc -> Math.abs(mc.player.getX() - 765.5) < 0.5);
      s.waitFor("walk_east_with_forward_key", GAME, 0.0F, 15.0F, mc -> {
         mc.player.setYRot(-90.0F);
         mc.player.setXRot(0.0F);
         mc.options.keyUp.setDown(true);
         mc.options.keyJump.setDown(mc.player.horizontalCollision);
         if (!(mc.player.getX() < 772.0) && server(mc, p -> p.getX() > 770.0)) {
            PreludeBot.release(mc);
            return true;
         } else {
            return false;
         }
      });
      s.action(
         "stage_two_and_kikka_still_closed",
         GAME,
         0.1F,
         (mc, log) -> HageQa.result(
            s,
            "stage_two",
            ClientReleaseGate.allows(847.0, 105.0)
               && !ClientReleaseGate.allows(2792.0, -147.0)
               && server(mc, p -> !ReleaseGate.allows(p, 2792.0, -147.0) && this.finished(p)),
            "position " + mc.player.position() + ", guide " + QuestClientModel.waypoint()
         )
      );
      s.capture("walked_onto_released_road", GAME, 0.4F);
      change(s, "lower_stage_while_outside", "hage");
      s.waitFor(
         "recover_without_resetting",
         GAME,
         0.25F,
         40.0F,
         mc -> ClientReleaseGate.current() == 1
            && held()
            && mc.player.getX() < 768.0
            && server(
               mc,
               p -> p.getX() < 768.0
                  && p.isAlive()
                  && this.finished(p)
                  && QuestService.state(p).quests.containsKey("journey/forest_kin")
                  && !QuestRules.isActive(QuestService.state(p), "journey/forest_kin")
            )
      );
      s.action("reopen_saved_character", GAME, 0.1F, (mc, log) -> server(mc, p -> {
         QuestQa.load(p, null);
         return null;
      }));
      s.waitFor("locked_on_reload", GAME, 0.4F, 15.0F, mc -> held() && server(mc, this::finished));
      change(s, "restore_road", "road");
      s.waitFor("resume_after_rollback", GAME, 0.2F, 20.0F, ReleaseGateScenario::road);
      s.action(
         "same_step_no_second_farewell",
         GAME,
         0.25F,
         (mc, log) -> HageQa.result(
            s,
            "save_and_rewards_preserved",
            server(mc, p -> this.finished(p) && "entry".equals(QuestService.currentStep(p, "journey/forest_kin").id)),
            "paid XP " + this.paid + ", " + QuestClientModel.waypoint()
         )
      );
      change(s, "release_kikka", "kikka");
      s.waitFor(
         "stage_three_includes_city",
         GAME,
         0.1F,
         15.0F,
         mc -> ClientReleaseGate.current() == 3 && ClientReleaseGate.allows(2792.0, -147.0) && server(mc, p -> ReleaseGate.allows(p, 2792.0, -147.0))
      );
      s.done(ANY, 0.2F);
   }

   private boolean finished(ServerPlayer player) {
      QuestState state = QuestService.state(player);
      return QuestRules.isDone(state, "prelude/sep_sendoff")
         && QuestRules.isDone(state, "prelude/sep_final_trial")
         && state.xpEarned == this.paid
         && state.items.containsAll(GIFTS);
   }

   private static boolean held() {
      QuestView.TrackerView tracker = QuestClientModel.view().tracker();
      return tracker != null && "blockclover.release.road".equals(tracker.text()) && !QuestClientModel.waypoint().shown();
   }

   private static boolean road(Minecraft mc) {
      QuestView.TrackerView tracker = QuestClientModel.view().tracker();
      return ClientReleaseGate.current() == 2
         && tracker != null
         && "journey/forest_kin".equals(tracker.quest())
         && QuestClientModel.waypoint().shown()
         && server(mc, p -> QuestRules.isActive(QuestService.state(p), "journey/forest_kin"));
   }

   private static void change(ClientAudit.Script s, String label, String stage) {
      s.action(label, GAME, 0.1F, (mc, log) -> server(mc, p -> {
         CloverServerConfig.qaReleaseStage(stage);
         return null;
      }));
   }

   private static <T> T server(Minecraft mc, Function<ServerPlayer, T> work) {
      try {
         return HageQa.onServer(mc, work);
      } catch (Exception var3) {
         throw new IllegalStateException(var3);
      }
   }

   @Override
   public void cleanup(Minecraft mc) {
      PreludeBot.release(mc);
      QuestClientModel.unlisten(this);
      if (this.original != null && mc.getSingleplayerServer() != null) {
         server(mc, p -> {
            CloverServerConfig.qaReleaseStage(this.original);
            ReleaseGate.qaAsTraveler(false);
            return null;
         });
      }
   }
}
