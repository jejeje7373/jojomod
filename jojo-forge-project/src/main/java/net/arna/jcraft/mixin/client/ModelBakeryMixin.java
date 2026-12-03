package net.arna.jcraft.mixin.client;

import java.util.List;
import java.util.Map;
import net.minecraft.client.color.block.BlockColors;
import net.minecraft.client.renderer.block.model.BlockModel;
import net.minecraft.client.resources.model.ModelBakery;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.client.resources.model.UnbakedModel;
import net.minecraft.client.resources.model.ModelBakery.LoadedJson;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.profiling.ProfilerFiller;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({ModelBakery.class})
public abstract class ModelBakeryMixin {
   @Unique
   private static final String STAND_DISC_PATH_PREFIX = "models/item/stand_disc_";
   @Unique
   private static final String SPEC_DISC_PATH_PREFIX = "models/item/spec_disc_";
   @Shadow
   @Final
   private Map<ResourceLocation, UnbakedModel> topLevelModels;

   @Shadow
   protected abstract void loadTopLevel(ModelResourceLocation var1);

   @Inject(
      method = {"<init>"},
      at = {@At("RETURN")}
   )
   private void jcraft$injectDiscsIntoTopLevel(
      BlockColors blockColors,
      ProfilerFiller profilerFiller,
      Map<ResourceLocation, BlockModel> modelResources,
      Map<ResourceLocation, List<LoadedJson>> blockStateResources,
      CallbackInfo ci
   ) {
      profilerFiller.push("jcraft_discs");
      modelResources.entrySet()
         .stream()
         .filter(entry -> entry.getKey().getPath().startsWith("models/item/stand_disc_") || entry.getKey().getPath().startsWith("models/item/spec_disc_"))
         .forEach(entry -> {
            ResourceLocation modelId = entry.getKey().withPath(p -> p.substring("models/item/".length(), p.length() - 5));
            ModelResourceLocation modelVariantId = new ModelResourceLocation(modelId, "inventory");
            this.loadTopLevel(modelVariantId);
            this.topLevelModels.get(modelVariantId).resolveParents(id -> ((ModelBakery)(Object)this).getModel(id));
         });
      profilerFiller.pop();
   }
}
