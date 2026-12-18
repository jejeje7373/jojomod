package com.blockclover.client.qa.scenario;

import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestClientModel;
import com.blockclover.combat.TellShape;
import com.blockclover.magic.PagePresentation;
import com.blockclover.npc.CloverPerson;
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
import com.blockclover.quest.site.DrillProp;
import com.blockclover.quest.site.Encounters;
import com.blockclover.quest.site.HageFieldEncounters;
import com.blockclover.quest.site.HageFieldRules;
import com.blockclover.quest.site.PreludePickups;
import com.blockclover.quest.site.SiteGround;
import com.blockclover.stats.CloverStats;
import com.blockclover.stats.StoryPace;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Pattern;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.Vec3;

public final class HagePreludeReworkScenario implements ClientQaScenario {
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final Pattern HYPHEN = Pattern.compile("[-\\u2013\\u2014]");
   private final List<QuestState.Notice> notices = new ArrayList<>();
   private final QuestClientModel.Listener listener = new QuestClientModel.Listener() {
      {
         Objects.requireNonNull(HagePreludeReworkScenario.this);
      }

      @Override
      public void notice(QuestState.Notice notice) {
         HagePreludeReworkScenario.this.notices.add(notice);
      }
   };
   private CameraType savedCamera;
   private String savedQuests;
   private Difficulty savedDifficulty = Difficulty.NORMAL;
   private long markTick;
   private int noticesBeforeAugust;

   @Override
   public String description() {
      return "Verify Wave 4+5 Hage prelude rework: bell key & crypt/whisper poll survival, no early Razorback, clean August Razorback win with zero Not now, Smoke on the Tower bonus, organic tracked report, ribcage pack, Yuno ally, one-time events";
   }

