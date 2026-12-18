package com.blockclover.client.qa.scenario;

import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestClientModel;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.npc.CloverPerson;
import com.blockclover.quest.QuestData;
import com.blockclover.quest.QuestDialogueEndPayload;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.site.SiteGround;
import com.blockclover.stats.CloverStats;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

public final class PreludePeopleTurnScenario implements ClientQaScenario {
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final List<PreludePeopleTurnScenario.NpcCase> CASES = List.of(
      new PreludePeopleTurnScenario.NpcCase("lily", "prelude/m1", "s1", "orphanage"),
      new PreludePeopleTurnScenario.NpcCase("orsi", "prelude/m1", "s2", "church"),
      new PreludePeopleTurnScenario.NpcCase("recca", "prelude/m2", "s1", "f_s1"),
      new PreludePeopleTurnScenario.NpcCase("nash", "prelude/m3", "s4", "orphanage"),
      new PreludePeopleTurnScenario.NpcCase("hollo", "prelude/m3", "s5", "orphanage"),
      new PreludePeopleTurnScenario.NpcCase("aruru", "prelude/sep_goodbyes", "s4", "orphanage"),
      new PreludePeopleTurnScenario.NpcCase("asta", "prelude/may_first_to_yield", "offer", "square"),
      new PreludePeopleTurnScenario.NpcCase("yuno", "prelude/jul_yuno_practice", "offer", "yard"),
      new PreludePeopleTurnScenario.NpcCase("farmer", "prelude/jun_grow", "s2", "farmstead"),
      new PreludePeopleTurnScenario.NpcCase("merchant", "prelude/jun_tower_road", "offer", "well"),
      new PreludePeopleTurnScenario.NpcCase("drouot", "prelude/sep_inspect", "s2", "tower"),
      new PreludePeopleTurnScenario.NpcCase("knight", "prelude/sep_final_trial", "meet", "skull"),
      new PreludePeopleTurnScenario.NpcCase("child", "prelude/ev_child", "s1", "rib_forest")
   );
   private int activeEntityId = -1;
   private float authoredYaw;
   private float approachOffYaw;
   private float prevBodyYaw;
   private float maxTickDelta;
   private int turnTicks;
   private int sampleTicks;

   @Override
   public String description() {
      return "All 13 Hage prelude story people hold authored poses, turn smoothly to face the player on talk, and settle back";
   }

