package com.blockclover.mixin;

import com.blockclover.client.light.AdaptiveSight;
import com.mojang.blaze3d.textures.GpuTextureView;
import net.minecraft.client.renderer.Lightmap;
import net.minecraft.client.renderer.state.LightmapRenderState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({Lightmap.class})
abstract class LightmapAdaptiveMixin {
   @Shadow
   @Final
   private GpuTextureView textureView;

   @Inject(
      method = {"render"},
      at = {@At("TAIL")},
      require = 0
   )
   private void blockclover$afterLightmapRender(LightmapRenderState state, CallbackInfo ci) {
      AdaptiveSight.onLightmapRendered(state, this.textureView);
   }
}
