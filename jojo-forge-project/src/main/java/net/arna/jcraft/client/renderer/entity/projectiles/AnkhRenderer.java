package net.arna.jcraft.client.renderer.entity.projectiles;

import lombok.NonNull;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.client.renderer.entity.AbstractEntityRenderer;
import net.arna.jcraft.common.entity.projectile.AnkhProjectile;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraft.core.BlockPos;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

@OnlyIn(Dist.CLIENT)
public class AnkhRenderer extends ProjectileRenderer<AnkhProjectile> {
   public static final String ID = "ankh";
   private static final RenderType RENDER_TYPE = RenderType.eyes(JCraft.id("textures/entity/projectiles/%s.png".formatted("ankh")));

   public AnkhRenderer(@NonNull Context context) {
      super(context, () -> new AbstractEntityRenderer.EntityAnimator("ankh"), b -> b.setRenderType(RENDER_TYPE), "ankh");
      if (context == null) {
         throw new NullPointerException("context is marked non-null but is null");
      }
   }

   public int getBlockLightLevel(@NonNull AnkhProjectile entity, @NonNull BlockPos pos) {
      if (entity == null) {
         throw new NullPointerException("entity is marked non-null but is null");
      } else if (pos == null) {
         throw new NullPointerException("pos is marked non-null but is null");
      } else {
         return 15;
      }
   }
}
