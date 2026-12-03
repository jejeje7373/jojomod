package net.arna.jcraft.client.renderer.entity.stands;

import lombok.NonNull;
import net.arna.jcraft.api.registry.JStandTypeRegistry;
import net.arna.jcraft.api.stand.StandType;
import net.arna.jcraft.client.renderer.entity.layer.CreamVoidLayer;
import net.arna.jcraft.common.entity.stand.CreamEntity;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import org.jetbrains.annotations.NotNull;

@OnlyIn(Dist.CLIENT)
public class CreamRenderer extends StandEntityRenderer<CreamEntity> {
   public CreamRenderer(@NonNull Context context) {
      super(
         context,
         b -> b.setRenderType(CreamRenderer::renderType)
               .addRenderLayer(new StandEntityRenderer.StandHandItemsRenderLayer())
               .addRenderLayer(new CreamVoidLayer()),
         (StandType)JStandTypeRegistry.CREAM.get(),
         -0.17453292F,
         -0.1F
      );
      if (context == null) {
         throw new NullPointerException("context is marked non-null but is null");
      }
   }

   @NotNull
   protected static RenderType renderType(@NonNull CreamEntity cream) {
      if (cream == null) {
         throw new NullPointerException("cream is marked non-null but is null");
      } else {
         return cream.getVoidTime() > 0
            ? (RenderType)renderType(RenderType::entitySolid).apply(cream)
            : (RenderType)StandEntityRenderer.<CreamEntity>renderType().apply(cream);
      }
   }

   protected float getRed(CreamEntity stand, float red, float alpha) {
      return red - (1.0F - alpha) / 2.0F;
   }

   protected float getGreen(CreamEntity stand, float green, float alpha) {
      return green - (1.0F - alpha) / 2.0F;
   }
}
