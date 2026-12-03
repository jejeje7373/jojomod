package net.arna.jcraft.client.renderer.entity.projectiles;

import lombok.NonNull;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.client.renderer.entity.AbstractEntityRenderer;
import net.arna.jcraft.common.entity.projectile.ScalpelProjectile;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;

public class ScalpelRenderer extends ProjectileRenderer<ScalpelProjectile> {
   public static final String ID = "scalpel";
   private static final RenderType RENDER_TYPE = RenderType.entityTranslucent(JCraft.id("textures/entity/projectiles/%s.png".formatted("scalpel")));

   public ScalpelRenderer(@NonNull Context context) {
      super(context, () -> new AbstractEntityRenderer.EntityAnimator("scalpel"), b -> b.setRenderType(RENDER_TYPE), "scalpel");
      if (context == null) {
         throw new NullPointerException("context is marked non-null but is null");
      }
   }
}
