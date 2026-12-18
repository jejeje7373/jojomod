package com.blockclover.client.qa.scenario;

import com.blockclover.BlockClover;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestClientModel;
import com.blockclover.client.quest.QuestUiQa;
import com.blockclover.combat.Combat;
import com.blockclover.loot.RoadTrinkets;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverPages;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.npc.CloverPerson;
import com.blockclover.quest.QuestData;
import com.blockclover.quest.QuestDialoguePayload;
import com.blockclover.quest.QuestLoader;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.QuestRules;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.QuestState;
import com.blockclover.quest.QuestView;
import com.blockclover.quest.QuestWaypointPayload;
import com.blockclover.quest.site.Encounters;
import com.blockclover.quest.site.SiteGround;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.stats.CloverMana;
import com.blockclover.stats.CloverStats;
import com.blockclover.stats.LevelRules;
import com.blockclover.stats.PlayerStats;
import com.blockclover.stats.Stat;
import com.google.gson.JsonObject;
import com.mojang.authlib.GameProfile;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoRemovePacket;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Entity.RemovalReason;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;

public final class JuneEncountersScenario implements ClientQaScenario {
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private final String quest;
   private final String book;
   private final String month;
   private final int level;
   private final boolean side;
   private final boolean deathTrial;
   private final boolean rejoinTrial;
   private boolean oldFieldVisit;
   private ClientAudit.Script audit;
   private JuneFightPlayer fighter;
   private FakePlayer visitor;
   private String lastStep = "";
   private String lastPlace = "";
   private long lastReply = -100L;
   private long xpBefore;
   private long stepStart;
   private String resumeStep;
   private int resumeCount;
   private int beforeCompletions;
   private boolean travelAgain;
   private int talks;
   private int lastAge = -1;
   private final int[] conversationAim = new int[]{0};
   private UUID ownerId;
   private List<UUID> beforeRetryFoes = List.of();
   private List<String> beforeRetryRoster = List.of();
   private final boolean[] retreatCounters = new boolean[2];

   public JuneEncountersScenario(String id, String book, String month, int level, boolean side, boolean death, boolean rejoin) {
      this.quest = "prelude/" + id;
      this.book = book;
      this.month = month;
      this.level = level;
      this.side = side;
      this.deathTrial = death;
      this.rejoinTrial = rejoin;
   }

   public static JuneEncountersScenario oldJuneVisit() {
      JuneEncountersScenario scenario = new JuneEncountersScenario("jun_grow", "asta", "june", 7, false, false, false);
      scenario.oldFieldVisit = true;
      return scenario;
   }

   @Override
   public String description() {
      return this.quest + " at the native quest site on Normal, using " + this.book;
   }

   @Override
   public long timeoutSeconds() {
      return 680L;
   }

