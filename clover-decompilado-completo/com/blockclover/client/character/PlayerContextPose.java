package com.blockclover.client.character;

import com.blockclover.client.combat.ClientSwordLocomotion;
import com.blockclover.client.farming.FarmGesture;
import com.blockclover.client.magic.anim.CloverPlayerAnimations;
import com.blockclover.combat.ComboOneMotion;
import com.blockclover.magic.CloverClipCore;
import com.blockclover.registry.CloverAttachments;
import java.util.Map;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.HumanoidModel.ArmPose;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.Pose;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

public final class PlayerContextPose {
   private static final String IDLE = ComboOneMotion.meleeTake("idle");
   private static final float[] SPINE = ComboOneMotion.spineHeights();
   private static final int BODY = 1;
   private static final int HEAD = 2;
   private static final int RIGHT_ARM = 3;
   private static final int LEFT_ARM = 5;
   private static final int RIGHT_LEG = 7;
   private static final int LEFT_LEG = 9;
   private static final PlayerModel TARGET = new PlayerModel(
      LayerDefinition.create(PlayerModel.createMesh(CubeDeformation.NONE, false), 64, 64).bakeRoot(), false
   );

   private PlayerContextPose() {
   }

   public static boolean isTarget(HumanoidModel<?> model) {
      return model == TARGET;
   }

   public static void groundSneak(ComboOneMotion.Pose pose, float weight) {
      if (!(weight <= 0.0F)) {
         Matrix4f matrix = new Matrix4f();
         float right = bootFloor(pose.boneMatrix("bipedRightShin", 0.0F, matrix), 1);
         float left = bootFloor(pose.boneMatrix("bipedLeftShin", 0.0F, matrix), -1);
         Vector3f var10000 = pose.boneOffset(0);
         var10000.y = var10000.y - Math.min(right, left);
      }
   }

   private static float bootFloor(Matrix4f m, int side) {
      float x = m.m01();
      float y = m.m11();
      float z = m.m21();
      float center = m.m31() + side * 2 * x;
      float inflation = side > 0 ? 0.24F : 0.28F;
      float sole = -inflation * y - (2.0F + inflation) * (Math.abs(x) + Math.abs(z));
      float toe = Math.min(-1.77F * side * x, 1.98F * side * x) - 0.017931F * y - 3.085317F * z;
      return center + Math.min(sole, toe);
   }

   static ComboOneMotion.Pose idle(AvatarRenderState state) {
      double seconds = Math.max(0.0F, state.ageInTicks) / 20.0 % ComboOneMotion.locomotionDuration(IDLE);
      return ComboOneMotion.sampleLocomotion(IDLE, seconds, true).aimHead(state.yRot, state.xRot, 1.0F, 1.0F);
   }

   static void mannequin(AvatarRenderState state) {
      if (!state.isPassenger && !state.hasPose(Pose.SLEEPING) && !state.isVisuallySwimming && !state.isFallFlying) {
         String clip = state.walkAnimationSpeed > 0.03F ? ComboOneMotion.meleeTake("walk_loop_f_0") : IDLE;
         double seconds = Math.max(0.0F, state.ageInTicks) / 20.0;
         ComboOneMotion.Pose pose = ComboOneMotion.sampleLocomotion(clip, seconds % ComboOneMotion.locomotionDuration(clip), true);
         if (state.isCrouching) {
            clip = "ue_crouch_loop";
            pose = ComboOneMotion.crouchStride(ComboOneMotion.crouch(seconds), pose, Math.clamp(state.walkAnimationSpeed * 5.0F, 0.0F, 1.0F));
            state.isCrouching = false;
         }

         CharacterRenderer.poseArticulated(state, held(pose.aimHead(state.yRot, state.xRot, 1.0F, 1.0F), state), clip);
      } else {
         context(state, null);
      }
   }

   private static ComboOneMotion.Pose copy(ComboOneMotion.Pose pose) {
      ComboOneMotion.Pose out = ComboOneMotion.writable();
      out.setBlend(pose, pose, 0.0F);
      return out;
   }

   private static Quaternionf rotation(ModelPart part) {
      return new Quaternionf().rotationZYX(part.zRot, -part.yRot, -part.xRot);
   }

   private static void part(ComboOneMotion.Pose out, int joint, ModelPart target, float x, float y) {
      out.boneRotation(joint).set(rotation(target));
      out.boneOffset(joint).set(-target.x - x, 24.0F - target.y - y, target.z);
   }

