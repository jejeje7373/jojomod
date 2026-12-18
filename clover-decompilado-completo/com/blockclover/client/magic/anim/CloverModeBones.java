package com.blockclover.client.magic.anim;

import com.blockclover.client.character.CharacterOutline;
import com.blockclover.client.combat.ClientTakes;
import com.blockclover.client.magic.ClientCombos;
import com.blockclover.client.magic.ClientLuckEffects;
import com.blockclover.client.magic.ClientMarsEffects;
import com.blockclover.client.magic.ClientModes;
import com.blockclover.client.magic.CloverEffectClock;
import com.blockclover.combat.ComboOneMotion;
import com.blockclover.magic.CloverMoveCore;
import com.blockclover.magic.CloverSkillKitLink;
import com.blockclover.magic.CloverYunoPose;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

public final class CloverModeBones {
   private static final float FP_ARM_Z = 0.1F;
   private static final float PLAYER_SCALE = 0.9375F;
   private static final Map<String, CloverSkillKitLink.RigPoint> BODY_ANCHORS = Map.ofEntries(
      Map.entry("right_hand", new CloverSkillKitLink.RigPoint("bipedRightForearm", 6.0F, 12.0F, 0.0F)),
      Map.entry("left_hand", new CloverSkillKitLink.RigPoint("bipedLeftForearm", -6.0F, 12.0F, 0.0F)),
      Map.entry("head", new CloverSkillKitLink.RigPoint("bipedHead", 0.0F, 28.0F, 0.0F)),
      Map.entry("chest", new CloverSkillKitLink.RigPoint("bipedBody", 0.0F, 19.0F, -2.0F)),
      Map.entry("right_upper_arm", new CloverSkillKitLink.RigPoint("bipedRightArm", 6.0F, 18.0F, 0.0F)),
      Map.entry("left_upper_arm", new CloverSkillKitLink.RigPoint("bipedLeftArm", -6.0F, 18.0F, 0.0F)),
      Map.entry("right_thigh", new CloverSkillKitLink.RigPoint("bipedRightLeg", 2.0F, 6.0F, 0.0F)),
      Map.entry("left_thigh", new CloverSkillKitLink.RigPoint("bipedLeftLeg", -2.0F, 6.0F, 0.0F)),
      Map.entry("right_leg", new CloverSkillKitLink.RigPoint("bipedRightShin", 2.0F, 12.0F, 0.0F)),
      Map.entry("left_leg", new CloverSkillKitLink.RigPoint("bipedLeftShin", -2.0F, 12.0F, 0.0F))
   );
   private static final Map<Integer, CloverModeBones.Bones> BONES = new HashMap<>();
   private static boolean skillBonesActive;
   private static final PoseStack SCRATCH = new PoseStack();
   private static final Matrix4f FP_LEFT = new Matrix4f();
   private static final Matrix4f FP_RIGHT = new Matrix4f();
   private static final Matrix4f FP_LEFT_UPPER = new Matrix4f();
   private static final Matrix4f FP_RIGHT_UPPER = new Matrix4f();
   private static final Matrix4f BODY_BASE = new Matrix4f();
   private static final Matrix4f JOINT = new Matrix4f();
   private static double fpLeftAt = Double.NaN;
   private static double fpRightAt = Double.NaN;
   private static long fpLeftFrame = -2L;
   private static long fpRightFrame = -2L;

   public static boolean isBodyAnchor(@Nullable String anchor) {
      if (anchor == null) {
         return false;
      } else {
         return switch (anchor) {
            case "head", "chest", "offhand", "hand" -> true;
            default -> BODY_ANCHORS.containsKey(CloverMoveCore.rigName(anchor));
         };
      }
   }

   private CloverModeBones() {
   }

   public static void setSkillBonesActive(boolean active) {
      skillBonesActive = active;
   }

   private static boolean tracked(int entityId) {
      return skillBonesActive
         || ClientModes.has(entityId)
         || ClientCombos.has(entityId)
         || ClientMarsEffects.wearing(entityId)
         || ClientLuckEffects.wearing(entityId);
   }

   @Nullable
   public static CloverModeBones.Bones get(int entityId) {
      if (!tracked(entityId)) {
         BONES.remove(entityId);
         return null;
      } else {
         return BONES.get(entityId);
      }
   }

   @Nullable
   public static CloverModeBones.Bones submittedAny(int entityId) {
      CloverModeBones.Bones b = BONES.get(entityId);
      return b != null && b.pose != null && b.skinFrame == CloverEffectClock.frame() ? b : null;
   }

