package net.arna.jcraft.client.renderer.entity.stands;

import lombok.NonNull;
import net.arna.jcraft.api.registry.JStandTypeRegistry;
import net.arna.jcraft.api.stand.StandType;
import net.arna.jcraft.client.renderer.entity.layer.HorusEyesLayer;
import net.arna.jcraft.common.entity.stand.HorusEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

@OnlyIn(Dist.CLIENT)
public class HorusRenderer extends StandEntityRenderer<HorusEntity> {
   public HorusRenderer(@NonNull Context context) {
      super(context, b -> b.addRenderLayer(new HorusEyesLayer()), (StandType)JStandTypeRegistry.HORUS.get(), false, false, 0.0F, 0.0F, 90.0F);
      if (context == null) {
         throw new NullPointerException("context is marked non-null but is null");
      }
   }
}
