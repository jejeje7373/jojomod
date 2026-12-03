package net.arna.jcraft.client.renderer.entity.projectiles;

import lombok.NonNull;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.client.renderer.entity.AbstractEntityRenderer;
import net.arna.jcraft.common.entity.projectile.LaserProjectile;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

@OnlyIn(Dist.CLIENT)
public class LaserProjectileRenderer extends ProjectileRenderer<LaserProjectile> {
   public static final String ID = "laser";
   private static final RenderType RENDER_TYPE = RenderType.entityTranslucent(JCraft.id("textures/entity/projectiles/%s.png".formatted("laser")));

   public LaserProjectileRenderer(@NonNull Context context) {
      super(context, () -> new AbstractEntityRenderer.EntityAnimator("laser"), b -> b.setRenderType(RENDER_TYPE), "laser");
      if (context == null) {
         throw new NullPointerException("context is marked non-null but is null");
      }
   }
}