   private static void limb(ComboOneMotion.Pose out, int joint, ModelPart target, float x, float y, boolean mounted) {
      part(out, joint, target, x, y);
      boolean arm = joint == 3 || joint == 5;
      Quaternionf lower = out.boneRotation(joint + 1);
      if (mounted && !arm) {
         lower.rotationX(-1.2F);
      } else {
         float side = arm ? Math.signum(x) : 0.0F;
         float upper = arm ? 4.0F : 6.0F;
         Vector3f end = new Vector3f(0.0F, -6.0F, 0.0F).rotate(lower).add(side, -upper, 0.0F);
         Vector3f ray = new Vector3f(side, -upper - 6.0F, 0.0F);
         out.boneRotation(joint).mul(new Quaternionf().rotationTo(end, ray));
         out.boneOffset(joint + 1).set(end).mul(ray.length() / end.length() - 1.0F);
      }
   }

   static ComboOneMotion.Pose held(ComboOneMotion.Pose base, AvatarRenderState state) {
      boolean two = state.rightArmPose.isTwoHanded() || state.leftArmPose.isTwoHanded();
      boolean right = two || action(state.rightArmPose) || state.attackTime > 0.0F && state.attackArm == HumanoidArm.RIGHT;
      boolean left = two || action(state.leftArmPose) || state.attackTime > 0.0F && state.attackArm == HumanoidArm.LEFT;
      if (!right && !left) {
         return base;
      } else {
         TARGET.setupAnim(state);
         ComboOneMotion.Pose out = copy(base);
         if (right) {
            ComboOneMotion.aimGrip(out, true, rotation(TARGET.rightArm));
         }

         if (left) {
            ComboOneMotion.aimGrip(out, false, rotation(TARGET.leftArm));
         }

         return out;
      }
   }

   private static boolean action(ArmPose pose) {
      return pose != ArmPose.EMPTY && pose != ArmPose.ITEM;
   }

   static ComboOneMotion.Pose carryPup(ComboOneMotion.Pose pose, AbstractClientPlayer player) {
      if ((Integer)player.getData(CloverAttachments.CARRIED_PUP) == 0) {
         return pose;
      } else {
         ComboOneMotion.Pose out = copy(pose);
         float pitch = (float)Math.toRadians(66.0);
         float turn = (float)Math.toRadians(27.0);
         ComboOneMotion.aimGrip(out, true, new Quaternionf().rotationYXZ(turn, pitch, 0.0F));
         ComboOneMotion.aimGrip(out, false, new Quaternionf().rotationYXZ(-turn, pitch, 0.0F));
         return out;
      }
   }

   static ComboOneMotion.Pose farming(ComboOneMotion.Pose pose, AvatarRenderState state) {
      FarmGesture gesture = (FarmGesture)state.getRenderData(FarmGesture.KEY);
      if (gesture != null && !(gesture.effort() <= 0.001F)) {
         TARGET.resetPose();
         gesture.apply(TARGET, state);
         ComboOneMotion.Pose out = copy(pose);
         out.boneRotation(3).mul(rotation(TARGET.rightArm));
         out.boneRotation(5).mul(rotation(TARGET.leftArm));
         out.boneRotation(2).mul(rotation(TARGET.head));
         if (gesture.mine()) {
            out.boneRotation(0).rotateX(-0.62F * gesture.effort());
            Vector3f var10000 = out.boneOffset(0);
            var10000.y = var10000.y - 3.52F * gesture.effort();
            return out;
         } else {
            Quaternionf lean = rotation(TARGET.body);
            out.boneRotation(1).mul(lean);

            for (int i = 0; i < SPINE.length; i++) {
               out.spineRotation(i).mul(lean);
            }

            return out;
         }
      } else {
         return pose;
      }
   }

   static void context(AvatarRenderState state, @Nullable AbstractClientPlayer player) {
      CloverPlayerAnimations.PoseFrame keyed = (CloverPlayerAnimations.PoseFrame)state.getRenderData(CloverPlayerAnimations.POSE);
      boolean cast = keyed != null && keyed.cast();
      TARGET.setupAnim(state);
      if (cast) {
         CloverPlayerAnimations.applyKeyed(TARGET, state, keyed);
      }

      ComboOneMotion.Pose out = copy(idle(state));
      ModelPart root = TARGET.root();
      Quaternionf rootQ = rotation(root);
      out.boneRotation(0).set(rootQ);
      out.boneOffset(0).set(0.0F, -24.0F, 0.0F).rotate(rootQ).add(-root.x, 24.0F - root.y, root.z);
      part(out, 2, TARGET.head, 0.0F, 24.0F);
      part(out, 1, TARGET.body, 0.0F, 24.0F);
      Quaternionf torso = out.boneRotation(1);

      for (int i = 0; i < SPINE.length; i++) {
         out.spineRotation(i).set(torso);
         out.spineOffset(i).set(0.0F, SPINE[i] - 24.0F, 0.0F).rotate(torso).add(0.0F, 24.0F, 0.0F).add(out.boneOffset(1));
      }

      limb(out, 3, TARGET.rightArm, 5.0F, 22.0F, false);
      limb(out, 5, TARGET.leftArm, -5.0F, 22.0F, false);
      limb(out, 7, TARGET.rightLeg, 2.0F, 12.0F, state.isPassenger);
      limb(out, 9, TARGET.leftLeg, -2.0F, 12.0F, state.isPassenger);
      if (cast && keyed.mobileCast() != null && player != null) {
         ClientSwordLocomotion.Frame frame = ClientSwordLocomotion.keyedCastFrame(player, keyed.mobileCast(), state.partialTick, out);
         state.bodyRot = frame.bodyYaw();
         CharacterRenderer.poseArticulated(state, frame.pose(), frame.clipId());
      } else {
         String action = cast ? "keyed_cast" : (state.isPassenger ? "riding" : state.pose.getSerializedName());
         CharacterRenderer.poseArticulated(state, cast ? out : farming(out, state), "player/" + action);
      }
   }

