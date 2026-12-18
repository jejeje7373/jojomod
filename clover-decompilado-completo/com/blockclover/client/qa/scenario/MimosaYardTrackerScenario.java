package com.blockclover.client.qa.scenario;

import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.magic.ClientMimosaEffects;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestClientModel;
import com.blockclover.client.quest.QuestMonthScreen;
import com.blockclover.client.quest.QuestUiQa;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverMimosaKit;
import com.blockclover.magic.CloverPages;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.magic.MovePicks;
import com.blockclover.magic.UnlockMarks;
import com.blockclover.network.CastStartPayload;
import com.blockclover.network.CloverMimosaEventPayload;
import com.blockclover.quest.CloverQuests;
import com.blockclover.quest.QuestData;
import com.blockclover.quest.QuestLoader;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.QuestRules;
import com.blockclover.quest.QuestSave;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.QuestState;
import com.blockclover.quest.QuestView;
import com.blockclover.quest.site.DrillProp;
import com.blockclover.quest.site.DrillRules;
import com.blockclover.quest.site.Drills;
import com.blockclover.quest.site.QuestTargets;
import com.blockclover.quest.site.SiteGround;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.stats.CloverMana;
import com.blockclover.stats.CloverStats;
import com.blockclover.stats.PlayerMana;
import com.blockclover.stats.PlayerStats;
import com.mojang.authlib.GameProfile;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;

public final class MimosaYardTrackerScenario implements ClientQaScenario {
   private static final String M4 = "prelude/m4";
   private static final String FIXED = "cast_targets";
   private static final String MOVING = "moving_target";
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final DrillProp.Kind TARGET = DrillProp.Kind.TARGET;
   private static final DrillProp.Kind SWING = DrillProp.Kind.SWING;
   private String zeroStory;
   private String savedStory;
   private CloverPlayerGrimoire savedBooks;
   private ItemStack savedHand;
   private PlayerStats savedStats;
   private PlayerMana savedMana;
   private UnlockMarks savedMarks;
   private MovePicks savedPicks;
   private GameType savedMode;
   private ServerLevel savedLevel;
   private Vec3 savedPos;
   private float yaw;
   private float pitch;
   private long previousCast;
   private final boolean verifyFaceGuides;
   private final boolean fixedViewsOnly;
   private String primaryRecord;
   private String neighborRecord;

   public MimosaYardTrackerScenario() {
      this(false);
   }

   public MimosaYardTrackerScenario(boolean verifyFaceGuides) {
      this(verifyFaceGuides, false);
   }

   private MimosaYardTrackerScenario(boolean verifyFaceGuides, boolean fixedViewsOnly) {
      this.verifyFaceGuides = verifyFaceGuides;
      this.fixedViewsOnly = fixedViewsOnly;
   }

   public static MimosaYardTrackerScenario fixedViews() {
      return new MimosaYardTrackerScenario(true, true);
   }

   @Override
   public String description() {
      return "Flower of Truth on the Hage yard targets, live quest card, repeat hint and separate player credit";
   }

