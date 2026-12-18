package com.blockclover.mixin;

import com.blockclover.client.magic.book.CloverBookViewProjection;
import net.minecraft.client.renderer.GameRenderer;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin({GameRenderer.class})
public abstract class GameRendererBookProjectionMixin {
   @ModifyArg(
      method = {"renderLevel"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/client/renderer/ProjectionMatrixBuffer;getBuffer(Lorg/joml/Matrix4f;)Lcom/mojang/blaze3d/buffers/GpuBufferSlice;"
      ),
      index = 0
   )
   private Matrix4f blockclover$captureBookWorldProjection(Matrix4f projection) {
      CloverBookViewProjection.capture(projection);
      return projection;
   }
}
