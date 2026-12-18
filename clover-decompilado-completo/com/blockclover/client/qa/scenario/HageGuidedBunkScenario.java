package com.blockclover.client.qa.scenario;

import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestClientModel;
import com.blockclover.client.quest.QuestJournalScreen;
import com.blockclover.client.quest.QuestUiQa;
import com.blockclover.quest.CloverQuests;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.QuestRules;
import com.blockclover.quest.QuestSave;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.QuestServiceRules;
import com.blockclover.quest.QuestState;
import com.blockclover.quest.QuestView;
import com.blockclover.quest.QuestWaypoints;
import com.blockclover.quest.StoryClock;
import com.blockclover.stats.CloverStats;
import com.blockclover.stats.PlayerStats;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.commands.arguments.EntityAnchorArgument.Anchor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickBlock;

public final class HageGuidedBunkScenario implements ClientQaScenario, QuestClientModel.Listener {
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final BlockPos BUNK = QuestWaypoints.BUNKS.getFirst();
   private final AtomicInteger interactions = new AtomicInteger();
   private int blocked;
   private int rests;
   private int day;
   private long roadStartTick;
   private volatile long interactionTick;
   private static final int ROAD_REMAINING = 400;
   private volatile UUID owner;
   private QuestSave save;
   private PlayerStats stats;
   private boolean oldAdvance;
   private long oldClock;
   private StoryClock oldStoryClock;
   private ResourceKey<Level> oldDimension;
   private GameType oldMode;
   private Vec3 oldPosition;
   private float yaw;
   private float pitch;
   private final Consumer<RightClickBlock> observe = e -> {
      if (e.getEntity() instanceof ServerPlayer p && p.getUUID().equals(this.owner) && e.getHand() == InteractionHand.MAIN_HAND && BUNK.equals(e.getPos())) {
         this.interactionTick = p.level().getGameTime();
         this.interactions.incrementAndGet();
      }
   };

   @Override
   public String description() {
      return "Use the orphanage bunk during guided Hage without a countdown";
   }

