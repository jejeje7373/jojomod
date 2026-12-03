package net.arna.jcraft.client.renderer.entity.stands;

import lombok.NonNull;
import net.arna.jcraft.api.registry.JStandTypeRegistry;
import net.arna.jcraft.api.stand.StandType;
import net.arna.jcraft.common.entity.stand.AbstractPurpleHazeEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

@OnlyIn(Dist.CLIENT)
public class PurpleHazeRenderer extends StandEntityRenderer<AbstractPurpleHazeEntity<?, ?>> {
   public PurpleHazeRenderer(@NonNull Context context) {
      super(context, b -> b.addRenderLayer(new StandEntityRenderer.StandHandItemsRenderLayer()), (StandType)JStandTypeRegistry.PURPLE_HAZE.get(), 0.0F, 0.0F);
      if (context == null) {
         throw new NullPointerException("context is marked non-null but is null");
      }
   }
}