   @Override
   public long timeoutSeconds() {
      return 320L;
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.waitFor("world_loaded", ANY, 0.0F, 80.0F, mc -> {
         RoadQuestScenario.closeChapterCards(mc);
         return mc.player != null && mc.level != null && mc.getSingleplayerServer() != null && mc.gui.screen() == null;
      });
      s.command("daytime_wave4", ANY, 0.05F, "execute in blockclover:hage run time set 3500");
      s.action("setup_april_bell_key", ANY, 0.1F, (mc, log) -> {
         this.savedCamera = mc.options.getCameraType();
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         this.notices.clear();
         QuestClientModel.listen(this.listener);
         HageQa.onServer(mc, p -> {
            this.savedQuests = ((QuestSave)p.getData(CloverQuests.QUEST_SAVE)).json().toString();
            this.savedDifficulty = p.level().getServer().getWorldData().getDifficulty();
            p.level().getServer().setDifficulty(Difficulty.NORMAL, true);
            PagePresentation.clear(p);
            ServerLevel hage = HageQa.hage(p);
            hage.getGameRules().set(GameRules.SPAWN_MOBS, false, hage.getServer());
            p.setGameMode(GameType.SURVIVAL);
            p.setHealth(p.getMaxHealth());
            p.getFoodData().setFoodLevel(20);
            QuestQa.reset(p);
            CloverStats.setLevel(p, 7);
            QuestQa.month(p, "april");
            QuestQa.complete(p, "prelude/apr_water");
            QuestQa.complete(p, "prelude/apr_ridge_scouts");
            QuestQa.complete(p, "prelude/er_tusks");
            QuestQa.complete(p, "prelude/er_pelts");
            QuestQa.goTo(p, "orphanage");
            return null;
         });
      });
      s.action("track_bell_key_discover_lead", ANY, 0.2F, (mc, log) -> QuestClientModel.track("wait:discover:prelude/apr_bell_key"));
      s.waitFor("bell_key_lead_points_to_hollo", ANY, 0.1F, 15.0F, mc -> {
         RoadQuestScenario.closeChapterCards(mc);
         QuestWaypointPayload wp = QuestClientModel.waypoint();
         return wp.shown() && "hollo".equals(wp.npc()) && wp.radius() != 0.5F;
      });
      s.action("verify_bell_key_hollo_waypoint", ANY, 0.05F, (mc, log) -> {
         QuestWaypointPayload wp = QuestClientModel.waypoint();
         HageQa.result(log, "bug6a_bell_key_points_to_hollo_not_bunk", wp.shown() && "hollo".equals(wp.npc()) && wp.radius() != 0.5F, "wp=" + wp);
      });
      s.action("start_bell_key_and_climb_tower", ANY, 0.1F, (mc, log) -> {
         HageQa.onServer(mc, p -> {
            QuestQa.start(p, "prelude/apr_bell_key");
            travel(p, new Vec3(87.5, 90.0, 38.5));
            return null;
         });
         QuestClientModel.track("prelude/apr_bell_key");
      });
      s.waitFor("bell_key_pickup_ready_no_passive_clear", ANY, 1.0F, 20.0F, mc -> serverBool(mc, p -> {
         QuestData.Step st = QuestService.currentStep(p, "prelude/apr_bell_key");
         boolean stillS1 = st != null && "s1".equals(st.id);
         boolean propReady = PreludePickups.activeProp(p, "bell_tower_key") != null || PreludePickups.withinReach(p, "bell_tower_key");
         return stillS1 && propReady;
      }));
      s.capture("rework_bell_key_pickup", ANY, 0.2F);
      s.action(
         "click_bell_tower_key_pickup",
         ANY,
         0.1F,
         (mc, log) -> HageQa.onServer(
            mc,
            p -> {
               QuestData.Step before = QuestService.currentStep(p, "prelude/apr_bell_key");
               HageQa.result(
                  log, "bug6b_climbing_did_not_auto_complete", before != null && "s1".equals(before.id), "step=" + (before == null ? "null" : before.id)
               );
               DrillProp prop = PreludePickups.activeProp(p, "bell_tower_key");
               if (prop != null) {
                  prop.interact(p, InteractionHand.MAIN_HAND, Vec3.ZERO);
               } else {
                  QuestService.targetedEvent(p, "recover", "bell_tower_key", "prelude/apr_bell_key", "s1", "bell_tower");
               }

               QuestData.Step after = QuestService.currentStep(p, "prelude/apr_bell_key");
               int held = QuestService.state(p).basket.getOrDefault("bell_tower_key", 0);
               HageQa.result(
                  log,
                  "bug6b_click_collected_key_and_advanced_s2",
                  after != null && "s2".equals(after.id) && held >= 1,
                  "after=" + (after == null ? "null" : after.id) + ", held=" + held
               );
               this.markTick = p.level().getGameTime();
               return null;
            }
         )
      );
      s.waitFor("bell_key_survives_story_polls", ANY, 0.05F, 15.0F, mc -> serverBool(mc, p -> p.level().getGameTime() - this.markTick >= 30L));
      s.action(
         "verify_bell_key_survived_polls_and_check_april_skull",
         ANY,
         0.05F,
         (mc, log) -> HageQa.onServer(
            mc,
            p -> {
               QuestData.Step afterPoll = QuestService.currentStep(p, "prelude/apr_bell_key");
               int heldAfterPoll = QuestService.state(p).basket.getOrDefault("bell_tower_key", 0);
               HageQa.result(
                  log,
                  "wave5_bell_key_survives_polls_no_rewind",
                  afterPoll != null && "s2".equals(afterPoll.id) && heldAfterPoll >= 1,
                  "step=" + (afterPoll == null ? "null" : afterPoll.id) + ", held=" + heldAfterPoll
               );
               Vec3 boarStart = SiteGround.anchor("skull", "boar_start");
               Vec3 target = SiteGround.near(HageQa.hage(p), boarStart != null ? boarStart : SiteGround.place(HageQa.hage(p), "skull"), 4);
               travel(p, target != null ? target : new Vec3(-412.5, 55.0, 15.5));
               this.markTick = p.level().getGameTime();
               return null;
            }
         )
      );
      s.waitFor("april_skull_poll_window", ANY, 0.05F, 15.0F, mc -> serverBool(mc, p -> p.level().getGameTime() - this.markTick >= 30L));
      s.action(
         "verify_no_april_razorback_spawn",
         ANY,
         0.05F,
         (mc, log) -> HageQa.onServer(
            mc,
            p -> {
               Mob earlyMatriarch = HageFieldEncounters.activeFoe(p, "matriarch");
               HageQa.result(
                  log,
                  "wave5_no_pre_month_razorback_spawn_in_april",
                  earlyMatriarch == null,
                  "month=" + QuestService.state(p).month + ", foe=" + earlyMatriarch
               );
               return null;
            }
         )
      );
      s.action("stage_may_mark_runner", ANY, 0.1F, (mc, log) -> {
         this.notices.clear();
         HageQa.onServer(mc, p -> {
            QuestQa.complete(p, "prelude/apr_bell_key");
            QuestQa.month(p, "may");
            QuestQa.start(p, "prelude/may_mark");
            QuestQa.step(p, "prelude/may_mark");
            Vec3 anchor = SiteGround.anchor("tower_road", "lane_start");
            Vec3 target = SiteGround.near(HageQa.hage(p), anchor != null ? anchor : SiteGround.place(HageQa.hage(p), "tower_road"), 4);
            travel(p, target != null ? target : new Vec3(39.5, 78.0, -74.5));
            return null;
         });
         QuestClientModel.track("prelude/may_mark");
      });
      s.waitFor("runner_mage_spawns", ANY, 0.1F, 25.0F, mc -> {
         RoadQuestScenario.closeChapterCards(mc);
         return serverBool(mc, p -> HageFieldEncounters.activeFoe(p, "runner") != null);
      });
      s.action(
         "verify_two_evades_keep_mage_alive_then_defeat_untouched",
         ANY,
         0.2F,
         (mc, log) -> HageQa.onServer(
            mc,
            p -> {
               Mob mage = HageFieldEncounters.activeFoe(p, "runner");
               HageFieldRules.Tracker tracker = HageFieldEncounters.tracker(p, "runner");
               if (mage != null && tracker != null) {
                  long now = p.level().getGameTime();
                  Vec3 start = p.position();
                  Vec3 clear = start.add(3.0, 0.0, 0.0);
                  TellShape line = TellShape.line(start.add(0.0, 0.0, -6.0), 0.0F, 8.0, 0.55);
                  tracker.onTell(line, now, 10, "mage_ember_bolt", true, p.getBoundingBox(), start);
                  HageFieldRules.EventResult r1 = tracker.onSpellEnded(now + 10L, "mage_ember_bolt", false, p.getBoundingBox().move(3.0, 0.0, 0.0), clear);
                  tracker.onTell(line, now + 20L, 10, "mage_ember_bolt", true, p.getBoundingBox(), start);
                  HageFieldRules.EventResult r2 = tracker.onSpellEnded(now + 30L, "mage_ember_bolt", false, p.getBoundingBox().move(3.0, 0.0, 0.0), clear);
                  HageQa.result(
                     log,
                     "bug5_two_evades_do_not_win_or_despawn_mage",
                     r1 == HageFieldRules.EventResult.RUNNER_STREAK_1
                        && r2 == HageFieldRules.EventResult.NONE
                        && mage.isAlive()
                        && !mage.isRemoved()
                        && !QuestService.state(p).flags.getOrDefault("hage.field.runner", false),
                     "r1=" + r1 + ", r2=" + r2 + ", alive=" + mage.isAlive()
                  );
                  mage.hurtServer(p.level(), p.damageSources().playerAttack(p), mage.getMaxHealth() + 50.0F);
                  return null;
               } else {
                  throw new IllegalStateException("Runner mage missing");
               }
            }
         )
      );
      s.waitFor("runner_bonus_toast_arrives", ANY, 0.2F, 15.0F, mc -> this.notices.stream().anyMatch(n -> "field_bonus".equals(n.kind())));
      s.capture("rework_smoke_tower_bonus", ANY, 0.2F);
      s.action(
         "verify_runner_defeat_and_bonus_flags",
         ANY,
         0.05F,
         (mc, log) -> HageQa.onServer(
            mc,
            p -> {
               QuestState st = QuestService.state(p);
               boolean deed = st.flags.getOrDefault("hage.field.runner", false);
               boolean bonus = st.flags.getOrDefault("hage.field.runner.bonus", false);
               boolean hasToast = this.notices.stream().anyMatch(n -> "field_bonus".equals(n.kind()));
               HageQa.result(
                  log,
                  "bug5_runner_defeat_sets_deed_and_untouched_bonus_toast",
                  deed && bonus && hasToast,
                  "deed=" + deed + ", bonus=" + bonus + ", toast=" + hasToast
               );
               return null;
            }
         )
      );
      s.action("travel_to_prowler_in_june", ANY, 0.1F, (mc, log) -> HageQa.onServer(mc, p -> {
         QuestQa.month(p, "june");
         Vec3 anchor = SiteGround.anchor("f_sv", "prowler_tracks");
         Vec3 target = SiteGround.near(HageQa.hage(p), anchor != null ? anchor : SiteGround.place(HageQa.hage(p), "f_sv"), 4);
         travel(p, target != null ? target : SiteGround.place(HageQa.hage(p), "f_sv"));
         return null;
      }));
      s.waitFor("prowler_spawns_for_organic_test", ANY, 0.1F, 25.0F, mc -> serverBool(mc, p -> HageFieldEncounters.activeFoe(p, "prowler") != null));
      s.action("defeat_prowler_organically_for_bug4", ANY, 0.1F, (mc, log) -> HageQa.onServer(mc, p -> {
         Mob foe = HageFieldEncounters.activeFoe(p, "prowler");
         if (foe == null) {
            throw new IllegalStateException("Prowler missing");
         } else {
            foe.hurtServer(p.level(), p.damageSources().playerAttack(p), foe.getMaxHealth() + 50.0F);
            return null;
         }
      }));
      s.waitFor(
         "organic_prowler_tracks_farmer_waypoint",
         ANY,
         0.1F,
         15.0F,
         mc -> {
            QuestView v = QuestClientModel.view();
            QuestWaypointPayload wp = QuestClientModel.waypoint();
            return v.tracker() != null
               && "prelude/jun_fence_prowler".equals(v.tracker().quest())
               && "s3".equals(v.tracker().step())
               && wp.shown()
               && "farmer".equals(wp.npc());
         }
      );
      s.action(
         "verify_bug4_and_repair_keeps_june",
         ANY,
         0.05F,
         (mc, log) -> HageQa.onServer(
            mc,
            p -> {
               int beforeMonth = QuestService.state(p).month;
               QuestQa.load(p, null);
               QuestState st = QuestService.state(p);
               HageQa.result(
                  log,
                  "bug4_organic_kill_tracks_report_and_repair_preserves_month",
                  "prelude/jun_fence_prowler".equals(st.tracked) && beforeMonth == QuestLoader.data().month("june") && st.month == beforeMonth,
                  "tracked=" + st.tracked + ", month=" + st.month
               );
               return null;
            }
         )
      );
      s.action(
         "stage_jun_whisper_one_way_flow",
         ANY,
         0.1F,
         (mc, log) -> {
            HageQa.onServer(
               mc,
               p -> {
                  QuestQa.start(p, "prelude/jun_whisper");
                  QuestData.Step step0 = QuestService.currentStep(p, "prelude/jun_whisper");
                  HageQa.result(
                     log,
                     "wave5_jun_whisper_step0_is_ambush",
                     step0 != null && "ambush".equals(step0.id) && "skull_bandit_nook".equals(step0.place),
                     "step0=" + (step0 == null ? "null" : step0.id + "@" + step0.place)
                  );
                  QuestQa.step(p, "prelude/jun_whisper");
                  Vec3 cacheStand = SiteGround.anchor("skull_clue_cache", "clue_stand");
                  Vec3 cacheSpot = SiteGround.near(HageQa.hage(p), cacheStand != null ? cacheStand : new Vec3(-451.5, 55.0, 32.5), 3);
                  travel(p, cacheSpot != null ? cacheSpot : new Vec3(-451.5, 55.0, 32.5));
                  return null;
               }
            );
            QuestClientModel.track("prelude/jun_whisper");
         }
      );
      s.waitFor(
         "jun_whisper_cache_pickup_ready",
         ANY,
         0.1F,
         20.0F,
         mc -> serverBool(
            mc,
            p -> {
               QuestData.Step st = QuestService.currentStep(p, "prelude/jun_whisper");
               return st != null
                  && "cache".equals(st.id)
                  && (PreludePickups.activeProp(p, "skull_clue_notes") != null || PreludePickups.withinReach(p, "skull_clue_notes"));
            }
         )
      );
      s.action("collect_skull_clue_notes_and_wait_polls", ANY, 0.05F, (mc, log) -> HageQa.onServer(mc, p -> {
         DrillProp prop = PreludePickups.activeProp(p, "skull_clue_notes");
         if (prop != null) {
            prop.interact(p, InteractionHand.MAIN_HAND, Vec3.ZERO);
         } else {
            QuestService.targetedEvent(p, "recover", "skull_clue_notes", "prelude/jun_whisper", "cache", "skull_clue_cache");
         }

         this.markTick = p.level().getGameTime();
         return null;
      }));
      s.waitFor("jun_whisper_notes_survive_story_polls", ANY, 0.05F, 15.0F, mc -> serverBool(mc, p -> p.level().getGameTime() - this.markTick >= 35L));
      s.action(
         "verify_notes_survived_polls_then_reach_crypt",
         ANY,
         0.05F,
         (mc, log) -> HageQa.onServer(
            mc,
            p -> {
               QuestData.Step st = QuestService.currentStep(p, "prelude/jun_whisper");
               int held = QuestService.state(p).basket.getOrDefault("skull_clue_notes", 0);
               HageQa.result(
                  log,
                  "wave5_jun_whisper_notes_survive_polls_no_rewind",
                  st != null && "crypt".equals(st.id) && held >= 1,
                  "step=" + (st == null ? "null" : st.id) + ", held=" + held
               );
               Vec3 cryptEntrance = SiteGround.anchor("skull_crypt", "entrance");
               Vec3 target = SiteGround.near(HageQa.hage(p), cryptEntrance != null ? cryptEntrance : new Vec3(-465.5, 55.0, 26.5), 3);
               travel(p, target != null ? target : new Vec3(-465.5, 55.0, 26.5));
               return null;
            }
         )
      );
      s.waitFor("jun_whisper_crypt_advances_to_report", ANY, 0.1F, 15.0F, mc -> serverBool(mc, p -> {
         QuestData.Step st = QuestService.currentStep(p, "prelude/jun_whisper");
         return st != null && "report".equals(st.id);
      }));
      s.action("mark_jun_whisper_report_poll_check", ANY, 0.05F, (mc, log) -> HageQa.onServer(mc, p -> {
         this.markTick = p.level().getGameTime();
         return null;
      }));
      s.waitFor("jun_whisper_report_survives_polls", ANY, 0.05F, 15.0F, mc -> serverBool(mc, p -> p.level().getGameTime() - this.markTick >= 25L));
      s.action(
         "complete_jun_whisper_with_orsi",
         ANY,
         0.05F,
         (mc, log) -> HageQa.onServer(
            mc,
            p -> {
               QuestData.Step beforeTurnIn = QuestService.currentStep(p, "prelude/jun_whisper");
               int heldBefore = QuestService.state(p).basket.getOrDefault("skull_clue_notes", 0);
               HageQa.result(
                  log,
                  "wave5_jun_whisper_crypt_to_report_no_restart",
                  beforeTurnIn != null && "report".equals(beforeTurnIn.id) && heldBefore >= 1,
                  "step=" + (beforeTurnIn == null ? "null" : beforeTurnIn.id) + ", held=" + heldBefore
               );
               QuestQa.goTo(p, "church");
               QuestState st = QuestService.state(p);
               st.place = "church";
               st.tracked = "prelude/jun_whisper";
               st.untracked = false;
               QuestRules.Box box = QuestRules.openDialogue(ctx(), st, "orsi");

               for (int i = 0; i < 8 && box != null; i++) {
                  QuestRules.reply(ctx(), st, box.token(), box.replies().getFirst().index());
                  box = QuestRules.dialogueBox(ctx(), st);
               }

               QuestService.saveSiteState(p);
               boolean done = QuestRules.isDone(st, "prelude/jun_whisper");
               int heldAfter = st.basket.getOrDefault("skull_clue_notes", 0);
               HageQa.result(log, "wave5_jun_whisper_completed_with_orsi", done && heldAfter == 0, "done=" + done + ", heldAfter=" + heldAfter);
               return null;
            }
         )
      );
      s.action("travel_to_ribcage_pack_den", ANY, 0.1F, (mc, log) -> HageQa.onServer(mc, p -> {
         QuestQa.month(p, "july");
         Vec3 packSpot = SiteGround.anchor("rib_edge", "dropped_pack");
         Vec3 pos = SiteGround.near(HageQa.hage(p), packSpot != null ? packSpot : SiteGround.place(HageQa.hage(p), "rib_edge"), 4);
         travel(p, pos != null ? pos : new Vec3(-525.5, 55.0, 8.5));
         return null;
      }));
      s.waitFor(
         "ridge_wolf_and_pack_spawn",
         ANY,
         0.1F,
         25.0F,
         mc -> serverBool(mc, p -> HageFieldEncounters.activeFoe(p, "ridge") != null && HageFieldEncounters.activeProp(p, "ridge") != null)
      );
      s.action("stand_on_pack_and_verify_no_auto_pickup", ANY, 0.5F, (mc, log) -> HageQa.onServer(mc, p -> {
         DrillProp prop = HageFieldEncounters.activeProp(p, "ridge");
         if (prop == null) {
            throw new IllegalStateException("Ridge pack missing");
         } else {
            travel(p, prop.position());
            return null;
         }
      }));
      s.action(
         "click_pack_then_kill_wolf_and_verify_carried_escape",
         ANY,
         0.6F,
         (mc, log) -> HageQa.onServer(
            mc,
            p -> {
               HageFieldRules.Tracker tracker = HageFieldEncounters.tracker(p, "ridge");
               DrillProp prop = HageFieldEncounters.activeProp(p, "ridge");
               HageQa.result(
                  log,
                  "bug9_proximity_did_not_auto_pickup_pack",
                  tracker != null && !tracker.carryingPack() && prop != null,
                  "carrying=" + (tracker != null && tracker.carryingPack())
               );
               prop.interact(p, InteractionHand.MAIN_HAND, Vec3.ZERO);
               QuestState st = QuestService.state(p);
               HageQa.result(
                  log,
                  "bug9_click_activates_and_tracks_ridge_escape",
                  tracker.carryingPack() && "prelude/jul_ridge_pack".equals(st.tracked),
                  "carrying=" + tracker.carryingPack() + ", tracked=" + st.tracked
               );
               Mob wolf = HageFieldEncounters.activeFoe(p, "ridge");
               if (wolf != null) {
                  wolf.hurtServer(p.level(), p.damageSources().playerAttack(p), wolf.getMaxHealth() + 50.0F);
               }

               return null;
            }
         )
      );
      s.waitFor("ridge_escape_waypoint_active_after_wolf_kill", ANY, 0.5F, 15.0F, mc -> {
         QuestWaypointPayload wp = QuestClientModel.waypoint();
         return wp.shown() && serverBool(mc, p -> {
            HageFieldRules.Tracker t = HageFieldEncounters.tracker(p, "ridge");
            return t != null && t.carryingPack() && t.foeDefeated();
         });
      });
      s.action("deliver_pack_to_escape_point", ANY, 0.2F, (mc, log) -> HageQa.onServer(mc, p -> {
         Vec3 escape = SiteGround.anchor("rib_edge", "escape_point");
         if (escape == null) {
            throw new IllegalStateException("escape_point anchor missing");
         } else {
            travel(p, escape);
            return null;
         }
      }));
      s.waitFor(
         "ridge_deed_completes_at_escape_point",
         ANY,
         0.2F,
         15.0F,
         mc -> serverBool(mc, p -> QuestService.state(p).flags.getOrDefault("hage.field.ridge", false))
      );
      s.action(
         "verify_bug9_completed_after_wolf_kill",
         ANY,
         0.05F,
         (mc, log) -> HageQa.onServer(
            mc,
            p -> {
               QuestData.Step st = QuestService.currentStep(p, "prelude/jul_ridge_pack");
               HageQa.result(
                  log,
                  "bug9_wolf_kill_kept_pack_and_escape_advanced_to_return",
                  QuestService.state(p).flags.getOrDefault("hage.field.ridge", false) && st != null && "return".equals(st.id),
                  "step=" + (st == null ? "null" : st.id)
               );
               return null;
            }
         )
      );
      s.action("stage_jul_wolves_s3_rib_edge", ANY, 0.1F, (mc, log) -> {
         HageQa.onServer(mc, p -> {
            QuestQa.month(p, "july");
            QuestQa.step(p, "prelude/jul_wolves");
            QuestQa.step(p, "prelude/jul_wolves");
            QuestQa.goTo(p, "rib_edge");
            return null;
         });
         QuestClientModel.track("prelude/jul_wolves");
      });
      s.waitFor("jul_wolves_s3_spawns_wolves_and_yuno_ally", ANY, 0.2F, 25.0F, mc -> serverBool(mc, p -> !Encounters.foes(p).isEmpty() && yunoAllyPresent(p)));
      s.capture("rework_yuno_ribcage_ally", ANY, 0.3F);
      s.action(
         "advance_to_rib_captain_arena_s5",
         ANY,
         0.1F,
         (mc, log) -> HageQa.onServer(
            mc,
            p -> {
               HageQa.result(
                  log,
                  "jul_wolves_s3_yuno_ally_fights_at_rib_edge",
                  !Encounters.foes(p).isEmpty() && yunoAllyPresent(p),
                  "foes=" + Encounters.foes(p).size() + ", yuno=" + yunoAllyPresent(p)
               );
               QuestQa.step(p, "prelude/jul_wolves");
               QuestQa.step(p, "prelude/jul_wolves");
               QuestQa.goTo(p, "rib_captain_arena");
               return null;
            }
         )
      );
      s.waitFor(
         "jul_wolves_s5_spawns_captain_helpers_and_yuno",
         ANY,
         0.2F,
         30.0F,
         mc -> serverBool(mc, p -> !Encounters.foes(p).isEmpty() && yunoAllyPresent(p) && nearbyBandits(p) >= 2)
      );
      s.action(
         "verify_jul_wolves_s5_and_bug10_one_time_event",
         ANY,
         0.1F,
         (mc, log) -> HageQa.onServer(
            mc,
            p -> {
               int foes = Encounters.foes(p).size();
               int bandits = nearbyBandits(p);
               boolean yuno = yunoAllyPresent(p);
               HageQa.result(
                  log,
                  "jul_wolves_s5_captain_helpers_and_yuno_spawned",
                  foes >= 1 && bandits >= 2 && yuno,
                  "foes=" + foes + ", nearbyBandits=" + bandits + ", yuno=" + yuno
               );
               QuestQa.start(p, "prelude/ev_merchant");
               QuestQa.complete(p, "prelude/ev_merchant");
               QuestQa.day(p, 2);
               QuestState st = QuestService.state(p);
               boolean done = QuestRules.isDone(st, "prelude/ev_merchant");
               boolean reEligible = QuestRules.eventsEligible(ctx(), st).stream().anyMatch(q -> "prelude/ev_merchant".equals(q.id));
               HageQa.result(log, "bug10_one_time_event_never_repeats", done && !reEligible, "done=" + done + ", reEligible=" + reEligible);
               return null;
            }
         )
      );
      s.action("stage_august_razorback", ANY, 0.1F, (mc, log) -> {
         this.noticesBeforeAugust = this.notices.size();
         HageQa.onServer(mc, p -> {
            QuestQa.month(p, "august");
            Vec3 boarStart = SiteGround.anchor("skull", "boar_start");
            Vec3 target = SiteGround.near(HageQa.hage(p), boarStart != null ? boarStart : SiteGround.place(HageQa.hage(p), "skull"), 4);
            travel(p, target != null ? target : new Vec3(-412.5, 55.0, 15.5));
            return null;
         });
      });
      s.waitFor("august_razorback_spawns", ANY, 0.1F, 25.0F, mc -> serverBool(mc, p -> HageFieldEncounters.activeFoe(p, "matriarch") != null));
      s.action("defeat_august_razorback_without_counter", ANY, 0.1F, (mc, log) -> HageQa.onServer(mc, p -> {
         Mob boar = HageFieldEncounters.activeFoe(p, "matriarch");
         if (boar == null) {
            throw new IllegalStateException("August Razorback missing");
         } else {
            boar.hurtServer(p.level(), p.damageSources().playerAttack(p), boar.getMaxHealth() + 100.0F);
            this.markTick = p.level().getGameTime();
            return null;
         }
      }));
      s.waitFor(
         "august_razorback_credited_and_settled",
         ANY,
         0.05F,
         15.0F,
         mc -> serverBool(mc, p -> QuestService.state(p).flags.getOrDefault("hage.field.matriarch", false) && p.level().getGameTime() - this.markTick >= 15L)
      );
      s.action(
         "verify_august_razorback_win_zero_not_now_and_stage_crypt_relic",
         ANY,
         0.05F,
         (mc, log) -> HageQa.onServer(
            mc,
            p -> {
               boolean deed = QuestService.state(p).flags.getOrDefault("hage.field.matriarch", false);
               QuestData.Step st = QuestService.currentStep(p, "prelude/jul_matriarch");
               long blockedCount = this.notices
                  .subList(Math.min(this.noticesBeforeAugust, this.notices.size()), this.notices.size())
                  .stream()
                  .filter(n -> "blocked".equals(n.kind()))
                  .count();
               HageQa.result(
                  log,
                  "wave5_august_razorback_wins_without_counter_and_zero_not_now",
                  deed && st != null && "report".equals(st.id) && blockedCount == 0L,
                  "deed=" + deed + ", step=" + (st == null ? "null" : st.id) + ", blockedNotices=" + blockedCount
               );
               QuestQa.start(p, "prelude/aug_skull_crypt");

               for (int i = 0; i < 6; i++) {
                  QuestData.Step cur = QuestService.currentStep(p, "prelude/aug_skull_crypt");
                  if (cur == null || "relic".equals(cur.id)) {
                     break;
                  }

                  QuestQa.step(p, "prelude/aug_skull_crypt");
               }

               Vec3 relicStand = SiteGround.anchor("skull_crypt", "relic_stand");
               Vec3 target = SiteGround.near(HageQa.hage(p), relicStand != null ? relicStand : new Vec3(-463.5, 39.0, 54.5), 3);
               travel(p, target != null ? target : new Vec3(-463.5, 39.0, 54.5));
               return null;
            }
         )
      );
      s.waitFor("crypt_relic_pickup_ready", ANY, 0.1F, 20.0F, mc -> serverBool(mc, p -> {
         QuestData.Step st = QuestService.currentStep(p, "prelude/aug_skull_crypt");
         return st != null && "relic".equals(st.id) && (PreludePickups.activeProp(p, "crypt_relic") != null || PreludePickups.withinReach(p, "crypt_relic"));
      }));
      s.action("collect_crypt_relic_and_wait_polls", ANY, 0.05F, (mc, log) -> HageQa.onServer(mc, p -> {
         DrillProp prop = PreludePickups.activeProp(p, "crypt_relic");
         if (prop != null) {
            prop.interact(p, InteractionHand.MAIN_HAND, Vec3.ZERO);
         } else {
            QuestService.targetedEvent(p, "recover", "crypt_relic", "prelude/aug_skull_crypt", "relic", "skull_crypt");
         }

         this.markTick = p.level().getGameTime();
         return null;
      }));
      s.waitFor("crypt_relic_survives_story_polls", ANY, 0.05F, 15.0F, mc -> serverBool(mc, p -> p.level().getGameTime() - this.markTick >= 30L));
      s.action(
         "verify_crypt_relic_and_notice_hygiene",
         ANY,
         0.05F,
         (mc, log) -> HageQa.onServer(
            mc,
            p -> {
               QuestData.Step afterPoll = QuestService.currentStep(p, "prelude/aug_skull_crypt");
               int heldAfterPoll = QuestService.state(p).basket.getOrDefault("crypt_relic", 0);
               HageQa.result(
                  log,
                  "wave5_crypt_relic_survives_polls_no_rewind",
                  afterPoll != null && "report".equals(afterPoll.id) && heldAfterPoll >= 1,
                  "step=" + (afterPoll == null ? "null" : afterPoll.id) + ", held=" + heldAfterPoll
               );
               List<String> hyphenViolations = new ArrayList<>();
               List<String> blockedNotices = new ArrayList<>();

               for (QuestState.Notice n : this.notices) {
                  if ("blocked".equals(n.kind())) {
                     blockedNotices.add(String.valueOf(n.key()));
                  }

                  if (n.key() != null) {
                     String text = I18n.get(n.key(), new Object[0]);
                     if (HYPHEN.matcher(text).find()) {
                        hyphenViolations.add(n.key() + "=" + text);
                     }
                  }
               }

               HageQa.result(log, "zero_hyphens_in_observed_notices", hyphenViolations.isEmpty(), hyphenViolations.toString());
               HageQa.result(log, "zero_blocked_notices_observed", blockedNotices.isEmpty(), blockedNotices.toString());
               return null;
            }
         )
      );
      s.action("restore_wave4_player", ANY, 0.1F, (mc, log) -> {
         if (this.savedCamera != null) {
            mc.options.setCameraType(this.savedCamera);
         }

         HageQa.onServer(mc, p -> {
            p.level().getServer().setDifficulty(this.savedDifficulty, true);
            if (this.savedQuests != null) {
               QuestQa.load(p, this.savedQuests);
            }

            p.setHealth(p.getMaxHealth());
            return null;
         });
      });
      s.done(ANY, 0.2F);
   }

