package com.blockclover.client.qa.scenario;

import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestClientModel;
import com.blockclover.quest.CloverQuests;
import com.blockclover.quest.QuestData;
import com.blockclover.quest.QuestLoader;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.QuestRules;
import com.blockclover.quest.QuestSave;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.QuestState;
import com.blockclover.quest.people.PeoplePlan;
import com.blockclover.quest.site.Encounters;
import com.blockclover.stats.CloverStats;
import com.blockclover.stats.StoryPace;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.world.level.GameType;

public final class PreludeEventsOnceScenario implements ClientQaScenario {
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final String MERCHANT = "prelude/ev_merchant";
   private static final String BOAR = "prelude/ev_boar";
   private static final String CHILD = "prelude/ev_child";
   private String heldMain;
   private int closeDay;
   private final List<QuestState.Notice> notices = new ArrayList<>();
   private final QuestClientModel.Listener listener = new QuestClientModel.Listener() {
      {
         Objects.requireNonNull(PreludeEventsOnceScenario.this);
      }

      @Override
      public void notice(QuestState.Notice notice) {
         PreludeEventsOnceScenario.this.notices.add(notice);
      }
   };
   private String savedQuests;
   private GameType savedMode;

   @Override
   public String description() {
      return "Hage events never lapse with a notice and fire once per player, through death";
   }

   private static QuestRules.Ctx ctx() {
      return new QuestRules.Ctx(QuestLoader.data(), CloverStats.table(), true, StoryPace.game());
   }

   private static boolean rolledSince(QuestState st, int day) {
      return QuestLoader.data()
         .quests
         .stream()
         .anyMatch(
            q -> q.kind.equals("event") && !q.id.equals("prelude/ev_child") && QuestRules.isActive(st, q.id) && st.quests.get(q.id).startDay() >= day + 3
         );
   }

