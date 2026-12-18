package com.blockclover.client.character;

import com.blockclover.BlockClover;
import com.blockclover.combat.ComboOneMotion;
import java.util.List;
import java.util.Objects;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.util.context.ContextKey;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

final class CloakModel extends PlayerModel {
   private static final ContextKey<CloakModel.ArticulatedCache> ARTICULATED_CACHE = new ContextKey(BlockClover.id("cloak_articulated_cache"));
   private final List<CloakPanel> panels;
   @Nullable
   private final CloakMotion.Fit fit;
   private final boolean needsArms;
   private final Matrix4f bodyInverse = new Matrix4f();
   private final Matrix4f pelvisInverse = new Matrix4f();
   private final Matrix4f armPose = new Matrix4f();
   private final Matrix4f legPose = new Matrix4f();
   private final Matrix4f rightInBody = new Matrix4f();
   private final Matrix4f leftInBody = new Matrix4f();
   private final Quaternionf relativeRotation = new Quaternionf();
   private final Vector3f relativeEuler = new Vector3f();
   private final Vector3f ankle = new Vector3f();
   private final Vector3f knee = new Vector3f();

   CloakModel(ModelPart root, List<CloakPanel> panels) {
      super(root, false);
      this.panels = List.copyOf(panels);
      this.fit = panels.stream().map(CloakPanel::fit).filter(Objects::nonNull).findFirst().orElse(null);
      boolean arms = false;

      for (int i = 0; i < this.panels.size(); i++) {
         if (this.panels.get(i).needsArms()) {
            arms = true;
            break;
         }
      }

      this.needsArms = arms;
   }

   public void setupAnim(AvatarRenderState state) {
      super.setupAnim(state);
      this.posePanels((double[])state.getRenderData(CloakStates.POSE), null);
   }

   void articulated(ComboOneModel.Draw draw) {
      this.articulated(draw, false);
   }

   void articulated(ComboOneModel.Draw draw, boolean coarse) {
      ComboOneMotion.Pose pose = draw.pose();
      AvatarRenderState avatar = draw.avatar();
      double[] motion = avatar == null ? null : (double[])avatar.getRenderData(CloakStates.POSE);
      CloakModel.ArticulatedCache cached = avatar == null ? null : (CloakModel.ArticulatedCache)avatar.getRenderData(ARTICULATED_CACHE);
      if (cached == null || this.needsArms && !cached.hasArms) {
         float rightArmX = 0.0F;
         float rightArmZ = 0.0F;
         float leftArmX = 0.0F;
         float leftArmZ = 0.0F;
         if (this.needsArms) {
            if (avatar != null) {
               ComboOneEquipment.apply(this, avatar);
            } else {
               ComboOneEquipment.posePart(pose, this.body, "bipedBody", 0.0F, 24.0F);
               ComboOneEquipment.posePart(pose, this.rightArm, "bipedRightArm", 5.0F, 22.0F);
               ComboOneEquipment.posePart(pose, this.leftArm, "bipedLeftArm", -5.0F, 22.0F);
            }

            transform(this.body, this.bodyInverse).invert();
            this.relativeArm(this.rightArm, this.rightInBody);
            this.relativeArm(this.leftArm, this.leftInBody);
            this.relativeRotation.setFromNormalized(this.rightInBody).getEulerAnglesZYX(this.relativeEuler);
            rightArmX = this.relativeEuler.x;
            rightArmZ = this.relativeEuler.z;
            this.relativeRotation.setFromNormalized(this.leftInBody).getEulerAnglesZYX(this.relativeEuler);
            leftArmX = this.relativeEuler.x;
            leftArmZ = this.relativeEuler.z;
         }

         float rearRight;
         float rearLeft;
         float foreRight;
         float foreLeft;
         if (cached != null) {
            rearRight = cached.rearRight;
            rearLeft = cached.rearLeft;
            foreRight = cached.foreRight;
            foreLeft = cached.foreLeft;
         } else {
            pose.boneMatrix("bipedBody", 12.0F, this.pelvisInverse).invert();
            float rightKnee = this.legAngle(pose, true, true);
            float rightAnkle = this.legAngle(pose, true, false);
            float leftKnee = this.legAngle(pose, false, true);
            float leftAnkle = this.legAngle(pose, false, false);
            rearRight = Math.max(0.0F, Math.max(rightKnee, rightAnkle));
            rearLeft = Math.max(0.0F, Math.max(leftKnee, leftAnkle));
            foreRight = Math.min(0.0F, Math.min(rightKnee, rightAnkle));
            foreLeft = Math.min(0.0F, Math.min(leftKnee, leftAnkle));
         }

         if (avatar != null) {
            CloakModel.ArticulatedCache store = cached != null ? cached : new CloakModel.ArticulatedCache();
            store.rearRight = rearRight;
            store.rearLeft = rearLeft;
            store.foreRight = foreRight;
            store.foreLeft = foreLeft;
            if (this.needsArms) {
               store.rightInBody = new Matrix4f(this.rightInBody);
               store.leftInBody = new Matrix4f(this.leftInBody);
               store.rightArmX = rightArmX;
               store.rightArmZ = rightArmZ;
               store.leftArmX = leftArmX;
               store.leftArmZ = leftArmZ;
               store.hasArms = true;
            }

            if (cached == null) {
               avatar.setRenderData(ARTICULATED_CACHE, store);
            }
         }

         for (int i = 0; i < this.panels.size(); i++) {
            CloakPanel panel = this.panels.get(i).lod(coarse);
            panel.pose(this.rightInBody, this.leftInBody, rightArmX, leftArmX, rightArmZ, leftArmZ, rearRight, rearLeft, foreRight, foreLeft);
            if (this.fit != null && panel.flies()) {
               panel.fly(motion, this.fit);
            }
         }
      } else {
         Matrix4f rBody = cached.rightInBody != null ? cached.rightInBody : this.rightInBody;
         Matrix4f lBody = cached.leftInBody != null ? cached.leftInBody : this.leftInBody;

         for (int ix = 0; ix < this.panels.size(); ix++) {
            CloakPanel panel = this.panels.get(ix).lod(coarse);
            panel.pose(
               rBody,
               lBody,
               cached.rightArmX,
               cached.leftArmX,
               cached.rightArmZ,
               cached.leftArmZ,
               cached.rearRight,
               cached.rearLeft,
               cached.foreRight,
               cached.foreLeft
            );
            if (this.fit != null && panel.flies()) {
               panel.fly(motion, this.fit);
            }
         }
      }
   }

