package com.jojo.mod.mob.client;

import com.jojo.mod.mob.HabitantEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

public class HabitantRenderer extends HumanoidMobRenderer<HabitantEntity, PlayerModel<HabitantEntity>> {
   private static final ResourceLocation[] SKINS = buildSkins();
   private static final ResourceLocation SILAS_SKIN = new ResourceLocation("jojo", "textures/entity/habitant/habitant_silas.png");
   private static final ResourceLocation DIEGO_SKIN = new ResourceLocation("jojo", "textures/entity/habitant/diegobrando.png");

   private final PlayerModel<HabitantEntity> classicModel;
   private final PlayerModel<HabitantEntity> slimModel;

   public HabitantRenderer(Context context) {
      super(context, new HabitantPlayerModel(context.bakeLayer(ModelLayers.PLAYER), false), 0.5F);
      this.classicModel = this.model;
      this.slimModel = new HabitantPlayerModel(context.bakeLayer(ModelLayers.PLAYER_SLIM), true);
   }

   private static final class HabitantPlayerModel extends PlayerModel<HabitantEntity> {
      HabitantPlayerModel(ModelPart root, boolean slim) {
         super(root, slim);
      }

      @Override
      public void setupAnim(
         HabitantEntity entity, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw, float headPitch
      ) {
         super.setupAnim(entity, limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch);
         if (entity.isDancing()) {
            float beat = ageInTicks * 0.42F;
            float wave = Mth.sin(beat);
            float cosWave = Mth.cos(beat);
            this.leftArm.xRot = -2.15F + wave * 0.45F;
            this.leftArm.zRot = -0.35F + cosWave * 0.25F;
            this.rightArm.xRot = -2.15F - wave * 0.45F;
            this.rightArm.zRot = 0.35F - cosWave * 0.25F;
            this.leftLeg.xRot = wave * 0.42F;
            this.rightLeg.xRot = -wave * 0.42F;
            this.head.zRot = cosWave * 0.16F;
            this.body.yRot = wave * 0.16F;
            this.hat.copyFrom(this.head);
            this.jacket.copyFrom(this.body);
            this.leftSleeve.copyFrom(this.leftArm);
            this.rightSleeve.copyFrom(this.rightArm);
            this.leftPants.copyFrom(this.leftLeg);
            this.rightPants.copyFrom(this.rightLeg);
         } else if (entity.isDrinking()) {
            this.rightArm.xRot = -1.35F + Mth.sin(ageInTicks * 0.35F) * 0.12F;
            this.rightArm.yRot = -0.35F;
            this.rightSleeve.copyFrom(this.rightArm);
         }
      }
   }

   @Override
   public void render(
      HabitantEntity entity, float entityYaw, float partialTicks, PoseStack poseStack, MultiBufferSource buffer, int packedLight
   ) {
      this.model = entity.isSlimModel() ? this.slimModel : this.classicModel;
      super.render(entity, entityYaw, partialTicks, poseStack, buffer, packedLight);
   }

   @Override
   public ResourceLocation getTextureLocation(HabitantEntity entity) {
      if (entity.isSecretEnemy()) {
         return SILAS_SKIN;
      }
      if (entity.isDiegoRacer()) {
         return DIEGO_SKIN;
      }
      int idx = Mth.clamp(entity.getSkinIndex(), 0, HabitantEntity.SKIN_COUNT - 1);
      return SKINS[idx];
   }

   private static ResourceLocation[] buildSkins() {
      ResourceLocation[] list = new ResourceLocation[HabitantEntity.SKIN_COUNT];
      for (int i = 0; i < list.length; i++) {
         list[i] = new ResourceLocation("jojo", "textures/entity/habitant/habitant_" + i + ".png");
      }
      return list;
   }
}
