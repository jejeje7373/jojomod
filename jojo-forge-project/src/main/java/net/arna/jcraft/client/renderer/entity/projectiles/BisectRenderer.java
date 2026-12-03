package net.arna.jcraft.client.renderer.entity.projectiles;

import lombok.NonNull;
import net.arna.jcraft.client.renderer.entity.AbstractEntityRenderer;
import net.arna.jcraft.common.entity.projectile.BisectProjectile;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;

public class BisectRenderer extends ProjectileRenderer<BisectProjectile> {
   public static final String ID = "bisect";

   public BisectRenderer(@NonNull Context context) {
      super(context, BisectRenderer.BisectAnimator::new, "bisect");
      if (context == null) {
         throw new NullPointerException("context is marked non-null but is null");
      }
   }

   public static class BisectAnimator extends AbstractEntityRenderer.EntityAnimator<BisectProjectile> {
      public BisectAnimator() {
         super("bisect");
      }

      public void setCustomAnimations(@NonNull BisectProjectile animatable, float partialTicks) {
         if (animatable == null) {
            throw new NullPointerException("animatable is marked non-null but is null");
         } else {
            super.setCustomAnimations(animatable, partialTicks);
            this.context().boneCache().getBakedModel().getBone("base").ifPresent(base -> {
               float scale = animatable.getScale();
               base.setScaleX(scale);
               if (scale < 0.5F) {
                  base.setScaleZ(scale);
               }
            });
         }
      }
   }
}
