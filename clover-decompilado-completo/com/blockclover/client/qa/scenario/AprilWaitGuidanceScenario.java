package com.blockclover.client.qa.scenario;

import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestClientModel;
import com.blockclover.client.quest.QuestJournalScreen;
import com.blockclover.client.quest.QuestUiQa;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.npc.CloverPerson;
import com.blockclover.quest.CloverQuests;
import com.blockclover.quest.QuestDialoguePayload;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.QuestRules;
import com.blockclover.quest.QuestSave;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.QuestServiceRules;
import com.blockclover.quest.QuestState;
import com.blockclover.quest.QuestView;
import com.blockclover.quest.QuestWaypointPayload;
import com.blockclover.quest.QuestWaypoints;
import com.blockclover.stats.CloverStats;
import com.blockclover.stats.PlayerStats;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

public final class AprilWaitGuidanceScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final String SCOUTS = "prelude/apr_ridge_scouts";
   private static final String WATER = "prelude/apr_water";
   private static final String OPEN_REST = "Rest at the orphanage to let the days pass";
   private String oldSave;
   private PlayerStats oldStats;
   private boolean oldAdvance;
   private ResourceKey<Level> oldLevel;
   private GameType oldMode;
   private Vec3 oldPosition;
   private float yaw;
   private float pitch;
   private long initialClock;
   private int startDay;
   private String second;

   @Override
   public String description() {
      return "April's real clock, journal directions to Lily and Yuno, and return to the bunk at evening";
   }

   @Override
   public long timeoutSeconds() {
      return 460L;
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.action("save_player_and_stage_april_after_training", GAME, 0.0F, (mc, log) -> HageQa.onServer(mc, p -> {
         this.oldSave = ((QuestSave)p.getData(CloverQuests.QUEST_SAVE)).json().toString();
         this.oldStats = CloverStats.stats(p);
         this.oldPosition = p.position();
         this.oldLevel = p.level().dimension();
         this.oldMode = p.gameMode.getGameModeForPlayer();
         this.yaw = p.getYRot();
         this.pitch = p.getXRot();
         ServerLevel hage = HageQa.hage(p);
         this.oldAdvance = (Boolean)hage.getGameRules().get(GameRules.ADVANCE_TIME);
         hage.getGameRules().set(GameRules.ADVANCE_TIME, true, hage.getServer());
         p.teleportTo(hage, 79.5, 73.0, 72.5, Set.of(), 150.0F, 10.0F, true);
         p.setGameMode(GameType.SURVIVAL);
         QuestQa.reset(p);
         CloverStats.setRace(p, "human", "commoner");
         CloverStats.setLevel(p, 5);
         QuestQa.month(p, "april");
         QuestQa.complete(p, "prelude/apr_water");
         return null;
      }));
      s.command("start_hage_clock_around_1315", GAME, 0.3F, "execute in blockclover:hage run time set 7250");
      s.waitFor(
         "april_progress_saved_in_orphanage",
         GAME,
         0.0F,
         18.0F,
         mc -> QuestClientModel.view().waiting().stream().anyMatch(w -> "prelude/apr_ridge_scouts".equals(w.id()))
      );
      s.action("close_normal_save", GAME, 0.0F, (mc, log) -> mc.disconnectFromWorld(Component.empty()));
      s.waitFor("april_world_closed", ANY, 0.0F, 60.0F, mc -> mc.level == null && mc.getSingleplayerServer() == null);
      s.action(
         "reopen_existing_april_save",
         ANY,
         0.0F,
         (mc, log) -> mc.createWorldOpenFlows().openWorld(System.getProperty("blockclover.clientAuditWorld", "CloverQaFlat"), () -> {})
      );
      s.waitFor(
         "hud_names_lilys_side_quest_at_orphanage",
         GAME,
         0.0F,
         90.0F,
         mc -> QuestUiQa.trackerWaitLines().contains("Smoke Beyond the South Field") && QuestUiQa.trackerWaitLines().contains("Sister Lily - Orphanage")
      );
      s.action(
         "verify_four_minute_clock_and_undiscovered_bell_key",
         GAME,
         0.0F,
         (mc, log) -> {
            QuestView view = QuestClientModel.view();
            QuestView.TrackerView t = view.tracker();
            this.initialClock = mc.level.getDefaultClockTime();
            this.startDay = view.day();
            int minutes = QuestServiceRules.minutesUntil(this.initialClock, 18);
            HageQa.result(
               log,
               "four_minutes_to_actual_rest_gate",
               t != null && t.opens() != null && t.opens().hour() == 18 && minutes == 4,
               minutes + " min, world clock " + this.initialClock + ", day " + this.startDay
            );
            HageQa.result(
               log,
               "no_hidden_or_future_leaks",
               view.waiting().getFirst().id().equals("prelude/apr_ridge_scouts")
                  && view.waiting().stream().noneMatch(w -> w.kind().equals("hidden") || w.id().equals("prelude/may_chores")),
               view.waiting().toString()
            );
            BlockPos bed = QuestWaypoints.BUNKS.getFirst();
            if (!QuestWaypoints.isBunk(mc.level, bed)) {
               throw new IllegalStateException("expected the actual ground-floor orphanage bunk");
            } else {
               mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(bed), Direction.UP, bed, false));
            }
         }
      );
      s.check(
         "daytime_bunk_left_real_gate_closed",
         GAME,
         0.6F,
         mc -> QuestClientModel.view().day() == this.startDay && QuestClientModel.view().tracker().opens() != null && !mc.player.isSleeping()
      );
      verifyRestCard(s, "four_minute_rest_instruction_and_activity_order", 4);
      s.capture("april_wait_four_minutes", GAME, 0.8F);
      s.action("draw_battle_bar", GAME, 1.0F, (mc, log) -> {
         if (!BattleMode.on()) {
            ClientAudit.Script.tapKey(mc, BattleMode.KEY);
         }
      });
      s.waitFor("battle_card_keeps_named_contacts", GAME, 0.0F, 8.0F, mc -> BattleMode.on() && QuestUiQa.trackerWaitLines().contains("Sister Lily - Orphanage"));
      verifyRestCard(s, "compact_card_shows_countdown_once_before_activities", 4);
      s.capture("april_wait_battle", GAME, 0.2F);
      s.action("stow_battle_bar", GAME, 0.4F, (mc, log) -> ClientAudit.Script.tapKey(mc, BattleMode.KEY));
      s.waitFor(
         "same_open_save_counts_down_to_three_real_minutes",
         GAME,
         0.0F,
         75.0F,
         mc -> QuestServiceRules.minutesUntil(mc.level.getDefaultClockTime(), 18) == 3 && paintedText(QuestUiQa.trackerLines()).contains(restAtEvening(3))
      );
      verifyRestCard(s, "three_minute_instruction_updates_in_place", 3);
      s.capture("april_rest_countdown_three_minutes", GAME, 0.2F);
      pickFirstSuggestion(s, "scouts");
      s.waitFor("fresh_pin_leads_to_lily", GAME, 0.0F, 12.0F, mc -> atContact(mc, "prelude/apr_ridge_scouts", "lily"));
      s.capture("scouts_guide", GAME, 0.3F);
      approachContact(s, "lily", -1.7, 0.0);
      talk(s, "lily", "apr_ridge_scouts_s1", 1);
      s.waitFor("accepted_scouts_pin_moves_to_south_hill", GAME, 0.0F, 15.0F, mc -> {
         QuestView.TrackerView t = QuestClientModel.view().tracker();
         QuestWaypointPayload wp = QuestClientModel.waypoint();
         return t != null && "prelude/apr_ridge_scouts".equals(t.quest()) && wp.shown() && "blockclover.prelude.place.hill_camp_south".equals(wp.placeName());
      });
      s.action("complete_scouts_side", GAME, 0.2F, (mc, log) -> server(mc, p -> QuestQa.complete(p, "prelude/apr_ridge_scouts")));
      s.waitFor(
         "completed_scouts_disappears_from_hints",
         GAME,
         0.0F,
         12.0F,
         mc -> server(mc, p -> QuestRules.isDone(QuestService.state(p), "prelude/apr_ridge_scouts"))
            && QuestClientModel.view().waiting().stream().noneMatch(w -> w.id().equals("prelude/apr_ridge_scouts"))
            && !QuestUiQa.trackerWaitLines().isEmpty()
            && !QuestUiQa.trackerWaitLines().contains("Smoke Beyond the South Field")
      );
      s.capture("scouts_done_remaining_leads", GAME, 0.2F);
      s.action("choose_remaining_offered_quest", GAME, 0.4F, (mc, log) -> {
         QuestView.WaitView lead = QuestClientModel.view().waiting().getFirst();
         if (lead.kind().equals("wait")) {
            throw new IllegalStateException("the fixture needs one remaining daily errand");
         } else {
            this.second = lead.id();
            log.log("Remaining available lead " + lead);
         }
      });
      pickFirstSuggestion(s, "errand");
      s.waitFor(
         "errand_is_the_temporary_pin",
         GAME,
         0.0F,
         10.0F,
         mc -> this.second.equals(QuestClientModel.view().tracker().quest()) && server(mc, p -> QuestService.state(p).waitDetour)
      );
      s.waitFor(
         "ordinary_clock_opens_main_and_reclaims_pin",
         GAME,
         0.0F,
         285.0F,
         mc -> {
            QuestView.TrackerView t = QuestClientModel.view().tracker();
            return t != null
               && t.quest() == null
               && t.opens() == null
               && QuestClientModel.view().waiting().isEmpty()
               && QuestServiceRules.hour(mc.level.getDefaultClockTime()) >= 18;
         }
      );
      s.action(
         "main_guide_and_unfinished_errand",
         GAME,
         0.0F,
         (mc, log) -> {
            QuestWaypointPayload wp = QuestClientModel.waypoint();
            long ticks = mc.level.getDefaultClockTime() - this.initialClock;
            HageQa.result(
               log,
               "evening_bunk_waypoint_returned",
               wp.shown() && wp.radius() == 0.5F && QuestUiQa.trackerWaitLines().isEmpty() && ticks >= 4000L,
               "elapsed " + ticks + " world ticks; " + wp
            );
            String card = paintedText(QuestUiQa.trackerLines());
            HageQa.result(
               log,
               "available_rest_instruction_replaces_wait_copy",
               card.contains("Rest at the orphanage to let the days pass") && !card.contains("in about") && !card.contains("While you wait"),
               card
            );
            HageQa.result(
               log,
               "no_quest_or_reward_change_on_return",
               server(
                  mc,
                  p -> {
                     QuestState state = QuestService.state(p);
                     return !state.waitDetour
                        && state.tracked == null
                        && QuestRules.isActive(state, this.second)
                        && state.quests.get("prelude/apr_ridge_scouts").completions == 1
                        && state.day == this.startDay;
                  }
               ),
               this.second
            );
         }
      );
      s.capture("main_guide_at_evening", GAME, 0.4F);
      s.action("restore_player", GAME, 0.8F, (mc, log) -> HageQa.onServer(mc, p -> {
         MinecraftServer srv = p.level().getServer();
         HageQa.hage(p).getGameRules().set(GameRules.ADVANCE_TIME, this.oldAdvance, srv);
         p.teleportTo(srv.getLevel(this.oldLevel), this.oldPosition.x, this.oldPosition.y, this.oldPosition.z, Set.of(), this.yaw, this.pitch, true);
         CloverStats.set(p, this.oldStats);
         QuestQa.load(p, this.oldSave);
         p.setGameMode(this.oldMode);
         return null;
      }));
      s.done(GAME, 0.3F);
   }

   private static String restAtEvening(int minutes) {
      return "You can rest at the orphanage this evening (in about " + minutes + " min).";
   }

   private static String paintedText(List<String> lines) {
      return String.join(" ", lines).replaceAll("\\s+", " ").trim();
   }

   private static void verifyRestCard(ClientAudit.Script s, String label, int minutes) {
      s.action(
         label,
         GAME,
         0.1F,
         (mc, log) -> {
            String prompt = restAtEvening(minutes);
            String card = paintedText(QuestUiQa.trackerLines());
            String heading = Component.translatable("blockclover.questui.tracker.waiting", new Object[]{"J"}).getString();
            String expected = prompt + " " + heading + " Smoke Beyond the South Field Sister Lily - Orphanage";
            int timer = card.indexOf("in about");
            HageQa.result(
               log,
               label,
               timer >= 0
                  && card.lastIndexOf("in about") == timer
                  && !card.contains("Rest at the orphanage to let the days pass")
                  && card.contains(expected)
                  && QuestServiceRules.minutesUntil(mc.level.getDefaultClockTime(), 18) == minutes,
               card
            );
         }
      );
   }

   private static void pickFirstSuggestion(ClientAudit.Script s, String label) {
      s.action("open_journal_for_" + label, GAME, 0.0F, (mc, log) -> ClientAudit.Script.tapKey(mc, 74));
      s.waitFor(label + "_main_tab", QuestJournalScreen.class, 0.0F, 8.0F, mc -> ((QuestJournalScreen)mc.gui.screen()).tab().equals("main"));
      s.waitFor(
         label + "_journal_keeps_future_rest_instruction",
         QuestJournalScreen.class,
         0.0F,
         6.0F,
         mc -> restAtEvening(QuestServiceRules.minutesUntil(mc.level.getDefaultClockTime(), 18))
            .equals(((QuestJournalScreen)mc.gui.screen()).waitInstruction())
      );
      s.capture(label + "_journal_lead", QuestJournalScreen.class, 0.35F);
      s.key("track_" + label, QuestJournalScreen.class, 0.5F, 257);
      s.key("close_" + label + "_journal", QuestJournalScreen.class, 0.9F, 74);
   }

   private static boolean atContact(Minecraft mc, String quest, String npc) {
      QuestView.TrackerView t = QuestClientModel.view().tracker();
      QuestWaypointPayload wp = QuestClientModel.waypoint();
      if (t != null && quest.equals(t.quest()) && wp.shown() && npc.equals(wp.npc())) {
         for (Entity e : mc.level.entitiesForRendering()) {
            if (e instanceof CloverPerson person
               && npc.equals(person.npcId())
               && !person.faded()
               && !person.isInvisible()
               && person.distanceToSqr(wp.x(), wp.y(), wp.z()) < 4.0) {
               return true;
            }
         }

         return false;
      } else {
         return false;
      }
   }

   private static void approachContact(ClientAudit.Script s, String npc, double dx, double dz) {
      s.action("approach_" + npc + "_using_live_waypoint", GAME, 0.0F, (mc, log) -> {
         QuestWaypointPayload wp = QuestClientModel.waypoint();
         HageQa.teleport(mc, wp.x() + dx, wp.y(), wp.z() + dz, 0.0F, 0.0F, GameType.SURVIVAL);
         log.log(npc + " waypoint " + wp);
      });
   }

   private static void talk(ClientAudit.Script s, String npc, String dialogue, int lines) {
      int[] aim = new int[]{0};
      s.waitFor(
         "aim_at_" + npc,
         GAME,
         0.4F,
         10.0F,
         mc -> {
            for (Entity entity : mc.level.entitiesForRendering()) {
               if (entity instanceof CloverPerson person
                  && person.npcId().equals(npc)
                  && !person.faded()
                  && !person.isInvisible()
                  && person.distanceToSqr(mc.player) < 16.0) {
                  ShoulderAimScenario.aimAt(mc, person.getEyePosition().add(0.0, -0.35, 0.0), aim);
                  return mc.hitResult instanceof EntityHitResult hit && hit.getEntity() == person;
               }
            }

            return false;
         }
      );
      s.action("use_key_on_" + npc, GAME, 0.0F, (mc, log) -> KeyMapping.click(mc.options.keyUse.getKey()));

      for (int i = 1; i <= lines; i++) {
         String text = "blockclover.prelude.dlg." + dialogue + ".n" + i;
         s.waitFor(npc + "_box_" + i, GAME, 0.0F, 8.0F, mc -> QuestClientModel.dialogue() != null && QuestClientModel.dialogue().text().equals(text));
         if (i == 1) {
            s.capture("laundry_" + npc + "_talk", GAME, 0.3F);
         }

         long[] retry = new long[]{0L};
         s.waitFor("answer_" + npc + "_" + i, GAME, 0.4F, 7.0F, mc -> {
            QuestDialoguePayload box = QuestClientModel.dialogue();
            if (box != null && box.text().equals(text)) {
               if (mc.level.getGameTime() >= retry[0]) {
                  QuestClientModel.reply(box.replies().getFirst().index());
                  retry[0] = mc.level.getGameTime() + 8L;
               }

               return false;
            } else {
               return true;
            }
         });
      }
   }

   private static <T> T server(Minecraft mc, Function<ServerPlayer, T> read) {
      try {
         return HageQa.onServer(mc, read);
      } catch (Exception var3) {
         throw new IllegalStateException(var3);
      }
   }
}
