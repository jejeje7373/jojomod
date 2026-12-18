package com.blockclover.mixin;

import com.blockclover.performance.CloverPerformance;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import java.util.concurrent.CompletableFuture;
import net.minecraft.server.level.ServerChunkCache;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(
   value = {ServerChunkCache.class},
   priority = 1500
)
abstract class PerfChunkRequestsMixin {
   @ModifyExpressionValue(
      method = {"getChunk", "getChunkFuture"},
      require = 0,
      at = {@At(
         value = "INVOKE",
         target = "Lnet/minecraft/server/level/ServerChunkCache;getChunkFutureMainThread(IILnet/minecraft/world/level/chunk/status/ChunkStatus;Z)Ljava/util/concurrent/CompletableFuture;"
      )}
   )
   private CompletableFuture<?> blockclover$recordSynchronousRequest(CompletableFuture<?> future) {
      CloverPerformance.chunkRequest(future);
      return future;
   }
}
