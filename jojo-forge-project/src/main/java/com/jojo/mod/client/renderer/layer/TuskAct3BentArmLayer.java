package com.jojo.mod.client.renderer.layer;

import com.jojo.mod.client.cinematic.RaceCinematicClientState;
import com.jojo.mod.client.effect.SpinRightArmVfxRenderer;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.PlayerModelPart;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/**
 * Renders an articulated 2-segment (upper arm + bent elbow + forearm) aiming arm
 * for Johnny during Tusk ACT 3 evolution (Scene 9, ticks 114..176) so the shoulder
 * stays welded to the torso while the forearm bends horizontally toward his temple.
 */
public final class TuskAct3BentArmLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
   public static final float START_TICK = 114.0F;
   public static final float END_TICK = 176.0F;

   private record ArmRig(ModelPart upper, ModelPart upperSleeve, ModelPart fore, ModelPart foreSleeve) {
   }

   private static final ArmRig RIGHT_CLASSIC = buildArmRig(false, true);
   private static final ArmRig LEFT_CLASSIC = buildArmRig(false, false);
   private static final ArmRig RIGHT_SLIM = buildArmRig(true, true);
   private static final ArmRig LEFT_SLIM = buildArmRig(true, false);

   private final boolean slim;

   public TuskAct3BentArmLayer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent, boolean slim) {
      super(parent);
      this.slim = slim;
   }

   public static boolean isActiveFor(AbstractClientPlayer player, float partialTick) {
      if (player == null || player.isSpectator() || player.isInvisible()) {
         return false;
      }
      RaceCinematicClientState.ActiveView view = RaceCinematicClientState.getActiveView();
      if (view == null || view.sceneId() != 9 || player.getId() != view.entityId0()) {
         return false;
      }
      float age = RaceCinematicClientState.getAge(partialTick);
      return age >= START_TICK && age < END_TICK;
   }

   @Override
   public void render(
      PoseStack poseStack,
      MultiBufferSource bufferSource,
      int packedLight,
      AbstractClientPlayer player,
      float limbSwing,
      float limbSwingAmount,
      float partialTick,
      float ageInTicks,
      float netHeadYaw,
      float headPitch
   ) {
      if (!isActiveFor(player, partialTick)) {
         return;
      }

      RaceCinematicClientState.ActiveView view = RaceCinematicClientState.getActiveView();
      if (view == null) {
         return;
      }
      float age = RaceCinematicClientState.getAge(partialTick);
      boolean firingRight = view.entityId1() != 0;
      float s = firingRight ? 1.0F : -1.0F;

      PlayerModel<AbstractClientPlayer> model = this.getParentModel();
      ModelPart sourceArm = firingRight ? model.rightArm : model.leftArm;
      if (sourceArm == null) {
         return;
      }

      float srcXDeg = sourceArm.xRot * Mth.RAD_TO_DEG;
      float srcYDeg = sourceArm.yRot * Mth.RAD_TO_DEG;
      float srcZDeg = sourceArm.zRot * Mth.RAD_TO_DEG;

      float shrugX;
      float shrugY;
      float uRx;
      float uRy;
      float uRz;
      float fRx;
      float fRy;
      float fRz;

      if (age < 128.0F) {
         float t = smoothStep((age - 114.0F) / 14.0F);
         shrugX = Mth.lerp(t, 0.0F, -0.5F * s);
         shrugY = Mth.lerp(t, 0.0F, -0.5F);
         uRx = Mth.lerp(t, srcXDeg, -26.0F);
         uRy = Mth.lerp(t, srcYDeg, -4.0F * s);
         uRz = Mth.lerp(t, srcZDeg, 58.0F * s);
         fRx = 0.0F;
         fRy = 0.0F;
         fRz = Mth.lerp(t, 0.0F, 56.0F * s);
      } else if (age < 144.0F) {
         float t = smoothStep((age - 128.0F) / 16.0F);
         shrugX = Mth.lerp(t, -0.5F * s, -1.4F * s);
         shrugY = Mth.lerp(t, -0.5F, -1.3F);
         uRx = Mth.lerp(t, -26.0F, -4.0F);
         uRy = -4.0F * s;
         uRz = Mth.lerp(t, 58.0F * s, 96.0F * s);
         fRx = 0.0F;
         fRy = 0.0F;
         fRz = Mth.lerp(t, 56.0F * s, 154.0F * s);
      } else if (age < 158.0F) {
         shrugX = -1.4F * s;
         shrugY = -1.3F;
         float trembleEnv = smoothStep((age - 146.0F) / 12.0F);
         float tremble = Mth.sin(age * 2.8F) * 0.75F * trembleEnv;
         float squeeze = age >= 154.0F ? smoothStep((age - 154.0F) / 4.0F) : 0.0F;
         uRx = -4.0F + Mth.cos(age * 2.3F) * 0.45F * trembleEnv;
         uRy = -4.0F * s;
         uRz = (96.0F + 2.0F * squeeze) * s + tremble * 0.5F;
         fRx = 0.0F;
         fRy = 0.0F;
         fRz = (154.0F + 2.5F * squeeze) * s + tremble;
      } else if (age < 163.0F) {
         float t = smoothStep((age - 158.0F) / 5.0F);
         shrugX = Mth.lerp(t, -1.4F * s, -0.6F * s);
         shrugY = Mth.lerp(t, -1.3F, -0.6F);
         uRx = Mth.lerp(t, -4.0F, -18.0F);
         uRy = Mth.lerp(t, -4.0F * s, 4.0F * s);
         uRz = Mth.lerp(t, 98.0F * s, 122.0F * s);
         fRx = 0.0F;
         fRy = 0.0F;
         fRz = Mth.lerp(t, 156.5F * s, 86.0F * s);
      } else {
         float t = smoothStep((age - 163.0F) / 13.0F);
         shrugX = Mth.lerp(t, -0.6F * s, 0.0F);
         shrugY = Mth.lerp(t, -0.6F, 0.0F);
         uRx = Mth.lerp(t, -18.0F, srcXDeg);
         uRy = Mth.lerp(t, 4.0F * s, srcYDeg);
         uRz = Mth.lerp(t, 122.0F * s, srcZDeg);
         fRx = 0.0F;
         fRy = 0.0F;
         fRz = Mth.lerp(t, 86.0F * s, 0.0F);
      }

      ArmRig rig = this.slim
         ? (firingRight ? RIGHT_SLIM : LEFT_SLIM)
         : (firingRight ? RIGHT_CLASSIC : LEFT_CLASSIC);

      float armCenterX = (firingRight ? (this.slim ? -0.5F : -1.0F) : (this.slim ? 0.5F : 1.0F)) / 16.0F;
      boolean showSleeve = player.isModelPartShown(firingRight ? PlayerModelPart.RIGHT_SLEEVE : PlayerModelPart.LEFT_SLEEVE);
      int boostedLight = LightTexture.pack(Math.max(LightTexture.block(packedLight), 12), Math.max(LightTexture.sky(packedLight), 12));
      int overlay = LivingEntityRenderer.getOverlayCoords(player, 0.0F);

      poseStack.pushPose();
      try {
         poseStack.translate((sourceArm.x + shrugX) / 16.0F, (sourceArm.y + shrugY) / 16.0F, sourceArm.z / 16.0F);
         poseStack.mulPose(Axis.ZP.rotationDegrees(uRz));
         poseStack.mulPose(Axis.YP.rotationDegrees(uRy));
         poseStack.mulPose(Axis.XP.rotationDegrees(uRx));

         VertexConsumer consumer = bufferSource.getBuffer(RenderType.entityTranslucent(player.getSkinTextureLocation()));
         rig.upper.render(poseStack, consumer, boostedLight, overlay);
         if (showSleeve) {
            rig.upperSleeve.render(poseStack, consumer, boostedLight, overlay);
         }

         poseStack.translate(armCenterX, 4.0F / 16.0F, 0.0F);
         poseStack.mulPose(Axis.ZP.rotationDegrees(fRz));
         poseStack.mulPose(Axis.YP.rotationDegrees(fRy));
         poseStack.mulPose(Axis.XP.rotationDegrees(fRx));

         rig.fore.render(poseStack, consumer, boostedLight, overlay);
         if (showSleeve) {
            rig.foreSleeve.render(poseStack, consumer, boostedLight, overlay);
         }
         renderHandTipCap(poseStack, consumer, boostedLight, overlay, firingRight, this.slim);

         if (age < 158.0F) {
            poseStack.pushPose();
            poseStack.translate(-armCenterX, -4.0F / 16.0F, 0.0F);
            SpinRightArmVfxRenderer.renderSingleNailInArmSpace(
               poseStack,
               bufferSource,
               firingRight ? HumanoidArm.RIGHT : HumanoidArm.LEFT,
               this.slim,
               ageInTicks
            );
            poseStack.popPose();
         }
      } finally {
         poseStack.popPose();
      }
   }

   private static void renderHandTipCap(
      PoseStack poseStack, VertexConsumer consumer, int packedLight, int overlay, boolean rightArm, boolean slim
   ) {
      float w = slim ? 3.0F : 4.0F;
      float halfW = (w * 0.5F) / 16.0F;
      float halfD = 2.0F / 16.0F;
      float y = 5.805F / 16.0F;

      float uBase = rightArm ? 40.0F : 32.0F;
      float vBase = rightArm ? 16.0F : 48.0F;
      float u0 = (uBase + 4.0F + w) / 64.0F;
      float u1 = (uBase + 4.0F + w * 2.0F) / 64.0F;
      float v0 = vBase / 64.0F;
      float v1 = (vBase + 4.0F) / 64.0F;

      Matrix4f pose = poseStack.last().pose();
      Matrix3f normal = poseStack.last().normal();

      consumer.vertex(pose, -halfW, y, -halfD).color(255, 255, 255, 255).uv(u0, v0).overlayCoords(overlay).uv2(packedLight).normal(normal, 0.0F, 1.0F, 0.0F).endVertex();
      consumer.vertex(pose, halfW, y, -halfD).color(255, 255, 255, 255).uv(u1, v0).overlayCoords(overlay).uv2(packedLight).normal(normal, 0.0F, 1.0F, 0.0F).endVertex();
      consumer.vertex(pose, halfW, y, halfD).color(255, 255, 255, 255).uv(u1, v1).overlayCoords(overlay).uv2(packedLight).normal(normal, 0.0F, 1.0F, 0.0F).endVertex();
      consumer.vertex(pose, -halfW, y, halfD).color(255, 255, 255, 255).uv(u0, v1).overlayCoords(overlay).uv2(packedLight).normal(normal, 0.0F, 1.0F, 0.0F).endVertex();
   }

   private static ArmRig buildArmRig(boolean slim, boolean rightArm) {
      float w = slim ? 3.0F : 4.0F;
      float upperOffsetX = rightArm ? (slim ? -2.0F : -3.0F) : -1.0F;
      float foreOffsetX = -w * 0.5F;

      int baseU = rightArm ? 40 : 32;
      int baseV = rightArm ? 16 : 48;
      int sleeveU = rightArm ? 40 : 48;
      int sleeveV = rightArm ? 32 : 48;

      MeshDefinition mesh = new MeshDefinition();
      PartDefinition root = mesh.getRoot();
      root.addOrReplaceChild(
         "upper",
         CubeListBuilder.create().texOffs(baseU, baseV).addBox(upperOffsetX, -2.0F, -2.0F, w, 6.2F, 4.0F),
         PartPose.ZERO
      );
      root.addOrReplaceChild(
         "upper_sleeve",
         CubeListBuilder.create().texOffs(sleeveU, sleeveV).addBox(upperOffsetX, -2.0F, -2.0F, w, 6.2F, 4.0F, new CubeDeformation(0.25F)),
         PartPose.ZERO
      );
      root.addOrReplaceChild(
         "fore",
         CubeListBuilder.create().texOffs(baseU, baseV + 6).addBox(foreOffsetX, -0.2F, -2.0F, w, 6.0F, 4.0F),
         PartPose.ZERO
      );
      root.addOrReplaceChild(
         "fore_sleeve",
         CubeListBuilder.create().texOffs(sleeveU, sleeveV + 6).addBox(foreOffsetX, -0.2F, -2.0F, w, 6.0F, 4.0F, new CubeDeformation(0.25F)),
         PartPose.ZERO
      );

      ModelPart baked = LayerDefinition.create(mesh, 64, 64).bakeRoot();
      return new ArmRig(
         baked.getChild("upper"),
         baked.getChild("upper_sleeve"),
         baked.getChild("fore"),
         baked.getChild("fore_sleeve")
      );
   }

   private static float smoothStep(float value) {
      float t = Mth.clamp(value, 0.0F, 1.0F);
      return t * t * (3.0F - 2.0F * t);
   }
}
