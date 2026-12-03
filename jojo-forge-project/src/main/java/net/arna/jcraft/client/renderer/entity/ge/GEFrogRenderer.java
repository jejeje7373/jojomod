package net.arna.jcraft.client.renderer.entity.ge;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import lombok.NonNull;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.FrogRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.animal.frog.Frog;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

@OnlyIn(Dist.CLIENT)
public class GEFrogRenderer extends FrogRenderer {
   private final ItemInHandRenderer heldItemRenderer;

   public GEFrogRenderer(Context context) {
      super(context);
      this.heldItemRenderer = context.getItemInHandRenderer();
   }

   public void render(Frog frogEntity, float f, float g, PoseStack matrixStack, @NonNull MultiBufferSource vertexConsumerProvider, int i) {
      if (vertexConsumerProvider == null) {
         throw new NullPointerException("vertexConsumerProvider is marked non-null but is null");
      } else {
         matrixStack.pushPose();
         matrixStack.translate(0.0, 0.4, 0.0);
         matrixStack.mulPose(Axis.YN.rotationDegrees(frogEntity.getYRot()));
         ItemStack itemStack = frogEntity.getItemBySlot(EquipmentSlot.MAINHAND);
         this.heldItemRenderer.renderItem(frogEntity, itemStack, ItemDisplayContext.GROUND, false, matrixStack, vertexConsumerProvider, i);
         matrixStack.popPose();
         super.render(frogEntity, f, g, matrixStack, vertexConsumerProvider, i);
      }
   }
}
