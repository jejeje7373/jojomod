package net.arna.jcraft.client.renderer.entity.projectiles;

import lombok.NonNull;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.client.renderer.entity.AbstractEntityRenderer;
import net.arna.jcraft.common.entity.projectile.BubbleProjectile;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

@OnlyIn(Dist.CLIENT)
public class BubbleRenderer extends ProjectileRenderer<BubbleProjectile> {
   public static final String ID = "bubble";
   private static final RenderType RENDER_TYPE = RenderType.entityTranslucent(JCraft.id("textures/entity/projectiles/%s.png".formatted("bubble")));

   public BubbleRenderer(@NonNull Context context) {
      super(context, () -> new AbstractEntityRenderer.EntityAnimator("bubble"), b -> b.setRenderType(RENDER_TYPE).setPrerenderEntry(pc -> {
            pc.setAlpha(Mth.fastInvCubeRoot((float)JUtils.nullSafeDistanceSqr(Minecraft.getInstance().player, (Entity)pc.animatable())));
            return pc;
         }), "bubble");
      if (context == null) {
         throw new NullPointerException("context is marked non-null but is null");
      }
   }
}
