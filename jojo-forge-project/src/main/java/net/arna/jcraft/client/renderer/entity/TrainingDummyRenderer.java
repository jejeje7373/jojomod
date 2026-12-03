package net.arna.jcraft.client.renderer.entity;

import com.mojang.blaze3d.vertex.PoseStack;
import lombok.NonNull;
import net.arna.jcraft.common.entity.TrainingDummyEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

@OnlyIn(Dist.CLIENT)
public class TrainingDummyRenderer extends AbstractEntityRenderer<TrainingDummyEntity> {
   public static final String ID = "training_dummy";

   public TrainingDummyRenderer(@NonNull Context context) {
      super(context, () -> new AbstractEntityRenderer.EntityAnimator("training_dummy"), "training_dummy");
      if (context == null) {
         throw new NullPointerException("context is marked non-null but is null");
      }
   }

   public void render(
      TrainingDummyEntity entity, float entityYaw, float partialTick, @NonNull PoseStack poseStack, @NonNull MultiBufferSource bufferSource, int packedLight
   ) {
      if (poseStack == null) {
         throw new NullPointerException("poseStack is marked non-null but is null");
      } else if (bufferSource == null) {
         throw new NullPointerException("bufferSource is marked non-null but is null");
      } else if (!entity.isInvisible()) {
         super.render(entity, entityYaw, partialTick, poseStack, bufferSource, packedLight);
      }
   }

   public boolean shouldRender(TrainingDummyEntity entity, @NonNull Frustum frustum, double camX, double camY, double camZ) {
      if (frustum == null) {
         throw new NullPointerException("frustum is marked non-null but is null");
      } else {
         return !entity.isInvisible() && super.shouldRender(entity, frustum, camX, camY, camZ);
      }
   }

   public boolean shouldShowName(TrainingDummyEntity entity) {
      return false;
   }
}
