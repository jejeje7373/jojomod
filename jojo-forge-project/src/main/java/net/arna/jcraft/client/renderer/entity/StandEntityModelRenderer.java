package net.arna.jcraft.client.renderer.entity;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.UUID;
import lombok.NonNull;
import mod.azure.azurelib.animation.impl.AzEntityAnimator;
import mod.azure.azurelib.model.AzBone;
import mod.azure.azurelib.render.AzLayerRenderer;
import mod.azure.azurelib.render.AzRendererConfig;
import mod.azure.azurelib.render.AzRendererPipeline;
import mod.azure.azurelib.render.AzRendererPipelineContext;
import mod.azure.azurelib.render.entity.AzEntityModelRenderer;
import mod.azure.azurelib.render.entity.AzEntityRendererPipeline;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.client.renderer.entity.stands.StandEntityRenderer;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

@OnlyIn(Dist.CLIENT)
public class StandEntityModelRenderer<T extends StandEntity<?, ?>> extends AzEntityModelRenderer<T> {
   public StandEntityModelRenderer(@NonNull AzRendererPipeline<UUID, T> entityRendererPipeline, @NonNull AzLayerRenderer<UUID, T> layerRenderer) {
      super((AzEntityRendererPipeline)entityRendererPipeline, layerRenderer);
      if (entityRendererPipeline == null) {
         throw new NullPointerException("entityRendererPipeline is marked non-null but is null");
      } else if (layerRenderer == null) {
         throw new NullPointerException("layerRenderer is marked non-null but is null");
      }
   }

   public void render(@NonNull AzRendererPipelineContext<UUID, T> pc, boolean isReRender) {
      if (pc == null) {
         throw new NullPointerException("pc is marked non-null but is null");
      } else {
         T animatable = (T)pc.animatable();
         float partialTick = pc.partialTick();
         if (!(StandEntityRenderer.getAlpha(animatable, partialTick) <= 0.0F)) {
            PoseStack poseStack = pc.poseStack();
            poseStack.pushPose();
            float lerpBodyRot = getStandLerpRot(animatable, partialTick);
            if (animatable.getPose() == Pose.SLEEPING) {
               Direction bedDirection = animatable.getBedOrientation();
               if (bedDirection != null) {
                  float eyePosOffset = animatable.getEyeHeight(Pose.STANDING) - 0.1F;
                  poseStack.translate((float)(-bedDirection.getStepX()) * eyePosOffset, 0.0F, (float)(-bedDirection.getStepZ()) * eyePosOffset);
               }
            }

            float nativeScale = animatable.getScale();
            float ageInTicks = (float)animatable.tickCount + partialTick;
            poseStack.scale(nativeScale, nativeScale, nativeScale);
            this.applyRotations(animatable, poseStack, ageInTicks, lerpBodyRot, partialTick, nativeScale);
            if (!isReRender) {
               AzEntityAnimator<T> animator = this.entityRendererPipeline.getRenderer().getAnimator();
               if (animator != null) {
                  this.handleAnimation(animator, animatable, pc.partialTick());
               }
            }

            this.entityRendererPipeline.modelRenderTranslations.set(poseStack.last().pose());
            if (pc.vertexConsumer() != null) {
               pc.rendererPipeline().updateAnimatedTextureFrame(animatable);

               for (AzBone bone : pc.bakedModel().getTopLevelBones()) {
                  this.renderRecursively(pc, bone, isReRender);
               }

               AzRendererConfig<UUID, T> config = pc.rendererPipeline().config();
               config.renderEntry(pc);
            }

            poseStack.popPose();
         }
      }
   }

   protected static <T extends StandEntity<?, ?>> float getStandLerpRot(@NonNull T animatable, float partialTick) {
      if (animatable == null) {
         throw new NullPointerException("animatable is marked non-null but is null");
      } else {
         LivingEntity user = animatable.getUser();
         boolean hasUser = user != null;
         return hasUser && !animatable.isRemote()
            ? Mth.rotLerp(partialTick, user.yHeadRotO, user.yHeadRot)
            : Mth.rotLerp(partialTick, animatable.yBodyRotO, animatable.yBodyRot);
      }
   }
}
