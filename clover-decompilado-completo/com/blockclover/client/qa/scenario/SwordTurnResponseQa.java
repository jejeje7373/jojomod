package com.blockclover.client.qa.scenario;

import com.blockclover.client.combat.ClientComboOne;
import com.blockclover.client.combat.ClientSwordLocomotion;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.combat.ComboOneMotion;
import com.blockclover.magic.CloverUnrealSword;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.phys.Vec3;

final class SwordTurnResponseQa {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final String PREFIX = "ue_great_sword_s2_";
   private final SwordRenderProbe probe;
   private long time;
   private long breathTick;
   private double breathing;
   private float target;
   private float previousFace;
   private float offset;
   private float startingLook;
   private int changes;
   private boolean movedTheRightWay;
   private double leftAt;
   private double returnedAt;
   private static final int[] SHAKES = new int[]{132, -155, 97, -114, 164, -135};
   private static final int[] SPRINT_TURNS = new int[]{165, -103, 108, -105, 110, -104};
   private CameraType sprintCamera;
   private String previousSprintTake;
   private final StringBuilder sprintSamples = new StringBuilder();
   private float previousAim;
   private float initialGap;
   private float lastHalfTurnFace;
   private float halfTurnPath;
   private boolean halfTurnResponded;
   private double previousSprintSeconds;
   private double maxSprintClockError;
   private long previousSprintTick;
   private int sprintClockIntervals;

   SwordTurnResponseQa(SwordRenderProbe probe) {
      this.probe = probe;
   }

   private static ClientSwordLocomotion.Frame frame(Minecraft mc) {
      return ClientSwordLocomotion.sample(mc.player, 0.0F);
   }

   private boolean close(Minecraft mc, String idle) {
      SwordRenderProbe.Draw draw = this.probe.last();
      if (draw != null && draw.clip().equals(idle)) {
         ClientSwordLocomotion.Frame frame = frame(mc);
         if (frame != null && frame.clipId().equals("ue_great_sword_s2_" + idle)) {
            float authoredFace = SwordLocomotionTrace.face(ComboOneMotion.sampleLocomotion(frame.clipId(), frame.seconds()), 0.0F);
            return Math.abs(Mth.wrapDegrees(draw.face() - this.target - authoredFace)) < 5.0F;
         } else {
            return false;
         }
      } else {
         return false;
      }
   }

   private void beginBreath(Minecraft mc) {
      ClientSwordLocomotion.Frame f = frame(mc);
      this.breathing = f.seconds();
      this.breathTick = mc.level.getGameTime();
   }

   private boolean breath(ClientAudit.Script s, Minecraft mc, String idle) {
      ClientSwordLocomotion.Frame f = frame(mc);
      if (f != null && f.clipId().equals("ue_great_sword_s2_" + idle)) {
         double elapsed = (mc.level.getGameTime() - this.breathTick) / 20.0;
         double duration = ComboOneMotion.locomotionDuration(f.clipId());
         double err = Math.IEEEremainder(f.seconds() - this.breathing - elapsed, duration);
         s.log(idle + " breath before " + this.breathing + ", after " + f.seconds() + ", elapsed " + elapsed + " s, phase error " + err + " s");
         return elapsed > 0.25 && Math.abs(err) < 0.075;
      } else {
         return false;
      }
   }

