package com.blockclover.mixin;

import com.blockclover.cutscene.SceneCamera;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin({ChunkMap.class})
abstract class SceneChunkViewMixin {
   @ModifyVariable(
      method = {"updateChunkTracking"},
      at = @At("STORE"),
      ordinal = 0,
      require = 1,
      allow = 1
   )
   private ChunkPos blockclover$sceneViewCentre(ChunkPos body, ServerPlayer player) {
      ChunkPos scene = SceneCamera.viewCentre(player);
      return scene != null ? scene : body;
   }
}
