package com.blockclover.client.qa.scenario;

import com.blockclover.client.camera.CloverFacing;
import com.blockclover.client.character.CharacterRenderer;
import com.blockclover.client.combat.ClientComboOne;
import com.blockclover.client.combat.ClientSwordLocomotion;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.combat.ComboOneChain;
import com.blockclover.combat.ComboOneMotion;
import java.util.Arrays;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

final class SwordRenderProbe implements CharacterRenderer.SwordDrawObserver {
   @Nullable
   private SwordRenderProbe.Draw last;
   private boolean watching;
   private int frames;
   private int ordinary;
   private int changes;
   private double maxFaceExcess;
   private double maxChestExcess;
   private double maxPalmExcess;
   private double maxTipExcess;
   private double maxChestAzimuth;
   private double worstDt;
   private String worst = "";
   private String worstFace = "";
   @Nullable
   private Vector3f previousNativeFront;
   @Nullable
   private CloverFacing.Aim previousAim;
   @Nullable
   private float[] testAims;
   private int handoffMask;
   private int referenceFrames;
   private double maxNativeAxisError;
   private double maxNativePointError;
   private double maxOpeningPalmExcess;
   final SwordRenderProbe.Draw[] contacts = new SwordRenderProbe.Draw[5];

   private static Vector3f bladeTip() {
      return new Vector3f(-0.0363F, 0.0F, -32.1175F);
   }

   void register() {
      CharacterRenderer.observeSwordDraws(this);
   }

   void close() {
      CharacterRenderer.observeSwordDraws(null);
   }

   @Nullable
   SwordRenderProbe.Draw last() {
      return this.last;
   }

   void expectClickHeadings(float[] aims) {
      this.testAims = aims;
   }

   void begin() {
      this.watching = true;
      this.frames = this.ordinary = this.changes = 0;
      this.maxFaceExcess = this.maxChestExcess = this.maxPalmExcess = this.maxTipExcess = this.maxChestAzimuth = this.worstDt = 0.0;
      this.worst = "";
      this.worstFace = "";
      this.previousNativeFront = null;
      this.previousAim = null;
      this.handoffMask = this.referenceFrames = 0;
      this.maxNativeAxisError = this.maxNativePointError = 0.0;
      this.maxOpeningPalmExcess = 0.0;
      Arrays.fill(this.contacts, null);
   }