   @Override
   public void build(ClientAudit.Script s) {
      this.audit = s;
      s.waitFor("survival_player_loaded", ANY, 0.0F, 40.0F, mc -> {
         if (mc.player == null) {
            return false;
         } else if (mc.player.isDeadOrDying()) {
            mc.player.respawn();
            return false;
         } else {
            RoadQuestScenario.closeChapterCards(mc);
            return mc.getSingleplayerServer() != null;
         }
      });
      s.action("stage_previous_month_and_earned_equipment", ANY, 0.0F, (mc, a) -> {
         this.fighter = new JuneFightPlayer(a);
         HageQa.onServer(mc, p -> {
            this.stage(p);
            return null;
         });
      });
      s.waitFor(
         "quest_is_offered_in_normal_ui",
         ANY,
         0.15F,
         35.0F,
         mc -> {
            RoadQuestScenario.closeChapterCards(mc);
            QuestView v = QuestClientModel.view();
            if (v.monthIndex() != QuestLoader.data().month(this.month)) {
               return false;
            } else {
               return v.journal().stream().noneMatch(e -> this.quest.equals(e.quest()))
                  ? false
                  : !this.side || v.waiting().stream().anyMatch(e -> this.quest.equals(e.id()));
            }
         }
      );
      s.action("take_quest_from_current_leads", ANY, 0.0F, (mc, a) -> {
         a.log("JUNE_OFFER hour=" + QuestClientModel.view().periodId() + " waits=" + QuestClientModel.view().waiting());
         QuestClientModel.track(this.quest);
      });
      s.waitFor("authoritative_tracker_points_to_first_giver", ANY, 0.0F, 25.0F, mc -> {
         RoadQuestScenario.closeChapterCards(mc);
         QuestView.TrackerView t = QuestClientModel.view().tracker();
         return t != null && this.quest.equals(t.quest()) && QuestClientModel.waypoint().shown();
      });
      s.capture("offer_and_first_giver", ClientAudit.InGame.class, 0.3F);
      if (this.deathTrial || this.rejoinTrial) {
         s.waitFor("play_until_one_earned_objective", ANY, 0.0F, 200.0F, mc -> this.play(mc, true));
         s.action(
            "record_partial_progress",
            ANY,
            0.0F,
            (mc, a) -> HageQa.onServer(
               mc,
               p -> {
                  QuestData.Step step = QuestService.currentStep(p, this.quest);
                  this.resumeStep = step.id;
                  this.resumeCount = QuestService.state(p).quests.get(this.quest).count;
                  this.beforeRetryFoes = Encounters.foes(p).stream().filter(LivingEntity::isAlive).<UUID>map(Entity::getUUID).toList();
                  this.beforeRetryRoster = roster(p);
                  if (this.resumeCount == 1 && !this.beforeRetryFoes.isEmpty()) {
                     a.log(
                        "JUNE_BEFORE_RETRY "
                           + this.resumeStep
                           + " count="
                           + this.resumeCount
                           + " remainingFoes="
                           + this.beforeRetryFoes
                           + " outstanding="
                           + this.beforeRetryRoster
                           + " ownerHealth="
                           + p.getHealth()
                     );
                     return null;
                  } else {
                     throw new IllegalStateException("Expected one earned credit and a surviving opponent, got " + step.id + "/" + this.resumeCount);
                  }
               }
            )
         );
         if (this.deathTrial) {
            this.death(s);
         } else {
            this.rejoin(s);
         }

         s.waitFor(
            "same_owner_and_earned_objective_restored",
            ANY,
            0.0F,
            70.0F,
            mc -> mc.player != null && mc.level != null && this.ownerId.equals(mc.player.getUUID()) && !mc.player.isDeadOrDying() ? server(mc, p -> {
               QuestState.Progress progress = QuestService.state(p).quests.get(this.quest);
               QuestData.Step step = QuestService.currentStep(p, this.quest);
               return progress != null && step != null && step.id.equals(this.resumeStep) && progress.count == this.resumeCount;
            }) : false
         );
         s.action("return_to_existing_fight_waypoint", ANY, 0.0F, (mc, a) -> {
            this.travelAgain = true;
            this.lastPlace = "";
            this.lastAge = -1;
            RoadQuestScenario.closeChapterCards(mc);
            QuestClientModel.track(this.quest);
         });
         s.waitFor(
            "new_foe_for_the_remaining_objective",
            ANY,
            0.0F,
            60.0F,
            mc -> {
               if (mc.player == null) {
                  return false;
               } else {
                  JuneEncountersScenario.State snap = server(mc, p -> this.snapshot(p, true));
                  return snap.foes != null && !snap.foes.ids().isEmpty()
                     ? server(
                        mc,
                        p -> {
                           if (Encounters.foes(p).stream().filter(LivingEntity::isAlive).anyMatch(m -> this.beforeRetryFoes.contains(m.getUUID()))) {
                              return false;
                           } else {
                              List<String> restored = roster(p);
                              HageQa.result(
                                 this.audit,
                                 "outstanding_opponent_restored",
                                 this.beforeRetryRoster.equals(restored),
                                 "before " + this.beforeRetryRoster + ", after " + restored
                              );
                              return true;
                           }
                        }
                     )
                     : false;
               }
            }
         );
      }

      s.waitFor("play_quest_through_real_objectives", ANY, 0.0F, 300.0F, mc -> this.play(mc, false));
      if (this.quest.endsWith("/sep_gate_patrol")) {
         s.waitFor("two_injured_wolves_survive_and_run_from_the_gate", ANY, 0.0F, 12.0F, mc -> server(mc, p -> this.fighter.livingWolvesRetreated()));
         s.action(
            "retreat_tracker_showed_both_live_counts",
            ANY,
            0.0F,
            (mc, a) -> HageQa.result(
               a,
               "visible_retreat_counters",
               this.retreatCounters[0] && this.retreatCounters[1],
               "Progress 0/2=" + this.retreatCounters[0] + ", Progress 1/2=" + this.retreatCounters[1]
            )
         );
      }

      s.action(
         "measure_owner_credit_reward_and_fight",
         ANY,
         0.2F,
         (mc, a) -> {
            PreludeBot.release(mc);
            HageQa.onServer(
               mc,
               p -> {
                  QuestState state = QuestService.state(p);
                  QuestState.Progress progress = state.quests.get(this.quest);
                  long xp = earned(p);
                  HageQa.result(
                     a,
                     "owner_completion_and_xp",
                     QuestRules.isDone(state, this.quest) && progress.completions == this.beforeCompletions + 1 && xp > this.xpBefore && this.talks > 0,
                     this.quest
                        + " book="
                        + this.book
                        + " reward+kill XP="
                        + (xp - this.xpBefore)
                        + " completions="
                        + progress.completions
                        + " conversations="
                        + this.talks
                  );
                  this.fighter.finish(p);
                  if (this.visitor != null) {
                     this.removeVisitor(p);
                  }

                  return null;
               }
            );
         }
      );
      s.waitFor(
         "journal_received_completed_quest",
         ANY,
         0.0F,
         20.0F,
         mc -> QuestClientModel.view().journal().stream().anyMatch(e -> e.quest().equals(this.quest) && e.status().equals("done"))
      );
      s.capture("finished_quest", ClientAudit.InGame.class, 0.4F);
      s.done(ANY, 0.2F);
   }

