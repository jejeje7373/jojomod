package net.arna.jcraft.client.renderer.entity.ge;

import lombok.NonNull;
import net.arna.jcraft.client.renderer.entity.AbstractEntityRenderer;
import net.arna.jcraft.client.renderer.entity.projectiles.ProjectileRenderer;
import net.arna.jcraft.common.entity.projectile.GETreeEntity;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import org.jetbrains.annotations.NotNull;

public class GETreeRenderer extends ProjectileRenderer<GETreeEntity> {
   public static final String ID = "getree";

   public GETreeRenderer(@NonNull Context context) {
      super(context, () -> new AbstractEntityRenderer.EntityAnimator("getree"), b -> b.setShadowRadius(2.5F).setPrerenderEntry(contextPipeline -> {
            GETreeEntity animatable = (GETreeEntity)contextPipeline.animatable();
            if (animatable.tickCount < 2) {
               contextPipeline.poseStack().scale(0.0F, 0.0F, 0.0F);
            }

            GETreeEntity.ANIMATION.sendForEntity(animatable);
            return contextPipeline;
         }), "getree");
      if (context == null) {
         throw new NullPointerException("context is marked non-null but is null");
      }
   }

   public boolean shouldRender(GETreeEntity entity, @NotNull Frustum frustum, double x, double y, double z) {
      return entity.tickCount > 2 && super.shouldRender(entity, frustum, x, y, z);
   }
}
