package com.blockclover.client.qa.scenario;

import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestClientModel;
import com.blockclover.client.quest.QuestUiQa;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.network.TrainStatPayload;
import com.blockclover.npc.CloverPerson;
import com.blockclover.quest.CloverQuests;
import com.blockclover.quest.QuestData;
import com.blockclover.quest.QuestDialoguePayload;
import com.blockclover.quest.QuestLoader;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.QuestRules;
import com.blockclover.quest.QuestSave;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.QuestView;
import com.blockclover.quest.QuestWaypointPayload;
import com.blockclover.quest.people.NashRace;
import com.blockclover.quest.people.PeoplePlan;
import com.blockclover.quest.site.DrillProp;
import com.blockclover.quest.site.SiteGround;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.stats.CloverMana;
import com.blockclover.stats.CloverStats;
import com.blockclover.stats.PlayerMana;
import com.blockclover.stats.PlayerStats;
import com.blockclover.stats.StatTutorial;
import com.blockclover.worldgen.HageWorld;
import com.mojang.authlib.GameProfile;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.common.util.FakePlayer;

public final class NashYardArrivalScenario implements ClientQaScenario {
   private static final String M4 = "prelude/m4";
   private static final Vec3 GATE = new Vec3(112.5, 73.0, 57.5);
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private final boolean completeLesson;
   private CloverPlayerGrimoire originalBooks;
   private PlayerMana originalMana;
   private ItemStack originalHand;
   private String originalStory;
   private String atGateSave;
   private PlayerStats originalStats;
   private ResourceKey<Level> originalLevel;
   private UUID playerBeforeLogout;
   private Vec3 originalPosition;
   private GameType originalMode;
   private CameraType originalCamera;
   private float yaw;
   private float pitch;
   private long lessonStarted;
   private int firstEntity;
   private int invitationEntity;
   private int originalTutorial;

   public NashYardArrivalScenario() {
      this(false);
   }

   public NashYardArrivalScenario(boolean completeLesson) {
      this.completeLesson = completeLesson;
   }

   @Override
   public String description() {
      return this.completeLesson
         ? "From Lily's dialogue through both spell drills to Nash's race"
         : "Nash at the yard gate during Lily's lessons and on a saved race invitation";
   }