   private void stage(ServerPlayer p) {
      p.setGameMode(GameType.SURVIVAL);
      HageQa.pastTower(p);
      QuestQa.goTo(p, "orphanage");
      MinecraftServer srv = p.level().getServer();
      srv.getCommands().performPrefixedCommand(srv.createCommandSourceStack().withSuppressedOutput(), "difficulty normal");
      srv.getCommands().performPrefixedCommand(srv.createCommandSourceStack().withSuppressedOutput(), "execute in blockclover:hage run time set 2000");
      GameRules rules = p.level().getGameRules();
      rules.set(GameRules.NATURAL_HEALTH_REGENERATION, true, srv);
      rules.set(GameRules.ADVANCE_TIME, false, srv);
      rules.set(GameRules.KEEP_INVENTORY, true, srv);
      rules.set(GameRules.SPAWN_MOBS, false, srv);
      rules.set(GameRules.IMMEDIATE_RESPAWN, false, srv);
      p.removeData(CloverAttachments.ROAD_TRINKETS);
      p.removeAllEffects();
      p.setAbsorptionAmount(0.0F);
      CloverStats.setRace(p, "human", "commoner");
      CloverStats.setLevel(p, this.level);
      CloverStats.resetPoints(p);
      int points = CloverStats.stats(p).unspent(CloverStats.table());
      boolean spendAll = this.month.equals("september") || this.quest.endsWith("/jul_matriarch");
      int each = spendAll ? points / 3 : 2;
      CloverStats.train(p, Stat.BODY, each);
      CloverStats.train(p, Stat.POWER, each);
      CloverStats.train(p, Stat.CONTROL, spendAll ? points - 2 * each : 1);
      CloverGrimoires.Book edition = CloverGrimoires.book(this.book);
      CloverPlayerGrimoire.bind(p, edition);
      p.setItemInHand(InteractionHand.MAIN_HAND, CloverPlayerGrimoire.stack(edition));
      if (!QuestQa.month(p, this.month)) {
         throw new IllegalStateException("No month " + this.month);
      } else {
         if (this.oldFieldVisit) {
            JsonObject old = QuestService.state(p).toJson();
            old.addProperty("schema", 5);
            old.addProperty("tracked", this.quest);
            JsonObject field = old.getAsJsonObject("quests").getAsJsonObject(this.quest);
            field.addProperty("status", "active");
            field.addProperty("step", 2);
            field.addProperty("count", 1);
            long xp = old.get("xpEarned").getAsLong();
            QuestQa.load(p, old.toString());
            QuestState restored = QuestService.state(p);
            QuestData.Step step = QuestService.currentStep(p, this.quest);
            HageQa.result(
               this.audit,
               "old_field_work_resumes_at_skull_approach",
               step != null && "approach".equals(step.id) && restored.quests.get(this.quest).count == 0 && restored.xpEarned == xp,
               "schema 5 farm step 2 -> " + (step == null ? null : step.id) + ", XP " + xp + "/" + restored.xpEarned
            );
         }

         if (this.side) {
            if (this.month.equals("september")) {
               QuestQa.complete(p, "prelude/sep_inspect");
               QuestQa.complete(p, "prelude/sep_final_trial");
               QuestQa.step(p, "prelude/sep_sendoff");
               QuestQa.step(p, "prelude/sep_sendoff");
            } else {
               String close = QuestLoader.data().months.get(QuestService.state(p).month).closesOn;
               if (!QuestQa.complete(p, close)) {
                  throw new IllegalStateException("No month-end prerequisite " + close);
               }
            }
         }

         CloverPages.refresh(p);
         CloverMana.fill(p);
         p.setHealth(p.getMaxHealth());
         p.getFoodData().setFoodLevel(20);
         p.getFoodData().setSaturation(5.0F);
         this.ownerId = p.getUUID();
         this.xpBefore = earned(p);
         QuestState.Progress progress = QuestService.state(p).quests.get(this.quest);
         this.beforeCompletions = progress == null ? 0 : progress.completions;
         this.audit
            .log(
               "JUNE_SETUP "
                  + this.quest
                  + " "
                  + CloverStats.stats(p)
                  + " book="
                  + this.book
                  + " health="
                  + p.getMaxHealth()
                  + " mana="
                  + CloverMana.current(p)
                  + " food=20 gear="
                  + ((RoadTrinkets.Collection)p.getData(CloverAttachments.ROAD_TRINKETS)).worn()
                  + " pages="
                  + edition.moves().stream().map(CloverGrimoires.Move::id).filter(id -> CloverPages.unlocked(p, id)).toList()
            );
         this.fighter.start(p, this.quest);
      }
   }

