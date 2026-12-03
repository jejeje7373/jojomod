package net.arna.jcraft.forge.mixin.client;

import net.arna.jcraft.api.registry.JItemRegistry;
import net.arna.jcraft.client.rendering.ModelWithCustomRenderer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.item.Item;
import net.minecraftforge.client.model.ForgeItemModelShaper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin({ForgeItemModelShaper.class})
public class ForgeItemModelShaperMixin {
   @Inject(
      method = {"getItemModel(Lnet/minecraft/world/item/Item;)Lnet/minecraft/client/resources/model/BakedModel;"},
      at = {@At("RETURN")},
      cancellable = true
   )
   private void overrideStandDiscModel(Item item, CallbackInfoReturnable<BakedModel> cir) {
      if (item == JItemRegistry.STAND_DISC.get() || item == JItemRegistry.SPEC_DISC.get()) {
         cir.setReturnValue(new ModelWithCustomRenderer((BakedModel)cir.getReturnValue()));
      }
   }
}