   private void posePanels(@Nullable double[] motion, @Nullable ComboOneMotion.Pose articulated) {
      transform(this.body, this.bodyInverse).invert();
      this.relativeArm(this.rightArm, this.rightInBody);
      this.relativeArm(this.leftArm, this.leftInBody);
      float rightArmX;
      float rightArmZ;
      float leftArmX;
      float leftArmZ;
      float rearRight;
      float rearLeft;
      float foreRight;
      float foreLeft;
      if (articulated == null) {
         rightArmX = this.rightArm.xRot;
         rightArmZ = this.rightArm.zRot;
         leftArmX = this.leftArm.xRot;
         leftArmZ = this.leftArm.zRot;
         float rightSwing = this.swing(this.rightLeg);
         float leftSwing = this.swing(this.leftLeg);
         rearRight = Math.max(0.0F, rightSwing);
         rearLeft = Math.max(0.0F, leftSwing);
         foreRight = Math.min(0.0F, rightSwing);
         foreLeft = Math.min(0.0F, leftSwing);
      } else {
         this.relativeRotation.setFromNormalized(this.rightInBody).getEulerAnglesZYX(this.relativeEuler);
         rightArmX = this.relativeEuler.x;
         rightArmZ = this.relativeEuler.z;
         this.relativeRotation.setFromNormalized(this.leftInBody).getEulerAnglesZYX(this.relativeEuler);
         leftArmX = this.relativeEuler.x;
         leftArmZ = this.relativeEuler.z;
         articulated.boneMatrix("bipedBody", 12.0F, this.pelvisInverse).invert();
         float rightKnee = this.legAngle(articulated, true, true);
         float rightAnkle = this.legAngle(articulated, true, false);
         float leftKnee = this.legAngle(articulated, false, true);
         float leftAnkle = this.legAngle(articulated, false, false);
         rearRight = Math.max(0.0F, Math.max(rightKnee, rightAnkle));
         rearLeft = Math.max(0.0F, Math.max(leftKnee, leftAnkle));
         foreRight = Math.min(0.0F, Math.min(rightKnee, rightAnkle));
         foreLeft = Math.min(0.0F, Math.min(leftKnee, leftAnkle));
      }

      for (int i = 0; i < this.panels.size(); i++) {
         CloakPanel panel = this.panels.get(i);
         panel.pose(this.rightInBody, this.leftInBody, rightArmX, leftArmX, rightArmZ, leftArmZ, rearRight, rearLeft, foreRight, foreLeft);
         if (this.fit != null && panel.flies()) {
            panel.fly(motion, this.fit);
         }
      }
   }

   @Nullable
   CloakMotion.Fit fit() {
      return this.fit;
   }

   private void relativeArm(ModelPart arm, Matrix4f target) {
      PartPose pivot = arm.getInitialPose();
      target.set(this.bodyInverse).mul(transform(arm, this.armPose)).translate(-pivot.x(), -pivot.y(), -pivot.z());
   }

   private float swing(ModelPart leg) {
      this.bodyInverse.transformPosition(transform(leg, this.legPose).transformPosition(this.ankle.set(0.0F, 12.0F, 0.0F)));
      return (float)Math.asin(Math.max(-1.0F, Math.min(1.0F, this.ankle.z / 12.0F)));
   }

   private float legAngle(ComboOneMotion.Pose pose, boolean right, boolean atKnee) {
      Vector3f point = atKnee ? this.knee.set(right ? 2.0F : -2.0F, 6.0F, 0.0F) : this.ankle.set(right ? 2.0F : -2.0F, 0.0F, 0.0F);
      String bone = atKnee ? (right ? "bipedRightLeg" : "bipedLeftLeg") : (right ? "bipedRightShin" : "bipedLeftShin");
      pose.boneMatrix(bone, atKnee ? 6.0F : 0.0F, this.legPose).transformPosition(point);
      this.pelvisInverse.transformPosition(point);
      return Math.clamp((float)Math.atan2(point.z, 12.0F - point.y), -1.5F, 1.5F);
   }

   private static Matrix4f transform(ModelPart part, Matrix4f result) {
      return result.translation(part.x, part.y, part.z).rotateZYX(part.zRot, part.yRot, part.xRot).scale(part.xScale, part.yScale, part.zScale);
   }

   private static final class ArticulatedCache {
      @Nullable
      Matrix4f rightInBody;
      @Nullable
      Matrix4f leftInBody;
      float rightArmX;
      float rightArmZ;
      float leftArmX;
      float leftArmZ;
      float rearRight;
      float rearLeft;
      float foreRight;
      float foreLeft;
      boolean hasArms;
   }
}