   @Nullable
   public static CloverModeBones.Bones spirit(LivingEntity entity, double now) {
      ClientTakes.Play play = ClientTakes.of(entity, now);
      if (play != null && CloverYunoPose.articulated(play.moveId())) {
         ComboOneMotion.Pose pose = ComboOneMotion.take(play.posed(entity, now), false);
         CloverModeBones.Bones b = BONES.computeIfAbsent(entity.getId(), ignored -> new CloverModeBones.Bones());
         Vec3 pos = entity.getPosition((float)(now - Math.floor(now)));
         b.x = pos.x;
         b.y = pos.y;
         b.z = pos.z;
         b.bodyYaw = play.yaw();
         b.scale = entity.getScale();
         b.crouching = false;
         b.at = now;
         Matrix4f base = new Matrix4f().rotationY((float)Math.toRadians(180.0F - b.bodyYaw)).scale(b.scale * (entity instanceof Player ? 0.9375F : 1.0F));
         setBodyParts(b, base, pose);
         return b;
      } else {
         return null;
      }
   }

   public static void captureBody(AvatarRenderState state, Vec3 camera, PoseStack feet, ComboOneMotion.Pose pose) {
      if (tracked(state.id) && !CharacterOutline.renderingShadowPass()) {
         ClientLevel level = Minecraft.getInstance().level;
         if (level != null) {
            CloverModeBones.Bones b = BONES.computeIfAbsent(state.id, ignored -> new CloverModeBones.Bones());
            b.x = state.x;
            b.y = state.y;
            b.z = state.z;
            b.scale = state.scale;
            b.bodyYaw = state.bodyRot;
            b.crouching = state.isCrouching;
            b.at = (double)level.getGameTime() + state.partialTick;
            BODY_BASE.translation((float)(camera.x - b.x), (float)(camera.y - b.y), (float)(camera.z - b.z)).mul(feet.last().pose());
            setBodyParts(b, BODY_BASE, pose);
            b.skin.set(BODY_BASE).scale(0.0625F);
            b.pose = pose;
            b.skinFrame = CloverEffectClock.frame();
         }
      }
   }

   @Nullable
   public static CloverModeBones.Bones submitted(int entityId) {
      CloverModeBones.Bones b = BONES.get(entityId);
      if (b == null) {
         return null;
      } else if (!tracked(entityId)) {
         BONES.remove(entityId);
         return null;
      } else {
         return b.pose != null && b.skinFrame == CloverEffectClock.frame() ? b : null;
      }
   }

   private static void setBodyParts(CloverModeBones.Bones b, Matrix4fc base, ComboOneMotion.Pose pose) {
      articulatedPart(base, pose, "bipedHead", 0.0F, 28.0F, 0.0F, 0.0F, 4.0F, 0.0F, b.head);
      articulatedPart(base, pose, "bipedBody", 0.0F, 19.0F, -2.0F, 0.0F, -5.0F, -2.0F, b.body);
      articulatedPart(base, pose, "bipedLeftForearm", -6.0F, 12.0F, 0.0F, -1.0F, -10.0F, 0.0F, b.leftArm);
      articulatedPart(base, pose, "bipedRightForearm", 6.0F, 12.0F, 0.0F, 1.0F, -10.0F, 0.0F, b.rightArm);
   }

   private static void articulatedPart(
      Matrix4fc base, ComboOneMotion.Pose pose, String bone, float x, float y, float z, float ax, float ay, float az, Matrix4f out
   ) {
      out.set(base)
         .scale(0.0625F)
         .mul(pose.boneMatrix(bone, y, JOINT))
         .translate(x, y, z)
         .scale(16.0F)
         .translate(-ax / 16.0F, -ay / 16.0F, -az / 16.0F)
         .scale(-1.0F, -1.0F, 1.0F);
   }

   public static void captureSpiritSleeves(PoseStack stack, ComboOneMotion.Pose pose, double now) {
      captureSleeve(stack, pose, false, now);
      captureSleeve(stack, pose, true, now);
   }

   public static void captureSleeve(PoseStack stack, ComboOneMotion.Pose pose, boolean right, double now) {
      if (right) {
         articulatedPart(stack.last().pose(), pose, "bipedRightForearm", 6.0F, 12.0F, 0.0F, 1.0F, -10.0F, 0.0F, FP_RIGHT);
         upperArmPart(stack.last().pose(), pose, "bipedRightArm", 6.0F, FP_RIGHT_UPPER);
         fpRightAt = now;
         fpRightFrame = CloverEffectClock.frame();
      } else {
         articulatedPart(stack.last().pose(), pose, "bipedLeftForearm", -6.0F, 12.0F, 0.0F, -1.0F, -10.0F, 0.0F, FP_LEFT);
         upperArmPart(stack.last().pose(), pose, "bipedLeftArm", -6.0F, FP_LEFT_UPPER);
         fpLeftAt = now;
         fpLeftFrame = CloverEffectClock.frame();
      }
   }

