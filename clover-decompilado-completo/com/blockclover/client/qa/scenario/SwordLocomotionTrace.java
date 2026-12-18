package com.blockclover.client.qa.scenario;

import com.blockclover.client.combat.ClientComboOne;
import com.blockclover.client.combat.ClientSwordLocomotion;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.combat.ComboOneChain;
import com.blockclover.combat.ComboOneMotion;
import com.blockclover.magic.CloverUnrealSword;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.client.event.ClientTickEvent.Post;
import org.joml.Vector3f;

final class SwordLocomotionTrace {
   private boolean active;
   private SwordLocomotionTrace.Pose previous;
   private long previousTick;
   private int samples;
   private int cuts;
   private double worstFace;
   private double worstChest;
   private double worstPoint;
   private String faceAt = "";
   private String chestAt = "";
   private String pointAt = "";
   private final List<String> edges = new ArrayList<>();
   private String lastClip = "";
   private SwordLocomotionTrace.Pose lastAttack;
   private SwordLocomotionTrace.Pose firstAfterAttack;
   private long lastAttackTick;
   private long recoveryTick;
   private boolean ordinaryAtRelease;

   void begin() {
      this.active = true;
      this.previous = null;
      this.samples = this.cuts = 0;
      this.worstFace = this.worstChest = this.worstPoint = 0.0;
      this.faceAt = this.chestAt = this.pointAt = "";
      this.edges.clear();
      this.lastClip = "";
      this.lastAttack = this.firstAfterAttack = null;
      this.ordinaryAtRelease = false;
   }

   void tick(Post event) {
      Minecraft mc = Minecraft.getInstance();
      if (this.active && mc.player != null && !mc.isPaused()) {
         long tick = mc.player.level().getGameTime();
         SwordLocomotionTrace.Pose now = sample(mc, 0.0F);
         if (this.lastAttack != null && this.firstAfterAttack == null) {
            if (now == null) {
               this.ordinaryAtRelease = true;
            } else if (!now.clip.startsWith("strike_")) {
               this.firstAfterAttack = now;
               this.recoveryTick = tick;
            }
         }

         String clip = now == null ? "ordinary renderer" : now.clip;
         if ((!clip.equals(this.lastClip) || tick != this.previousTick + 1L) && this.edges.size() < 28) {
            LocalPlayer p = mc.player;
            this.edges
               .add(
                  tick
                     + " "
                     + this.lastClip
                     + " -> "
                     + clip
                     + " (dt "
                     + (this.lastClip.isEmpty() ? 0L : tick - this.previousTick)
                     + ", ground "
                     + p.onGround()
                     + ", dy "
                     + p.getDeltaMovement().y
                     + ", feet "
                     + p.position()
                     + ", held "
                     + CloverUnrealSword.held(p)
                     + ", crouch/swim/flight "
                     + p.isShiftKeyDown()
                     + "/"
                     + p.isInWater()
                     + "/"
                     + p.getAbilities().flying
                     + ", head "
                     + (now == null ? "?" : now.face)
                     + ", look "
                     + p.getYRot()
                     + ")"
               );
         }

         this.lastClip = clip;
         if (this.previous != null && now != null && tick == this.previousTick + 1L) {
            this.samples++;
            if (!this.previous.clip.equals(now.clip)) {
               this.cuts++;
            }

            float face = Math.abs(Mth.wrapDegrees(this.previous.face - now.face));
            float chest = Math.abs(Mth.wrapDegrees(this.previous.chest - now.chest));
            double point = Math.max(this.previous.palm.distance(now.palm), this.previous.heel.distance(now.heel));
            String seam = this.previous.clip + " -> " + now.clip;
            if (face > this.worstFace) {
               this.worstFace = face;
               this.faceAt = seam;
            }

            if (chest > this.worstChest) {
               this.worstChest = chest;
               this.chestAt = seam;
            }

            if (point > this.worstPoint) {
               this.worstPoint = point;
               this.pointAt = seam;
            }
         }

         this.previousTick = tick;
         this.previous = sample(mc, 0.999F);
         if (this.previous != null && this.previous.clip.startsWith("strike_")) {
            this.lastAttack = this.previous;
            this.lastAttackTick = tick;
         }
      }
   }

