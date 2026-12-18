package com.blockclover.mixin;

import com.blockclover.client.bench.DrawCallCounter;
import com.mojang.blaze3d.systems.RenderPass;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin({RenderPass.class})
public abstract class RenderPassMixin {
   @ModifyVariable(
      method = {"bindTexture"},
      at = @At("HEAD"),
      argsOnly = true,
      ordinal = 0
   )
   private String blockclover$countBind(String name) {
      DrawCallCounter.bind();
      return name;
   }

   @ModifyVariable(
      method = {"drawIndexed", "multiDrawIndexed", "drawIndexedIndirect", "draw", "multiDraw", "drawIndirect"},
      at = @At("HEAD"),
      argsOnly = true,
      ordinal = 0
   )
   private int blockclover$countDraw(int value) {
      DrawCallCounter.increment();
      return value;
   }
}