   private static void upperArmPart(Matrix4fc base, ComboOneMotion.Pose pose, String bone, float x, Matrix4f out) {
      out.set(base).scale(0.0625F).mul(pose.boneMatrix(bone, 20.0F, JOINT)).translate(x, 18.0F, 0.0F).scale(16.0F).scale(-1.0F, -1.0F, 1.0F);
   }

   public static Matrix4fc firstPersonUpperArm(HumanoidArm arm) {
      return arm == HumanoidArm.LEFT ? FP_LEFT_UPPER : FP_RIGHT_UPPER;
   }

   @Nullable
   public static Matrix4fc firstPersonArm(HumanoidArm arm, double now) {
      boolean left = arm == HumanoidArm.LEFT;
      return (left ? fpLeftAt : fpRightAt) == now ? (left ? FP_LEFT : FP_RIGHT) : null;
   }

   public static void capture(HumanoidModel<?> model, HumanoidRenderState state) {
      if (state instanceof AvatarRenderState avatar && (ClientModes.has(avatar.id) || ClientCombos.has(avatar.id))) {
         CloverModeBones.Bones b = BONES.computeIfAbsent(avatar.id, id -> new CloverModeBones.Bones());
         b.x = state.x;
         b.y = state.y + (state.isCrouching ? state.scale * -2.0F / 16.0F : 0.0F);
         b.z = state.z;
         b.bodyYaw = state.bodyRot;
         b.scale = state.scale;
         b.crouching = state.isCrouching;
         PoseStack ps = SCRATCH;
         ps.pushPose();
         ps.last().pose().identity();
         ps.scale(state.scale, state.scale, state.scale);
         ps.mulPose(Axis.YP.rotationDegrees(180.0F - state.bodyRot));
         ps.scale(-1.0F, -1.0F, 1.0F);
         ps.scale(0.9375F, 0.9375F, 0.9375F);
         ps.translate(0.0F, -1.501F, 0.0F);
         model.root().translateAndRotate(ps);
         part(ps, model.head, b.head);
         part(ps, model.body, b.body);
         part(ps, model.leftArm, b.leftArm);
         part(ps, model.rightArm, b.rightArm);
         ps.popPose();
         ClientLevel level = Minecraft.getInstance().level;
         b.at = level == null ? Double.NaN : (double)level.getGameTime() + state.partialTick;
      }
   }

   private static void part(PoseStack ps, ModelPart part, Matrix4f out) {
      ps.pushPose();
      part.translateAndRotate(ps);
      out.set(ps.last().pose());
      ps.popPose();
   }

   static void captureFirstPerson(PoseStack poseStack, ModelPart part, boolean right, double now) {
      Matrix4f out = right ? FP_RIGHT : FP_LEFT;
      out.set(poseStack.last().pose())
         .translate(part.getInitialPose().x() / 16.0F, part.getInitialPose().y() / 16.0F, part.getInitialPose().z() / 16.0F)
         .rotateZ(right ? 0.1F : -0.1F);
      (right ? FP_RIGHT_UPPER : FP_LEFT_UPPER).set(out).translate(right ? -0.0625F : 0.0625F, 0.25F, 0.0F);
      if (right) {
         fpRightAt = now;
      } else {
         fpLeftAt = now;
      }

      if (right) {
         fpRightFrame = CloverEffectClock.frame();
      } else {
         fpLeftFrame = CloverEffectClock.frame();
      }
   }

   public static boolean firstPersonArmDrawn(HumanoidArm arm) {
      return CloverEffectClock.frame() - (arm == HumanoidArm.LEFT ? fpLeftFrame : fpRightFrame) <= 1L;
   }

   static void clear() {
      BONES.clear();
      skillBonesActive = false;
      fpRightAt = Double.NaN;
      fpLeftAt = Double.NaN;
   }

   public static final class Bones {
      private final Matrix4f head = new Matrix4f();
      private final Matrix4f body = new Matrix4f();
      private final Matrix4f leftArm = new Matrix4f();
      private final Matrix4f rightArm = new Matrix4f();
      private final Matrix4f skin = new Matrix4f();
      @Nullable
      private ComboOneMotion.Pose pose;
      private double x;
      private double y;
      private double z;
      private double at = Double.NaN;
      private long skinFrame = -1L;
      private float bodyYaw;
      private float scale;
      private boolean crouching;

      public Matrix4fc head() {
         return this.head;
      }

      public Matrix4fc body() {
         return this.body;
      }

      public Matrix4fc leftArm() {
         return this.leftArm;
      }

      public Matrix4fc rightArm() {
         return this.rightArm;
      }

      public double x() {
         return this.x;
      }

      public double y() {
         return this.y;
      }

      public double z() {
         return this.z;
      }

      public double at() {
         return this.at;
      }

