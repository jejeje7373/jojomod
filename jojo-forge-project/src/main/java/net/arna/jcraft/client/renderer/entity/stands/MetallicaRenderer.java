package net.arna.jcraft.client.renderer.entity.stands;

import lombok.NonNull;
import net.arna.jcraft.api.registry.JStandTypeRegistry;
import net.arna.jcraft.api.stand.StandType;
import net.arna.jcraft.common.entity.stand.MetallicaEntity;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

@OnlyIn(Dist.CLIENT)
public class MetallicaRenderer extends StandEntityRenderer<MetallicaEntity> {
   private final ItemInHandRenderer heldItemRenderer;
   private static final ItemStack IRON_NUGGET = Items.IRON_NUGGET.getDefaultInstance();

   public MetallicaRenderer(@NonNull Context context) {
      super(context, (StandType)JStandTypeRegistry.METALLICA.get());
      if (context == null) {
         throw new NullPointerException("context is marked non-null but is null");
      } else {
         this.heldItemRenderer = context.getItemInHandRenderer();
      }
   }
}
