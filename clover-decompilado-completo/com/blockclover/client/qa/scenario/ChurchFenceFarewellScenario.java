package com.blockclover.client.qa.scenario;

import com.blockclover.client.npc.PersonFade;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestClientModel;
import com.blockclover.npc.CloverPerson;
import com.blockclover.quest.CloverQuests;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.QuestSave;
import com.blockclover.quest.QuestWaypointPayload;
import com.blockclover.stats.CloverStats;
import com.blockclover.stats.PlayerStats;
import com.blockclover.worldgen.HageWorld;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

public final class ChurchFenceFarewellScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.AnyScreen.class;
   private static final String OATH = "prelude/m5";
   private ResourceKey<Level> oldLevel;
   private Vec3 oldFeet;
   private float oldYaw;
   private float oldPitch;
   private GameType oldMode;
   private CameraType oldCamera;
   private PlayerStats oldStats;
   private String oldStory;
   private int asta;
   private final List<Float> samples = new ArrayList<>();
   private static final Vec3 SPOT = new Vec3(59.5, 73.0, 34.5);
   private long cueTick = -1L;
   private long bodyTick = -1L;
   private long seenTick = -1L;
   private long fullTick = -1L;
   private final List<String> trace = new ArrayList<>();
   private float heldYaw;
   private float heldPitch;

   @Override
   public String description() {
      return "Asta's church fence dialogue and visible departure into Yuno's objective";
   }

   @Override
   public long timeoutSeconds() {
      return 260L;
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.command("evening_at_the_fence", GAME, 0.0F, "execute in blockclover:hage run time set 12300");
      s.action("arrive_at_the_church_fence", GAME, 0.0F, (mc, log) -> {
         this.oldCamera = mc.options.getCameraType();
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         HageQa.onServer(mc, p -> {
            this.oldLevel = p.level().dimension();
            this.oldFeet = p.position();
            this.oldYaw = p.getYRot();
            this.oldPitch = p.getXRot();
            this.oldMode = p.gameMode.getGameModeForPlayer();
            this.oldStory = ((QuestSave)p.getData(CloverQuests.QUEST_SAVE)).json().toString();
            this.oldStats = CloverStats.stats(p);
            p.setGameMode(GameType.SURVIVAL);
            p.teleportTo(HageQa.hage(p), 63.1, 73.0, 35.5, Set.of(), 90.0F, 0.0F, true);
            if (!QuestQa.reset(p)) {
               QuestQa.load(p, "{}");
               QuestQa.reset(p);
            }

            QuestQa.start(p, "prelude/m5");
            QuestQa.step(p, "prelude/m5");
            return null;
         });
      });
      s.waitFor("church_ground_loaded", GAME, 0.0F, 35.0F, HageQa.settled(63.1, 35.5, 1));
      s.action("track_the_boys_oath", GAME, 0.1F, (mc, log) -> QuestClientModel.track("prelude/m5"));
      aim(s, "asta", "first");
      s.action("record_the_fence_actor", GAME, 0.15F, (mc, log) -> {
         EntityHitResult hit = (EntityHitResult)mc.hitResult;
         this.asta = hit.getEntity().getId();
         log.log("Church fence Asta " + this.asta + " at " + hit.getEntity().position() + ", Survival player " + mc.player.position());
      });
      s.check("no_yuno_before_his_cue", GAME, 0.0F, mc -> yuno(mc) == null);
      s.capture("fence_asta_before", GAME, 0.15F);
      use(s, "asta", "first_approach");
      s.action("close_before_last_line", GAME, 0.35F, (mc, log) -> QuestClientModel.closeDialogue());
      s.waitFor(
         "closing_early_keeps_same_visible_asta",
         GAME,
         1.0F,
         6.0F,
         mc -> QuestClientModel.dialogue() == null
            && mc.level.getEntity(this.asta) instanceof CloverPerson person
            && !person.faded()
            && PersonFade.of(person) == 1.0F
            && "s2".equals(QuestClientModel.view().tracker().step())
      );
      aim(s, "asta", "return");
      use(s, "asta", "reopen");
      s.action("answer_asta_me_too", GAME, 0.35F, (mc, log) -> QuestClientModel.reply(QuestClientModel.dialogue().replies().getFirst().index()));
      s.waitFor(
         "asta_finishes_his_oath", GAME, 0.0F, 8.0F, mc -> QuestClientModel.dialogue() != null && QuestClientModel.dialogue().text().endsWith("m5_asta.r1_2")
      );
      s.action("hold_camera_between_asta_and_yunos_spot", GAME, 0.0F, (mc, log) -> {
         look(mc, new Vec3(60.5, 74.2, 34.5));
         this.heldYaw = mc.player.getYRot();
         this.heldPitch = mc.player.getXRot();
      });
      s.capture("fence_asta_last_line", GAME, 0.25F);
      s.action("continue_from_last_line", GAME, 0.1F, (mc, log) -> QuestClientModel.reply(QuestClientModel.dialogue().replies().getFirst().index()));
      s.waitFor("same_actor_reaches_mid_fade", GAME, 0.0F, 7.0F, mc -> {
         this.watch(mc, s);
         if (mc.level.getEntity(this.asta) instanceof CloverPerson person && person.faded()) {
            float alpha = PersonFade.of(person);
            this.samples.add(alpha);
            return alpha < 0.68F && !person.isPickable();
         } else {
            return false;
         }
      });
      s.capture("fence_asta_mid_fade", GAME, 0.0F);
      s.waitFor("departing_asta_finishes_fade", GAME, 0.0F, 6.0F, mc -> {
         this.watch(mc, s);
         if (mc.level.getEntity(this.asta) instanceof CloverPerson person) {
            this.samples.add(PersonFade.of(person));
            return false;
         } else {
            return true;
         }
      });
      s.action(
         "check_visible_opacity_and_player_camera",
         GAME,
         0.0F,
         (mc, log) -> {
            boolean descending = true;

            for (int ix = 1; ix < this.samples.size(); ix++) {
               descending &= this.samples.get(ix) <= this.samples.get(ix - 1);
            }

            HageQa.result(
               log,
               "opaque_through_partly_visible_to_clear_before_removal",
               this.samples.size() >= 6 && this.samples.getFirst() > 0.75F && this.samples.getLast() < 0.15F && descending,
               this.samples.toString()
            );
            HageQa.result(log, "ordinary_shoulder_view_held", mc.options.getCameraType() == CameraType.THIRD_PERSON_BACK, mc.options.getCameraType().toString());
         }
      );
      s.capture("fence_asta_gone", GAME, 0.0F);

      for (int i = 1; i <= 12; i++) {
         String frame = String.format(Locale.ROOT, "yuno_cue_%02d", i);
         s.action(frame + "_sample", GAME, 0.2F, (mc, log) -> {
            this.watch(mc, log);
            log.log("frame " + frame + " at cue+" + (mc.level.getGameTime() - this.cueTick) + " ticks: " + yunoState(mc));
         });
         s.capture(frame, GAME, 0.0F);
      }

      s.waitFor("yuno_fades_in_with_the_camera_held", GAME, 0.0F, 20.0F, mc -> {
         this.watch(mc, s);
         return this.fullTick >= 0L;
      });
      s.action(
         "check_yuno_on_cue",
         GAME,
         0.0F,
         (mc, log) -> {
            log.log(
               "Yuno watch: cue "
                  + this.cueTick
                  + ", body "
                  + this.bodyTick
                  + ", first opacity "
                  + this.seenTick
                  + ", full "
                  + this.fullTick
                  + " "
                  + this.trace
            );
            HageQa.result(
               log,
               "yuno_fully_shown_within_2s_of_the_step",
               this.cueTick >= 0L && this.fullTick >= 0L && this.fullTick - this.cueTick <= 40L,
               "cue " + this.cueTick + " full " + this.fullTick
            );
            HageQa.result(
               log, "yuno_fades_in_not_pops", this.seenTick >= 0L && this.fullTick > this.seenTick, "first " + this.seenTick + " full " + this.fullTick
            );
            HageQa.result(
               log,
               "camera_held_still",
               Math.abs(Mth.wrapDegrees(mc.player.getYRot() - this.heldYaw)) < 0.01F && Math.abs(mc.player.getXRot() - this.heldPitch) < 0.01F,
               mc.player.getYRot() + "/" + mc.player.getXRot()
            );
         }
      );
      s.waitFor("yuno_is_the_next_waypoint", GAME, 0.0F, 20.0F, mc -> {
         QuestWaypointPayload wp = QuestClientModel.waypoint();
         return QuestClientModel.dialogue() == null && wp.shown() && "yuno".equals(wp.npc()) && "s3".equals(QuestClientModel.view().tracker().step());
      });
      s.waitFor("walk_along_the_fence_to_yunos_waypoint", GAME, 0.0F, 10.0F, mc -> {
         QuestWaypointPayload wp = QuestClientModel.waypoint();
         Vec3 offset = new Vec3(wp.x() + 2.2, wp.y(), wp.z()).subtract(mc.player.position());
         boolean there = offset.horizontalDistance() < 0.45;
         mc.options.keyUp.setDown(!there);
         if (!there) {
            mc.player.setYRot((float)Math.toDegrees(Math.atan2(-offset.x, offset.z)));
         }

         return there;
      });
      s.action("face_yunos_conversation_spot", GAME, 0.0F, (mc, log) -> {
         PreludeBot.release(mc);
         log.log("Yuno waypoint " + QuestClientModel.waypoint() + " from " + mc.player.position());
      });
      s.waitFor("yuno_visible_at_fence", GAME, 0.0F, 18.0F, mc -> nearbyYuno(mc) != null);
      s.action("record_yunos_position", GAME, 0.0F, (mc, log) -> {
         CloverPerson yuno = nearbyYuno(mc);
         log.log("Yuno at " + (yuno == null ? "absent" : yuno.position()) + " from " + mc.player.position());
      });
      aim(s, "yuno", "next");
      use(s, "yuno", "next_talk");
      s.capture("yuno_talk_opened_by_interact", GAME, 0.3F);
      s.action("leave_for_the_far_field", GAME, 0.0F, (mc, log) -> {
         QuestClientModel.closeDialogue();
         HageQa.teleport(mc, -9.4, 73.0, 167.2, 0.0F, 0.0F, GameType.SURVIVAL);
      });
      s.waitFor("yuno_body_out_of_range", GAME, 1.0F, 20.0F, mc -> yuno(mc) == null && mc.player.position().distanceTo(SPOT) > 120.0);
      s.action("return_to_the_fence", GAME, 0.5F, (mc, log) -> {
         QuestWaypointPayload wp = QuestClientModel.waypoint();
         HageQa.teleport(mc, wp.x() + 2.2, wp.y(), wp.z(), 90.0F, 0.0F, GameType.SURVIVAL);
         this.cueTick = this.bodyTick = this.seenTick = this.fullTick = -1L;
         this.trace.clear();
      });
      s.waitFor("back_at_the_fence", GAME, 0.0F, 30.0F, mc -> mc.player.position().distanceTo(SPOT) < 4.0);
      s.action("rejoin_hold_camera_on_yunos_spot", GAME, 0.0F, (mc, log) -> {
         look(mc, SPOT.add(0.0, 1.2, 0.0));
         this.heldYaw = mc.player.getYRot();
         this.heldPitch = mc.player.getXRot();
         this.cueTick = mc.level.getGameTime();
      });

      for (int i = 1; i <= 5; i++) {
         String frame = "yuno_rejoin_" + i;
         s.action(frame + "_sample", GAME, 0.3F, (mc, log) -> {
            this.watch(mc, log);
            log.log("frame " + frame + " at back+" + (mc.level.getGameTime() - this.cueTick) + " ticks: " + yunoState(mc));
         });
         s.capture(frame, GAME, 0.0F);
      }

      s.waitFor("rejoined_yuno_shown", GAME, 0.0F, 20.0F, mc -> {
         this.watch(mc, s);
         return this.fullTick >= 0L;
      });
      s.action(
         "check_yuno_after_rejoin",
         GAME,
         0.0F,
         (mc, log) -> {
            log.log("Rejoin watch: back " + this.cueTick + ", body " + this.bodyTick + ", full " + this.fullTick + " " + this.trace);
            HageQa.result(
               log,
               "rejoined_yuno_shown_within_3s",
               this.fullTick >= 0L && this.fullTick - this.cueTick <= 60L,
               "back " + this.cueTick + " full " + this.fullTick
            );
            HageQa.result(
               log, "rejoin_camera_held_still", Math.abs(Mth.wrapDegrees(mc.player.getYRot() - this.heldYaw)) < 0.01F, String.valueOf(mc.player.getYRot())
            );
         }
      );
      aim(s, "yuno", "rejoin");
      use(s, "yuno", "rejoin_talk");
      s.action(
         "restore_player",
         GAME,
         0.35F,
         (mc, log) -> {
            QuestClientModel.closeDialogue();
            mc.options.setCameraType(this.oldCamera);
            HageQa.onServer(
               mc,
               p -> {
                  p.teleportTo(
                     Objects.requireNonNull(p.level().getServer().getLevel(this.oldLevel)),
                     this.oldFeet.x,
                     this.oldFeet.y,
                     this.oldFeet.z,
                     Set.of(),
                     this.oldYaw,
                     this.oldPitch,
                     true
                  );
                  QuestQa.load(p, this.oldStory);
                  CloverStats.set(p, this.oldStats);
                  p.setGameMode(this.oldMode);
                  return null;
               }
            );
         }
      );
      s.done(GAME, 0.3F);
   }

   private static CloverPerson yuno(Minecraft mc) {
      for (Entity actor : mc.level.entitiesForRendering()) {
         if (actor instanceof CloverPerson person && "yuno".equals(person.npcId()) && person.position().distanceTo(SPOT) < 6.0) {
            return person;
         }
      }

      return null;
   }

   private static String yunoState(Minecraft mc) {
      CloverPerson y = yuno(mc);
      return y == null
         ? "no body"
         : String.format(Locale.ROOT, "body %d age %d faded %s opacity %.2f at %s", y.getId(), y.tickCount, y.faded(), PersonFade.of(y), y.position());
   }

   private void watch(Minecraft mc, ClientAudit.Script log) {
      long t = mc.level.getGameTime();
      if (this.cueTick < 0L && "s3".equals(QuestClientModel.view().tracker().step())) {
         this.cueTick = t;
         log.log("step s3 at tick " + t);
      }

      CloverPerson y = yuno(mc);
      float alpha = y == null ? -1.0F : PersonFade.of(y);
      if (y != null && this.bodyTick < 0L) {
         this.bodyTick = t;
      }

      if (alpha > 0.0F && this.seenTick < 0L) {
         this.seenTick = t;
      }

      if (alpha >= 0.99F && this.fullTick < 0L) {
         this.fullTick = t;
      }

      if (y != null && this.trace.size() < 40) {
         this.trace.add(String.format(Locale.ROOT, "%d:%.2f", t, alpha));
      }
   }

   private static void look(Minecraft mc, Vec3 at) {
      Vec3 d = at.subtract(mc.player.getEyePosition());
      mc.player.setYRot((float)Math.toDegrees(Math.atan2(-d.x, d.z)));
      mc.player.setXRot((float)(-Math.toDegrees(Math.atan2(d.y, d.horizontalDistance()))));
   }

   private static CloverPerson nearbyYuno(Minecraft mc) {
      for (Entity actor : mc.level.entitiesForRendering()) {
         if (actor instanceof CloverPerson person && "yuno".equals(person.npcId()) && !person.faded()) {
            return person;
         }
      }

      return null;
   }

   private static void aim(ClientAudit.Script s, String npc, String label) {
      int[] aiming = new int[]{0};
      s.waitFor(
         label + "_aim_at_" + npc,
         GAME,
         0.0F,
         20.0F,
         mc -> {
            if (mc.level != null && mc.level.dimension() == HageWorld.LEVEL) {
               for (Entity e : mc.level.entitiesForRendering()) {
                  if (e instanceof CloverPerson person
                     && npc.equals(person.npcId())
                     && !person.faded()
                     && !person.isInvisible()
                     && person.distanceToSqr(mc.player) < 20.0) {
                     ShoulderAimScenario.aimAt(mc, person.getEyePosition().add(0.0, -0.3, 0.0), aiming);
                     return mc.hitResult instanceof EntityHitResult hit && hit.getEntity() == person;
                  }
               }

               return false;
            } else {
               return false;
            }
         }
      );
   }

   private static void use(ClientAudit.Script s, String npc, String label) {
      s.action(label + "_right_click", GAME, 0.0F, (mc, log) -> KeyMapping.click(mc.options.keyUse.getKey()));
      s.waitFor(
         label + "_opens_dialogue",
         GAME,
         0.0F,
         6.0F,
         mc -> QuestClientModel.dialogue() != null && QuestClientModel.dialogue().text().endsWith("m5_" + npc + ".n1")
      );
   }
}