   void sprintReversals(ClientAudit.Script s, String stance, String fast, int side) {
      s.action(stance + "_sustain_forward_and_sprint_for_six_pivots", GAME, 0.2F, (mc, script) -> {
         this.sprintCamera = mc.options.getCameraType();
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         this.previousSprintTake = "";
         this.sprintClockIntervals = 0;
         this.maxSprintClockError = 0.0;
         this.offset = SwordLocomotionTrace.face(ComboOneMotion.sampleLocomotion("ue_great_sword_s2_" + fast + "_loop", 0.0), 0.0F);
         this.probe.begin();
      });

      for (int i = 0; i < SPRINT_TURNS.length; i++) {
         int index = i;
         int delta = SPRINT_TURNS[i] * side;
         String turn = fast + (delta > 0 ? "_turn_r" : "_turn_l");
         s.action(
            stance + "_sprint_new_heading_" + (i + 1),
            GAME,
            0.0F,
            (mc, script) -> {
               ClientSwordLocomotion.Frame f = frame(mc);
               if (index > 0 && (f == null || !f.clipId().contains("_turn_") || f.seconds() >= ComboOneMotion.locomotionDuration(f.clipId()) - 0.05)) {
                  script.fail(stance + " sprint turn " + index + " finished before it was interrupted: " + f);
               }

               this.previousFace = this.probe.last().face();
               this.previousAim = mc.player.getYRot();
               this.target = this.previousFace - this.offset + delta;
               mc.player.setYRot(this.target);
               this.time = mc.level.getGameTime();
               this.sprintSamples.setLength(0);
               script.log(
                  stance
                     + " sprint camera "
                     + (index + 1)
                     + ": "
                     + this.previousAim
                     + " -> "
                     + this.target
                     + " (actual change "
                     + Mth.wrapDegrees(this.target - this.previousAim)
                     + " deg), visible face/body "
                     + this.previousFace
                     + "/"
                     + this.probe.last().body()
                     + ", source "
                     + this.probe.last().clip()
               );
               if (Math.abs(Mth.wrapDegrees(this.target - this.previousAim)) < 90.0F) {
                  script.fail(stance + " sprint input was under a quarter-turn");
               }
            }
         );
         s.waitFor(
            stance + "_rendered_sprint_pivot_" + (i + 1),
            GAME,
            0.0F,
            2.0F,
            mc -> {
               ClientSwordLocomotion.Frame f = frame(mc);
               SwordRenderProbe.Draw d = this.probe.last();
               long now = mc.level.getGameTime();
               if (f != null && now != this.previousSprintTick) {
                  if (this.previousSprintTake.equals(f.clipId()) && now == this.previousSprintTick + 1L && f.clipId().contains("_turn_")) {
                     this.maxSprintClockError = Math.max(this.maxSprintClockError, Math.abs(f.seconds() - this.previousSprintSeconds - 0.05));
                     this.sprintClockIntervals++;
                  }

                  this.previousSprintTick = now;
                  this.previousSprintTake = f.clipId();
                  this.previousSprintSeconds = f.seconds();
                  if (now - this.time <= 8L) {
                     this.sprintSamples
                        .append(' ')
                        .append(now - this.time)
                        .append(": ")
                        .append(d.clip())
                        .append(" face/body ")
                        .append(d.face())
                        .append('/')
                        .append(d.body());
                  }

                  if (now - this.time == 8L) {
                     s.log(stance + " sprint input " + (index + 1) + " at " + this.target + ", first ticks:" + this.sprintSamples);
                  }
               }

               float moved = Mth.wrapDegrees(d.face() - this.previousFace) * Math.signum((float)delta);
               if (f != null && turn.equals(d.clip()) && !(moved < 4.0F)) {
                  long lag = now - this.time;
                  s.log(
                     stance
                        + " held-sprint heading "
                        + (index + 1)
                        + ": "
                        + delta
                        + " degrees, rendered "
                        + d.clip()
                        + ", moved "
                        + moved
                        + " degrees toward input in "
                        + lag
                        + " ticks, source "
                        + f.seconds()
                        + " s;"
                        + this.sprintSamples
                  );
                  if (lag > 7L || !mc.options.keyUp.isDown() || !mc.options.keySprint.isDown() || !mc.player.isSprinting()) {
                     s.fail(stance + " pivot missed its seven-tick response or dropped forward/sprint");
                  }

                  return true;
               } else {
                  return false;
               }
            }
         );
      }

      if (stance.equals("combat")) {
         s.capture("combat_sprint_interrupted_pivot", GAME, 0.0F);
      }

      s.action(
         stance + "_near_half_turn_before_sprint_pivot_ends",
         GAME,
         0.0F,
         (mc, script) -> {
            SwordRenderProbe.Draw d = this.probe.last();
            ClientSwordLocomotion.Frame f = frame(mc);
            if (f == null || !f.clipId().contains("_turn_") || f.seconds() >= ComboOneMotion.locomotionDuration(f.clipId())) {
               script.fail(stance + " near-180 input must interrupt a running pivot");
            }

            this.lastHalfTurnFace = d.face();
            this.target = this.lastHalfTurnFace - this.offset + side * 179;
            this.initialGap = Math.abs(Mth.wrapDegrees(this.target + this.offset - this.lastHalfTurnFace));
            this.halfTurnPath = 0.0F;
            this.halfTurnResponded = false;
            this.time = mc.level.getGameTime();
            script.log(
               stance
                  + " near-180 sprint aim "
                  + mc.player.getYRot()
                  + " -> "
                  + this.target
                  + ", initial face/body "
                  + this.lastHalfTurnFace
                  + "/"
                  + d.body()
                  + ", clip "
                  + d.clip()
            );
            mc.player.setYRot(this.target);
         }
      );
      s.waitFor(
         stance + "_unfinished_running_pivot_takes_short_way_to_half_turn",
         GAME,
         0.0F,
         2.0F,
         mc -> {
            SwordRenderProbe.Draw d = this.probe.last();
            this.halfTurnPath = this.halfTurnPath + Math.abs(Mth.wrapDegrees(d.face() - this.lastHalfTurnFace));
            this.lastHalfTurnFace = d.face();
            float gap = Math.abs(Mth.wrapDegrees(this.target + this.offset - d.face()));
            long lag = mc.level.getGameTime() - this.time;
            if (gap < this.initialGap - 12.0F && lag <= 7L) {
               this.halfTurnResponded = true;
            }

            if (gap > 12.0F) {
               return false;
            } else {
               s.log(
                  stance
                     + " near-180 visible path "
                     + this.halfTurnPath
                     + " degrees to within "
                     + gap
                     + " degrees in "
                     + lag
                     + " ticks; timely response "
                     + this.halfTurnResponded
               );
               return this.halfTurnResponded && this.halfTurnPath <= this.initialGap + 28.0F && lag <= 14L;
            }
         }
      );
      s.waitFor(
         stance + "_fast_loop_faces_last_held_heading",
         GAME,
         0.0F,
         3.0F,
         mc -> this.close(mc, fast + "_loop") && mc.options.keyUp.isDown() && mc.options.keySprint.isDown() && mc.player.isSprinting()
      );
      s.check(
         stance + "_six_sprint_pivots_stay_continuous_at_source_speed",
         GAME,
         0.15F,
         mc -> {
            boolean smooth = this.probe.finish(s, stance + " six overlapping running turns");
            double lag = mc.level.getGameTime() - this.time;
            s.log(
               stance
                  + " final forward sprint restored in "
                  + lag
                  + " ticks, timed "
                  + this.sprintClockIntervals
                  + " adjacent native pivot frames, maximum clock delta error "
                  + this.maxSprintClockError
                  + " s"
            );
            boolean freeCamera = Math.abs(Mth.wrapDegrees(mc.gameRenderer.mainCamera().yRot() - this.target)) < 3.0F;
            mc.options.setCameraType(this.sprintCamera);
            return smooth && this.sprintClockIntervals >= 3 && this.maxSprintClockError < 0.002 && lag <= 24.0 && freeCamera;
         }
      );
   }

