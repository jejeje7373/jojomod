package com.blockclover.mixin;

import com.blockclover.client.world.CloverDungeonRoomLight;
import com.mojang.blaze3d.vertex.QuadInstance;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.BlockQuadOutput;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({ModelBlockRenderer.class})
abstract class DungeonRoomLightMixin {
   @Shadow
   @Final
   private QuadInstance quadInstance;

   @Inject(
      method = {"putQuadWithTint"},
      at = {@At("HEAD")}
   )
   private void blockclover$lightChamber(
      BlockQuadOutput output, float x, float y, float z, BlockAndTintGetter level, BlockState state, BlockPos pos, BakedQuad face, CallbackInfo ci
   ) {
      CloverDungeonRoomLight.illuminate(level, pos, state, face, this.quadInstance);
   }
}