   private static List<String> roster(ServerPlayer p) {
      return Encounters.foes(p).stream().filter(LivingEntity::isAlive).map(Combat::claimOf).map(c -> c.kit() + " level " + c.level()).sorted().toList();
   }

   private static long earned(ServerPlayer p) {
      PlayerStats stats = CloverStats.stats(p);
      return LevelRules.xpTotal(CloverStats.table(), stats.level()) + stats.xp();
   }

   private void death(ClientAudit.Script s) {
      s.waitFor("remaining_enemy_defeats_the_nonattacking_owner", ANY, 0.0F, 170.0F, mc -> {
         if (mc.player == null) {
            return false;
         } else if (mc.player.isDeadOrDying()) {
            PreludeBot.release(mc);
            return true;
         } else {
            JuneEncountersScenario.State snap = server(mc, p -> this.snapshot(p, false));
            this.fighter.controls(mc, snap.foes, true);
            return false;
         }
      });
      s.action(
         "use_normal_respawn",
         ANY,
         0.3F,
         (mc, a) -> {
            if (!mc.player.isDeadOrDying()) {
               throw new IllegalStateException("Actual death required");
            } else {
               server(
                  mc,
                  p -> {
                     QuestState.Progress progress = QuestService.state(p).quests.get(this.quest);
                     HageQa.result(
                        a,
                        "owner_died_with_earned_credit",
                        p.getHealth() == 0.0F && progress.count == this.resumeCount,
                        "server HP=" + p.getHealth() + " count=" + progress.count + " last opponent=" + this.beforeRetryRoster
                     );
                     return null;
                  }
               );
               mc.player.respawn();
            }
         }
      );
   }

   private void rejoin(ClientAudit.Script s) {
      s.action("leave_existing_survival_save", ANY, 0.15F, (mc, a) -> {
         PreludeBot.release(mc);
         if (this.visitor != null) {
            HageQa.onServer(mc, p -> {
               this.removeVisitor(p);
               return null;
            });
         }

         mc.disconnectFromWorld(Component.empty());
      });
      s.waitFor("world_closed", ANY, 0.0F, 60.0F, mc -> mc.level == null && mc.getSingleplayerServer() == null);
      s.action(
         "reopen_same_world",
         ANY,
         0.2F,
         (mc, a) -> mc.createWorldOpenFlows().openWorld(System.getProperty("blockclover.clientAuditWorld", "CloverQaFlat"), () -> {})
      );
   }

