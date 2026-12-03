package net.arna.jcraft.client.renderer.entity.stands;

import lombok.NonNull;
import net.arna.jcraft.api.registry.JStandTypeRegistry;
import net.arna.jcraft.api.stand.StandType;
import net.arna.jcraft.client.renderer.entity.layer.SPHairLayer;
import net.arna.jcraft.common.entity.stand.AbstractStarPlatinumEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

@OnlyIn(Dist.CLIENT)
public class SPTWRenderer extends StandEntityRenderer<AbstractStarPlatinumEntity<?, ?>> {
   public SPTWRenderer(@NonNull Context context) {
      super(
         context,
         b -> b.addRenderLayer(new StandEntityRenderer.StandHandItemsRenderLayer()).addRenderLayer(new SPHairLayer()),
         (StandType)JStandTypeRegistry.STAR_PLATINUM_THE_WORLD.get(),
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
}
