package net.arna.jcraft.client.renderer.entity.stands;

import lombok.NonNull;
import net.arna.jcraft.api.registry.JStandTypeRegistry;
import net.arna.jcraft.api.stand.StandType;
import net.arna.jcraft.common.entity.stand.MandomEntity;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

@OnlyIn(Dist.CLIENT)
public class MandomRenderer extends StandEntityRenderer<MandomEntity> {
   public MandomRenderer(@NonNull Context context) {
      super(context, b -> b.setRenderType(renderType(RenderType::entityTranslucentCull)), (StandType)JStandTypeRegistry.MANDOM.get(), 0.0F, 0.0F);
      if (context == null) {
         throw new NullPointerException("context is marked non-null but is null");
      }
   }
}