   @Override
   public long timeoutSeconds() {
      return 365L;
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.command("daylight_in_the_yard", GAME, 0.0F, "execute in blockclover:hage run time set noon");
      s.command("clear_view_of_the_targets", GAME, 0.0F, "execute in blockclover:hage run weather clear");
      s.action("stand_at_actual_yard", GAME, 0.5F, (mc, log) -> HageQa.onServer(mc, p -> {
         this.savedLevel = p.level();
         this.savedPos = p.position();
         this.yaw = p.getYRot();
         this.pitch = p.getXRot();
         this.savedMode = p.gameMode.getGameModeForPlayer();
         this.savedStory = ((QuestSave)p.getData(CloverQuests.QUEST_SAVE)).json().toString();
         this.savedBooks = CloverPlayerGrimoire.of(p);
         this.savedHand = p.getMainHandItem().copy();
         this.savedStats = CloverStats.stats(p);
         this.savedMana = (PlayerMana)p.getData(CloverAttachments.PLAYER_MANA);
         this.savedMarks = (UnlockMarks)p.getData(CloverAttachments.UNLOCK_MARKS);
         this.savedPicks = (MovePicks)p.getData(CloverAttachments.MOVE_PICKS);
         Vec3 pos = SiteGround.anchor("yard", "cast_stand").add(5.0, 0.0, 0.0);
         p.setGameMode(GameType.SURVIVAL);
         p.teleportTo(HageQa.hage(p), pos.x, pos.y, pos.z, Set.of(), -90.0F, 0.0F, true);
         return null;
      }));
      s.action("stage_first_spell_lesson", GAME, 0.2F, (mc, log) -> HageQa.onServer(mc, p -> {
         QuestQa.reset(p);

         for (String prior : List.of("prelude/m6", "prelude/m1", "prelude/m2", "prelude/m3")) {
            QuestQa.complete(p, prior);
         }

         p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
         p.removeData(CloverAttachments.BOUND_GRIMOIRES);
         CloverPlayerGrimoire.bind(p, CloverGrimoires.book("mimosa"));
         CloverStats.setLevel(p, 3);
         CloverMana.fill(p);
         QuestQa.start(p, "prelude/m4");

         for (int ix = 0; ix < 3; ix++) {
            QuestQa.step(p, "prelude/m4");
         }

         QuestData.Step step = QuestRules.currentStep(QuestLoader.data(), QuestService.state(p), "prelude/m4");
         HageQa.result(log, "actual_m4_spell_step", step != null && "cast_targets".equals(step.drill), String.valueOf(step));
         HageQa.result(log, "earned_truth_page_open", CloverPages.unlocked(p, "mimosa_flower_of_truth"), CloverPages.steps(p, "mimosa").toString());
         return null;
      }));
      HageQa.putAwayReveal(s, "earned_mimosa_page");
      s.waitFor("acknowledge_prior_quest_receipts", ClientAudit.AnyScreen.class, 0.7F, 18.0F, mc -> {
         if (mc.gui.screen() instanceof QuestMonthScreen month) {
            month.onClose();
         }

         return mc.gui.screen() == null && QuestClientModel.view().montage() == null;
      });
      s.action("track_lesson", GAME, 0.1F, (mc, log) -> QuestClientModel.track("prelude/m4"));
      HageQa.drawBook(s, "draw_rolled_starter", "mimosa");
      s.waitForTicks("yard_populated", GAME, 0.0F, 360, 40.0F, mc -> prop(mc, TARGET, 4) != null && prop(mc, SWING, 2) != null);
      s.action(
         "yard_trace",
         GAME,
         0.0F,
         (mc, log) -> HageQa.onServer(
            mc,
            p -> {
               Vec3 target = SiteGround.anchor("yard", "cast_5");
               log.log(
                  "yard place "
                     + SiteGround.place(p.level(), "yard")
                     + ", story "
                     + QuestService.state(p).started
                     + ", target chunk ticking "
                     + (target != null && p.level().isPositionEntityTicking(BlockPos.containing(target)))
                     + ", server targets "
                     + Drills.props(p, TARGET).size()
                     + ", swings "
                     + Drills.props(p, SWING).size()
               );
               return null;
            }
         )
      );
      s.action(
         "check_built_target_banks",
         GAME,
         0.0F,
         (mc, log) -> HageQa.onServer(
            mc,
            p -> {
               int fixed = 0;
               int hay = 0;
               int chain = 0;

               for (int ixx = 1; ixx <= 5; ixx++) {
                  BlockPos at = BlockPos.containing(SiteGround.anchor("yard", "cast_" + ixx));
                  if (p.level().getBlockState(at).is(Blocks.TARGET)) {
                     fixed++;
                  }

                  if (p.level().getBlockState(at.above()).is(Blocks.HAY_BLOCK)) {
                     hay++;
                  }
               }

               for (int ix = 1; ix <= 3; ix++) {
                  BlockPos atx = BlockPos.containing(SiteGround.anchor("yard", "swing_" + ix));
                  if (p.level().getBlockState(atx.above()).is(Blocks.IRON_CHAIN)) {
                     chain++;
                  }
               }

               HageQa.result(
                  log,
                  "yard_blocks_and_hanging_frame",
                  fixed == 5 && hay == 3 && chain == 3,
                  fixed + " fixed faces, " + hay + " on hay wall, " + chain + " chain anchors"
               );
               return null;
            }
         )
      );
      row(s, "initial_zero", "Distinct targets hit 0/5", true);
      s.action("empty_first_lesson_owner_record", GAME, 0.0F, (mc, log) -> HageQa.onServer(mc, p -> {
         this.zeroStory = ((QuestSave)p.getData(CloverQuests.QUEST_SAVE)).json().toString();
         return null;
      }));
      if (this.verifyFaceGuides) {
         YardTargetSweepScenario.guides(s, "five_open_fixed_faces", -1, 0, -1);
      }

      if (this.verifyFaceGuides) {
         YardGuideFrames.fixed(s, "yard_five_remaining");
      }

      this.cast(s, "first_hay_wall_face", TARGET, 2);
      row(s, "first_counts", "Distinct targets hit 1/5", true);
      if (this.verifyFaceGuides) {
         YardTargetSweepScenario.guides(s, "only_the_credited_fixed_face_complete", -1, 4, -1);
      }

      s.action(
         "second_player_same_face",
         GAME,
         0.0F,
         (mc, log) -> HageQa.onServer(
            mc,
            p -> {
               FakePlayer peer = new FakePlayer(p.level(), new GameProfile(UUID.randomUUID(), "YardNeighbor"));
               peer.setPos(p.position());
               QuestQa.load(peer, this.zeroStory);
               DrillProp board = Drills.props(p, TARGET).stream().filter(q -> q.spot() == 2).findFirst().orElseThrow();
               boolean clean = count(peer, "cast_targets") == 0;
               QuestTargets.onMoveImpact(peer, board.getBoundingBox().getCenter(), 0.1);
               HageQa.result(
                  log,
                  "same_face_counts_for_second_player",
                  clean && count(peer, "cast_targets") == 1 && count(p, "cast_targets") == 1,
                  "owner " + count(p, "cast_targets") + ", other player " + count(peer, "cast_targets")
               );
               if (this.verifyFaceGuides) {
                  DrillProp post = Drills.props(p, TARGET).stream().filter(q -> q.spot() == 0).findFirst().orElseThrow();
                  QuestTargets.onMoveImpact(peer, post.getBoundingBox().getCenter(), 0.1);
                  HageQa.result(
                     log,
                     "neighbors_have_distinct_fixed_credit",
                     count(p, "cast_targets") == 1 && count(peer, "cast_targets") == 2,
                     "owner "
                        + p.getUUID()
                        + " "
                        + QuestService.state(p).drillHits.get("cast_targets")
                        + ", neighbor "
                        + peer.getUUID()
                        + " "
                        + QuestService.state(peer).drillHits.get("cast_targets")
                  );
                  this.primaryRecord = ((QuestSave)p.getData(CloverQuests.QUEST_SAVE)).json().toString();
                  this.neighborRecord = ((QuestSave)peer.getData(CloverQuests.QUEST_SAVE)).json().toString();
               }

               return null;
            }
         )
      );
      if (this.verifyFaceGuides) {
         YardGuideFrames.behindShoulder(s, "yard_left_post_behind_shoulder");
         YardGuideFrames.fixed(s, "yard_owner_fixed_marks");
         s.action("load_neighbor_record_for_render", GAME, 0.0F, (mc, log) -> HageQa.onServer(mc, p -> {
            QuestQa.load(p, this.neighborRecord);
            return null;
         }));
         YardTargetSweepScenario.guides(s, "neighbor_sees_own_two_checks", -1, 5, -1);
         YardGuideFrames.fixed(s, "yard_neighbor_fixed_marks");
         s.action("restore_primary_record_for_play", GAME, 0.0F, (mc, log) -> HageQa.onServer(mc, p -> {
            QuestQa.load(p, this.primaryRecord);
            return null;
         }));
         YardTargetSweepScenario.guides(s, "owner_restored_to_own_one_check", -1, 4, -1);
         s.waitForTicks("flower_at_the_credited_face_finished_fading", GAME, 0.0F, 200, 25.0F, mc -> {
            CloverMimosaEventPayload ended = ClientMimosaEffects.events(mc.player.getId(), this.previousCast, "mimosa_flower_of_truth").ended();
            return ended != null && mc.level.getGameTime() - ended.tick() > 25L;
         });
         YardGuideFrames.fixed(s, "yard_owner_after_flowers_fade");
         YardGuideFrames.behindShoulder(s, "yard_shoulder_after_flowers_fade");
         if (this.fixedViewsOnly) {
            this.finish(s);
            return;
         }
      }

      s.waitFor("staging_toasts_drained", GAME, 0.0F, 30.0F, mc -> QuestUiQa.toastsQueued() == 0 && QuestUiQa.toastsShown() < 3);
      this.cast(s, "repeat_same_face", TARGET, 2);
      s.waitForTicks(
         "explain_why_repeat_stays_one",
         GAME,
         0.0F,
         100,
         20.0F,
         mc -> QuestUiQa.drillHintShown().contains("different fixed target") && QuestUiQa.trackerCounterLines().contains("Distinct targets hit 1/5")
      );
      s.action(
         "repeat_hint_trace",
         GAME,
         0.0F,
         (mc, log) -> log.log(
            "repeat hint "
               + QuestUiQa.drillHintState()
               + "; tracker "
               + QuestUiQa.trackerCounterLines()
               + "; server tally "
               + HageQa.onServer(mc, p -> count(p, "cast_targets"))
         )
      );
      s.capture("repeat_hint_and_tracker", GAME, 0.05F);
      if (this.verifyFaceGuides) {
         YardTargetSweepScenario.guides(s, "repeated_face_remains_complete", -1, 4, -1);
      }

      for (int i : List.of(0, 1, 3, 4)) {
         this.cast(s, "remaining_face_" + i, TARGET, i);
         int n = i < 2 ? i + 2 : i + 1;
         row(s, "now_" + n, "Distinct targets hit " + n + "/5", n == 5);
      }

      row(s, "new_unit_starts_zero", "Distinct swinging targets hit 0/3", true);
      if (this.verifyFaceGuides) {
         YardTargetSweepScenario.guides(s, "fifth_face_hands_over_to_swing_bank", -1, -1, 0);
      }

      this.cast(s, "fixed_face_during_swing_lesson", TARGET, 0);
      s.waitFor(
         "wrong_bank_redirects_to_hanging_frame",
         GAME,
         0.0F,
         8.0F,
         mc -> QuestUiQa.drillHintShown().contains("hanging from chains") && QuestUiQa.trackerCounterLines().contains("Distinct swinging targets hit 0/3")
      );
      s.action("walk_to_swinging_frame", GAME, 0.1F, (mc, log) -> HageQa.onServer(mc, p -> {
         Vec3 at = SiteGround.anchor("yard", "swing_stand");
         p.teleportTo(p.level(), at.x, at.y, at.z, Set.of(), -90.0F, 0.0F, true);
         return null;
      }));
      this.cast(s, "truth_hits_hanging_face", SWING, 0);
      row(s, "hanging_face_counts_toward_hit_practice", "Distinct swinging targets hit 1/3", true);
      if (this.verifyFaceGuides) {
         YardTargetSweepScenario.guides(s, "only_first_swing_complete", -1, -1, 1);
      }

      if (this.verifyFaceGuides) {
         YardGuideFrames.swinging(s);
      }

      s.action(
         "confirm_quest_advance",
         GAME,
         0.0F,
         (mc, log) -> HageQa.onServer(
            mc,
            p -> {
               QuestState state = QuestService.state(p);
               QuestData.Step step = QuestRules.currentStep(QuestLoader.data(), state, "prelude/m4");
               HageQa.result(
                  log,
                  "server_advanced_to_unique_swing_lesson",
                  "moving_target".equals(step.drill) && count(p, "moving_target") == 1,
                  step.drill + " " + count(p, "moving_target")
               );
               return null;
            }
         )
      );
      this.cast(s, "repeat_hanging_face", SWING, 0);
      s.waitFor(
         "repeat_does_not_advance_swing_lesson",
         GAME,
         0.0F,
         8.0F,
         mc -> QuestUiQa.drillHintShown().contains("different swinging target")
            && QuestUiQa.trackerCounterLines().contains("Distinct swinging targets hit 1/3")
      );
      if (this.verifyFaceGuides) {
         YardTargetSweepScenario.guides(s, "repeat_leaves_swing_marks_unchanged", -1, -1, 1);
      }

      this.cast(s, "middle_hanging_face", SWING, 1);
      row(s, "two_swinging_faces_credit", "Distinct swinging targets hit 2/3", true);
      if (this.verifyFaceGuides) {
         YardTargetSweepScenario.guides(s, "two_swinging_faces_complete", -1, -1, 3);
      }

      this.cast(s, "last_hanging_face", SWING, 2);
      s.waitForTicks("third_swing_ends_the_first_target_lesson", GAME, 0.0F, 200, 20.0F, mc -> {
         QuestView.TrackerView tracker = QuestClientModel.view().tracker();
         return tracker != null && "prelude/m4".equals(tracker.quest()) && "s2e".equals(tracker.step());
      });
      s.action(
         "third_swing_trace",
         GAME,
         0.0F,
         (mc, log) -> log.log(
            "after third swing: server step "
               + HageQa.onServer(
                  mc, p -> QuestRules.currentStep(QuestLoader.data(), QuestService.state(p), "prelude/m4") + ", swing tally " + count(p, "moving_target")
               )
               + "; tracker "
               + QuestUiQa.trackerCounterLines()
         )
      );
      if (this.verifyFaceGuides) {
         YardTargetSweepScenario.guides(s, "no_face_marks_after_the_last_required_hit", -1, -1, -1);
      }

      if (this.verifyFaceGuides) {
         YardGuideFrames.capture(s, "yard_after_lesson", SWING, -1, false);
      }

      s.capture("third_swing_hands_off_the_lesson", GAME, 0.1F);
      this.finish(s);
   }

