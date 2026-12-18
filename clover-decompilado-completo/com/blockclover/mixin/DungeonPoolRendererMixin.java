package com.blockclover.mixin;

import com.blockclover.client.world.CloverDungeonAmbient;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.FluidRenderer;
import net.minecraft.client.renderer.block.FluidRenderer.Output;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({FluidRenderer.class})
abstract class DungeonPoolRendererMixin {
   @Inject(
      method = {"tesselate"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void blockclover$authoredPool(BlockAndTintGetter view, BlockPos pos, Output output, BlockState state, FluidState fluid, CallbackInfo ci) {
      if (fluid.is(Fluids.WATER) && CloverDungeonAmbient.managed(pos, 7)) {
         ci.cancel();
      }
   }
}
