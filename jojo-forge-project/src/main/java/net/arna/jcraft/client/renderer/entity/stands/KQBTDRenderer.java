package net.arna.jcraft.client.renderer.entity.stands;

import net.arna.jcraft.api.registry.JStandTypeRegistry;
import net.arna.jcraft.api.stand.StandType;
import net.arna.jcraft.client.renderer.entity.layer.KQBTDEyesLayer;
import net.arna.jcraft.common.entity.stand.KQBTDEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;

public class KQBTDRenderer extends StandEntityRenderer<KQBTDEntity> {
   public KQBTDRenderer(Context context) {
      super(
         context,
         b -> b.addRenderLayer(new StandEntityRenderer.StandHandItemsRenderLayer()).addRenderLayer(new KQBTDEyesLayer()),
         (StandType)JStandTypeRegistry.KILLER_QUEEN_BITES_THE_DUST.get(),
         0.0F,
         -0.2F
      );
   }
}