   @Override
   public long timeoutSeconds() {
      return 300L;
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.waitFor("alive", ANY, 0.0F, 20.0F, mc -> mc.player != null && mc.level != null);
      s.action("prepare_hage_morning", ANY, 0.2F, (mc, log) -> {
         ClientAudit.Script.runCommand(mc, "gamerule advance_time false");
         ClientAudit.Script.runCommand(mc, "gamerule spawn_mobs false");
         ClientAudit.Script.runCommand(mc, "execute in blockclover:hage run time set 3000");
         HageQa.onServer(mc, p -> {
            p.setGameMode(GameType.SURVIVAL);
            CloverStats.setRace(p, "human", "commoner");
            CloverStats.setLevel(p, 9);
            CloverPlayerGrimoire.bind(p, CloverGrimoires.book("yuno"));
            return null;
         });
      });

      for (PreludePeopleTurnScenario.NpcCase c : CASES) {
         s.action("stage_" + c.npc, ANY, 0.1F, (mc, log) -> HageQa.onServer(mc, p -> {
            this.activeEntityId = -1;
            QuestService.endDialogue(p, QuestDialogueEndPayload.Reason.CLOSED);
            QuestQa.reset(p);
            QuestQa.complete(p, "prelude/m6");
            QuestQa.start(p, c.quest);

            for (int i = 0; i < 12; i++) {
               QuestData.Step step = QuestService.currentStep(p, c.quest);
               if (step == null || c.stepId.equals(step.id)) {
                  break;
               }

               QuestQa.step(p, c.quest);
            }

            QuestQa.goTo(p, c.place);
            return null;
         }));
         s.waitFor("spawn_" + c.npc, ANY, 0.0F, 20.0F, mc -> {
            RoadQuestScenario.closeChapterCards(mc);
            CloverPerson person = findNpc(mc, c.npc);
            if (person == null) {
               return false;
            } else {
               this.activeEntityId = person.getId();
               return true;
            }
         });
         s.action("approach_off_angle_" + c.npc, ANY, 0.35F, (mc, log) -> {
            CloverPerson clientNpc = findById(mc, this.activeEntityId);
            if (clientNpc == null) {
               HageQa.result(log, c.npc + "_present", false, "missing client entity");
            } else {
               this.authoredYaw = clientNpc.yBodyRot;
               HageQa.onServer(mc, p -> {
                  if (p.level().getEntity(this.activeEntityId) instanceof CloverPerson npc) {
                     Vec3 pos = npc.position();
                     Vec3 stand = pickOffAngleSpot(p, pos, this.authoredYaw);
                     float lookAtNpc = (float)Math.toDegrees(Math.atan2(stand.x - pos.x, pos.z - stand.z));
                     p.teleportTo(p.level(), stand.x, stand.y, stand.z, Set.of(), lookAtNpc, 0.0F, true);
                     p.setDeltaMovement(Vec3.ZERO);
                     float npcToPlayer = (float)Math.toDegrees(Math.atan2(pos.x - stand.x, stand.z - pos.z));
                     this.approachOffYaw = Math.abs(Mth.wrapDegrees(npcToPlayer - this.authoredYaw));
                     return null;
                  } else {
                     return null;
                  }
               });
            }
         });
         s.action(
            "check_authored_and_talk_" + c.npc,
            ANY,
            0.85F,
            (mc, log) -> {
               CloverPerson person = findById(mc, this.activeEntityId);
               if (person != null && mc.player != null && mc.gameMode != null) {
                  float preDelta = Math.abs(Mth.wrapDegrees(person.yBodyRot - this.authoredYaw));
                  HageQa.result(
                     log,
                     c.npc + "_authored_pose_before_talk",
                     preDelta < 20.0F,
                     "authored "
                        + fmt(this.authoredYaw)
                        + ", body "
                        + fmt(person.yBodyRot)
                        + ", drift "
                        + fmt(preDelta)
                        + ", playerOff "
                        + fmt(this.approachOffYaw)
                  );
                  this.prevBodyYaw = person.yBodyRot;
                  this.maxTickDelta = 0.0F;
                  this.turnTicks = 0;
                  this.sampleTicks = 0;
                  mc.gameMode.interact(mc.player, person, new EntityHitResult(person, person.getEyePosition().add(0.0, -0.3, 0.0)), InteractionHand.MAIN_HAND);
               } else {
                  HageQa.result(log, c.npc + "_authored_pose_before_talk", false, "missing actor before talk");
               }
            }
         );
         s.waitFor("smooth_turn_" + c.npc, ANY, 0.0F, 4.0F, mc -> {
            CloverPerson person = findById(mc, this.activeEntityId);
            if (person == null) {
               return true;
            } else {
               float step = Math.abs(Mth.wrapDegrees(person.yBodyRot - this.prevBodyYaw));
               if (step > this.maxTickDelta) {
                  this.maxTickDelta = step;
               }

               if (step > 0.5F) {
                  this.turnTicks++;
               }

               this.prevBodyYaw = person.yBodyRot;
               return ++this.sampleTicks >= 34;
            }
         });
         s.action(
            "verify_facing_and_step_away_" + c.npc,
            ANY,
            0.0F,
            (mc, log) -> {
               CloverPerson person = findById(mc, this.activeEntityId);
               if (person != null && mc.player != null) {
                  float to = (float)Math.toDegrees(Math.atan2(person.getX() - mc.player.getX(), mc.player.getZ() - person.getZ()));
                  float head = Mth.wrapDegrees(person.yHeadRot - to);
                  float body = Mth.wrapDegrees(person.yBodyRot - to);
                  boolean talking = QuestClientModel.dialogue() != null;
                  HageQa.result(
                     log,
                     c.npc + "_faces_the_player",
                     Math.abs(head) < 12.0F && Math.abs(body) < 30.0F,
                     "head " + fmt(head) + ", body " + fmt(body) + ", talking=" + talking
                  );
                  boolean smooth = this.maxTickDelta <= 15.0F && (this.approachOffYaw < 20.0F || this.turnTicks >= 5);
                  HageQa.result(
                     log,
                     c.npc + "_smooth_body_turn",
                     smooth,
                     "approachOff=" + fmt(this.approachOffYaw) + ", maxTickStep=" + fmt(this.maxTickDelta) + ", turnTicks=" + this.turnTicks
                  );
                  HageQa.onServer(mc, p -> {
                     QuestService.endDialogue(p, QuestDialogueEndPayload.Reason.CLOSED);
                     Entity serverEntity = p.level().getEntity(this.activeEntityId);
                     if (serverEntity != null) {
                        Vec3 away = pickAwaySpot(p, serverEntity.position(), this.authoredYaw);
                        p.teleportTo(p.level(), away.x, away.y, away.z, Set.of(), p.getYRot(), 0.0F, true);
                        p.setDeltaMovement(Vec3.ZERO);
                     }

                     return null;
                  });
               } else {
                  HageQa.result(log, c.npc + "_faces_the_player", false, "missing actor during talk");
               }
            }
         );
         s.waitFor(
            "wait_rest_return_" + c.npc,
            ANY,
            0.5F,
            6.0F,
            mc -> {
               CloverPerson person = findById(mc, this.activeEntityId);
               return person != null
                  && Math.abs(Mth.wrapDegrees(person.yBodyRot - this.authoredYaw)) < 15.0F
                  && Math.abs(Mth.wrapDegrees(person.yHeadRot - this.authoredYaw)) < 15.0F;
            }
         );
         s.action(
            "verify_rest_return_" + c.npc,
            ANY,
            0.0F,
            (mc, log) -> {
               CloverPerson person = findById(mc, this.activeEntityId);
               if (person == null) {
                  HageQa.result(log, c.npc + "_returns_to_authored_pose", false, "missing actor after step away");
               } else {
                  float offBody = Math.abs(Mth.wrapDegrees(person.yBodyRot - this.authoredYaw));
                  float offHead = Math.abs(Mth.wrapDegrees(person.yHeadRot - this.authoredYaw));
                  HageQa.result(
                     log,
                     c.npc + "_returns_to_authored_pose",
                     offBody < 20.0F && offHead < 20.0F,
                     "authored "
                        + fmt(this.authoredYaw)
                        + ", body "
                        + fmt(person.yBodyRot)
                        + " (off "
                        + fmt(offBody)
                        + "), head "
                        + fmt(person.yHeadRot)
                        + " (off "
                        + fmt(offHead)
                        + ")"
                  );
               }
            }
         );
      }

      s.action("cleanup", ANY, 0.2F, (mc, log) -> HageQa.onServer(mc, p -> {
         QuestService.endDialogue(p, QuestDialogueEndPayload.Reason.CLOSED);
         QuestQa.reset(p);
         return null;
      }));
      s.done(ANY, 0.3F);
   }

