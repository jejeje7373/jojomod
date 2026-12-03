package net.arna.jcraft.client.renderer.entity;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import lombok.NonNull;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.client.model.entity.StandMeteorModel;
import net.arna.jcraft.common.entity.StandMeteorEntity;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

@OnlyIn(Dist.CLIENT)
public class StandMeteorRenderer extends MobRenderer<StandMeteorEntity, StandMeteorModel> {
   public static final ModelLayerLocation STAND_METEOR_LAYER = new ModelLayerLocation(JCraft.id("stand_meteor"), "main");

   public StandMeteorRenderer(Context context) {
      super(context, new StandMeteorModel(context.bakeLayer(STAND_METEOR_LAYER)), 0.2F);
   }

   public void render(
      @NonNull StandMeteorEntity entity, float entityYaw, float partialTicks, @NonNull PoseStack poseStack, @NonNull MultiBufferSource buffer, int packedLight
   ) {
      if (entity == null) {
         throw new NullPointerException("entity is marked non-null but is null");
      } else if (poseStack == null) {
         throw new NullPointerException("poseStack is marked non-null but is null");
      } else if (buffer == null) {
         throw new NullPointerException("buffer is marked non-null but is null");
      } else {
         poseStack.pushPose();
         poseStack.mulPose(Axis.XP.rotationDegrees((float)entity.tickCount + partialTicks));
         poseStack.mulPose(Axis.YP.rotationDegrees((float)entity.tickCount + partialTicks));
         super.render(entity, entityYaw, partialTicks, poseStack, buffer, packedLight);
         poseStack.popPose();
      }
   }

   @NonNull
   public ResourceLocation getTextureLocation(@NonNull StandMeteorEntity entity) {
      if (entity == null) {
         throw new NullPointerException("entity is marked non-null but is null");
      } else {
         return JCraft.id("textures/entity/stand_meteor.png");
      }
   }
}