   private void finish(ClientAudit.Script s) {
      s.action("restore_qa_player", GAME, 0.0F, (mc, log) -> HageQa.onServer(mc, p -> {
         p.teleportTo(this.savedLevel, this.savedPos.x, this.savedPos.y, this.savedPos.z, Set.of(), this.yaw, this.pitch, true);
         QuestQa.load(p, this.savedStory);
         p.setData(CloverAttachments.BOUND_GRIMOIRES, this.savedBooks);
         p.setItemInHand(InteractionHand.MAIN_HAND, this.savedHand);
         CloverStats.set(p, this.savedStats);
         p.setData(CloverAttachments.PLAYER_MANA, this.savedMana);
         p.setData(CloverAttachments.UNLOCK_MARKS, this.savedMarks);
         p.setData(CloverAttachments.MOVE_PICKS, this.savedPicks);
         p.setGameMode(this.savedMode);
         CloverPages.refresh(p);
         return null;
      }));
      s.done(ClientAudit.AnyScreen.class, 0.2F);
   }

   private static int count(ServerPlayer p, String drill) {
      return DrillRules.total(QuestService.state(p).drillHits.getOrDefault(drill, Map.of()));
   }

   private static DrillProp prop(Minecraft mc, DrillProp.Kind kind, int index) {
      for (Entity entity : mc.level.entitiesForRendering()) {
         if (entity instanceof DrillProp prop && prop.kind() == kind && prop.spot() == index) {
            return prop;
         }
      }

      return null;
   }

