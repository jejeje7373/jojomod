package net.arna.jcraft.client.renderer.entity.stands;

import lombok.NonNull;
import net.arna.jcraft.api.registry.JStandTypeRegistry;
import net.arna.jcraft.api.stand.StandType;
import net.arna.jcraft.client.renderer.entity.layer.SunGlowLayer;
import net.arna.jcraft.common.entity.stand.TheSunEntity;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraft.core.BlockPos;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

@OnlyIn(Dist.CLIENT)
public class TheSunRenderer extends StandEntityRenderer<TheSunEntity> {
   public TheSunRenderer(@NonNull Context context) {
      super(
         context,
         b -> b.setScale(TheSunEntity::getRawScale).addRenderLayer(new SunGlowLayer()).setRenderType(renderType(RenderType::dragonExplosionAlpha)),
         (StandType)JStandTypeRegistry.THE_SUN.get(),
         false,
         false,
         0.0F,
         0.0F,
         90.0F
      );
      if (context == null) {
         throw new NullPointerException("context is marked non-null but is null");
      }
   }

   public int getBlockLightLevel(@NonNull TheSunEntity entity, @NonNull BlockPos pos) {
      if (entity == null) {
         throw new NullPointerException("entity is marked non-null but is null");
      } else if (pos == null) {
         throw new NullPointerException("pos is marked non-null but is null");
      } else {
         return 15;
      }
   }

   protected int getSkyLightLevel(@NonNull TheSunEntity entity, @NonNull BlockPos pos) {
      if (entity == null) {
         throw new NullPointerException("entity is marked non-null but is null");
      } else if (pos == null) {
         throw new NullPointerException("pos is marked non-null but is null");
      } else {
         return 15;
      }
   }
}
