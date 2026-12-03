package net.arna.jcraft.client.renderer.entity.stands;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.UUID;
import lombok.NonNull;
import mod.azure.azurelib.model.AzBone;
import mod.azure.azurelib.render.AzRendererPipelineContext;
import net.arna.jcraft.api.registry.JStandTypeRegistry;
import net.arna.jcraft.api.stand.StandType;
import net.arna.jcraft.client.renderer.entity.AbstractEntityRenderer;
import net.arna.jcraft.common.entity.stand.WhiteSnakeEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ShieldItem;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

@OnlyIn(Dist.CLIENT)
public class WhiteSnakeRenderer extends StandEntityRenderer<WhiteSnakeEntity> {
   public WhiteSnakeRenderer(@NonNull Context context) {
      super(
         context, b -> b.addRenderLayer(new WhiteSnakeRenderer.WhiteSnakeHandItemsRenderLayer()), (StandType)JStandTypeRegistry.WHITE_SNAKE.get(), -0.1F, -0.1F
      );
      if (context == null) {
         throw new NullPointerException("context is marked non-null but is null");
      }
   }

   private static class WhiteSnakeHandItemsRenderLayer extends AbstractEntityRenderer.HandItemsRenderLayer<WhiteSnakeEntity> {
      protected void renderItemForBone(AzRendererPipelineContext<UUID, WhiteSnakeEntity> context, AzBone bone, ItemStack itemStack, WhiteSnakeEntity animatable) {
         PoseStack poseStack = context.poseStack();
         poseStack.mulPose(Axis.XP.rotationDegrees(bone.getRotX() - 90.0F));
         poseStack.mulPose(Axis.ZP.rotationDegrees(bone.getRotZ() - 90.0F));
         if (itemStack == this.mainHandItem) {
            poseStack.mulPose(Axis.XP.rotationDegrees(-90.0F));
            if (itemStack.getItem() instanceof ShieldItem) {
               poseStack.translate(0.0, 0.125, -0.25);
            }
         } else if (itemStack == this.offHandItem) {
            poseStack.mulPose(Axis.XP.rotationDegrees(-90.0F));
            if (itemStack.getItem() instanceof ShieldItem) {
               poseStack.translate(0.0, 0.125, 0.25);
               poseStack.mulPose(Axis.YP.rotationDegrees(180.0F));
            }
         }

         super.superRenderItemForBone(context, bone, itemStack, animatable);
      }

      protected float getItemAlpha(AzRendererPipelineContext<UUID, WhiteSnakeEntity> context, WhiteSnakeEntity animatable) {
         return StandEntityRenderer.getItemRenderAlpha(animatable, context.partialTick());
      }
   }
}