   void add(ClientAudit.Script s, boolean combat) {
      String stance = combat ? "combat" : "carry";
      String idle = combat ? "idle_combat" : "idle";
      s.action(stance + "_align_for_yaw_wrap_input", GAME, 0.3F, (mc, script) -> {
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         this.startingLook = mc.player.getYRot();
         this.target = 174.0F;
         mc.player.setYRot(this.target);
         ClientSwordLocomotion.Frame f = frame(mc);
         this.offset = SwordLocomotionTrace.face(ComboOneMotion.sampleLocomotion("ue_great_sword_s2_" + idle, f.seconds()), 0.0F);
      });
      s.waitFor(stance + "_ready_at_positive_yaw_boundary", GAME, 0.3F, 5.0F, mc -> this.close(mc, idle));
      s.action(stance + "_cross_yaw_wrap_while_breathing", GAME, 0.27F, (mc, script) -> {
         this.beginBreath(mc);
         this.probe.begin();
         this.target = -177.0F;
         this.previousFace = this.probe.last().face();
         mc.player.setYRot(this.target);
         this.time = mc.level.getGameTime();
      });
      s.waitFor(
         stance + "_takes_short_9_degree_path_across_wrap",
         GAME,
         0.0F,
         2.0F,
         mc -> Mth.wrapDegrees(this.probe.last().face() - this.previousFace) > 3.0F && this.close(mc, idle)
      );
      s.check(stance + "_small_camera_turn_reacts_promptly", GAME, 0.0F, mc -> {
         long lag = mc.level.getGameTime() - this.time;
         s.log(stance + " signed wrap response " + Mth.wrapDegrees(this.probe.last().face() - this.previousFace) + " deg in " + lag + " ticks");
         return lag <= 8L;
      });
      s.action(stance + "_begin_large_camera_turn", GAME, 0.0F, (mc, script) -> {
         this.previousFace = this.probe.last().face();
         mc.player.setYRot(this.target = mc.player.getYRot() + 153.0F);
      });
      s.waitFor(stance + "_large_turn_is_in_progress", GAME, 0.0F, 3.0F, mc -> {
         SwordRenderProbe.Draw d = this.probe.last();
         float moved = Mth.wrapDegrees(d.face() - this.previousFace);
         return d.clip().startsWith("turn") && moved > 8.0F && moved < 130.0F;
      });
      s.action(stance + "_reverse_before_native_turn_finishes", GAME, 0.0F, (mc, script) -> {
         this.previousFace = this.probe.last().face();
         this.target = this.previousFace - this.offset - 114.0F;
         mc.player.setYRot(this.target);
         this.time = mc.level.getGameTime();
         this.movedTheRightWay = false;
      });
      s.waitFor(stance + "_visible_face_reverses_while_old_take_would_still_be_playing", GAME, 0.0F, 3.0F, mc -> {
         this.movedTheRightWay = Mth.wrapDegrees(this.probe.last().face() - this.previousFace) < -3.0F;
         return this.movedTheRightWay;
      });
      s.check(stance + "_bounded_reversal_lag", GAME, 0.0F, mc -> {
         long lag = mc.level.getGameTime() - this.time;
         s.log(stance + " reversed world face in " + lag + " ticks; target " + this.target + ", current " + this.probe.last().face());
         return this.movedTheRightWay && lag <= 7L;
      });
      s.capture(stance + "_changing_direction_mid_turn", GAME, 0.0F);
      s.action(stance + "_oscillate_camera_during_turns", GAME, 0.0F, (mc, script) -> {
         this.changes = 0;
         this.time = mc.level.getGameTime() - 3L;
      });
      s.waitFor(stance + "_six_new_camera_headings_in_eighteen_ticks", GAME, 0.0F, 3.0F, mc -> {
         if (this.changes < SHAKES.length && mc.level.getGameTime() - this.time >= 3L) {
            this.target = this.probe.last().face() - this.offset + SHAKES[this.changes++];
            mc.player.setYRot(this.target);
            this.time = mc.level.getGameTime();
         }

         return this.changes == SHAKES.length;
      });
      s.waitFor(
         stance + "_face_catches_final_camera_target",
         GAME,
         0.0F,
         3.0F,
         mc -> Math.abs(Mth.wrapDegrees(this.probe.last().face() - this.target - this.offset)) < 11.0F
      );
      s.check(
         stance + "_final_tracking_and_camera_latency",
         GAME,
         0.0F,
         mc -> {
            long lag = mc.level.getGameTime() - this.time;
            s.log(
               stance
                  + " final yaw reached after "
                  + lag
                  + " ticks; camera "
                  + mc.gameRenderer.mainCamera().yRot()
                  + ", look "
                  + this.target
                  + ", face "
                  + this.probe.last().face()
            );
            return lag <= 19L && Math.abs(Mth.wrapDegrees(mc.gameRenderer.mainCamera().yRot() - this.target)) < 3.0F;
         }
      );
      s.waitFor(stance + "_settles_while_mouse_is_held_still", GAME, 0.32F, 4.0F, mc -> this.close(mc, idle));
      s.check(stance + "_turns_preserve_idle_breath_clock", GAME, 0.0F, mc -> this.breath(s, mc, idle));
      s.check(stance + "_stress_has_no_frame_snap", GAME, 0.0F, mc -> this.probe.finish(s, stance + " overlapping camera turns"));
      s.action(stance + "_briefly_leave_player_out_of_frame", GAME, 0.15F, (mc, script) -> {
         this.beginBreath(mc);
         this.leftAt = this.probe.last().time();
         Vec3 at = mc.player.position();
         ArmorStand camera = new ArmorStand(mc.level, 0.0, 0.0, 0.0);
         camera.snapTo(at.x, at.y + 2.0, at.z + 22.0, 0.0F, 0.0F);
         camera.setYHeadRot(0.0F);
         mc.setCameraEntity(camera);
         this.time = mc.level.getGameTime();
      });
      s.waitFor(stance + "_gap_of_eight_real_ticks", GAME, 0.0F, 3.0F, mc -> mc.level.getGameTime() - this.time >= 8L);
      s.action(stance + "_return_to_player_camera", GAME, 0.0F, (mc, script) -> {
         this.returnedAt = this.probe.last().time();
         mc.setCameraEntity(mc.player);
      });
      s.waitFor(stance + "_previous_idle_reappears", GAME, 0.0F, 3.0F, mc -> this.probe.last().time() > this.returnedAt && this.close(mc, idle));
      s.check(stance + "_render_gap_preserves_pose_phase", GAME, 0.0F, mc -> {
         s.log(stance + " out-of-frustum last drawn times " + this.leftAt + " / " + this.returnedAt);
         return this.returnedAt - this.leftAt < 2.0 && this.breath(s, mc, idle);
      });
      s.action(stance + "_ground_contact_flag_flickers_above_real_sole", GAME, 0.0F, (mc, script) -> {
         this.beginBreath(mc);
         this.probe.begin();
         mc.player.setOnGround(false);
         ClientSwordLocomotion.Frame still = frame(mc);
         if (still == null || !("ue_great_sword_s2_" + idle).equals(still.clipId())) {
            script.fail(stance + " briefly lost the grounded body above a solid sole");
         }
      });
      s.waitFor(stance + "_physical_floor_reconfirms_contact", GAME, 0.3F, 3.0F, mc -> mc.player.onGround() && this.close(mc, idle));
      s.check(stance + "_floor_flicker_preserves_native_idle", GAME, 0.1F, mc -> this.probe.finish(s, stance + " sole contact") && this.breath(s, mc, idle));
      s.action(stance + "_restore_prior_travel_heading", GAME, 0.0F, (mc, script) -> mc.player.setYRot(this.target = this.startingLook));
      s.waitFor(stance + "_ready_for_next_movement", GAME, 0.3F, 4.0F, mc -> this.close(mc, idle));
   }

