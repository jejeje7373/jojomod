package net.arna.jcraft.client.renderer.entity.stands;

import lombok.NonNull;
import net.arna.jcraft.api.registry.JStandTypeRegistry;
import net.arna.jcraft.api.stand.StandType;
import net.arna.jcraft.client.renderer.entity.layer.TWOHEyesLayer;
import net.arna.jcraft.common.entity.stand.TheWorldOverHeavenEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

@OnlyIn(Dist.CLIENT)
public class TheWorldOverHeavenRenderer extends StandEntityRenderer<TheWorldOverHeavenEntity> {
   public TheWorldOverHeavenRenderer(@NonNull Context context) {
      super(
         context,
         b -> b.addRenderLayer(new StandEntityRenderer.StandHandItemsRenderLayer()).addRenderLayer(new TWOHEyesLayer()),
         (StandType)JStandTypeRegistry.THE_WORLD_OVER_HEAVEN.get(),
         -0.17453292F,
         -0.31F
      );
      if (context == null) {
         throw new NullPointerException("context is marked non-null but is null");
      }
   }
}
