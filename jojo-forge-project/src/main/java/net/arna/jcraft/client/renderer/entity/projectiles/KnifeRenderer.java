package net.arna.jcraft.client.renderer.entity.projectiles;

import lombok.NonNull;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.client.renderer.entity.AbstractEntityRenderer;
import net.arna.jcraft.common.entity.projectile.KnifeProjectile;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LightLayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

@OnlyIn(Dist.CLIENT)
public class KnifeRenderer extends ProjectileRenderer<KnifeProjectile> {
   public static final String ID = "knife";
   private static final RenderType RENDER_TYPE = RenderType.entityTranslucent(JCraft.id("textures/entity/projectiles/%s.png".formatted("knife")));

   public KnifeRenderer(@NonNull Context context) {
      super(context, () -> new AbstractEntityRenderer.EntityAnimator("knife"), b -> b.setRenderType(RENDER_TYPE), "knife");
      if (context == null) {
         throw new NullPointerException("context is marked non-null but is null");
      }
   }

   public int getBlockLightLevel(@NonNull KnifeProjectile entityIn, @NonNull BlockPos blockPos) {
      if (entityIn == null) {
         throw new NullPointerException("entityIn is marked non-null but is null");
      } else if (blockPos == null) {
         throw new NullPointerException("blockPos is marked non-null but is null");
      } else {
         return !entityIn.getLightning() && !entityIn.isOnFire() ? entityIn.level().getBrightness(LightLayer.BLOCK, entityIn.blockPosition()) : 15;
      }
   }
}
