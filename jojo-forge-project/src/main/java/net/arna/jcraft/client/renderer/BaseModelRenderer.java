package net.arna.jcraft.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.UUID;
import lombok.NonNull;
import mod.azure.azurelib.animation.impl.AzEntityAnimator;
import mod.azure.azurelib.model.AzBakedModel;
import mod.azure.azurelib.model.AzBone;
import mod.azure.azurelib.render.AzLayerRenderer;
import mod.azure.azurelib.render.AzRendererConfig;
import mod.azure.azurelib.render.AzRendererPipelineContext;
import mod.azure.azurelib.render.entity.AzEntityModelRenderer;
import mod.azure.azurelib.render.entity.AzEntityRendererPipeline;
import net.minecraft.world.entity.Entity;

public class BaseModelRenderer<T extends Entity> extends AzEntityModelRenderer<T> {
   public BaseModelRenderer(@NonNull AzEntityRendererPipeline<T> pipeline, @NonNull AzLayerRenderer<UUID, T> layerRenderer) {
      super(pipeline, layerRenderer);
      if (pipeline == null) {
         throw new NullPointerException("pipeline is marked non-null but is null");
      } else if (layerRenderer == null) {
         throw new NullPointerException("layerRenderer is marked non-null but is null");
      }
   }

   public void render(@NonNull AzRendererPipelineContext<UUID, T> pc, boolean isReRender) {
      if (pc == null) {
         throw new NullPointerException("pc is marked non-null but is null");
      } else {
         T animatable = (T)pc.animatable();
         PoseStack poseStack = pc.poseStack();
         poseStack.pushPose();
         this.midRender(pc);
         if (!isReRender) {
            AzEntityAnimator<T> animator = this.entityRendererPipeline.getRenderer().getAnimator();
            if (animator != null) {
               this.handleAnimation(animator, animatable, pc.partialTick());
            }
         }

         this.entityRendererPipeline.modelRenderTranslations.set(poseStack.last().pose());
         if (pc.vertexConsumer() != null) {
            AzBakedModel model = pc.bakedModel();
            pc.rendererPipeline().updateAnimatedTextureFrame(animatable);

            for (AzBone bone : model.getTopLevelBones()) {
               this.renderRecursively(pc, bone, isReRender);
            }

            AzRendererConfig<UUID, T> config = pc.rendererPipeline().config();
            config.renderEntry(pc);
         }

         poseStack.popPose();
      }
   }

   protected void midRender(@NonNull AzRendererPipelineContext<UUID, T> pc) {
      if (pc == null) {
         throw new NullPointerException("pc is marked non-null but is null");
      }
   }
}
