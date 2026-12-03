package net.arna.jcraft.client.renderer.features;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.arna.jcraft.platform.JComponentPlatformUtils;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;

public class ArmoredMoveFeatureRenderer<T extends LivingEntity, M extends EntityModel<T>> extends RenderLayer<T, M> {
   public ArmoredMoveFeatureRenderer(Context context, LivingEntityRenderer<T, M> entityRenderer) {
      super(entityRenderer);
   }

   public void render(
      PoseStack matrixStack,
      MultiBufferSource vertexConsumers,
      int light,
      T entity,
      float limbAngle,
      float limbDistance,
      float tickDelta,
      float animationProgress,
      float headYaw,
      float headPitch
   ) {
      if (!entity.isInvisible()) {
         float armoredHitTicks = (float)JComponentPlatformUtils.getMiscData(entity).getArmoredHitTicks();
         float flashTime = Mth.lerp(1.0F - tickDelta, armoredHitTicks - 1.0F, armoredHitTicks) / 10.0F;
         if (!(flashTime <= 0.0F)) {
            M model = (M)this.getParentModel();
            VertexConsumer vertexConsumer = vertexConsumers.getBuffer(RenderType.lightning());
            matrixStack.pushPose();
            float s = 0.75F + flashTime - flashTime * flashTime * flashTime * flashTime;
            matrixStack.scale(s, s, s);
            model.renderToBuffer(matrixStack, vertexConsumer, 255, OverlayTexture.NO_OVERLAY, 1.0F, 0.5F + flashTime / 2.0F, flashTime, flashTime);
            matrixStack.popPose();
         }
      }
   }
}
