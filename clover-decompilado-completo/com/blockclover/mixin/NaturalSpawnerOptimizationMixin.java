package com.blockclover.mixin;

import com.blockclover.performance.NaturalSpawningOptimization;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.NaturalSpawner;
import net.minecraft.world.level.NaturalSpawner.SpawnState;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin({NaturalSpawner.class})
abstract class NaturalSpawnerOptimizationMixin {
   @Redirect(
      method = {"spawnForChunk(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/level/chunk/LevelChunk;Lnet/minecraft/world/level/NaturalSpawner$SpawnState;Ljava/util/List;)V"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/level/NaturalSpawner$SpawnState;canSpawnForCategoryLocal(Lnet/minecraft/world/entity/MobCategory;Lnet/minecraft/world/level/ChunkPos;)Z"
      )
   )
   private static boolean blockclover$skipEmptyChunkCategory(SpawnState state, MobCategory mobCategory, ChunkPos chunkPos) {
      return (NaturalSpawningOptimization.activeChunkMask() & NaturalSpawningOptimization.categoryBit(mobCategory)) == 0
         ? false
         : ((NaturalSpawnerSpawnStateAccessor)state).blockclover$canSpawnForCategoryLocal(mobCategory, chunkPos);
   }

   @Redirect(
      method = {"spawnCategoryForPosition(Lnet/minecraft/world/entity/MobCategory;Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/level/chunk/ChunkAccess;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/NaturalSpawner$SpawnPredicate;Lnet/minecraft/world/level/NaturalSpawner$AfterSpawnCallback;)V"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/server/level/ServerLevel;getNearestPlayer(DDDDZ)Lnet/minecraft/world/entity/player/Player;"
      )
   )
   @Nullable
   private static Player blockclover$reuseNearestSpawningPlayer(ServerLevel level, double x, double y, double z, double maxDist, boolean filterOutCreative) {
      if (!filterOutCreative && maxDist < 0.0) {
         NaturalSpawningOptimization.SpawningPlayerLookup lookup = (NaturalSpawningOptimization.SpawningPlayerLookup)level.getChunkSource().chunkMap;
         ServerPlayer fast = lookup.blockclover$findNearestSpawningPlayer(x, y, z);
         if (fast != null) {
            return fast;
         }
      }

      return level.getNearestPlayer(x, y, z, maxDist, filterOutCreative);
   }
}