      public float bodyYaw() {
         return this.bodyYaw;
      }

      public float scale() {
         return this.scale;
      }

      public boolean crouching() {
         return this.crouching;
      }

      public Matrix4fc skin() {
         return this.skin;
      }

      @Nullable
      public ComboOneMotion.Pose pose() {
         return this.pose;
      }

      @Nullable
      public CloverMoveCore.Frame rigPointFrame(CloverSkillKitLink.RigPoint point) {
         if (this.pose == null) {
            return null;
         } else {
            Matrix4f m = new Matrix4f(this.skin).mul(this.pose.boneMatrix(point.bone(), point.y(), new Matrix4f()));
            Vector3f at = m.transformPosition(new Vector3f(point.x(), point.y(), point.z()));
            Vector3f right = m.transformDirection(new Vector3f(1.0F, 0.0F, 0.0F));
            Vector3f up = m.transformDirection(new Vector3f(0.0F, 1.0F, 0.0F));
            Vector3f forward = m.transformDirection(new Vector3f(0.0F, 0.0F, -1.0F));
            if (right.lengthSquared() > 1.0E-12F) {
               right.normalize();
            } else {
               right.set(1.0F, 0.0F, 0.0F);
            }

            if (up.lengthSquared() > 1.0E-12F) {
               up.normalize();
            } else {
               up.set(0.0F, 1.0F, 0.0F);
            }

            if (forward.lengthSquared() > 1.0E-12F) {
               forward.normalize();
            } else {
               forward.set(0.0F, 0.0F, -1.0F);
            }

            return new CloverMoveCore.Frame(
               new double[]{this.x + at.x, this.y + at.y, this.z + at.z},
               new double[]{right.x, right.y, right.z},
               new double[]{up.x, up.y, up.z},
               new double[]{forward.x, forward.y, forward.z}
            );
         }
      }

      @Nullable
      public CloverMoveCore.Frame anchorFrame(String name) {
         if ("sword".equals(name)) {
            if (this.pose == null) {
               return null;
            } else {
               Matrix4f m = new Matrix4f(this.skin).mul(this.pose.swordMatrix(new Matrix4f()));
               Vector3f at = m.transformPosition(new Vector3f(0.0F, 0.0F, 0.0F));
               Vector3f right = m.transformDirection(new Vector3f(1.0F, 0.0F, 0.0F));
               Vector3f up = m.transformDirection(new Vector3f(0.0F, 1.0F, 0.0F));
               Vector3f forward = m.transformDirection(new Vector3f(0.0F, 0.0F, -1.0F));
               if (right.lengthSquared() > 1.0E-12F) {
                  right.normalize();
               } else {
                  right.set(1.0F, 0.0F, 0.0F);
               }

               if (up.lengthSquared() > 1.0E-12F) {
                  up.normalize();
               } else {
                  up.set(0.0F, 1.0F, 0.0F);
               }

               if (forward.lengthSquared() > 1.0E-12F) {
                  forward.normalize();
               } else {
                  forward.set(0.0F, 0.0F, -1.0F);
               }

               return new CloverMoveCore.Frame(
                  new double[]{this.x + at.x, this.y + at.y, this.z + at.z},
                  new double[]{right.x, right.y, right.z},
                  new double[]{up.x, up.y, up.z},
                  new double[]{forward.x, forward.y, forward.z}
               );
            }
         } else {
            CloverSkillKitLink.RigPoint rp = CloverSkillKitLink.RIG_POINTS.get(name);
            if (rp == null) {
               rp = CloverSkillKitLink.HUMANOID_SOCKETS.get(name);
            }

            if (rp == null) {
               rp = CloverModeBones.BODY_ANCHORS.get(name);
            }

            return rp == null ? null : this.rigPointFrame(rp);
         }
      }

      @Nullable
      public Matrix4fc wornPart(String anchor, Matrix4f scratch) {
         return switch (anchor) {
            case "head" -> this.head;
            case "chest" -> this.body;
            case "offhand" -> this.leftArm;
            case "hand" -> this.rightArm;
            default -> {
               if (this.pose == null) {
                  yield null;
               } else {
                  CloverSkillKitLink.RigPoint rp = CloverModeBones.BODY_ANCHORS.get(CloverMoveCore.rigName(anchor));
                  if (rp == null) {
                     yield null;
                  } else {
                     float sampleY = rp.bone().endsWith("Arm") ? rp.y() + 2.0F : rp.y();
                     scratch.set(this.skin)
                        .mul(this.pose.boneMatrix(rp.bone(), sampleY, new Matrix4f()))
                        .translate(rp.x(), rp.y(), rp.z())
                        .scale(16.0F)
                        .scale(-1.0F, -1.0F, 1.0F);
                     yield scratch;
                  }
               }
            }
         };
      }
   }
}