   private static void row(ClientAudit.Script s, String label, String text, boolean capture) {
      s.waitFor(label, GAME, 0.0F, 8.0F, mc -> QuestUiQa.trackerShown() && QuestUiQa.trackerCounterLines().contains(text));
      s.action(label + "_read_card", GAME, 0.0F, (mc, log) -> log.log("top-right " + QuestUiQa.trackerCounterLines()));
      if (capture) {
         s.capture(label + "_tracker", GAME, 0.12F);
      }
   }

   void cast(ClientAudit.Script s, String label, DrillProp.Kind kind, int index) {
      int[] steady = new int[]{0};
      int[] tracking = new int[]{0};
      s.waitFor(
         label + "_ready",
         GAME,
         0.0F,
         40.0F,
         mc -> CloverMimosaKit.cooldownLeft(mc.player, "mimosa_flower_of_truth", 0.0F) <= 0.0F && BattleMode.bookDrawn(mc.player)
      );
      s.waitFor(label + "_aim", GAME, 0.0F, 12.0F, mc -> {
         DrillProp target = prop(mc, kind, index);
         if (target == null) {
            return false;
         } else {
            Vec3 aim = target.getBoundingBox().getCenter();
            if (kind == SWING) {
               ShoulderAimScenario.aimAt(mc, aim, tracking);
               return ++steady[0] >= 14;
            } else {
               return ShoulderAimScenario.aimAt(mc, aim, steady);
            }
         }
      });
      s.action(label + "_cast_page_one", GAME, 0.0F, (mc, log) -> {
         HageQa.onServer(mc, p -> {
            DrillProp target = Drills.props(p, kind).stream().filter(q -> q.spot() == index).findFirst().orElseThrow();
            log.log(label + " server aim " + CloverCastService.aim(p, p.level()) + " and face " + target.getBoundingBox());
            return null;
         });
         HageQa.castPage(mc, "mimosa_flower_of_truth");
      });
      s.waitFor(label + "_truth_accepted", GAME, 0.0F, 5.0F, mc -> {
         CastStartPayload run = ClientCasts.active(mc.player.getId(), mc.level.getGameTime());
         if (run != null && "mimosa_flower_of_truth".equals(run.moveId()) && run.startTick() > this.previousCast) {
            this.previousCast = run.startTick();
            return true;
         } else {
            return false;
         }
      });
      s.waitForTicks(label + "_follow_through_release", GAME, 0.0F, 60, 12.0F, mc -> {
         DrillProp target = prop(mc, kind, index);
         if (target == null) {
            return false;
         } else {
            ShoulderAimScenario.aimAt(mc, target.getBoundingBox().getCenter(), tracking);
            return ClientMimosaEffects.events(mc.player.getId(), this.previousCast, "mimosa_flower_of_truth").last("tell") != null;
         }
      });
      s.action(label + "_release_contact", GAME, 0.0F, (mc, log) -> {
         ClientMimosaEffects.Events events = ClientMimosaEffects.events(mc.player.getId(), this.previousCast, "mimosa_flower_of_truth");
         log.log(label + " telegraphed contact " + events.last("tell") + " aimed target " + prop(mc, kind, index).getId());
      });
   }
}
