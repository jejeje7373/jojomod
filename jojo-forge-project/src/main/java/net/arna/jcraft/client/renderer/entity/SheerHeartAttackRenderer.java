package net.arna.jcraft.client.renderer.entity;

import net.arna.jcraft.JCraft;
import net.arna.jcraft.common.entity.SheerHeartAttackEntity;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

@OnlyIn(Dist.CLIENT)
public class SheerHeartAttackRenderer extends AbstractEntityRenderer<SheerHeartAttackEntity> {
   public static final String ID = "sha";
   private static final RenderType RENDER_TYPE = RenderType.entityTranslucent(JCraft.id("textures/entity/%s.png".formatted("sha")));

   public SheerHeartAttackRenderer(Context context) {
      super(context, () -> new AbstractEntityRenderer.EntityAnimator("sha"), b -> b.setRenderType(RENDER_TYPE).setScale(0.5F), "sha");
   }
}
