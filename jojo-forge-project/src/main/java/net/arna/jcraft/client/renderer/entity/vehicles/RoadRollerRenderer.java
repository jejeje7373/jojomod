package net.arna.jcraft.client.renderer.entity.vehicles;

import lombok.NonNull;
import mod.azure.azurelib.animation.controller.AzAnimationController;
import mod.azure.azurelib.animation.controller.AzAnimationControllerContainer;
import mod.azure.azurelib.animation.impl.AzEntityAnimator;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.client.renderer.entity.AbstractEntityRenderer;
import net.arna.jcraft.common.entity.vehicle.RoadRollerEntity;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import org.jetbrains.annotations.NotNull;

@OnlyIn(Dist.CLIENT)
public class RoadRollerRenderer extends AbstractEntityRenderer<RoadRollerEntity> {
   public static final String ID = "road_roller";
   private static final RenderType RENDER_TYPE = RenderType.entityTranslucent(JCraft.id("textures/entity/%s.png".formatted("road_roller")));

   public RoadRollerRenderer(@NonNull Context context) {
      super(context, RoadRollerRenderer.RoadRollerAnimator::new, b -> b.setRenderType(RENDER_TYPE), "road_roller");
      if (context == null) {
         throw new NullPointerException("context is marked non-null but is null");
      }
   }

   public boolean shouldShowName(@NonNull RoadRollerEntity animatable) {
      if (animatable == null) {
         throw new NullPointerException("animatable is marked non-null but is null");
      } else {
         return animatable.shouldShowName() && super.shouldShowName(animatable);
      }
   }

   public static class RoadRollerAnimator extends AzEntityAnimator<RoadRollerEntity> {
      protected static final ResourceLocation ANIMATION = JCraft.id("animations/%s.animation.json".formatted("road_roller"));

      public void registerControllers(@NonNull AzAnimationControllerContainer<RoadRollerEntity> animationControllerContainer) {
         if (animationControllerContainer == null) {
            throw new NullPointerException("animationControllerContainer is marked non-null but is null");
         } else {
            animationControllerContainer.add(AzAnimationController.builder(this, "death").setTransitionLength(0).build(), new AzAnimationController[0]);
            animationControllerContainer.add(AzAnimationController.builder(this, "shake").setTransitionLength(0).build(), new AzAnimationController[0]);
            animationControllerContainer.add(AzAnimationController.builder(this, "movement").setTransitionLength(5).build(), new AzAnimationController[0]);
            animationControllerContainer.add(AzAnimationController.builder(this, "steering").setTransitionLength(5).build(), new AzAnimationController[0]);
            animationControllerContainer.add(AzAnimationController.builder(this, "hit").setTransitionLength(0).build(), new AzAnimationController[0]);
         }
      }

      @NotNull
      public ResourceLocation getAnimationLocation(@NonNull RoadRollerEntity animatable) {
         if (animatable == null) {
            throw new NullPointerException("animatable is marked non-null but is null");
         } else {
            return ANIMATION;
         }
      }
   }
}