   public static ComboOneMotion.Pose fromKeyed(Map<String, CloverClipCore.BonePose> keyed, double ageInTicks) {
      double seconds = Math.max(0.0, ageInTicks) / 20.0 % ComboOneMotion.locomotionDuration(IDLE);
      ComboOneMotion.Pose out = copy(ComboOneMotion.sampleLocomotion(IDLE, seconds, true));
      TARGET.resetPose();
      applyKeyedRoot(TARGET.root(), keyed.get("biped"));
      applyKeyedPart(TARGET.body, keyed.get("bipedBody"));
      applyKeyedPart(TARGET.rightArm, keyed.get("bipedRightArm"));
      applyKeyedPart(TARGET.leftArm, keyed.get("bipedLeftArm"));
      applyKeyedPart(TARGET.rightLeg, keyed.get("bipedRightLeg"));
      applyKeyedPart(TARGET.leftLeg, keyed.get("bipedLeftLeg"));
      applyKeyedPart(TARGET.head, keyed.get("bipedHead"));
      ModelPart root = TARGET.root();
      Quaternionf rootQ = rotation(root);
      out.boneRotation(0).set(rootQ);
      out.boneOffset(0).set(0.0F, -24.0F, 0.0F).rotate(rootQ).add(-root.x, 24.0F - root.y, root.z);
      part(out, 2, TARGET.head, 0.0F, 24.0F);
      part(out, 1, TARGET.body, 0.0F, 24.0F);
      Quaternionf torso = out.boneRotation(1);

      for (int i = 0; i < SPINE.length; i++) {
         out.spineRotation(i).set(torso);
         out.spineOffset(i).set(0.0F, SPINE[i] - 24.0F, 0.0F).rotate(torso).add(0.0F, 24.0F, 0.0F).add(out.boneOffset(1));
      }

      limb(out, 3, TARGET.rightArm, 5.0F, 22.0F, false);
      limb(out, 5, TARGET.leftArm, -5.0F, 22.0F, false);
      limb(out, 7, TARGET.rightLeg, 2.0F, 12.0F, false);
      limb(out, 9, TARGET.leftLeg, -2.0F, 12.0F, false);
      return out;
   }

   private static void applyKeyedRoot(ModelPart root, @Nullable CloverClipCore.BonePose b) {
      if (b != null) {
         float xr = b.rot() == null ? 0.0F : (float)(-b.rot()[0]);
         float yr = b.rot() == null ? 0.0F : (float)(-b.rot()[1]);
         float zr = b.rot() == null ? 0.0F : (float)b.rot()[2];
         Vector3f feet = new Quaternionf().rotationZYX(zr, yr, xr).transform(new Vector3f(0.0F, 24.0F, 0.0F));
         root.xRot = xr;
         root.yRot = yr;
         root.zRot = zr;
         root.x = -feet.x + (b.pos() == null ? 0.0F : (float)(-b.pos()[0]));
         root.y = 24.0F - feet.y + (b.pos() == null ? 0.0F : (float)(-b.pos()[1]));
         root.z = -feet.z + (b.pos() == null ? 0.0F : (float)b.pos()[2]);
      }
   }

   private static void applyKeyedPart(ModelPart part, @Nullable CloverClipCore.BonePose b) {
      if (b != null) {
         if (b.rot() != null) {
            part.xRot = part.xRot + (float)(-b.rot()[0]);
            part.yRot = part.yRot + (float)(-b.rot()[1]);
            part.zRot = part.zRot + (float)b.rot()[2];
         }

         if (b.pos() != null) {
            part.x = part.x + (float)(-b.pos()[0]);
            part.y = part.y + (float)(-b.pos()[1]);
            part.z = part.z + (float)b.pos()[2];
         }
      }
   }
}