   private static boolean boarRolls(QuestState st) {
      return QuestRules.isActive(st, "prelude/ev_boar") || QuestRules.eventsEligible(ctx(), st).stream().anyMatch(q -> q.id.equals("prelude/ev_boar"));
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.waitFor("world_loaded", ANY, 0.0F, 80.0F, mc -> {
         RoadQuestScenario.closeChapterCards(mc);
         return mc.player != null && mc.level != null && mc.getSingleplayerServer() != null && mc.gui.screen() == null;
      });
      s.action("setup", ANY, 0.1F, (mc, log) -> {
         QuestClientModel.listen(this.listener);
         HageQa.onServer(mc, p -> {
            this.savedQuests = ((QuestSave)p.getData(CloverQuests.QUEST_SAVE)).json().toString();
            this.savedMode = p.gameMode.getGameModeForPlayer();
            p.setGameMode(GameType.SURVIVAL);
            QuestQa.reset(p);
            QuestQa.month(p, "august");
            QuestQa.goTo(p, "well");
            HageQa.result(log, "merchant_started", QuestQa.start(p, "prelude/ev_merchant"), QuestQa.show(p));
            return null;
         });
      });
      s.action("a_pass_days", ANY, 0.3F, (mc, log) -> {
         this.notices.clear();
         HageQa.onServer(mc, p -> QuestQa.day(p, 2));
      });
      s.action("a_checks", ANY, 1.0F, (mc, log) -> HageQa.onServer(mc, p -> {
         List<QuestState.Notice> over = this.notices.stream().filter(n -> n.kind().contains("lapsed")).toList();
         HageQa.result(log, "a_no_event_over_notice", over.isEmpty(), "notices=" + this.notices.size() + " over=" + over);
         HageQa.result(log, "a_merchant_still_waits", QuestRules.isActive(QuestService.state(p), "prelude/ev_merchant"), QuestQa.show(p));
         return null;
      }));
      s.action("b_finish_boar_then_month", ANY, 0.2F, (mc, log) -> {
         this.notices.clear();
         HageQa.onServer(mc, p -> {
            QuestQa.complete(p, "prelude/ev_boar");
            boolean rolled = false;

            for (int i = 0; i < 30; i++) {
               QuestQa.day(p, 1);
               rolled |= boarRolls(QuestService.state(p));
            }

            HageQa.result(log, "b_boar_done", QuestRules.isDone(QuestService.state(p), "prelude/ev_boar"), QuestQa.show(p));
            HageQa.result(log, "b_boar_never_rolls_again", !rolled, "30 days rolled");
            return null;
         });
      });
      s.action(
         "b_no_boar_notice",
         ANY,
         1.0F,
         (mc, log) -> HageQa.result(
            log,
            "b_no_second_boar_event",
            this.notices.stream().noneMatch(n -> "event_started".equals(n.kind()) && "prelude/ev_boar".equals(n.quest())),
            "notices=" + this.notices.size()
         )
      );
      s.action("c_die", ANY, 0.2F, (mc, log) -> HageQa.onServer(mc, p -> {
         p.hurtServer(p.level(), p.damageSources().genericKill(), Float.MAX_VALUE);
         return null;
      }));
      s.waitFor("c_death_screen", ANY, 0.1F, 10.0F, mc -> mc.gui.screen() instanceof DeathScreen);
      s.action("c_respawn", DeathScreen.class, 1.0F, (mc, log) -> mc.player.respawn());
      s.waitFor("c_respawned", ANY, 0.2F, 20.0F, mc -> mc.player != null && mc.player.isAlive() && !(mc.gui.screen() instanceof DeathScreen));
      s.action("c_checks", ANY, 0.5F, (mc, log) -> HageQa.onServer(mc, p -> {
         QuestState st = QuestService.state(p);
         HageQa.result(log, "c_once_only_kept_after_respawn", QuestRules.isDone(st, "prelude/ev_boar") && !boarRolls(st), QuestQa.show(p));
         QuestState fromSave = new QuestSave(((QuestSave)p.getData(CloverQuests.QUEST_SAVE)).json().deepCopy()).state();
         HageQa.result(log, "c_save_has_boar_done", QuestRules.isDone(fromSave, "prelude/ev_boar"), "the attachment a respawn copies");
         return null;
      }));
      s.action(
         "d_early_close",
         ANY,
         0.2F,
         (mc, log) -> HageQa.onServer(
            mc,
            p -> {
               QuestQa.reset(p);
               QuestQa.month(p, "april");
               QuestQa.goTo(p, "well");
               QuestQa.start(p, "prelude/ev_merchant");
               QuestData data = QuestLoader.data();
               int april = data.month("april");
               this.closeDay = QuestService.state(p).day;
               String closer = data.months.get(april).closesOn;
               data.quests
                  .stream()
                  .filter(q -> q.kind.equals("main") && "april".equals(q.month) && !q.id.equals(closer))
                  .forEach(q -> QuestQa.complete(p, q.id));
               QuestQa.complete(p, closer);

               for (int i = 0; i < 40 && QuestService.state(p).month == april; i++) {
                  QuestState st = QuestService.state(p);
                  QuestRules.Suggestion lead = QuestRules.waiting(ctx(), st).stream().filter(w -> !w.kind().equals("event")).findFirst().orElse(null);
                  QuestData.Quest open = QuestRules.activeQuests(data, st)
                     .stream()
                     .filter(q -> !q.kind.equals("main") && !q.kind.equals("event"))
                     .findFirst()
                     .orElse(null);
                  if (open != null) {
                     QuestQa.complete(p, open.id);
                  } else {
                     if (lead == null) {
                        break;
                     }

                     QuestQa.complete(p, lead.id().startsWith("discover:") ? lead.id().substring(9) : lead.id());
                  }
               }

               QuestState st = QuestService.state(p);
               HageQa.result(log, "d_event_open_at_close", QuestRules.isActive(st, "prelude/ev_merchant"), QuestQa.show(p));
               HageQa.result(
                  log,
                  "d_month_closed_early",
                  st.month > april && st.day == this.closeDay,
                  "month " + st.month + " day " + st.day + " from " + this.closeDay + " waiting " + QuestRules.waiting(ctx(), st)
               );
               return null;
            }
         )
      );
      s.action("e_boar_held_setup", ANY, 0.2F, (mc, log) -> HageQa.onServer(mc, p -> {
         QuestQa.reset(p);
         QuestQa.month(p, "august");
         QuestQa.goTo(p, "well");
         QuestData data = QuestLoader.data();
         QuestState st = QuestService.state(p);
         QuestData.Quest main = QuestRules.activeQuests(data, st).stream().filter(q -> q.kind.equals("main")).findFirst().orElse(null);
         if (main == null) {
            main = data.quests.stream().filter(q -> q.kind.equals("main") && "august".equals(q.month)).findFirst().orElseThrow();
            QuestQa.start(p, main.id);
         }

         this.heldMain = main.id;
         HageQa.result(log, "e_boar_started", QuestQa.start(p, "prelude/ev_boar"), QuestQa.show(p));
         st = QuestService.state(p);
         st.quests.get(this.heldMain).count = 1;
         st.tracked = "prelude/ev_boar";
         return null;
      }));
      s.action("e_boar_held_checks", ANY, 3.0F, (mc, log) -> HageQa.onServer(mc, p -> {
         QuestState st = QuestService.state(p);
         QuestData.Step step = QuestLoader.data().quest("prelude/ev_boar").steps.getFirst();
         HageQa.result(log, "e_no_boar_during_main_step", Encounters.foes(p).isEmpty(), "foes=" + Encounters.foes(p));
         HageQa.result(log, "e_tracker_says_held", step.heldHint.equals(QuestRules.tracker(ctx(), st).hint()), "hint=" + QuestRules.tracker(ctx(), st).hint());
         HageQa.result(log, "e_event_stays_open", QuestRules.isActive(st, "prelude/ev_boar"), QuestQa.show(p));
         st.quests.get(this.heldMain).count = 0;
         return null;
      }));
      s.waitFor("e_boar_comes_when_free", ANY, 0.5F, 15.0F, mc -> {
         try {
            return HageQa.onServer(mc, p -> !Encounters.foes(p).isEmpty());
         } catch (Exception var2) {
            return false;
         }
      });
      s.action("e_boar_checks", ANY, 0.2F, (mc, log) -> HageQa.onServer(mc, p -> {
         HageQa.result(log, "e_boar_spawns_when_free", !Encounters.foes(p).isEmpty(), "foes=" + Encounters.foes(p));
         QuestQa.complete(p, "prelude/ev_boar");
         return null;
      }));
      s.action(
         "f_merchant_at_night",
         ANY,
         0.2F,
         (mc, log) -> HageQa.onServer(
            mc,
            p -> {
               QuestQa.start(p, "prelude/ev_merchant");
               QuestState night = QuestService.state(p).copy();
               night.hour = 23;
               night.tracked = "prelude/ev_merchant";
               QuestRules.Tracker tracker = QuestRules.tracker(ctx(), night);
               String where = PeoplePlan.of(QuestLoader.data(), night, 23, Set.of(), (place, npc) -> false).get("merchant");
               HageQa.result(
                  log,
                  "f_merchant_there_at_night",
                  "well".equals(where) && tracker.opens() == null,
                  "place=" + where + " opens=" + tracker.opens() + " hint=" + tracker.hint()
               );
               return null;
            }
         )
      );
      s.action("g_away_from_well", ANY, 0.2F, (mc, log) -> HageQa.onServer(mc, p -> {
         QuestQa.complete(p, "prelude/ev_merchant");
         return QuestQa.goTo(p, "orphanage");
      }));
      s.action(
         "g_child_solo_days",
         ANY,
         2.0F,
         (mc, log) -> HageQa.onServer(
            mc,
            p -> {
               QuestQa.start(p, "prelude/ev_child");
               int start = QuestService.state(p).day;
               QuestQa.day(p, 1);
               QuestQa.step(p, "prelude/ev_child");
               boolean waitingAfterStep = QuestRules.eventWaiting(ctx(), QuestService.state(p));
               QuestQa.day(p, 2);
               QuestState st = QuestService.state(p);
               QuestState.Progress progress = st.quests.get("prelude/ev_child");
               HageQa.result(
                  log,
                  "g_child_solo_days_from_start",
                  QuestRules.isActive(st, "prelude/ev_child")
                     && progress.step == 1
                     && progress.startDay() == start
                     && progress.stepDay > start
                     && waitingAfterStep
                     && st.day - start == 3
                     && (!QuestRules.eventWaiting(ctx(), st) || rolledSince(st, start)),
                  "start "
                     + start
                     + " startDay "
                     + progress.startDay
                     + " stepDay "
                     + progress.stepDay
                     + " day "
                     + st.day
                     + " waitingAfterStep "
                     + waitingAfterStep
                     + " "
                     + QuestQa.show(p)
               );
               return null;
            }
         )
      );
      s.action("restore", ANY, 0.1F, (mc, log) -> {
         QuestClientModel.unlisten(this.listener);
         HageQa.onServer(mc, p -> {
            if (this.savedQuests != null) {
               QuestQa.load(p, this.savedQuests);
            }

            if (this.savedMode != null) {
               p.setGameMode(this.savedMode);
            }

            return null;
         });
      });
      s.done(ANY, 0.1F);
   }
}