   @Override
   public void accept(double time, float body, @Nullable String clip, @Nullable ComboOneMotion.Pose pose, float partial) {
      if (pose == null) {
         if (this.watching) {
            this.ordinary++;
         }
      } else {
         Minecraft mc = Minecraft.getInstance();
         ComboOneChain.Phase phase = clip == null ? ClientComboOne.phase(mc.player.getId(), partial) : null;
         int strike = phase == null ? -1 : phase.strike();
         double local = phase == null ? -1.0 : phase.localSeconds();
         String kind = clip != null ? clip.replace("ue_great_sword_s2_", "") : "strike_" + strike;
         float face = SwordLocomotionTrace.face(pose, body);
         Vector3f axis = new Vector3f(0.0F, 0.0F, -1.0F);
         pose.transform("bipedBody", new Vector3f(0.0F, 19.0F, 0.0F), axis);
         float chest = Mth.wrapDegrees(body + (float)Math.toDegrees(Math.atan2(axis.x, -axis.z)));
         Vector3f palm = new Vector3f(6.0F, 13.3F, 0.0F);
         pose.transform("bipedRightForearm", palm, new Vector3f());
         Vector3f tip = bladeTip();
         pose.sword(tip, new Vector3f());
         float rotation = (float)Math.toRadians(-body);
         Vector3f front = new Vector3f(0.0F, 0.0F, -1.0F);
         pose.transform("bipedHead", new Vector3f(0.0F, 24.0F, 0.0F), front);
         Vector3f right = new Vector3f(1.0F, 0.0F, 0.0F);
         pose.transform("bipedBody", new Vector3f(0.0F, 19.0F, 0.0F), right);
         SwordRenderProbe.Draw next = new SwordRenderProbe.Draw(
            time,
            body,
            face,
            chest,
            kind,
            strike,
            local,
            palm.rotateY(rotation),
            tip.rotateY(rotation),
            front.rotateY(rotation),
            axis.rotateY(rotation),
            right.rotateY(rotation)
         );
         SwordRenderProbe.Draw previous = this.last;
         this.last = next;
         if (this.watching) {
            this.frames++;
            if (strike >= 0) {
               double contact = (ComboOneChain.contactFrame(strike) - ComboOneChain.startFrame(strike)) / 60.0;
               if (local >= contact && (this.contacts[strike] == null || local < this.contacts[strike].local)) {
                  this.contacts[strike] = next;
               }

               if (this.testAims != null && (strike > 0 || local >= contact)) {
                  float u = (float)Math.clamp(local / contact, 0.0, 1.0);
                  float from = this.testAims[Math.max(0, strike - 1)];
                  float to = this.testAims[strike];
                  float expectedYaw = from + Mth.wrapDegrees(to - from) * (u * u * (3.0F - 2.0F * u));
                  ComboOneMotion.Pose nativePose = ComboOneMotion.sampleInPlace(phase);

                  for (String bone : new String[]{"bipedHead", "bipedBody"}) {
                     int height = bone.equals("bipedHead") ? 24 : 19;

                     for (int axisIndex = 0; axisIndex < 2; axisIndex++) {
                        Vector3f a = new Vector3f(axisIndex, 0.0F, axisIndex - 1);
                        Vector3f b = new Vector3f(a);
                        pose.transform(bone, new Vector3f(0.0F, height, 0.0F), a);
                        nativePose.transform(bone, new Vector3f(0.0F, height, 0.0F), b);
                        a.rotateY(rotation);
                        b.rotateY((float)Math.toRadians(-expectedYaw));
                        double error = Math.toDegrees(Math.atan2(a.cross(b, new Vector3f()).length(), a.dot(b)));
                        this.maxNativeAxisError = Math.max(this.maxNativeAxisError, error);
                     }
                  }

                  Vector3f grip = new Vector3f(6.0F, 13.3F, 0.0F);
                  nativePose.transform("bipedRightForearm", grip, new Vector3f());
                  Vector3f blade = bladeTip();
                  nativePose.sword(blade, new Vector3f());
                  float turn = (float)Math.toRadians(-expectedYaw);
                  this.maxNativePointError = Math.max(
                     this.maxNativePointError, (double)Math.max(grip.rotateY(turn).distance(palm), blade.rotateY(turn).distance(tip))
                  );
                  this.referenceFrames++;
               }
            }

            if (previous != null) {
               double dt = time - previous.time;
               if (!(dt <= 1.0E-5) && !(dt > 2.5)) {
                  if (!kind.equals(previous.clip)) {
                     this.changes++;
                     if (this.testAims != null && strike >= 0 && previous.strike >= 0) {
                        this.handoffMask |= 1 << strike;
                        return;
                     }
                  } else {
                     if (strike == 0 && this.testAims == null && previous.local < 0.3 && local > 0.16666666666666666) {
                        Vector3f oldGrip = nativePalm(previous.local, previous.body);
                        Vector3f nextGrip = nativePalm(local, body);
                        this.maxOpeningPalmExcess = Math.max(
                           this.maxOpeningPalmExcess, next.palm.distance(previous.palm) - oldGrip.distance(nextGrip) - 12.0 * dt
                        );
                        return;
                     }

                     if (strike >= 0 && (strike != 0 || this.testAims != null || !(local <= 0.16666666666666666))) {
                        return;
                     }
                  }

                  this.maxPalmExcess = Math.max(this.maxPalmExcess, next.palm.distance(previous.palm) - 12.0 * dt);
                  this.maxTipExcess = Math.max(this.maxTipExcess, next.tip.distance(previous.tip) - 32.0 * dt);
                  double faceExcess = angle(previous.front, next.front) - 42.0 * dt;
                  double chestExcess = Math.max(angle(previous.chestFront, next.chestFront), angle(previous.chestRight, next.chestRight)) - 42.0 * dt;
                  ClientSwordLocomotion.Frame raw = clip == null ? null : ClientSwordLocomotion.sample(mc.player, partial);
                  Vector3f nativeFront = new Vector3f(0.0F, 0.0F, -1.0F);
                  if (raw != null) {
                     raw.pose().transform("bipedHead", new Vector3f(0.0F, 24.0F, 0.0F), nativeFront);
                     nativeFront.rotateY((float)Math.toRadians(-raw.bodyYaw()));
                  }

                  CloverFacing.Aim aim = CloverFacing.swordAim(mc.player, partial);
                  if (faceExcess > this.maxFaceExcess) {
                     this.worstFace = previous.clip
                        + " -> "
                        + kind
                        + " at "
                        + previous.time
                        + ".."
                        + time
                        + " displayed "
                        + previous.face
                        + " -> "
                        + next.face
                        + " over "
                        + dt
                        + " tick"
                        + (this.previousNativeFront != null && raw != null ? ", native axis travel " + angle(this.previousNativeFront, nativeFront) : "")
                        + ", aim "
                        + this.previousAim
                        + " -> "
                        + aim;
                  }

                  this.previousAim = aim;
                  this.previousNativeFront = nativeFront;
                  this.maxChestAzimuth = Math.max(this.maxChestAzimuth, Math.abs(Mth.wrapDegrees(chest - previous.chest)) - 42.0 * dt);
                  if (faceExcess > this.maxFaceExcess || chestExcess > this.maxChestExcess) {
                     this.worst = previous.clip
                        + " -> "
                        + kind
                        + " at "
                        + previous.time
                        + ".."
                        + time
                        + " body basis "
                        + previous.body
                        + "->"
                        + body
                        + " chest azimuth "
                        + previous.chest
                        + "->"
                        + chest
                        + " chest normal "
                        + previous.chestFront
                        + "->"
                        + next.chestFront
                        + " palm/tip moved "
                        + previous.palm.distance(next.palm)
                        + "/"
                        + previous.tip.distance(next.tip)
                        + " px";
                     this.worstDt = dt;
                  }

                  this.maxFaceExcess = Math.max(this.maxFaceExcess, faceExcess);
                  this.maxChestExcess = Math.max(this.maxChestExcess, chestExcess);
               }
            }
         }
      }
   }

