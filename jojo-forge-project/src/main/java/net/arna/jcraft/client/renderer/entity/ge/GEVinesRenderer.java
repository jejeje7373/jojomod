package net.arna.jcraft.client.renderer.entity.ge;

import lombok.NonNull;
import net.arna.jcraft.client.renderer.entity.AbstractEntityRenderer;
import net.arna.jcraft.client.renderer.entity.projectiles.ProjectileRenderer;
import net.arna.jcraft.common.entity.projectile.GEVinesEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;

public class GEVinesRenderer extends ProjectileRenderer<GEVinesEntity> {
   public static final String ID = "gevine";

   public GEVinesRenderer(@NonNull Context context) {
      super(context, () -> new AbstractEntityRenderer.EntityAnimator("gevine"), b -> b.setShadowRadius(1.5F).setPrerenderEntry(contextPipeline -> {
            GEVinesEntity animatable = (GEVinesEntity)contextPipeline.animatable();
            if (animatable.tickCount < 2) {
               contextPipeline.poseStack().scale(0.0F, 0.0F, 0.0F);
            }

            GEVinesEntity.ANIMATION.sendForEntity(animatable);
            return contextPipeline;
         }), "gevine");
      if (context == null) {
         throw new NullPointerException("context is marked non-null but is null");
      }
   }
}