   private JuneEncountersScenario.State snapshot(ServerPlayer p, boolean travel) {
      QuestState.Progress progress = QuestService.state(p).quests.get(this.quest);
      QuestData.Step step = QuestService.currentStep(p, this.quest);
      if (step == null) {
         return new JuneEncountersScenario.State(
            "done", "", "", 0, 0, progress == null ? 0 : progress.completions, QuestRules.isDone(QuestService.state(p), this.quest) ? "done" : "absent", null
         );
      } else {
         if (travel && (this.travelAgain || !step.id.equals(this.lastStep))) {
            boolean move = this.travelAgain || !step.place.equals(this.lastPlace);
            this.lastStep = step.id;
            this.stepStart = p.level().getGameTime();
            this.lastPlace = step.place;
            this.travelAgain = false;
            if (move) {
               QuestQa.goTo(p, step.place);
            }

            this.audit
               .log(
                  "JUNE_OBJECTIVE "
                     + this.quest
                     + "/"
                     + step.id
                     + " "
                     + step.type
                     + " "
                     + step.place
                     + " count="
                     + progress.count
                     + "/"
                     + step.of()
                     + " survivalHP="
                     + p.getHealth()
                     + " XP="
                     + earned(p)
               );
         }

         List<Mob> foes = Encounters.foes(p).stream().filter(LivingEntity::isAlive).toList();
         if (!foes.isEmpty() && this.visitor == null) {
            this.addVisitor(p, foes.getFirst());
         }

         JuneFightPlayer.Frame frame = this.fighter.observe(p, foes);
         return new JuneEncountersScenario.State(step.id, step.type, step.npc, progress.step, progress.count, progress.completions, progress.status, frame);
      }
   }

   private boolean play(Minecraft mc, boolean untilFirstCredit) {
      RoadQuestScenario.closeChapterCards(mc);
      if (mc.player == null || mc.level == null) {
         return false;
      } else if (mc.player.isDeadOrDying()) {
         throw new IllegalStateException("Unexpected defeat while playing " + this.quest + "/" + this.lastStep);
      } else {
         int age = mc.player.tickCount;
         if (age == this.lastAge) {
            return false;
         } else {
            this.lastAge = age;
            JuneEncountersScenario.State snap = server(mc, p -> this.snapshot(p, true));
            if (snap.status.equals("done")) {
               PreludeBot.release(mc);
               return !untilFirstCredit;
            } else {
               if ("talk".equals(snap.type)) {
                  if (mc.level.getGameTime() - this.stepStart > 900L) {
                     throw new IllegalStateException(
                        "Giver did not advance " + snap + " path=" + QuestClientModel.waypoint() + " dialogue=" + QuestClientModel.dialogue()
                     );
                  }

                  PreludeBot.release(mc);
                  this.talk(mc, snap);
               } else if (!snap.foes.ids().isEmpty()) {
                  if (this.quest.endsWith("/sep_gate_patrol")) {
                     this.observeRetreatCounter(mc);
                  }

                  if (untilFirstCredit && snap.count >= 1) {
                     PreludeBot.release(mc);
                     return true;
                  }

                  this.fighter.controls(mc, snap.foes, false);
               } else {
                  PreludeBot.release(mc);
               }

               if (age % 140 == 0) {
                  String line = "JUNE_PLAY "
                     + snap
                     + " @ "
                     + mc.player.position()
                     + " HP="
                     + mc.player.getHealth()
                     + " waypoint="
                     + QuestClientModel.waypoint();
                  this.audit.log(line);
                  BlockClover.LOGGER.info("{}", line);
               }

               return false;
            }
         }
      }
   }

   private void observeRetreatCounter(Minecraft mc) {
      QuestView.TrackerView tracked = QuestClientModel.view().tracker();
      if (tracked != null && this.quest.equals(tracked.quest()) && tracked.counter() != null) {
         QuestView.Counter counter = tracked.counter();
         int count = counter.count();
         if ("total".equals(counter.unit()) && counter.goal() == 2 && count >= 0 && count <= 1 && !this.retreatCounters[count]) {
            String text = Component.translatable("blockclover.quest.tracker.progress.total", new Object[]{count, 2}).getString();
            if (QuestUiQa.trackerLines().stream().anyMatch(text::equals)) {
               this.retreatCounters[count] = true;
               this.audit.log("JUNE_VISIBLE_RETREAT_PROGRESS " + text);
               if (count == 1) {
                  new PreludeBot(this.audit).shoot(mc, "sep_gate_patrol_first_retreat_fight");
               }
            }
         }
      }
   }

   private void talk(Minecraft mc, JuneEncountersScenario.State snap) {
      long now = mc.level.getGameTime();
      if (now >= this.lastReply + 8L) {
         QuestDialoguePayload box = QuestClientModel.dialogue();
         if (box != null && !box.replies().isEmpty()) {
            QuestClientModel.reply(box.replies().getFirst().index());
            this.talks++;
            this.lastReply = now;
         } else {
            if (talkAtGuide(mc, snap.npc, this.conversationAim)) {
               this.lastReply = now;
            }
         }
      }
   }

