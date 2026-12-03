package net.arna.jcraft.client.renderer.entity.stands;

import lombok.NonNull;
import mod.azure.azurelib.animation.controller.AzAnimationController;
import mod.azure.azurelib.animation.controller.AzAnimationControllerContainer;
import mod.azure.azurelib.render.entity.AzEntityRendererConfig;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.registry.JStandTypeRegistry;
import net.arna.jcraft.api.stand.StandType;
import net.arna.jcraft.client.renderer.entity.StandEntityModelRenderer;
import net.arna.jcraft.client.renderer.entity.layer.STWGlowLayer;
import net.arna.jcraft.common.entity.stand.ShadowTheWorldEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraft.resources.ResourceLocation;

public class ShadowTheWorldRenderer extends StandEntityRenderer<ShadowTheWorldEntity> {
   private ShadowTheWorldRenderer(@NonNull Context context, @NonNull StandType type) {
      super(context, type);
      if (context == null) {
         throw new NullPointerException("context is marked non-null but is null");
      } else if (type == null) {
         throw new NullPointerException("type is marked non-null but is null");
      }
   }

   public static StandEntityRenderer<ShadowTheWorldEntity> of(@NonNull Context context) {
      if (context == null) {
         throw new NullPointerException("context is marked non-null but is null");
      } else {
         StandType type = (StandType)JStandTypeRegistry.SHADOW_THE_WORLD.get();
         String id = type.getId().getPath();
         ResourceLocation animation = JCraft.id("animations/%s.animation.json".formatted(id));
         ResourceLocation model = type.getId().withPath("geo/%s.geo.json".formatted(id));
         ResourceLocation texture = getTextureLocation(type);
         return StandEntityRenderer.of(
            AzEntityRendererConfig.<ShadowTheWorldEntity>builder(model, texture)
               .addRenderLayer(new StandEntityRenderer.StandHandItemsRenderLayer<>())
               .addRenderLayer(new STWGlowLayer())
               .setAnimatorProvider(() -> new ShadowTheWorldRenderer.STWAnimator(animation, false, false, -0.17453292F, -0.17453292F, 90.0F))
               .setModelRenderer((pc, layer) -> new StandEntityModelRenderer<>(pc, layer))
               .setRenderType(renderType())
               .setPrerenderEntry(preRenderEntry())
               .build(),
            context
         );
      }
   }

   private static class STWAnimator extends StandEntityRenderer.StandAnimator<ShadowTheWorldEntity> {
      public STWAnimator(
         @NonNull ResourceLocation animation, boolean flipBody, boolean flipHead, float torsoPitchOffset, float headPitchOffset, float velInfluence
      ) {
         super(animation, flipBody, flipHead, torsoPitchOffset, headPitchOffset, velInfluence);
         if (animation == null) {
            throw new NullPointerException("animation is marked non-null but is null");
         }
      }

      @Override
      public void registerControllers(@NonNull AzAnimationControllerContainer<ShadowTheWorldEntity> animationControllerContainer) {
         if (animationControllerContainer == null) {
            throw new NullPointerException("animationControllerContainer is marked non-null but is null");
         } else {
            animationControllerContainer.add(AzAnimationController.builder(this, "desummon").setTransitionLength(0).build(), new AzAnimationController[0]);
            super.registerControllers(animationControllerContainer);
         }
      }
   }
}
