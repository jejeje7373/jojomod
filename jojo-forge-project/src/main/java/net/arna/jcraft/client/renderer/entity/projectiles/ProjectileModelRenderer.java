package net.arna.jcraft.client.renderer.entity.projectiles;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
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
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

@OnlyIn(Dist.CLIENT)
public class ProjectileModelRenderer<T extends AbstractArrow> extends AzEntityModelRenderer<T> {
   public ProjectileModelRenderer(@NonNull AzEntityRendererPipeline<T> pipeline, @NonNull AzLayerRenderer<UUID, T> layerRenderer) {
      super(pipeline, layerRenderer);
      if (pipeline == null) {
         throw new NullPointerException("pipeline is marked non-null but is null");
      } else if (layerRenderer == null) {
         throw new NullPointerException("layerRenderer is marked non-null but is null");
      }
   }

   public static void lookAt(PoseStack poseStack, AbstractArrow animatable, float partialTick) {
      float yaw = Mth.lerp(partialTick, animatable.yRotO, animatable.getYRot());
      float pitch = Mth.lerp(partialTick, animatable.xRotO, animatable.getXRot());
      if (animatable.noPhysics) {
         yaw += 180.0F;
      }

      poseStack.mulPose(Axis.YP.rotationDegrees(yaw - 90.0F));
      poseStack.mulPose(Axis.ZP.rotationDegrees(pitch));
   }

   public static void faceRotationInverted(PoseStack poseStack, Entity animatable, float partialTick) {
      float yaw = Mth.lerp(partialTick, animatable.yRotO, animatable.getYRot()) - 90.0F;
      float pitch = Mth.lerp(partialTick, animatable.xRotO, animatable.getXRot());
      poseStack.mulPose(Axis.YN.rotationDegrees(yaw));
      poseStack.mulPose(Axis.ZP.rotationDegrees(pitch));
   }

   public void render(@NonNull AzRendererPipelineContext<UUID, T> pc, boolean isReRender) {
      if (pc == null) {
         throw new NullPointerException("pc is marked non-null but is null");
      } else {
         T animatable = (T)pc.animatable();
         float partialTick = pc.partialTick();
         PoseStack poseStack = pc.poseStack();
         poseStack.pushPose();
         lookAt(poseStack, animatable, partialTick);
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
