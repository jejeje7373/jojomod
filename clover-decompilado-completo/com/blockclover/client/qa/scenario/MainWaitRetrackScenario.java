package com.blockclover.client.qa.scenario;

import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestClientModel;
import com.blockclover.client.quest.QuestJournalScreen;
import com.blockclover.client.quest.QuestMonthScreen;
import com.blockclover.client.quest.QuestUiQa;
import com.blockclover.farming.CloverFarming;
import com.blockclover.farming.FarmBasket;
import com.blockclover.npc.CloverPerson;
import com.blockclover.quest.CloverQuests;
import com.blockclover.quest.QuestData;
import com.blockclover.quest.QuestDialoguePayload;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.QuestSave;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.QuestServiceRules;
import com.blockclover.quest.QuestState;
import com.blockclover.quest.QuestView;
import com.blockclover.quest.QuestWaypointPayload;
import com.blockclover.quest.QuestWaypoints;
import com.blockclover.quest.site.Errands;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.stats.CloverStats;
import com.blockclover.stats.PlayerStats;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.commands.arguments.EntityAnchorArgument.Anchor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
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
import net.neoforged.neoforge.network.PacketDistributor;

public final class MainWaitRetrackScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final Class<?> BOOK = QuestJournalScreen.class;
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final String SCOUTS = "prelude/apr_ridge_scouts";
   private static final String SENDOFF = "prelude/sep_sendoff";
   private static final String STORY = "Main story";
   private static final String LILY = "Smoke Beyond the South Field";
   private static final BlockPos BUNK = QuestWaypoints.BUNKS.getFirst();
   private String originalSave;
   private PlayerStats originalStats;
   private FarmBasket originalBasket;
   private int originalFood;
   private CameraType originalCamera;
   private GameType originalMode;
   private ResourceKey<Level> originalLevel;
   private Vec3 originalPosition;
   private float yaw;
   private float pitch;
   private boolean oldAdvance;
   private long oldWorldTime;
   private long clockOffset;
   private int aprilDay;
   private MainWaitRetrackScenario.SideProgress accepted;

   @Override
   public String description() {
      return "Retrack April's main-story wait via J, through side travel, rejoin, evening and the September sleep step";
   }

   @Override
   public long timeoutSeconds() {
      return 365L;
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.action("stage_survival_after_april_training", GAME, 0.0F, (mc, log) -> {
         this.originalCamera = mc.options.getCameraType();
         mc.options.setCameraType(CameraType.FIRST_PERSON);
         HageQa.onServer(mc, p -> {
            this.originalSave = ((QuestSave)p.getData(CloverQuests.QUEST_SAVE)).json().toString();
            this.originalStats = CloverStats.stats(p);
            this.originalBasket = (FarmBasket)p.getData(CloverAttachments.FARM_BASKET);
            this.originalFood = p.getFoodData().getFoodLevel();
            this.originalMode = p.gameMode.getGameModeForPlayer();
            this.originalLevel = p.level().dimension();
            this.originalPosition = p.position();
            this.yaw = p.getYRot();
            this.pitch = p.getXRot();
            ServerLevel hage = HageQa.hage(p);
            this.oldAdvance = (Boolean)hage.getGameRules().get(GameRules.ADVANCE_TIME);
            this.oldWorldTime = hage.getDefaultClockTime();
            hage.getGameRules().set(GameRules.ADVANCE_TIME, true, hage.getServer());
            p.teleportTo(hage, 79.5, 73.0, 72.5, Set.of(), 150.0F, 10.0F, true);
            p.setGameMode(GameType.SURVIVAL);
            if (((QuestSave)p.getData(CloverQuests.QUEST_SAVE)).newer()) {
               QuestQa.load(p, "{}");
            }

            QuestQa.reset(p);
            CloverStats.setRace(p, "human", "commoner");
            CloverStats.setLevel(p, 5);
            QuestQa.month(p, "april");
            QuestQa.complete(p, "prelude/apr_water");
            return null;
         });
      });
      s.command("stage_world_clock_in_the_afternoon", GAME, 0.2F, "execute in blockclover:hage run time set 9900");
      s.waitFor("real_rest_wait_and_live_bunk_pin", GAME, 0.15F, 15.0F, MainWaitRetrackScenario::aprilWait);
      s.action("remember_server_clock_and_personal_day", GAME, 0.0F, (mc, log) -> HageQa.onServer(mc, p -> {
         this.clockOffset = p.level().getDefaultClockTime() - p.level().getGameTime();
         this.aprilDay = QuestService.state(p).day;
         log.log("Clock " + p.level().getDefaultClockTime() + ", personal day " + this.aprilDay);
         return null;
      }));
      s.capture("april_initial_countdown_and_laundry", GAME, 0.3F);
      open(s, "tracked");
      select(s, "current_main_wait", "Main story", 265);
      detail(s, "untrack_available", "Main story", "Untrack");
      s.key("untrack_main_from_journal", BOOK, 0.25F, 257);
      close(s, "after_untrack");
      s.waitFor("deliberate_untrack_removes_tracker_and_pin", GAME, 0.1F, 10.0F, MainWaitRetrackScenario::hidden);
      open(s, "discoverable");
      detail(s, "untracked_wait_selected_on_reopen", "Main story", "Track");
      s.capture("journal_untracked_wait_track", BOOK, 0.35F);
      close(s, "before_rejoin");
      s.waitFor("reading_j_did_not_retrack", GAME, 0.1F, 8.0F, MainWaitRetrackScenario::hidden);
      s.action("disconnect_from_the_untracked_survival_save", GAME, 0.2F, (mc, log) -> mc.disconnectFromWorld(Component.empty()));
      s.waitFor("save_closed", ANY, 0.0F, 45.0F, mc -> mc.level == null && mc.getSingleplayerServer() == null);
      s.action(
         "open_the_same_world",
         ANY,
         0.25F,
         (mc, log) -> mc.createWorldOpenFlows().openWorld(System.getProperty("blockclover.clientAuditWorld", "CloverQaFlat"), () -> {})
      );
      s.waitFor(
         "rejoin_preserves_hidden_choice_and_running_wait",
         GAME,
         0.3F,
         60.0F,
         mc -> QuestClientModel.view().mainRest() != null && hidden(mc) && this.beforeEvening(mc)
      );
      s.capture("same_save_still_untracked", GAME, 0.3F);
      open(s, "after_rejoin");
      detail(s, "persisted_wait_offers_track", "Main story", "Track");
      s.key("retrack_main_from_reopened_save", BOOK, 0.25F, 257);
      close(s, "after_retrack");
      s.waitFor("countdown_side_leads_and_exact_bunk_restored", GAME, 0.3F, 10.0F, MainWaitRetrackScenario::aprilWait);
      s.capture("retracked_countdown_and_bunk", GAME, 0.3F);
      open(s, "choose_side");
      select(s, "lilys_offer", "Smoke Beyond the South Field", 264);
      detail(s, "side_offers_track", "Smoke Beyond the South Field", "Track");
      s.key("track_lilys_available_side_quest", BOOK, 0.3F, 257);
      close(s, "side_tracked");
      s.waitFor("side_points_to_lily", GAME, 0.2F, 12.0F, mc -> sidePin("lily"));
      s.action("approach_sister_lily_at_tracked_contact", GAME, 0.3F, (mc, log) -> {
         QuestWaypointPayload wp = QuestClientModel.waypoint();
         HageQa.teleport(mc, wp.x() - 1.6, wp.y(), wp.z(), -90.0F, 0.0F, GameType.SURVIVAL);
      });
      long[] retry = new long[]{0L};
      s.waitFor(
         "speak_to_lily_in_survival",
         GAME,
         0.3F,
         15.0F,
         mc -> {
            QuestDialoguePayload box = QuestClientModel.dialogue();
            if (box != null) {
               return box.text().equals("blockclover.prelude.dlg.apr_ridge_scouts_s1.n1");
            } else {
               for (Entity entity : mc.level.entitiesForRendering()) {
                  if (entity instanceof CloverPerson person
                     && person.npcId().equals("lily")
                     && !person.faded()
                     && mc.player.distanceToSqr(person) < 12.0
                     && mc.player.hasLineOfSight(person)
                     && mc.level.getGameTime() >= retry[0]) {
                     Vec3 aim = person.getEyePosition().add(0.0, -0.3, 0.0);
                     mc.player.lookAt(Anchor.EYES, aim);
                     mc.gameMode.interact(mc.player, person, new EntityHitResult(person, aim), InteractionHand.MAIN_HAND);
                     retry[0] = mc.level.getGameTime() + 8L;
                  }
               }

               return false;
            }
         }
      );
      s.action("accept_laundry_dialogue", GAME, 0.45F, (mc, log) -> {
         QuestDialoguePayload box = QuestClientModel.dialogue();
         QuestClientModel.reply(box.replies().getFirst().index());
      });
      s.waitFor(
         "accepted_side_points_to_south_hill",
         GAME,
         0.2F,
         15.0F,
         mc -> {
            QuestView.TrackerView t = QuestClientModel.view().tracker();
            QuestWaypointPayload wp = QuestClientModel.waypoint();
            return t != null
               && "prelude/apr_ridge_scouts".equals(t.quest())
               && wp.shown()
               && "blockclover.prelude.place.hill_camp_south".equals(wp.placeName())
               && QuestClientModel.dialogue() == null;
         }
      );
      s.action("record_side_progress_before_repinning", GAME, 0.0F, (mc, log) -> {
         this.accepted = read(mc, MainWaitRetrackScenario.SideProgress::read);
         log.log("Accepted side quest: " + this.accepted);
      });
      s.capture("side_quest_yuno_pin", GAME, 0.3F);
      open(s, "side_active");
      s.waitFor("active_side_tab", BOOK, 0.25F, 6.0F, mc -> ((QuestJournalScreen)mc.gui.screen()).tab().equals("side"));
      s.key("choose_main_tab", BOOK, 0.2F, 49);
      detail(s, "main_wait_offers_track_from_side", "Main story", "Track");
      s.capture("main_wait_available_while_side_tracked", BOOK, 0.3F);
      s.key("switch_from_side_back_to_wait", BOOK, 0.25F, 257);
      close(s, "switch_back");
      s.waitFor(
         "restored_main_keeps_the_accepted_side",
         GAME,
         0.2F,
         10.0F,
         mc -> aprilWait(mc) && this.beforeEvening(mc) && this.accepted.equals(read(mc, MainWaitRetrackScenario.SideProgress::read))
      );
      s.waitFor(
         "ordinary_clock_opens_evening_rest",
         GAME,
         0.25F,
         145.0F,
         mc -> {
            QuestView.TrackerView t = QuestClientModel.view().tracker();
            return t != null
               && t.quest() == null
               && t.opens() == null
               && bunkPin()
               && QuestUiQa.trackerLines().stream().anyMatch(l -> l.contains("Rest at the orphanage"))
               && QuestServiceRules.hour(mc.level.getDefaultClockTime()) >= 18;
         }
      );
      s.action(
         "clock_and_progress_before_bunk_use",
         GAME,
         0.1F,
         (mc, log) -> HageQa.onServer(
            mc,
            p -> {
               QuestState st = QuestService.state(p);
               long world = p.level().getDefaultClockTime();
               HageQa.result(
                  log,
                  "journal_tracking_never_changed_clock_or_side_progress",
                  Math.abs(world - p.level().getGameTime() - this.clockOffset) <= 1L
                     && st.day == this.aprilDay
                     && this.accepted.equals(MainWaitRetrackScenario.SideProgress.read(p))
                     && !st.sleptAhead,
                  "world "
                     + world
                     + ", time offset delta "
                     + (world - p.level().getGameTime() - this.clockOffset)
                     + ", personal day "
                     + st.day
                     + ", side "
                     + MainWaitRetrackScenario.SideProgress.read(p)
               );
               return null;
            }
         )
      );
      s.capture("main_rest_open_at_evening", GAME, 0.3F);
      s.action(
         "approach_bunk_indicated_by_waypoint",
         GAME,
         0.0F,
         (mc, log) -> HageQa.teleport(mc, BUNK.getX() + 1.5, BUNK.getY(), BUNK.getZ() + 0.5, 90.0F, 35.0F, GameType.SURVIVAL)
      );
      s.action("use_the_actual_orphanage_bunk", GAME, 0.8F, (mc, log) -> {
         if (!QuestWaypoints.isBunk(mc.level, BUNK)) {
            throw new IllegalStateException("Missing orphanage bunk");
         } else {
            mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(BUNK), Direction.UP, BUNK, false));
         }
      });
      s.waitFor("ordinary_april_month_card", QuestMonthScreen.class, 0.1F, 25.0F, mc -> true);
      s.key("continue_into_may", QuestMonthScreen.class, 1.0F, 257);
      s.waitFor(
         "may_moving_mark_is_next",
         GAME,
         0.3F,
         20.0F,
         mc -> {
            QuestView.TrackerView t = QuestClientModel.view().tracker();
            return t != null
               && "prelude/may_mark".equals(t.quest())
               && QuestClientModel.view().day() == this.aprilDay + 1
               && QuestClientModel.waypoint().shown()
               && QuestUiQa.trackerLines().contains("The Moving Mark");
         }
      );
      s.capture("may_main_after_normal_rest", GAME, 0.3F);
      authoredSleepStep(s);
      s.action(
         "restore_original_player_and_clock",
         GAME,
         0.3F,
         (mc, log) -> {
            mc.options.setCameraType(this.originalCamera);
            HageQa.onServer(
               mc,
               p -> {
                  MinecraftServer srv = p.level().getServer();
                  srv.getCommands()
                     .performPrefixedCommand(
                        srv.createCommandSourceStack().withSuppressedOutput(),
                        "execute in blockclover:hage run time set " + Math.floorMod(this.oldWorldTime, 24000)
                     );
                  HageQa.hage(p).getGameRules().set(GameRules.ADVANCE_TIME, this.oldAdvance, srv);
                  p.teleportTo(
                     srv.getLevel(this.originalLevel),
                     this.originalPosition.x,
                     this.originalPosition.y,
                     this.originalPosition.z,
                     Set.of(),
                     this.yaw,
                     this.pitch,
                     true
                  );
                  p.setData(CloverAttachments.FARM_BASKET, this.originalBasket);
                  PacketDistributor.sendToPlayer(p, CloverFarming.snapshot(p), new CustomPacketPayload[0]);
                  p.getFoodData().setFoodLevel(this.originalFood);
                  CloverStats.set(p, this.originalStats);
                  QuestQa.load(p, this.originalSave);
                  p.setGameMode(this.originalMode);
                  return null;
               }
            );
         }
      );
      s.done(GAME, 0.2F);
   }

   private static void authoredSleepStep(ClientAudit.Script s) {
      s.command("stage_september_daytime", GAME, 0.2F, "execute in blockclover:hage run time set 6200");
      s.action("stage_sendoff_before_last_shared_meal", GAME, 0.3F, (mc, log) -> HageQa.onServer(mc, p -> {
         QuestQa.reset(p);
         CloverStats.setLevel(p, 9);
         QuestQa.month(p, "september");
         QuestQa.complete(p, "prelude/sep_inspect");
         QuestQa.complete(p, "prelude/sep_final_trial");
         QuestQa.goTo(p, "stove");
         if (!QuestQa.step(p, "prelude/sep_sendoff")) {
            throw new IllegalStateException("Missing Send-Off offer after the final trial");
         } else {
            p.setData(CloverAttachments.FARM_BASKET, FarmBasket.EMPTY);
            p.getFoodData().setFoodLevel(15);
            Errands.give(p, "hearth_flatbread");
            return null;
         }
      }));
      s.waitFor("sendoff_eat_step", GAME, 0.2F, 10.0F, mc -> "s2".equals(releasedStep(mc, "prelude/sep_sendoff")));
      s.action("eat_sendoff_meal_using_R", GAME, 0.4F, (mc, log) -> ClientAudit.Script.tapKey(mc, 82));
      s.waitFor(
         "meal_enters_authored_sleep_wait",
         GAME,
         0.3F,
         12.0F,
         mc -> "s3".equals(releasedStep(mc, "prelude/sep_sendoff")) && QuestClientModel.view().mainRest() != null && bunkPin()
      );
      open(s, "authored_sleep");
      select(s, "sendoff_wait", "The Send-Off", 265);
      detail(s, "authored_wait_has_untrack", "The Send-Off", "Untrack");
      s.key("untrack_sendoff", BOOK, 0.2F, 257);
      close(s, "sendoff_hidden");
      s.waitFor("authored_wait_stays_hidden", GAME, 0.2F, 8.0F, MainWaitRetrackScenario::hidden);
      open(s, "find_sendoff");
      select(s, "untracked_sendoff", "The Send-Off", 265);
      detail(s, "existing_quest_offers_track", "The Send-Off", "Track");
      s.key("retrack_sendoff", BOOK, 0.2F, 257);
      close(s, "sendoff_retracked");
      s.waitFor(
         "sendoff_keeps_s3_with_live_timer_and_bunk",
         GAME,
         0.3F,
         10.0F,
         mc -> {
            QuestView.TrackerView t = QuestClientModel.view().tracker();
            return t != null
               && "prelude/sep_sendoff".equals(t.quest())
               && "s3".equals(t.step())
               && t.opens() != null
               && bunkPin()
               && QuestUiQa.trackerLines().stream().anyMatch(l -> l.contains("in about"));
         }
      );
      s.capture("sendoff_sleep_retracked", GAME, 0.3F);
   }

   private static String releasedStep(Minecraft mc, String quest) {
      return read(mc, p -> {
         QuestData.Step step = QuestService.currentStep(p, quest);
         return step == null ? "" : step.id;
      });
   }

   private boolean beforeEvening(Minecraft mc) {
      return read(mc, p -> {
         QuestState st = QuestService.state(p);
         return st.day == this.aprilDay && !st.sleptAhead && QuestServiceRules.hour(p.level().getDefaultClockTime()) < 18;
      });
   }

   private static boolean aprilWait(Minecraft mc) {
      QuestView v = QuestClientModel.view();
      QuestView.TrackerView t = v.tracker();
      int minutes = QuestServiceRules.minutesUntil(mc.level.getDefaultClockTime(), 18);
      return t != null
         && t.quest() == null
         && t.opens() != null
         && t.opens().hour() == 18
         && bunkPin()
         && !QuestUiQa.trackerWaitLines().isEmpty()
         && String.join(" ", QuestUiQa.trackerLines()).contains("in about " + minutes + " min");
   }

   private static boolean hidden(Minecraft mc) {
      QuestView v = QuestClientModel.view();
      return v.untracked()
         && v.tracker() == null
         && !QuestClientModel.waypoint().shown()
         && QuestUiQa.trackerLines().isEmpty()
         && read(mc, p -> QuestService.state(p).untracked);
   }

   private static boolean bunkPin() {
      QuestWaypointPayload wp = QuestClientModel.waypoint();
      return wp.shown()
         && wp.radius() == 0.5F
         && QuestWaypoints.BUNKS.stream().anyMatch(b -> Vec3.atBottomCenterOf(b).distanceToSqr(wp.x(), wp.y(), wp.z()) < 0.01);
   }

   private static boolean sidePin(String npc) {
      QuestView.TrackerView t = QuestClientModel.view().tracker();
      QuestWaypointPayload wp = QuestClientModel.waypoint();
      return t != null && "prelude/apr_ridge_scouts".equals(t.quest()) && wp.shown() && npc.equals(wp.npc());
   }

   private static void open(ClientAudit.Script s, String phase) {
      s.action("open_j_" + phase, GAME, 0.25F, (mc, log) -> ClientAudit.Script.tapKey(mc, 74));
   }

   private static void close(ClientAudit.Script s, String phase) {
      s.key("close_j_" + phase, BOOK, 0.4F, 74);
   }

   private static void detail(ClientAudit.Script s, String phase, String title, String button) {
      s.waitFor(
         phase,
         BOOK,
         0.2F,
         5.0F,
         mc -> {
            QuestJournalScreen page = (QuestJournalScreen)mc.gui.screen();
            List<String> lines = page.waitDetailLines();
            return lines.size() >= 4
               && title.equals(lines.getFirst())
               && button.equals(lines.get(3))
               && (!title.equals("Main story") || page.waitInstruction().contains("in about"));
         }
      );
   }

   private static void select(ClientAudit.Script s, String phase, String title, int key) {
      long[] next = new long[]{0L};
      s.waitFor("select_" + phase, BOOK, 0.3F, 8.0F, mc -> {
         List<String> lines = ((QuestJournalScreen)mc.gui.screen()).waitDetailLines();
         if (lines.isEmpty()) {
            return false;
         } else if (title.equals(lines.getFirst())) {
            return true;
         } else {
            if (mc.level.getGameTime() >= next[0]) {
               try {
                  ClientAudit.Script.tapKey(mc, key);
               } catch (ReflectiveOperationException var6) {
                  throw new IllegalStateException("Could not select journal row", var6);
               }

               next[0] = mc.level.getGameTime() + 4L;
            }

            return false;
         }
      });
   }

   private static <T> T read(Minecraft mc, Function<ServerPlayer, T> query) {
      try {
         return HageQa.onServer(mc, query);
      } catch (Exception var3) {
         throw new IllegalStateException(var3);
      }
   }

   private record SideProgress(int step, int count, int completions, boolean paid, String status, long questXp, Map<String, Integer> trust) {
      static MainWaitRetrackScenario.SideProgress read(ServerPlayer player) {
         QuestState s = QuestService.state(player);
         QuestState.Progress progress = s.quests.get("prelude/apr_ridge_scouts");
         return new MainWaitRetrackScenario.SideProgress(
            progress.step, progress.count, progress.completions, progress.paid, progress.status, s.xpEarned, Map.copyOf(s.trust)
         );
      }
   }
}
