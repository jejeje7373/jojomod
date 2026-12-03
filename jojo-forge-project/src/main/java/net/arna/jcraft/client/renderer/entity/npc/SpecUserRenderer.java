package net.arna.jcraft.client.renderer.entity.npc;

import lombok.NonNull;
import mod.azure.azurelib.animation.controller.AzAnimationController;
import mod.azure.azurelib.animation.controller.AzAnimationControllerContainer;
import mod.azure.azurelib.model.AzBakedModel;
import mod.azure.azurelib.model.AzBone;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.spec.SpecUserMob;
import net.arna.jcraft.client.renderer.entity.AbstractEntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraft.resources.ResourceLocation;

public class SpecUserRenderer<T extends SpecUserMob> extends AbstractEntityRenderer<T> {
   protected static final ResourceLocation GENERIC_ANIMATIONS = JCraft.id("animations/spec/spec_user.animation.json");

   public SpecUserRenderer(@NonNull Context context, @NonNull ResourceLocation model, @NonNull ResourceLocation texture) {
      super(
         context,
         () -> new SpecUserRenderer.SpecUserAnimator(GENERIC_ANIMATIONS),
         b -> b.addRenderLayer(new AbstractEntityRenderer.HandItemsRenderLayer<>()).setRenderEntry(pc -> {
               ((SpecUserMob)pc.animatable()).updateAnimations();
               return pc;
            }),
         model,
         texture
      );
      if (context == null) {
         throw new NullPointerException("context is marked non-null but is null");
      } else if (model == null) {
         throw new NullPointerException("model is marked non-null but is null");
      } else if (texture == null) {
         throw new NullPointerException("texture is marked non-null but is null");
      }
   }

   private static class SpecUserAnimator<T extends SpecUserMob> extends AbstractEntityRenderer.EntityAnimator<T> {
      public SpecUserAnimator(@NonNull ResourceLocation animation) {
         super(animation);
         if (animation == null) {
            throw new NullPointerException("animation is marked non-null but is null");
         }
      }

      @Override
      public void registerControllers(@NonNull AzAnimationControllerContainer<T> animationControllerContainer) {
         if (animationControllerContainer == null) {
            throw new NullPointerException("animationControllerContainer is marked non-null but is null");
         } else {
            animationControllerContainer.add(AzAnimationController.builder(this, "movement").setTransitionLength(0).build(), new AzAnimationController[0]);
            animationControllerContainer.add(
               AzAnimationController.builder(this, "base_controller").setTransitionLength(0).build(), new AzAnimationController[0]
            );
         }
      }

      public void setCustomAnimations(T animatable, float partialTicks) {
         AzBakedModel model = this.context().boneCache().getBakedModel();
         AzBone head = model.getBoneOrNull("head");
         if (head != null) {
            head.setRotX(-animatable.getXRot() * 0.017453292F);
            head.setRotY((animatable.getYRot() - animatable.getViewYRot(partialTicks)) * 0.017453292F);
         }
      }
   }
}
