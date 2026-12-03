package net.arna.jcraft.client.renderer.entity.stands;

import lombok.NonNull;
import net.arna.jcraft.api.registry.JStandTypeRegistry;
import net.arna.jcraft.api.stand.StandType;
import net.arna.jcraft.common.entity.stand.KingCrimsonEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

@OnlyIn(Dist.CLIENT)
public class KingCrimsonRenderer extends StandEntityRenderer<KingCrimsonEntity> {
   public KingCrimsonRenderer(@NonNull Context context) {
      super(context, b -> b.addRenderLayer(new StandEntityRenderer.StandHandItemsRenderLayer()), (StandType)JStandTypeRegistry.KING_CRIMSON.get(), 0.0F, 0.0F);
      if (context == null) {
         throw new NullPointerException("context is marked non-null but is null");
      }
   }

   protected float getGreen(KingCrimsonEntity stand, float green, float alpha) {
      return green - (1.0F - alpha);
   }

   protected float getBlue(KingCrimsonEntity stand, float blue, float alpha) {
      return blue - (1.0F - alpha);
   }
}
