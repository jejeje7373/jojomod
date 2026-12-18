package com.blockclover.mixin;

import com.blockclover.client.release.ReleaseMapOverlay;
import com.blockclover.worldgen.HageWorld;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(
   targets = {"xaero.common.minimap.render.MinimapFBORenderer"},
   remap = false
)
abstract class ReleaseMinimapMixin {
   @Inject(
      method = {"renderChunksToFBO"},
      require = 0,
      at = {@At(
         value = "FIELD",
         target = "Lxaero/hud/minimap/common/config/option/MinimapProfiledConfigOptions;CHUNK_GRID:Lxaero/lib/common/config/option/RangeConfigOption;"
      )}
   )
   private void blockclover$hideClosedChunks(
      CallbackInfo ci,
      @Local(argsOnly = true) PoseStack pose,
      @Local(argsOnly = true) ResourceKey<Level> dimension,
      @Local(name = {"radiusBlocks"}) double radius,
      @Local(name = {"xFloored"}) int x,
      @Local(name = {"zFloored"}) int z,
      @Local(name = {"overlayBufferBuilder"}) VertexConsumer overlay
   ) {
      if (dimension == HageWorld.LEVEL) {
         ReleaseMapOverlay.minimap(pose, overlay, x, z, radius);
      }
   }
}
