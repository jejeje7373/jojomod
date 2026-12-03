package com.jojo.mod.client.renderer;

import com.jojo.mod.client.model.StandArrowModel;
import com.jojo.mod.item.StandArrowItem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import software.bernie.geckolib.renderer.GeoItemRenderer;

public final class StandArrowRenderer extends GeoItemRenderer<StandArrowItem> {
   private static final ResourceLocation GUI_ICON_TEXTURE = new ResourceLocation("jojo", "textures/item/stand_arrow.png");

   public StandArrowRenderer() {
      super(new StandArrowModel());
   }

   public void renderByItem(
      ItemStack stack, ItemDisplayContext displayContext, PoseStack poseStack, MultiBufferSource bufferSource, int packedLight, int packedOverlay
   ) {
      poseStack.pushPose();
      if (displayContext == ItemDisplayContext.GUI) {
         renderGuiIcon(poseStack, bufferSource);
      } else {
         super.renderByItem(stack, displayContext, poseStack, bufferSource, packedLight, packedOverlay);
      }

      poseStack.popPose();
   }

   private static void renderGuiIcon(PoseStack poseStack, MultiBufferSource bufferSource) {
      VertexConsumer consumer = bufferSource.getBuffer(RenderType.entityTranslucent(GUI_ICON_TEXTURE));
      Matrix4f pose = poseStack.last().pose();
      Matrix3f normal = poseStack.last().normal();
      float z = 0.5F;
      vertex(consumer, pose, normal, 0.0F, 1.0F, z, 0.0F, 0.0F);
      vertex(consumer, pose, normal, 1.0F, 1.0F, z, 1.0F, 0.0F);
      vertex(consumer, pose, normal, 1.0F, 0.0F, z, 1.0F, 1.0F);
      vertex(consumer, pose, normal, 0.0F, 0.0F, z, 0.0F, 1.0F);
   }

   private static void vertex(VertexConsumer consumer, Matrix4f pose, Matrix3f normal, float x, float y, float z, float u, float v) {
      consumer.vertex(pose, x, y, z)
         .color(255, 255, 255, 255)
         .uv(u, v)
         .overlayCoords(OverlayTexture.NO_OVERLAY)
         .uv2(15728880)
         .normal(normal, 0.0F, 0.0F, 1.0F)
         .endVertex();
   }
}
