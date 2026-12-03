package net.samuel.softandwet.fabric.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.UUID;
import mod.azure.azurelib.animation.impl.AzEntityAnimator;
import mod.azure.azurelib.model.AzBone;
import mod.azure.azurelib.render.AzLayerRenderer;
import mod.azure.azurelib.render.AzRendererPipelineContext;
import mod.azure.azurelib.render.entity.AzEntityModelRenderer;
import mod.azure.azurelib.render.entity.AzEntityRendererPipeline;
import net.samuel.softandwet.common.entity.BubbleTrapEntity;
import net.samuel.softandwet.common.entity.HeldCollectBubbleEntity;
import net.samuel.softandwet.common.entity.SoftAndWetBubbleEntity;

public final class SoftAndWetBubbleModelRenderer extends AzEntityModelRenderer<SoftAndWetBubbleEntity> {
   public SoftAndWetBubbleModelRenderer(AzEntityRendererPipeline<SoftAndWetBubbleEntity> pipeline, AzLayerRenderer<UUID, SoftAndWetBubbleEntity> layer) {
      super(pipeline, layer);
   }

   public void render(AzRendererPipelineContext<UUID, SoftAndWetBubbleEntity> context, boolean reRender) {
      SoftAndWetBubbleEntity entity = (SoftAndWetBubbleEntity)context.animatable();
      PoseStack pose = context.poseStack();
      pose.pushPose();
      pose.mulPose(Axis.YP.rotationDegrees(entity.getModelYaw(context.partialTick()) - 90.0F));
      pose.mulPose(Axis.ZP.rotationDegrees(entity.getModelPitch(context.partialTick())));
      if (entity instanceof BubbleTrapEntity || entity.getMode() == SoftAndWetBubbleEntity.Mode.CAPTURED) {
         float scale = entity.getCaptureDiameter() / 2.0F;
         pose.scale(scale, scale, scale);
         pose.translate(0.0, -1.0, 0.0);
      } else if (entity.isCaptureBubble()) {
         float scale = entity.getCaptureDiameter() / 0.9375F;
         pose.scale(scale, scale, scale);
         pose.translate(0.0, -0.9375, 0.0);
      } else if (entity instanceof HeldCollectBubbleEntity || entity.isItemBubble()) {
         pose.scale(2.0F, 2.0F, 2.0F);
         pose.translate(0.0, -0.9375, 0.0);
      }

      if (!reRender) {
         AzEntityAnimator<SoftAndWetBubbleEntity> animator = this.entityRendererPipeline.getRenderer().getAnimator();
         if (animator != null) {
            this.handleAnimation(animator, entity, context.partialTick());
         }
      }

      this.entityRendererPipeline.modelRenderTranslations.set(pose.last().pose());
      if (context.vertexConsumer() != null) {
         context.rendererPipeline().updateAnimatedTextureFrame(entity);

         for (AzBone bone : context.bakedModel().getTopLevelBones()) {
            this.renderRecursively(context, bone, reRender);
         }

         context.rendererPipeline().config().renderEntry(context);
      }

      pose.popPose();
   }
}
