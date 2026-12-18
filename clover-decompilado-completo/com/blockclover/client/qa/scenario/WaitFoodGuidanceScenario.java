package com.blockclover.client.qa.scenario;

import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestClientModel;
import com.blockclover.client.quest.QuestJournalScreen;
import com.blockclover.client.quest.QuestUiQa;
import com.blockclover.farming.FarmSites;
import com.blockclover.quest.CloverQuests;
import com.blockclover.quest.QuestData;
import com.blockclover.quest.QuestLoader;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.QuestRules;
import com.blockclover.quest.QuestSave;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.QuestState;
import com.blockclover.quest.QuestView;
import com.blockclover.quest.QuestWaypointPayload;
import com.blockclover.stats.CloverStats;
import com.blockclover.stats.PlayerStats;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

public final class WaitFoodGuidanceScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final Class<?> BOOK = QuestJournalScreen.class;
   private static final String ERRAND = "prelude/er_wheat";
   private static final String ROW = "row:wheat";
   private static final String STOCK = "Stock up on wheat";
   private static final String FOOD = "Optional harvest for your own food supplies.";
   private String oldSave;
   private PlayerStats oldStats;
   private Vec3 oldPos;
   private ResourceKey<Level> oldLevel;
   private GameType oldMode;
   private float yaw;
   private float pitch;

   @Override
   public String description() {
      return "Optional wheat field forage and Recca's paid errand through the Survival wait tracker and journal";
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.action("stage_real_april_afternoon_with_one_offered_errand", GAME, 0.0F, (mc, log) -> HageQa.onServer(mc, p -> {
         this.oldSave = ((QuestSave)p.getData(CloverQuests.QUEST_SAVE)).json().toString();
         this.oldStats = CloverStats.stats(p);
         this.oldPos = p.position();
         this.oldLevel = p.level().dimension();
         this.oldMode = p.gameMode.getGameModeForPlayer();
         this.yaw = p.getYRot();
         this.pitch = p.getXRot();
         p.teleportTo(HageQa.hage(p), 72.5, 73.0, 49.5, Set.of(), 17.0F, 5.0F, true);
         p.setGameMode(GameType.SURVIVAL);
         if (((QuestSave)p.getData(CloverQuests.QUEST_SAVE)).newer()) {
            QuestQa.load(p, "{}");
         }

         QuestQa.reset(p);
         CloverStats.setRace(p, "human", "commoner");
         CloverStats.setLevel(p, 4);
         QuestQa.month(p, "april");
         QuestQa.complete(p, "prelude/apr_water");
         QuestState state = QuestService.state(p);

         for (QuestData.Quest q : QuestRules.activeQuests(QuestLoader.data(), state)) {
            if (!q.kind.equals("main")) {
               state.quests.get(q.id).status = q.errand() ? "lapsed" : "done";
            }
         }

         state.errandDay = state.day;
         state.drillDay = state.day;
         state.drillUsed = 10.0;
         return QuestQa.start(p, "prelude/er_wheat");
      }));
      s.command("start_afternoon_wait", GAME, 0.2F, "execute in blockclover:hage run time set 7250");
      s.waitFor(
         "rest_gate_with_paid_wheat_errand_and_optional_wheat_field",
         GAME,
         0.0F,
         18.0F,
         mc -> {
            QuestView v = QuestClientModel.view();
            return v.mainRest() != null
               && v.mainRest().hour() != null
               && v.waiting().size() == 2
               && "prelude/er_wheat".equals(v.waiting().getFirst().id())
               && "row:wheat".equals(v.waiting().getLast().id())
               && QuestUiQa.trackerWaitLines().contains("Wheat for Bread");
         }
      );
      s.capture("paid_errand_on_wait_tracker", GAME, 0.5F);
      s.action("open_normal_journal", GAME, 0.0F, (mc, log) -> ClientAudit.Script.tapKey(mc, 74));
      s.waitFor(
         "real_wheat_errand_has_objective_rewards_and_track_action",
         BOOK,
         0.0F,
         8.0F,
         mc -> {
            QuestJournalScreen j = (QuestJournalScreen)mc.gui.screen();
            List<String> lines = j.waitDetailLines();
            return lines.contains("Wheat for Bread")
               && lines.contains("Track")
               && lines.get(2).contains("Recca")
               && lines.get(2).contains("XP")
               && !j.displayedObjective().isEmpty();
         }
      );
      s.capture("recca_wheat_errand_objective_reward", BOOK, 0.3F);
      s.key("select_unpaid_wheat_row", BOOK, 0.2F, 264);
      s.waitFor(
         "field_has_optional_food_text_empty_objective_empty_reward_and_mark_field",
         BOOK,
         0.0F,
         8.0F,
         mc -> {
            QuestJournalScreen j = (QuestJournalScreen)mc.gui.screen();
            List<String> lines = j.waitDetailLines();
            return lines.contains("Stock up on wheat")
               && lines.contains("Optional harvest for your own food supplies.")
               && lines.contains("Optional activity")
               && lines.contains("Mark field")
               && lines.get(2).isEmpty()
               && j.displayedObjective().isEmpty();
         }
      );
      s.capture("optional_wheat_journal_mark_field", BOOK, 0.3F);
      s.key("mark_wheat_field", BOOK, 0.2F, 257);
      s.key("return_to_world", BOOK, 0.5F, 74);
      s.waitFor(
         "optional_field_tracker_text_no_quota_and_real_waypoint",
         GAME,
         0.0F,
         12.0F,
         mc -> {
            QuestView.TrackerView t = QuestClientModel.view().tracker();
            List<String> lines = QuestUiQa.trackerLines();
            QuestWaypointPayload wp = QuestClientModel.waypoint();
            FarmSites.Row row = FarmSites.row("f_s2", "wheat");
            return t != null
               && "row:wheat".equals(t.step())
               && t.quest() == null
               && t.of() == 0
               && t.counter() == null
               && lines.contains("Stock up on wheat")
               && lines.contains("Optional harvest for your own food supplies.")
               && QuestUiQa.trackerCounterLines().isEmpty()
               && t.place().equals("blockclover.prelude.place.f_s2")
               && wp.shown()
               && wp.placeName().equals(t.place())
               && row != null
               && row.work().get(1).distanceToSqr(wp.x(), wp.y(), wp.z()) <= 1.0;
         }
      );
      s.capture("optional_wheat_field_tracker_and_waypoint", GAME, 0.4F);
      s.action("reopen_journal_with_field_marked", GAME, 0.0F, (mc, log) -> ClientAudit.Script.tapKey(mc, 74));
      s.waitFor("marker_can_be_cleared_without_abandoning_a_quest", BOOK, 0.0F, 8.0F, mc -> {
         List<String> lines = ((QuestJournalScreen)mc.gui.screen()).waitDetailLines();
         return lines.contains("Stock up on wheat") && lines.contains("Clear marker");
      });
      s.key("clear_marker", BOOK, 0.3F, 257);
      s.key("close_journal", BOOK, 0.4F, 74);
      s.waitFor("rest_tracker_back_with_reccas_errand_still_available", GAME, 0.0F, 8.0F, mc -> {
         QuestView.TrackerView t = QuestClientModel.view().tracker();
         return t != null && t.opens() != null && QuestUiQa.trackerWaitLines().contains("Wheat for Bread");
      });
      s.action("stage_prior_hand_in_to_use_daily_xp_allowance", GAME, 0.0F, (mc, log) -> HageQa.onServer(mc, p -> QuestQa.complete(p, "prelude/er_practice")));
      s.action("open_journal_after_prior_hand_in", GAME, 0.5F, (mc, log) -> ClientAudit.Script.tapKey(mc, 74));
      s.waitFor("real_wheat_offer_now_promises_dish_and_trust", BOOK, 0.2F, 8.0F, mc -> {
         List<String> detail = ((QuestJournalScreen)mc.gui.screen()).waitDetailLines();
         if (!detail.contains("Wheat for Bread")) {
            return false;
         } else {
            String reward = detail.get(2);
            return reward.toLowerCase(Locale.ROOT).contains("stewed tatoes") && reward.contains("Recca") && !reward.contains("XP");
         }
      });
      s.capture("recca_wheat_errand_food_after_daily_xp", BOOK, 0.3F);
      s.key("close_journal_after_reward_check", BOOK, 0.3F, 74);
      s.action("stage_wait_after_all_paid_offers_finished", GAME, 0.0F, (mc, log) -> HageQa.onServer(mc, p -> QuestQa.complete(p, "prelude/er_wheat")));
      s.waitFor(
         "food_only_wait_reminder_without_paid_claim",
         GAME,
         0.0F,
         12.0F,
         mc -> QuestUiQa.trackerWaitLines().contains("Stock up on wheat")
            && QuestUiQa.trackerWaitLines().stream().anyMatch(line -> line.startsWith("Optional food - "))
            && !QuestUiQa.trackerWaitLines().contains("Wheat for Bread")
            && QuestClientModel.view().waiting().size() == 1
      );
      s.capture("remaining_field_activity_after_paid_errands", GAME, 0.4F);
      s.action("reload_completed_errand_from_saved_attachment", GAME, 0.0F, (mc, log) -> HageQa.onServer(mc, p -> {
         QuestQa.load(p, null);
         return null;
      }));
      s.check(
         "completed_errand_stays_absent_after_reload",
         GAME,
         0.6F,
         mc -> QuestClientModel.view().journal().stream().noneMatch(e -> e.quest().equals("prelude/er_wheat"))
            && QuestClientModel.view().waiting().stream().noneMatch(e -> e.id().equals("prelude/er_wheat"))
      );
      s.action("restore_native_save", GAME, 0.0F, (mc, log) -> HageQa.onServer(mc, p -> {
         p.teleportTo(p.level().getServer().getLevel(this.oldLevel), this.oldPos.x, this.oldPos.y, this.oldPos.z, Set.of(), this.yaw, this.pitch, true);
         CloverStats.set(p, this.oldStats);
         QuestQa.load(p, this.oldSave);
         p.setGameMode(this.oldMode);
         return null;
      }));
      s.done(GAME, 0.2F);
   }
}
