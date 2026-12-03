package net.arna.jcraft.client.renderer.entity;

import lombok.NonNull;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.common.entity.projectile.SandTornadoEntity;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

@OnlyIn(Dist.CLIENT)
public class SandTornadoRenderer extends AbstractEntityRenderer<SandTornadoEntity> {
   public static final String ID = "sandtornado";
   private static final RenderType RENDER_TYPE = RenderType.entityTranslucent(JCraft.id("textures/entity/%s.png".formatted("sandtornado")));

   public SandTornadoRenderer(@NonNull Context context) {
      super(context, () -> new AbstractEntityRenderer.EntityAnimator("sandtornado"), b -> b.setShadowRadius(1.1F).setRenderType(RENDER_TYPE), "sandtornado");
      if (context == null) {
         throw new NullPointerException("context is marked non-null but is null");
      }
   }

   public boolean shouldShowName(@NonNull SandTornadoEntity animatable) {
      if (animatable == null) {
         throw new NullPointerException("animatable is marked non-null but is null");
      } else {
         return false;
      }
   }
}