   @Override
   public void notice(QuestState.Notice n) {
      if (n.kind().equals("blocked")) {
         this.blocked++;
      }

      if (n.kind().equals("rested")) {
         this.rests++;
      }
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.waitFor("living_owner", ANY, 0.0F, 90.0F, mc -> {
         if (mc.player != null && mc.player.isDeadOrDying()) {
            mc.player.respawn();
            return false;
         } else {
            RoadQuestScenario.closeChapterCards(mc);
            return mc.player != null && mc.getSingleplayerServer() != null && mc.gui.screen() == null;
         }
      });
      s.action("load_may_daytime_save_beside_the_bunk", ANY, 0.0F, (mc, log) -> {
         HageQa.onServer(mc, p -> {
            this.owner = p.getUUID();
            this.save = (QuestSave)p.getData(CloverQuests.QUEST_SAVE);
            this.oldStoryClock = (StoryClock)p.getData(CloverQuests.STORY_CLOCK);
            this.stats = CloverStats.stats(p);
            this.oldMode = p.gameMode.getGameModeForPlayer();
            this.oldPosition = p.position();
            this.oldDimension = p.level().dimension();
            this.yaw = p.getYRot();
            this.pitch = p.getXRot();
            ServerLevel hage = HageQa.hage(p);
            this.oldAdvance = (Boolean)hage.getGameRules().get(GameRules.ADVANCE_TIME);
            this.oldClock = hage.getDefaultClockTime();
            p.teleportTo(hage, BUNK.getX() + 1.5, BUNK.getY(), BUNK.getZ() + 0.5, Set.of(), 90.0F, 35.0F, true);
            p.setGameMode(GameType.SURVIVAL);
            hage.getGameRules().set(GameRules.ADVANCE_TIME, false, hage.getServer());
            clock(p, 18000L);
            QuestQa.reset(p);
            QuestQa.month(p, "may");
            QuestQa.complete(p, "prelude/may_mark");
            this.day = QuestService.state(p).day;
            QuestQa.setStoryTime(p, this.day, 6000);
            return null;
         });
         QuestClientModel.listen(this);
         NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, RightClickBlock.class, this.observe);
      });
      s.waitFor(
         "real_bunk_and_active_side_guidance",
         ANY,
         0.6F,
         65.0F,
         mc -> {
            RoadQuestScenario.closeChapterCards(mc);
            return mc.level != null
               && mc.player != null
               && mc.gui.screen() == null
               && QuestWaypoints.isBunk(mc.level, BUNK)
               && mc.player.distanceToSqr(Vec3.atCenterOf(BUNK)) < 10.0
               && QuestUiQa.showsTrainingLead();
         }
      );
      s.waitFor(
         "personal_afternoon_under_midnight_sky",
         ANY,
         0.2F,
         12.0F,
         mc -> mc.player != null
            && "afternoon".equals(QuestClientModel.view().periodId())
            && QuestServiceRules.hour(QuestClientModel.storyTimeOfDay(mc.player)) == 12
            && QuestServiceRules.hour(mc.level.getDefaultClockTime()) == 0
      );
      s.key("open_personal_calendar", ANY, 0.2F, 74);
      s.capture("journal_personal_afternoon_under_midnight_sky", QuestJournalScreen.class, 0.35F);
      s.key("close_personal_calendar", QuestJournalScreen.class, 0.15F, 74);
      this.use(s, "daytime", 1);
      s.check(
         "daytime_keeps_quest_day_and_shows_no_countdown",
         ANY,
         0.6F,
         mc -> this.blocked == 0 && this.rests == 0 && QuestClientModel.view().day() == this.day && QuestUiQa.showsTrainingLead()
      );
      s.capture("daytime_bunk_preserves_side_waypoint", ANY, 0.1F);
      s.action("personal_evening_under_shared_noon", ANY, 0.0F, (mc, log) -> HageQa.onServer(mc, p -> {
         clock(p, 6000L);
         QuestQa.setStoryTime(p, this.day, 12300);
         return null;
      }));
      this.use(s, "evening", 2);
      s.waitFor(
         "one_successful_rest_advances_the_personal_day",
         ANY,
         0.3F,
         12.0F,
         mc -> this.rests == 1 && this.blocked == 0 && QuestClientModel.view().day() == this.day + 1
      );
      s.action("return_to_bunk_view", ANY, 0.2F, (mc, log) -> RoadQuestScenario.closeChapterCards(mc));
      this.use(s, "repeat_evening", 3);
      s.check(
         "second_use_does_not_rest_twice_or_show_countdown",
         ANY,
         0.5F,
         mc -> this.blocked == 0 && this.rests == 1 && QuestClientModel.view().day() == this.day + 1
      );
      s.action("personal_clock_near_midnight_under_shared_noon", ANY, 0.0F, (mc, log) -> HageQa.onServer(mc, p -> {
         QuestQa.setStoryTime(p, this.day + 1, 17960);
         return null;
      }));
      s.waitFor(
         "playing_through_personal_midnight_adds_one_day",
         ANY,
         0.2F,
         20.0F,
         mc -> {
            try {
               return QuestClientModel.view().day() == this.day + 2
                  && HageQa.onServer(
                     mc,
                     p -> QuestServiceRules.hour(p.level().getDefaultClockTime()) == 12
                        && QuestServiceRules.hour(StoryClock.timeOfDay(p)) == 0
                        && StoryClock.day(p) == this.day + 2
                        && QuestService.state(p).day == this.day + 2
                  );
            } catch (Exception var3) {
               throw new IllegalStateException(var3);
            }
         }
      );
      this.roadReturn(s, false, 4);
      this.roadReturn(s, true, 5);
      s.action(
         "log_input_and_restore_fixture",
         ANY,
         0.1F,
         (mc, log) -> {
            log.log("Server bunk interactions=" + this.interactions + ", client blocked notices=" + this.blocked + ", successful rests=" + this.rests);
            QuestClientModel.unlisten(this);
            NeoForge.EVENT_BUS.unregister(this.observe);
            HageQa.onServer(
               mc,
               p -> {
                  ServerLevel hage = HageQa.hage(p);
                  clock(p, this.oldClock);
                  hage.getGameRules().set(GameRules.ADVANCE_TIME, this.oldAdvance, hage.getServer());
                  p.teleportTo(
                     hage.getServer().getLevel(this.oldDimension),
                     this.oldPosition.x,
                     this.oldPosition.y,
                     this.oldPosition.z,
                     Set.of(),
                     this.yaw,
                     this.pitch,
                     true
                  );
                  p.setGameMode(this.oldMode);
                  CloverStats.set(p, this.stats);
                  p.setData(CloverQuests.QUEST_SAVE, this.save);
                  p.setData(CloverQuests.STORY_CLOCK, this.oldStoryClock);
                  QuestQa.load(p, null);
                  return null;
               }
            );
         }
      );
      s.done(ANY, 0.1F);
   }

   private void roadReturn(ClientAudit.Script s, boolean atGate, int click) {
      String id = atGate ? "exam" : "west_portal";
      long threshold = atGate ? 72000L : 18000L;
      s.action("load_returning_traveler_before_" + id, ANY, 0.1F, (mc, log) -> HageQa.onServer(mc, p -> {
         QuestQa.returningRoadTraveler(p, atGate, 400);
         this.roadStartTick = p.level().getGameTime();
         return null;
      }));
      this.use(s, id, click);
      s.waitFor("next_poll_keeps_" + id + "_closed_after_bunk", ANY, 0.2F, 12.0F, mc -> this.roadState(mc, atGate, threshold, false));
      s.capture("back_in_hage_after_rest_" + id, ANY, 0.15F);
      if (atGate) {
         s.action("close_returning_travelers_world", ANY, 0.2F, (mc, log) -> mc.disconnectFromWorld(Component.empty()));
         s.waitFor("returning_world_closed", ANY, 0.0F, 65.0F, mc -> mc.level == null && mc.getSingleplayerServer() == null);
         s.action(
            "reopen_same_road_save",
            ANY,
            0.2F,
            (mc, log) -> mc.createWorldOpenFlows().openWorld(System.getProperty("blockclover.clientAuditWorld", "CloverQaFlat"), () -> {})
         );
         s.waitFor("reopened_exam_wait_still_closed", ANY, 0.2F, 65.0F, mc -> this.roadState(mc, true, threshold, false));
      }

      s.waitFor(id + "_opens_only_after_remaining_play", ANY, 0.2F, 60.0F, mc -> this.roadState(mc, atGate, threshold, true));
   }

   private boolean roadState(Minecraft mc, boolean atGate, long threshold, boolean expectedOpen) {
      if (mc.player != null && mc.getSingleplayerServer() != null) {
         QuestView.TrackerView wait = QuestClientModel.view().journalWait();

         try {
            return HageQa.onServer(
               mc,
               p -> {
                  QuestState state = QuestService.state(p);
                  long played = this.interactionTick - this.roadStartTick + StoryClock.timeOfDay(p);
                  if (state == null
                     || !this.owner.equals(p.getUUID())
                     || StoryClock.day(p) != 25
                     || QuestServiceRules.hour(StoryClock.timeOfDay(p)) != 6
                     || played < 25L
                     || Math.abs(state.roadClock - (threshold - 400L) - played) > 22L) {
                     return false;
                  } else {
                     return !atGate
                        ? QuestRules.isActive(state, "journey/west_portal")
                           && state.roadDayTwoStart >= threshold == expectedOpen
                           && state.roadClock >= threshold == expectedOpen
                        : state.roadArrival == 56000L
                           && wait != null
                           && (
                              expectedOpen
                                 ? "blockclover.road.ready.exam".equals(wait.hint()) || "blockclover.road.level.exam".equals(wait.hint())
                                 : "blockclover.road.wait.exam".equals(wait.hint())
                           )
                           && state.roadClock >= threshold == expectedOpen;
                  }
               }
            );
         } catch (Exception var8) {
            throw new IllegalStateException(var8);
         }
      } else {
         return false;
      }
   }

   private void use(ClientAudit.Script s, String step, int expected) {
      long[] nextUse = new long[]{0L};
      s.waitFor("server_received_orphanage_bunk_use_" + step, ANY, 0.3F, 20.0F, mc -> {
         if (this.interactions.get() >= expected) {
            return true;
         } else {
            RoadQuestScenario.closeChapterCards(mc);
            if (mc.gui.screen() != null || System.nanoTime() < nextUse[0]) {
               return false;
            } else if (!QuestWaypoints.isBunk(mc.level, BUNK)) {
               throw new IllegalStateException("Missing orphanage bunk");
            } else {
               Vec3 at = Vec3.atCenterOf(BUNK);
               mc.player.lookAt(Anchor.EYES, at);
               mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, new BlockHitResult(at, Direction.UP, BUNK, false));
               nextUse[0] = System.nanoTime() + 2000000000L;
               return false;
            }
         }
      });
   }

   private static void clock(ServerPlayer p, long time) {
      MinecraftServer server = p.level().getServer();
      server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), "execute in blockclover:hage run time set " + time);
   }
}