   @Override
   public long timeoutSeconds() {
      return this.completeLesson ? 470L : 330L;
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.command("morning_in_hage", ClientAudit.InGame.class, 0.0F, "execute in blockclover:hage run time set day");
      s.action("stand_facing_the_gate_before_lilys_lesson", ANY, 0.0F, (mc, log) -> {
         this.originalCamera = mc.options.getCameraType();
         mc.options.setCameraType(CameraType.FIRST_PERSON);
         HageQa.onServer(mc, p -> {
            this.originalLevel = p.level().dimension();
            this.originalPosition = p.position();
            this.originalMode = p.gameMode.getGameModeForPlayer();
            this.yaw = p.getYRot();
            this.pitch = p.getXRot();
            this.originalStats = CloverStats.stats(p);
            this.originalTutorial = StatTutorial.state(p);
            this.originalStory = story(p);
            this.originalBooks = CloverPlayerGrimoire.of(p);
            this.originalMana = (PlayerMana)p.getData(CloverAttachments.PLAYER_MANA);
            this.originalHand = p.getMainHandItem().copy();
            p.setGameMode(GameType.SURVIVAL);
            standAtGate(p);
            QuestQa.reset(p);
            CloverStats.setRace(p, "human", "commoner");
            CloverStats.setLevel(p, 3);
            CloverStats.resetPoints(p);
            if (this.completeLesson) {
               p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
               p.removeData(CloverAttachments.BOUND_GRIMOIRES);
               CloverPlayerGrimoire.bind(p, CloverGrimoires.book("mimosa"));
               CloverMana.fill(p);
            }

            QuestQa.start(p, "prelude/m4");
            return null;
         });
      });
      s.waitFor("yard_loaded_before_lesson", ANY, 0.0F, 30.0F, HageQa.settled(115.0, 57.5, 1));
      s.action("enter_lilys_yard_lesson_in_view", ANY, 0.0F, (mc, log) -> {
         QuestClientModel.track("prelude/m4");
         HageQa.onServer(mc, p -> {
            advanceTo(p, "s2b");
            this.lessonStarted = p.level().getGameTime();
            return null;
         });
      });
      s.waitFor("nash_already_visible_at_race_gate", ANY, 0.0F, 6.0F, mc -> gateActor(mc) != null);
      s.action(
         "count_unique_visible_nash_and_measure_arrival",
         ANY,
         0.0F,
         (mc, log) -> {
            this.firstEntity = gateActor(mc).getId();
            HageQa.onServer(
               mc,
               p -> {
                  long ticks = p.level().getGameTime() - this.lessonStarted;
                  CloverPerson actor = (CloverPerson)p.level().getEntity(this.firstEntity);
                  FakePlayer other = new FakePlayer(p.level(), new GameProfile(UUID.randomUUID(), "OtherYardPlayer"));
                  HageQa.result(log, "prompt_staging_in_view", ticks <= 35L && step(p).equals("s2b"), ticks + " server ticks; " + step(p));
                  QuestQa.start(other, "prelude/m4");
                  QuestData data = QuestLoader.data();
                  String firstPlace = PeoplePlan.of(data, QuestService.state(p), 9, Set.of(), (place, npc) -> false).get("nash");
                  String otherPlace = PeoplePlan.of(data, QuestService.state(other), 9, Set.of(), (place, npc) -> false).get("nash");
                  HageQa.result(
                     log,
                     "one_actor_and_independent_player_placements",
                     "yard_gate".equals(firstPlace)
                        && "orphanage".equals(otherPlace)
                        && actor != null
                        && actor.broadcastToPlayer(p)
                        && !actor.broadcastToPlayer(other),
                     "only visible Nash " + this.firstEntity + " at " + firstPlace + ", other player's Nash at " + otherPlace
                  );
                  return null;
               }
            );
         }
      );
      if (this.completeLesson) {
         lilyAndTargets(s);
      }

      s.action("spend_one_training_point", ANY, 0.0F, (mc, log) -> {
         HageQa.onServer(mc, p -> {
            if (!this.completeLesson) {
               advanceTo(p, "s2e");
            }

            HageQa.result(log, "reached_training_point_step", "s2e".equals(step(p)), step(p));
            int points = CloverStats.stats(p).unspent(CloverStats.table());
            HageQa.result(log, "training_points_available", points > 0, "unspent " + points);
            return null;
         });
         ClientPacketDistributor.sendToServer(new TrainStatPayload("body", 1), new CustomPacketPayload[0]);
      });
      if (this.completeLesson) {
         walk(s, "walk_back_to_the_race_gate", () -> GATE.add(2.0, 0.0, 0.0));
      }

      s.waitFor(
         "nash_waypoint_appears_with_same_actor",
         ANY,
         0.0F,
         8.0F,
         mc -> {
            QuestWaypointPayload wp = QuestClientModel.waypoint();
            CloverPerson nash = gateActor(mc);
            return nash != null
               && nash.getId() == this.firstEntity
               && wp.shown()
               && wp.npc().equals("nash")
               && nash.position().distanceToSqr(wp.x(), wp.y(), wp.z()) < 9.0;
         }
      );
      s.action("persist_active_nash_conversation_step", ANY, 0.0F, (mc, log) -> HageQa.onServer(mc, p -> {
         HageQa.result(log, "normal_spend_unlocked_race_invitation", step(p).equals("s3"), step(p));
         this.atGateSave = story(p);
         return null;
      }));
      talk(s, "fast_arrival", "nash");
      s.capture("nash_gate_invitation", ANY, 0.2F);
      if (!this.completeLesson) {
         s.action("leave_the_yard_and_release_its_actors", ANY, 0.0F, (mc, log) -> {
            QuestClientModel.closeDialogue();
            HageQa.onServer(mc, p -> p.teleportTo(p.level().getServer().overworld(), 0.5, -59.0, 0.5, Set.of(), 0.0F, 0.0F, true));
         });
         s.waitFor("previous_gate_body_unloaded", ANY, 0.8F, 10.0F, mc -> mc.level != null && mc.level.dimension() != HageWorld.LEVEL);
         s.action("return_with_saved_active_talk", ANY, 0.0F, (mc, log) -> HageQa.onServer(mc, p -> {
            standAtGate(p);
            QuestQa.load(p, this.atGateSave);
            return null;
         }));
         s.waitFor(
            "one_fresh_visible_gate_actor_on_resume",
            ANY,
            0.0F,
            8.0F,
            mc -> mc.level != null && mc.level.dimension() == HageWorld.LEVEL && gateActor(mc) != null && gateActor(mc).getId() != this.firstEntity
         );
         talk(s, "resumed_save", "nash");
         s.action("disconnect_during_open_nash_invitation", ANY, 0.0F, (mc, log) -> {
            HageQa.onServer(mc, p -> {
               if ("s3".equals(step(p)) && QuestService.dialogueOpen(p)) {
                  this.playerBeforeLogout = p.getUUID();
                  log.log("Closing the saved world on talk_nash for " + this.playerBeforeLogout + " at " + p.position());
                  return null;
               } else {
                  throw new IllegalStateException("Missing live Nash invitation");
               }
            });
            mc.disconnectFromWorld(Component.empty());
         });
         s.waitFor("saved_world_and_integrated_server_closed", ANY, 0.0F, 60.0F, mc -> mc.level == null && mc.getSingleplayerServer() == null);
         s.action(
            "open_same_persisted_world",
            ANY,
            0.3F,
            (mc, log) -> mc.createWorldOpenFlows().openWorld(System.getProperty("blockclover.clientAuditWorld", "CloverQaFlat"), () -> {})
         );
         s.waitFor(
            "saved_invitation_reacquires_gate_actor_and_waypoint",
            ClientAudit.InGame.class,
            0.0F,
            100.0F,
            mc -> {
               if (mc.player != null && mc.level != null && mc.level.dimension() == HageWorld.LEVEL) {
                  CloverPerson actor = gateActor(mc);
                  QuestWaypointPayload waypoint = QuestClientModel.waypoint();
                  return actor != null
                     && mc.player.getUUID().equals(this.playerBeforeLogout)
                     && mc.player.position().distanceToSqr(GATE) < 12.0
                     && QuestClientModel.dialogue() == null
                     && waypoint.shown()
                     && "nash".equals(waypoint.npc())
                     && actor.position().distanceToSqr(waypoint.x(), waypoint.y(), waypoint.z()) < 9.0;
               } else {
                  return false;
               }
            }
         );
         s.action(
            "persisted_s3_and_private_actor_on_login",
            ANY,
            0.0F,
            (mc, log) -> {
               int actorId = gateActor(mc).getId();
               HageQa.onServer(
                  mc,
                  p -> {
                     HageQa.result(
                        log,
                        "s3_and_private_gate_nash_loaded_from_disk",
                        "s3".equals(step(p))
                           && p.getUUID().equals(this.playerBeforeLogout)
                           && p.level().getEntity(actorId) instanceof CloverPerson person
                           && person.broadcastToPlayer(p),
                        "quest prelude/m4/" + step(p) + ", single Nash " + actorId + " for " + p.getUUID()
                     );
                     return null;
                  }
               );
            }
         );
         talk(s, "reopened_world", "nash");
         s.capture("nash_invitation_after_reopen", ANY, 0.2F);
      }

      s.action("record_nash_who_offered_the_race", ANY, 0.0F, (mc, log) -> this.invitationEntity = gateActor(mc).getId());

      for (String node : List.of("n1", "n2")) {
         readLine(s, "nash", node);
      }

      s.waitFor(
         "accept_race_and_replace_gate_actor",
         ANY,
         0.0F,
         8.0F,
         mc -> {
            QuestView.TrackerView tracker = QuestClientModel.view().tracker();
            CloverPerson runner = gateActor(mc);
            return QuestClientModel.dialogue() == null
               && tracker != null
               && "s3b".equals(tracker.step())
               && runner != null
               && runner.getId() != this.invitationEntity;
         }
      );
      s.action(
         "restore_player",
         ANY,
         0.0F,
         (mc, log) -> {
            int runner = gateActor(mc).getId();
            mc.options.setCameraType(this.originalCamera);
            HageQa.onServer(
               mc,
               p -> {
                  NashRace.Seen race = NashRace.seen(p);
                  HageQa.result(
                     log,
                     "unique_private_runner_replaced_gate_body",
                     race != null && race.entity() == runner,
                     "from gate body " + this.invitationEntity + " to the only visible runner " + runner + ", step " + step(p)
                  );
                  p.teleportTo(
                     Objects.requireNonNull(p.level().getServer().getLevel(this.originalLevel)),
                     this.originalPosition.x,
                     this.originalPosition.y,
                     this.originalPosition.z,
                     Set.of(),
                     this.yaw,
                     this.pitch,
                     true
                  );
                  QuestQa.load(p, this.originalStory);
                  CloverStats.set(p, this.originalStats);
                  StatTutorial.reset(p, this.originalTutorial);
                  if (this.completeLesson) {
                     p.setData(CloverAttachments.BOUND_GRIMOIRES, this.originalBooks);
                     p.setData(CloverAttachments.PLAYER_MANA, this.originalMana);
                     p.setItemInHand(InteractionHand.MAIN_HAND, this.originalHand);
                  }

                  p.setGameMode(this.originalMode);
                  return null;
               }
            );
         }
      );
      s.done(ANY, 0.2F);
   }

