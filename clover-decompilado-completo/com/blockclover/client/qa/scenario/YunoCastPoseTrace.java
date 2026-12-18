package com.blockclover.client.qa.scenario;

import com.blockclover.client.combat.ClientTakes;
import com.blockclover.client.magic.ClientModes;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.magic.CloverUnrealMove;
import com.blockclover.magic.CloverYunoKit;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

final class YunoCastPoseTrace {
   private static final String TORNADO = "mv_yuno_tornado_eruption";
   private static final String HAWK = "mv_yuno_hawk_liftoff";
   private static final String SHOWER = "mv_yuno_wind_blades_shower_007";
   private static final String SPIRIT = "mv_yuno_spirit_dive_crown";
   private static final String[] DIRECTIONS = new String[]{"f_0", "f_r_45", "f_r_90", "b_r_45", "b_180", "b_l_45", "f_l_90", "f_l_45"};
   double tornadoLift;
   double hawkKnee;
   double rightLead;
   double leftLead;
   double gaitDifference;
   double standingDifference;
   boolean crown;
   boolean ring;
   boolean sustain;
   boolean showerEntry;
   boolean showerReturn;
   boolean dismissal;
   boolean tornadoLoad;
   int movingSamples;
   int plantedSamples;

   void resetShower() {
      this.rightLead = this.leftLead = this.gaitDifference = this.standingDifference = 0.0;
      this.movingSamples = this.plantedSamples = 0;
   }

   void sample(Minecraft mc) {
      LocalPlayer player = mc.player;
      long now = mc.level.getGameTime();
      ClientTakes.Play play = ClientTakes.of(player, now);
      if (play != null && (CloverYunoKit.isPage(play.moveId()) || "yuno_spirit_dive".equals(play.moveId()))) {
         CloverUnrealMove.Pose pose = play.posed(player, now);
         String take = pose.take().id();
         double t = play.tick();
         if ("mv_yuno_tornado_eruption".equals(take)) {
            if (t >= 17.0 && t <= 22.0 && hand(pose, false, 1) < -2.0) {
               this.tornadoLoad = true;
            }

            if (t >= 24.0 && t <= 30.0) {
               this.tornadoLift = Math.max(this.tornadoLift, hand(pose, false, 1));
            }
         } else if ("mv_yuno_hawk_liftoff".equals(take) && t >= 7.0 && t <= 12.0) {
            this.hawkKnee = Math.max(this.hawkKnee, pose.bone("bipedRightShin").p()[1] - pose.bone("bipedLeftShin").p()[1]);
         } else if ("mv_yuno_wind_blades_shower_007".equals(take)) {
            CloverUnrealMove.Crossfade blend = pose.torsoBlend();
            if (blend != null && "mv_yuno_spirit_dive_crown".equals(blend.a().held().data().id())) {
               if (t <= 9.0) {
                  this.showerEntry = true;
               }

               if (t >= 74.0) {
                  this.showerReturn = true;
               }
            }

            if (t >= 26.0 && t <= 65.0) {
               double lead = hand(pose, true, 2) - hand(pose, false, 2);
               this.rightLead = Math.max(this.rightLead, lead);
               this.leftLead = Math.max(this.leftLead, -lead);
               double dx = player.getX() - player.xo;
               double dz = player.getZ() - player.zo;
               double speed = Math.hypot(dx, dz);
               if (speed < 0.001) {
                  this.plantedSamples++;
               }

               if (player.onGround() && speed >= 0.09) {
                  CloverUnrealMove.Pose control = play.posed();
                  this.standingDifference = Math.max(this.standingDifference, legAngle(pose, control));
                  double a = Math.toRadians(play.yaw());
                  double c = Math.cos(a);
                  double s = Math.sin(a);
                  int dir = Math.floorMod((int)Math.round(Math.atan2(-c * dx - s * dz, -s * dx + c * dz) / (Math.PI / 4)), 8);
                  ClientModes.Mode mode = ClientModes.get(player.getId(), now);
                  double clock = mode == null ? t : mode.s(now);
                  String gait = "ue_melee_s2_" + (speed > 0.23 ? "run_" : "walk_") + DIRECTIONS[dir] + "_loop_ip";
                  control.walkingLegs(CloverUnrealMove.loopedPose(gait, Math.max(0.0, clock) / 20.0), 1.0);
                  this.gaitDifference = Math.max(this.gaitDifference, legAngle(pose, control));
                  this.movingSamples++;
               }
            }
         } else if ("mv_yuno_spirit_dive_crown".equals(take) && "yuno_spirit_dive".equals(play.moveId())) {
            ClientModes.Mode mode = ClientModes.get(player.getId(), now);
            if (mode == null) {
               return;
            }

            switch (mode.phase(now)) {
               case ACTIVATION:
                  double[] left = pose.anchor("left_hand").at();
                  double[] neck = pose.bone("bipedHead").p();
                  if (t >= 12.0 && t <= 19.0 && left[1] * 16.0 - neck[1] > 3.0 && left[0] * 16.0 - neck[0] < -6.0) {
                     this.crown = true;
                  }

                  if (t >= 24.0 && t <= 30.0 && hand(pose, true, 2) < -6.0) {
                     this.ring = true;
                  }
                  break;
               case HELD:
                  this.sustain = true;
                  break;
               case END:
                  this.dismissal = this.dismissal | t >= mode.def().mode().end();
            }
         }
      }
   }

   private static double hand(CloverUnrealMove.Pose pose, boolean left, int axis) {
      double[] palm = pose.anchor(left ? "left_hand" : "right_hand").at();
      double[] shoulder = pose.bone(left ? "bipedLeftArm" : "bipedRightArm").p();
      return 16.0 * palm[axis] - shoulder[axis];
   }

   private static double legAngle(CloverUnrealMove.Pose a, CloverUnrealMove.Pose b) {
      double largest = 0.0;

      for (String bone : CloverUnrealMove.BONES.subList(7, 11)) {
         double[] x = a.bone(bone).q();
         double[] y = b.bone(bone).q();
         double dot = 0.0;

         for (int i = 0; i < 4; i++) {
            dot += x[i] * y[i];
         }

         largest = Math.max(largest, Math.toDegrees(2.0 * Math.acos(Math.min(1.0, Math.abs(dot)))));
      }

      return largest;
   }

   void reportShower(ClientAudit.Script audit, boolean moving) {
      HageQa.result(
         audit,
         "007_alternates_hands",
         this.rightLead > 2.0 && this.leftLead > 2.0 && this.plantedSamples >= 2,
         "right/left lead in model pixels " + this.rightLead + "/" + this.leftLead + ", stationary samples " + this.plantedSamples
      );
      if (moving) {
         HageQa.result(
            audit,
            "007_footwork_while_strafing",
            this.movingSamples >= 3 && this.standingDifference > 3.0 && this.gaitDifference > 3.0,
            this.movingSamples
               + " moving samples; maximum degrees from standing and pure directional gait "
               + this.standingDifference
               + "/"
               + this.gaitDifference
         );
      }
   }
}
