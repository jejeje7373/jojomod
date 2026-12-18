package com.blockclover.mixin;

import com.blockclover.client.character.CharacterOutline;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(
   targets = {"net.irisshaders.iris.pipeline.IrisRenderingPipeline"},
   remap = false
)
abstract class IrisCharacterOutlineMixin {
   @Inject(
      method = {"finalizeLevelRendering"},
      at = {@At(
         value = "INVOKE",
         target = "Lnet/irisshaders/iris/pipeline/CompositeRenderer;renderAll()V"
      )},
      require = 0
   )
   private void blockclover$inkBeforeComposites(CallbackInfo ci) {
      CharacterOutline.beforePackComposites(this);
   }
}