   void movingAttackEntry(ClientAudit.Script s) {
      s.action("move_forward_in_combat_stance", GAME, 0.0F, (mc, script) -> mc.options.keyUp.setDown(true));
      s.waitFor("combat_walking_before_attack", GAME, 0.0F, 4.0F, mc -> this.probe.last().clip().equals("walk_combat_loop_f_0"));
      s.action("attack_directly_from_moving_combat_walk", GAME, 0.0F, (mc, script) -> {
         this.probe.begin();
         KeyMapping.click(mc.options.keyAttack.getKey());
      });
      s.waitFor("moving_entry_starts_the_first_attack", GAME, 0.0F, 3.0F, mc -> this.probe.last().strike() == 0 && CloverUnrealSword.combatStance(mc.player));
      s.action("release_walk_after_attack_started", GAME, 0.0F, (mc, script) -> mc.options.keyUp.setDown(false));
      s.check("rendered_moving_attack_entry_is_continuous", GAME, 0.32F, mc -> this.probe.finish(s, "walking combat -> first attack"));
      s.waitFor(
         "moving_entry_recovers_into_combat_idle",
         GAME,
         0.0F,
         6.0F,
         mc -> ClientComboOne.phase(mc.player.getId(), 0.0F) == null && this.probe.last().clip().equals("idle_combat")
      );
   }
}