   boolean finish(ClientAudit.Script s, String label) {
      this.active = false;
      s.log(
         label
            + ": "
            + this.samples
            + " consecutive tick boundaries, "
            + this.cuts
            + " clip changes; max instantaneous face "
            + this.worstFace
            + " degrees ("
            + this.faceAt
            + "), chest "
            + this.worstChest
            + " degrees ("
            + this.chestAt
            + "); palm or heel "
            + this.worstPoint
            + " px ("
            + this.pointAt
            + ")"
      );
      if (this.cuts < 1 || this.worstFace > 10.0 || this.worstChest > 10.0 || this.worstPoint > 3.5 || label.contains("attack")) {
         s.log(label + " states: " + this.edges);
      }

      boolean continuous = this.samples >= 5 && this.cuts >= 1 && this.worstFace <= 10.0 && this.worstChest <= 10.0 && this.worstPoint <= 3.5;
      if (!label.contains("attack")) {
         return continuous;
      } else if (this.lastAttack != null && this.firstAfterAttack != null) {
         double face = Math.abs(Mth.wrapDegrees(this.firstAfterAttack.face - this.lastAttack.face));
         double chest = Math.abs(Mth.wrapDegrees(this.firstAfterAttack.chest - this.lastAttack.chest));
         double point = Math.max(this.lastAttack.palm.distance(this.firstAfterAttack.palm), this.lastAttack.heel.distance(this.firstAfterAttack.heel));
         s.log(
            "Last M1 -> "
               + this.firstAfterAttack.clip
               + ": "
               + (this.recoveryTick - this.lastAttackTick)
               + " tick(s), face/chest "
               + face
               + "/"
               + chest
               + " degrees, palm/heel "
               + point
               + " px, ordinary-render interval "
               + this.ordinaryAtRelease
         );
         return continuous && !this.ordinaryAtRelease && this.recoveryTick - this.lastAttackTick <= 4L && face < 18.0 && chest < 18.0 && point < 4.0;
      } else {
         return false;
      }
   }

   static float face(ComboOneMotion.Pose pose, float worldYaw) {
      return direction(pose, worldYaw, "bipedHead", 24.0F);
   }

   private static float direction(ComboOneMotion.Pose pose, float yaw, String joint, float height) {
      Vector3f forward = new Vector3f(0.0F, 0.0F, -1.0F);
      pose.transform(joint, new Vector3f(0.0F, height, 0.0F), forward);
      return Mth.wrapDegrees(yaw + (float)Math.toDegrees(Math.atan2(forward.x, -forward.z)));
   }

   private static Vector3f joint(ComboOneMotion.Pose pose, float yaw, String bone, float x, float y) {
      Vector3f point = new Vector3f(x, y, 0.0F);
      pose.transform(bone, point, new Vector3f());
      return point.rotateY((float)Math.toRadians(-yaw));
   }

   private static SwordLocomotionTrace.Pose sample(Minecraft mc, float partial) {
      LocalPlayer player = mc.player;
      ComboOneChain.Phase phase = ClientComboOne.phase(player.getId(), partial);
      ComboOneMotion.Pose pose;
      String clip;
      float worldYaw;
      if (phase == null) {
         ClientSwordLocomotion.Frame frame = ClientSwordLocomotion.sample(player, partial);
         if (frame == null) {
            return null;
         }

         clip = frame.clipId().replace("ue_great_sword_s2_", "");
         pose = frame.pose();
         worldYaw = frame.bodyYaw();
      } else {
         clip = "strike_" + (phase.strike() + 1);
         pose = ComboOneMotion.sampleInPlace(phase);
         worldYaw = ClientComboOne.bodyYaw(player.getId(), partial);
      }

      return new SwordLocomotionTrace.Pose(
         clip,
         face(pose, worldYaw),
         direction(pose, worldYaw, "bipedBody", 19.0F),
         joint(pose, worldYaw, "bipedRightForearm", 6.0F, 13.3F),
         joint(pose, worldYaw, "bipedLeftShin", -2.0F, 0.0F)
      );
   }

   private record Pose(String clip, float face, float chest, Vector3f palm, Vector3f heel) {
   }
}
