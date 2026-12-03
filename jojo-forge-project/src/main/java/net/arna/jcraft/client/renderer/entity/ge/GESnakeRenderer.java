package net.arna.jcraft.client.renderer.entity.ge;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.UUID;
import lombok.NonNull;
import mod.azure.azurelib.animation.controller.AzAnimationController;
import mod.azure.azurelib.animation.controller.AzAnimationControllerContainer;
import mod.azure.azurelib.model.AzBone;
import mod.azure.azurelib.render.AzRendererPipelineContext;
import mod.azure.azurelib.render.layer.AzBlockAndItemLayer;
import net.arna.jcraft.client.renderer.entity.AbstractEntityRenderer;
import net.arna.jcraft.common.entity.GESnakeEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ShieldItem;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

@OnlyIn(Dist.CLIENT)
public class GESnakeRenderer extends AbstractEntityRenderer<GESnakeEntity> {
   private static final String ID = "gesnake";

   public GESnakeRenderer(@NonNull Context context) {
      super(
         context,
         () -> new GESnakeRenderer.SnakeAnimator("gesnake"),
         b -> b.addRenderLayer(new GESnakeRenderer.GESnakeRendererLayer()).setPrerenderEntry(pc -> {
               GESnakeEntity snake = (GESnakeEntity)pc.animatable();
               if (snake.moveAnalysis.isMoving()) {
                  GESnakeEntity.MOVE.sendForEntity(snake);
               }

               return pc;
            }),
         "gesnake"
      );
      if (context == null) {
         throw new NullPointerException("context is marked non-null but is null");
      }
   }

   protected static class GESnakeRendererLayer extends AzBlockAndItemLayer<UUID, GESnakeEntity> {
      protected ItemStack mainHandItem;

      public void preRender(AzRendererPipelineContext<UUID, GESnakeEntity> context) {
         super.preRender(context);
         this.mainHandItem = ((GESnakeEntity)context.animatable()).getItemBySlot(EquipmentSlot.MAINHAND);
      }

      public ItemStack itemStackForBone(AzBone bone, GESnakeEntity animatable) {
         return bone.getName().equals("body") ? this.mainHandItem : null;
      }

      protected void renderItemForBone(AzRendererPipelineContext<UUID, GESnakeEntity> context, AzBone bone, ItemStack itemStack, GESnakeEntity animatable) {
         PoseStack poseStack = context.poseStack();
         if (itemStack == this.mainHandItem) {
            poseStack.mulPose(Axis.XP.rotationDegrees(-90.0F));
            if (itemStack.getItem() instanceof ShieldItem) {
               poseStack.translate(0.0, 0.125, -0.25);
            }
         }

         super.renderItemForBone(context, bone, itemStack, animatable);
      }
   }

   protected static class SnakeAnimator extends AbstractEntityRenderer.EntityAnimator<GESnakeEntity> {
      public SnakeAnimator(@NonNull String id) {
         super(id);
         if (id == null) {
            throw new NullPointerException("id is marked non-null but is null");
         }
      }

      @Override
      public void registerControllers(@NonNull AzAnimationControllerContainer<GESnakeEntity> animationControllerContainer) {
         if (animationControllerContainer == null) {
            throw new NullPointerException("animationControllerContainer is marked non-null but is null");
         } else {
            animationControllerContainer.add(
               AzAnimationController.builder(this, "movement_controller").setTransitionLength(5).build(), new AzAnimationController[0]
            );
            animationControllerContainer.add(
               AzAnimationController.builder(this, "attack_controller").setTransitionLength(0).build(), new AzAnimationController[0]
            );
         }
      }
   }
}
