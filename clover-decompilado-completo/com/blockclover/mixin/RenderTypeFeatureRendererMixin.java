package com.blockclover.mixin;

import com.blockclover.client.character.CharacterOutline;
import net.minecraft.client.renderer.StagedVertexBuffer.ExecuteInfo;
import net.minecraft.client.renderer.feature.RenderTypeFeatureRenderer;
import net.minecraft.client.renderer.rendertype.PreparedRenderType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin({RenderTypeFeatureRenderer.class})
public abstract class RenderTypeFeatureRendererMixin {
   @Redirect(
      method = {"executeGroup"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/client/renderer/rendertype/PreparedRenderType;drawFromBuffer(Lnet/minecraft/client/renderer/StagedVertexBuffer$ExecuteInfo;)V"
      )
   )
   private void blockclover$drawWithOutlineDepth(PreparedRenderType renderType, ExecuteInfo info) {
      renderType.drawFromBuffer(info);
      CharacterOutline.afterDraw(renderType, info);
   }
}
