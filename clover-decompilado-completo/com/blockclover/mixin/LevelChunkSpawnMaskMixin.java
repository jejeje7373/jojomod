package com.blockclover.mixin;

import com.blockclover.performance.NaturalSpawningOptimization;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin({LevelChunk.class})
abstract class LevelChunkSpawnMaskMixin implements NaturalSpawningOptimization.SpawnMaskCache {
   @Unique
   private boolean blockclover$spawnMaskValid;
   @Unique
   private int blockclover$spawnMask;
   @Unique
   private long blockclover$spawnMaskTick;
   @Unique
   private int blockclover$spawnMaskSections;

   @Override
   public int blockclover$spawnableCategoryMask(ServerLevel level, long gameTime) {
      LevelChunk self = (LevelChunk)this;
      int sectionCount = self.getSections().length;
      if (this.blockclover$spawnMaskValid
         && this.blockclover$spawnMaskSections == sectionCount
         && gameTime >= this.blockclover$spawnMaskTick
         && gameTime - this.blockclover$spawnMaskTick < 200L) {
         return this.blockclover$spawnMask;
      } else {
         int mask = NaturalSpawningOptimization.computeChunkCategoryMask(self, level);
         this.blockclover$spawnMask = mask;
         this.blockclover$spawnMaskTick = gameTime;
         this.blockclover$spawnMaskSections = sectionCount;
         this.blockclover$spawnMaskValid = true;
         return mask;
      }
   }
}