   private static double angle(Vector3f a, Vector3f b) {
      return Math.toDegrees(Math.atan2(a.cross(b, new Vector3f()).length(), a.dot(b)));
   }

   private static Vector3f nativePalm(double seconds, float yaw) {
      Vector3f palm = new Vector3f(6.0F, 13.3F, 0.0F);
      ComboOneMotion.sampleInPlace(ComboOneChain.phaseAt(0, seconds)).transform("bipedRightForearm", palm, new Vector3f());
      return palm.rotateY((float)Math.toRadians(-yaw));
   }

   boolean finish(ClientAudit.Script s, String name) {
      this.watching = false;
      s.log(
         name
            + ": "
            + this.frames
            + " submitted frames, "
            + this.ordinary
            + " ordinary bodies, "
            + this.changes
            + " source changes, face/chest angular discontinuity above 42 deg/tick = "
            + this.maxFaceExcess
            + "/"
            + this.maxChestExcess
            + " deg at "
            + this.worst
            + " across "
            + this.worstDt
            + " tick; chest azimuth excess "
            + this.maxChestAzimuth
            + " deg; hand/blade-tip excess "
            + this.maxPalmExcess
            + "/"
            + this.maxTipExcess
            + " model px, later opening hand excess above native travel "
            + this.maxOpeningPalmExcess
            + " px"
      );
      if (this.maxFaceExcess >= 5.0) {
         s.log("Largest painted face discontinuity " + this.worstFace);
      }

      if (this.testAims != null) {
         s.log(
            "Native reference at "
               + this.referenceFrames
               + " actual render timestamps; four handoffs mask "
               + this.handoffMask
               + ", max world head/chest 3-D axis error "
               + this.maxNativeAxisError
               + " deg and hand/blade-tip error "
               + this.maxNativePointError
               + " px"
         );
      }

      return this.frames >= 6
         && this.ordinary == 0
         && this.maxFaceExcess < 5.0
         && this.maxChestExcess < 5.0
         && this.maxPalmExcess < 2.5
         && this.maxOpeningPalmExcess < 2.5
         && this.maxTipExcess < 6.0
         && (this.testAims == null || this.handoffMask == 30 && this.referenceFrames > 10 && this.maxNativeAxisError < 0.2 && this.maxNativePointError < 0.05);
   }

   record Draw(
      double time,
      float body,
      float face,
      float chest,
      String clip,
      int strike,
      double local,
      Vector3f palm,
      Vector3f tip,
      Vector3f front,
      Vector3f chestFront,
      Vector3f chestRight
   ) {
   }
}
