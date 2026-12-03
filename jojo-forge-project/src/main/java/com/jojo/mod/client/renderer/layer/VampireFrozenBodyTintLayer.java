package com.jojo.mod.client.renderer.layer;

import com.jojo.mod.client.effect.VampireFrozenClientEffects;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.LivingEntity;

public final class VampireFrozenBodyTintLayer<T extends LivingEntity, M extends EntityModel<T>> extends RenderLayer<T, M> {
   private static final float FREEZER_BODY_RED = 0.88F;
   private static final float FREEZER_BODY_GREEN = 0.98F;
   private static final float FREEZER_BODY_BLUE = 1.0F;

   public VampireFrozenBodyTintLayer(RenderLayerParent<T, M> parent) {
      super(parent);
   }

   public void render(
      PoseStack poseStack,
      MultiBufferSource bufferSource,
      int packedLight,
      T entity,
      float limbSwing,
      float limbSwingAmount,
      float partialTick,
      float ageInTicks,
      float netHeadYaw,
      float headPitch
   ) {
      if (VampireFrozenClientEffects.shouldRenderLayerFallback() && VampireFrozenClientEffects.isFrozen(entity.getId()) && !entity.isInvisible()) {
         VertexConsumer consumer = bufferSource.getBuffer(RenderType.entityCutoutNoCull(VampireFrozenClientEffects.BODY_TINT_TEXTURE));
         this.getParentModel().renderToBuffer(poseStack, consumer, packedLight, OverlayTexture.NO_OVERLAY, 0.88F, 0.98F, 1.0F, 1.0F);
      }
   }
}