   static boolean talkAtGuide(Minecraft mc, String npc, int[] aim) {
      QuestWaypointPayload wp = QuestClientModel.waypoint();
      if (wp.shown() && npc.equals(wp.npc())) {
         Integer person = server(
            mc,
            p -> {
               List<CloverPerson> matches = p.level()
                  .getEntitiesOfClass(
                     CloverPerson.class,
                     p.getBoundingBox().inflate(80.0),
                     e -> npc.equals(e.npcId()) && e.isSilent() && (!e.isInvisible() || "drouot".equals(npc)) && e.broadcastToPlayer(p)
                  );
               CloverPerson targetx = matches.stream().min(Comparator.comparingDouble(e -> e.distanceToSqr(wp.x(), wp.y(), wp.z()))).orElse(null);
               if (p.tickCount % 140 == 0) {
                  BlockClover.LOGGER
                     .info(
                        "June giver {}: {} nearby, nearest {}, player {}, guide {}",
                        new Object[]{npc, matches.size(), targetx == null ? null : targetx.position(), p.position(), wp}
                     );
               }

               if (targetx == null) {
                  if (Double.isFinite(wp.y()) && p.distanceToSqr(wp.x(), wp.y(), wp.z()) > 36.0 && p.tickCount % 12 == 0) {
                     p.teleportTo(p.level(), wp.x() + 1.6, wp.y(), wp.z(), Set.of(), p.getYRot(), 0.0F, true);
                  }

                  return -1;
               } else {
                  if ((targetx.distanceTo(p) > 2.7 || p.tickCount % 80 == 0) && p.tickCount % 5 == 0) {
                     double angle = p.tickCount / 80 * Math.PI / 2.0;
                     Vec3 desired = targetx.position().add(1.6 * Math.cos(angle), 0.0, 1.6 * Math.sin(angle));
                     Vec3 at = SiteGround.near(p.level(), desired, 2);
                     if (at != null) {
                        p.teleportTo(p.level(), at.x, at.y, at.z, Set.of(), p.getYRot(), 0.0F, true);
                     }
                  }

                  return targetx.getId();
               }
            }
         );
         Entity target = mc.level.getEntity(person);
         if (target != null && target.distanceTo(mc.player) < 4.0F) {
            ShoulderAimScenario.aimAt(mc, target.getEyePosition().add(0.0, -0.28, 0.0), aim);
            if (mc.hitResult instanceof EntityHitResult hit && hit.getEntity() == target) {
               KeyMapping.click(mc.options.keyUse.getKey());
               return true;
            }
         }

         return false;
      } else {
         return false;
      }
   }

   private void addVisitor(ServerPlayer p, Mob first) {
      this.visitor = new FakePlayer(p.level(), new GameProfile(UUID.randomUUID(), "HageVisitor"));
      this.visitor.setInvulnerable(false);
      this.visitor.setGameMode(GameType.SURVIVAL);
      this.visitor.connection.markClientLoaded();
      Vec3 at = SiteGround.near(p.level(), first.position().add(2.5, 0.0, 0.0));
      if (at == null) {
         at = p.position();
      }

      this.visitor.snapTo(at.x, at.y, at.z, 0.0F, 0.0F);
      p.connection.send(ClientboundPlayerInfoUpdatePacket.createPlayerInitializing(List.of(this.visitor)));
      p.level().addNewPlayer(this.visitor);
      float before = first.getHealth();
      this.visitor.attack(first);
      if (this.visitor.distanceTo(first) < 5.0F) {
         HageQa.result(
            this.audit,
            "foreign_attack_preserves_claim",
            first.getHealth() == before && !Combat.canHarm(this.visitor, first) && !first.broadcastToPlayer(this.visitor),
            first.getHealth() + "/" + before + " claim=" + Combat.claimOf(first)
         );
      }
   }

   private void removeVisitor(ServerPlayer p) {
      this.visitor.level().removePlayerImmediately(this.visitor, RemovalReason.UNLOADED_WITH_PLAYER);
      p.connection.send(new ClientboundPlayerInfoRemovePacket(List.of(this.visitor.getUUID())));
      this.visitor = null;
   }

   private static <T> T server(Minecraft mc, Function<ServerPlayer, T> work) {
      try {
         return HageQa.onServer(mc, work);
      } catch (Exception var3) {
         throw new IllegalStateException(var3);
      }
   }

   private record State(String id, String type, String npc, int number, int count, int completions, String status, JuneFightPlayer.Frame foes) {
   }
}