   private static String story(ServerPlayer p) {
      return ((QuestSave)p.getData(CloverQuests.QUEST_SAVE)).json().toString();
   }

   private static void standAtGate(ServerPlayer p) {
      p.teleportTo(HageQa.hage(p), 115.0, GATE.y, GATE.z, Set.of(), 90.0F, 0.0F, true);
   }

   private static String step(ServerPlayer p) {
      QuestData.Step step = QuestRules.currentStep(QuestLoader.data(), QuestService.state(p), "prelude/m4");
      return step == null ? "" : step.id;
   }

   private static void advanceTo(ServerPlayer p, String to) {
      for (int i = 0; i < 10 && !step(p).equals(to); i++) {
         QuestQa.step(p, "prelude/m4");
      }

      if (!step(p).equals(to)) {
         throw new IllegalStateException("Could not stage " + to + ", reached " + step(p));
      }
   }

   private static CloverPerson gateActor(Minecraft mc) {
      CloverPerson nash = null;
      if (mc.level == null) {
         return null;
      } else {
         for (Entity entity : mc.level.entitiesForRendering()) {
            if (entity instanceof CloverPerson person
               && person.npcId().equals("nash")
               && person.isSilent()
               && !person.faded()
               && !person.isInvisible()
               && !person.isRemoved()) {
               if (nash != null || person.position().distanceToSqr(GATE) > 9.0) {
                  return null;
               }

               nash = person;
            }
         }

         return nash;
      }
   }

