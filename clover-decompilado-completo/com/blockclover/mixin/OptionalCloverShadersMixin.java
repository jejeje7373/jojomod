package com.blockclover.mixin;

import com.blockclover.client.render.CloverPipelineHealth;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import java.util.List;
import net.minecraft.client.renderer.ShaderManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin({ShaderManager.class})
abstract class OptionalCloverShadersMixin {
   @ModifyExpressionValue(
      method = {"apply(Lnet/minecraft/client/renderer/ShaderManager$Configs;Lnet/minecraft/server/packs/resources/ResourceManager;Lnet/minecraft/util/profiling/ProfilerFiller;)V"},
      at = {@At(
         value = "INVOKE",
         target = "Lnet/minecraft/client/renderer/RenderPipelines;getStaticPipelines()Ljava/util/List;"
      )}
   )
   private List<RenderPipeline> blockclover$afterLoad(List<RenderPipeline> registered) {
      return CloverPipelineHealth.deferOptional(registered);
   }
}