   private static QuestRules.Ctx ctx() {
      return new QuestRules.Ctx(QuestLoader.data(), CloverStats.table(), true, StoryPace.game());
   }

   private static void travel(ServerPlayer player, Vec3 pos) {
      if (pos != null) {
         ServerLevel hage = HageQa.hage(player);
         hage.getChunk((int)Math.floor(pos.x) >> 4, (int)Math.floor(pos.z) >> 4);
         player.teleportTo(hage, pos.x, pos.y, pos.z, Set.of(), player.getYRot(), 10.0F, true);
      }
   }

   private static boolean yunoAllyPresent(ServerPlayer player) {
      return !player.level()
         .getEntitiesOfClass(CloverPerson.class, player.getBoundingBox().inflate(48.0), c -> "fighter_yuno".equals(c.npcId()) && c.isAlive() && !c.isRemoved())
         .isEmpty();
   }

   private static int nearbyBandits(ServerPlayer player) {
      return player.level()
         .getEntitiesOfClass(CloverPerson.class, player.getBoundingBox().inflate(48.0), c -> c.npcId().contains("bandit") && c.isAlive() && !c.isRemoved())
         .size();
   }

   private static boolean serverBool(Minecraft mc, Function<ServerPlayer, Boolean> fn) {
      try {
         return Boolean.TRUE.equals(HageQa.onServer(mc, fn));
      } catch (Exception var3) {
         return false;
      }
   }
}