   private static CloverPerson findNpc(Minecraft mc, String npcId) {
      if (mc.level != null && mc.player != null) {
         CloverPerson best = null;

         for (Entity e : mc.level.entitiesForRendering()) {
            if (e instanceof CloverPerson c
               && c.isSilent()
               && c.isAlive()
               && npcId.equals(c.npcId())
               && c.distanceToSqr(mc.player) < 1024.0
               && (best == null || c.distanceToSqr(mc.player) < best.distanceToSqr(mc.player))) {
               best = c;
            }
         }

         return best;
      } else {
         return null;
      }
   }

   private static CloverPerson findById(Minecraft mc, int id) {
      if (mc.level != null && id >= 0) {
         return mc.level.getEntity(id) instanceof CloverPerson c && c.isAlive() ? c : null;
      } else {
         return null;
      }
   }

   private static Vec3 pickOffAngleSpot(ServerPlayer p, Vec3 npcPos, float authoredYaw) {
      int[] offsets = new int[]{180, 150, -150, 120, -120, 95, -95, 75, -75};
      double[] radii = new double[]{2.4, 1.9, 3.0};

      for (int off : offsets) {
         for (double r : radii) {
            Vec3 dir = Vec3.directionFromRotation(0.0F, authoredYaw + off);
            Vec3 candidate = npcPos.add(dir.scale(r));
            Vec3 ground = SiteGround.near(p.level(), candidate, 1);
            if (ground != null && !(Math.abs(ground.y - npcPos.y) > 1.5)) {
               double distSq = ground.subtract(npcPos).horizontalDistanceSqr();
               if (!(distSq < 1.6900000000000002) && !(distSq > 17.64)) {
                  float npcToStand = (float)Math.toDegrees(Math.atan2(npcPos.x - ground.x, ground.z - npcPos.z));
                  if (Math.abs(Mth.wrapDegrees(npcToStand - authoredYaw)) >= 70.0F) {
                     return ground;
                  }
               }
            }
         }
      }

      Vec3 dir = Vec3.directionFromRotation(0.0F, authoredYaw + 180.0F);
      Vec3 fallback = SiteGround.near(p.level(), npcPos.add(dir.scale(2.2)), 2);
      return fallback != null ? fallback : npcPos.add(dir.scale(2.0));
   }

   private static Vec3 pickAwaySpot(ServerPlayer p, Vec3 npcPos, float authoredYaw) {
      for (int off : new int[]{0, 90, -90, 180, 45, -45, 135, -135}) {
         Vec3 candidate = npcPos.add(Vec3.directionFromRotation(0.0F, authoredYaw + off).scale(10.0));
         Vec3 ground = SiteGround.near(p.level(), candidate, 2);
         if (ground != null && ground.subtract(npcPos).horizontalDistanceSqr() >= 64.0) {
            return ground;
         }
      }

      return npcPos.add(Vec3.directionFromRotation(0.0F, authoredYaw).scale(9.0));
   }

   private static String fmt(float v) {
      return String.format(Locale.ROOT, "%.1f", v);
   }

   private record NpcCase(String npc, String quest, String stepId, String place) {
   }
}