   private static String dialogueNode(String npc) {
      QuestDialoguePayload box = QuestClientModel.dialogue();
      String prefix = "blockclover.prelude.dlg.m4_" + npc + ".";
      return box != null && box.npc().equals(npc) && box.text().startsWith(prefix) ? box.text().substring(prefix.length()) : "";
   }

   private static void talk(ClientAudit.Script s, String label, String npc) {
      int[] aim = new int[]{0};
      s.waitFor(
         label + "_aim_at_" + npc,
         ANY,
         0.0F,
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
      s.action(label + "_right_click", ANY, 0.0F, (mc, log) -> {
         log.log("Using " + npc + " at " + mc.hitResult + " from " + mc.player.position());
         KeyMapping.click(mc.options.keyUse.getKey());
      });
      s.waitFor(label + "_ordinary_dialogue", ANY, 0.0F, 6.0F, mc -> "n1".equals(dialogueNode(npc)));
   }

   private static void readLine(ClientAudit.Script s, String npc, String node) {
      long[] nextPress = new long[]{0L};
      s.waitFor(npc + "_" + node, ANY, 0.0F, 6.0F, mc -> dialogueNode(npc).startsWith(node));
      s.waitFor("answer_" + npc + "_" + node, ANY, 0.0F, 6.0F, mc -> {
         if (!dialogueNode(npc).startsWith(node)) {
            return true;
         } else {
            long now = mc.level.getGameTime();
            if (now >= nextPress[0]) {
               QuestClientModel.reply(QuestClientModel.dialogue().replies().getFirst().index());
               nextPress[0] = now + 8L;
            }

            return false;
         }
      });
   }

   private static void walk(ClientAudit.Script s, String label, Supplier<Vec3> feet) {
      s.waitFor(label, ANY, 0.0F, 16.0F, mc -> {
         Vec3 offset = feet.get().subtract(mc.player.position());
         boolean arrived = offset.horizontalDistance() < 0.45;
         mc.options.keyUp.setDown(!arrived);
         if (!arrived) {
            mc.player.setYRot((float)Math.toDegrees(Math.atan2(-offset.x, offset.z)));
         }

         return arrived;
      });
      s.action(label + "_stop", ANY, 0.0F, (mc, log) -> {
         PreludeBot.release(mc);
         log.log("Walked to " + mc.player.position() + " for " + feet.get());
      });
   }

   private static void lilyAndTargets(ClientAudit.Script s) {
      walk(s, "walk_to_lily", () -> SiteGround.anchor("yard", "lily").add(0.0, 0.0, 1.9));
      talk(s, "lilys_spell_lesson", "lily");

      for (String node : List.of("n1", "n2", "n3", "n4")) {
         readLine(s, "lily", node);
      }

      s.action("lily_finished_the_lesson_dialogue", ANY, 0.0F, (mc, log) -> HageQa.onServer(mc, p -> {
         if (!"s2c".equals(step(p))) {
            throw new IllegalStateException("Lily has not opened target practice; active step " + step(p));
         } else {
            return null;
         }
      }));
      walk(s, "walk_to_the_spell_targets", () -> SiteGround.anchor("yard", "cast_stand").add(5.0, 0.0, 0.0));
      HageQa.drawBook(s, "draw_mimosa_for_lilys_lessons", "mimosa");
      MimosaYardTrackerScenario spells = new MimosaYardTrackerScenario();

      for (int i = 0; i < 5; i++) {
         spells.cast(s, "lesson_fixed_" + i, DrillProp.Kind.TARGET, i);
         credited(s, "fixed_" + i, "Distinct targets hit " + (i + 1) + "/5");
      }

      for (int i = 1; i <= 8; i++) {
         spells.cast(s, "repeat_cast_" + i, DrillProp.Kind.TARGET, 0);
         credited(s, "practice_" + i, "Target hits " + i + "/8");
      }

      s.capture("both_target_drills_finished", ANY, 0.0F);
      s.action("put_away_the_grimoire", ANY, 0.0F, (mc, log) -> {
         if (BattleMode.on()) {
            KeyMapping.click(BattleMode.KEY.getKey());
         }
      });
   }

   private static void credited(ClientAudit.Script s, String label, String row) {
      boolean[] seen = new boolean[]{false};
      s.waitFor("credit_" + label, ANY, 0.0F, 8.0F, mc -> {
         seen[0] = QuestUiQa.trackerCounterLines().contains(row);
         return seen[0];
      });
      s.action("record_" + label, ANY, 0.0F, (mc, log) -> {
         if (!seen[0]) {
            throw new IllegalStateException("Expected " + row + ", saw " + QuestUiQa.trackerCounterLines());
         } else {
            log.log("Top-right tracker: " + row);
         }
      });
   }
}
