package net.arna.jcraft.client.renderer.entity.stands;

import net.arna.jcraft.api.registry.JStandTypeRegistry;
import net.arna.jcraft.api.stand.StandType;
import net.arna.jcraft.client.renderer.entity.layer.MRGlowLayer;
import net.arna.jcraft.common.entity.stand.MagiciansRedEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;

public class MagiciansRedRenderer extends StandEntityRenderer<MagiciansRedEntity> {
   public MagiciansRedRenderer(Context context) {
      super(
         context,
         b -> b.addRenderLayer(new StandEntityRenderer.StandHandItemsRenderLayer()).addRenderLayer(new MRGlowLayer()),
         (StandType)JStandTypeRegistry.MAGICIANS_RED.get(),
         -0.1F,
         -0.05F
      );
   }
}
