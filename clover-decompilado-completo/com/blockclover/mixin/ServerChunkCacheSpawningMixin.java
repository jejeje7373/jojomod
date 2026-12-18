package com.blockclover.mixin;

import com.blockclover.performance.NaturalSpawningOptimization;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.DistanceManager;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.util.Util;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.NaturalSpawner;
import net.minecraft.world.level.NaturalSpawner.SpawnState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({ServerChunkCache.class})
abstract class ServerChunkCacheSpawningMixin implements NaturalSpawningOptimization.SpawningStats {
   @Shadow
   @Final
   public ServerLevel level;
   @Shadow
   @Final
   public ChunkMap chunkMap;
   @Shadow
   @Final
   private DistanceManager distanceManager;
   @Unique
   @Nullable
   private List<LevelChunk> blockclover$sliceChunks;
   @Unique
   private boolean blockclover$optimizingTick;
   @Unique
   private boolean blockclover$lastSpatialGridActive;
   @Unique
   private int blockclover$currentStride;
   @Unique
   private long blockclover$currentTimeDiff;
   @Unique
   private int blockclover$activeCategoryMask;
   @Unique
   @Nullable
   private List<MobCategory> blockclover$currentCategories;
   @Unique
   @Nullable
   private SpawnState blockclover$currentSpawnState;

   @Inject(
      method = {"tickChunks(Lnet/minecraft/util/profiling/ProfilerFiller;J)V"},
      at = {@At("HEAD")}
   )
   private void blockclover$beginSpawningOptimization(ProfilerFiller profiler, long timeDiff, CallbackInfo ci) {
      this.blockclover$currentTimeDiff = timeDiff;
      this.blockclover$currentCategories = List.of();
      this.blockclover$currentSpawnState = null;
      this.blockclover$activeCategoryMask = 0;
      boolean enabled = NaturalSpawningOptimization.isEnabled();
      this.blockclover$optimizingTick = enabled;
      if (!enabled) {
         this.blockclover$currentStride = 1;
         this.blockclover$lastSpatialGridActive = false;
      } else {
         int candidateChunks = this.distanceManager.getNaturalSpawnChunkCount();
         this.blockclover$currentStride = NaturalSpawningOptimization.computeStride(candidateChunks);
         this.blockclover$lastSpatialGridActive = ((NaturalSpawningOptimization.SpawningPlayerLookup)this.chunkMap).blockclover$beginSpawningTick(this.level);
      }
   }

   @Redirect(
      method = {"tickChunks(Lnet/minecraft/util/profiling/ProfilerFiller;J)V"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/level/NaturalSpawner;getFilteredSpawningCategories(Lnet/minecraft/world/level/NaturalSpawner$SpawnState;ZZ)Ljava/util/List;"
      )
   )
   private List<MobCategory> blockclover$filterSpawningCategories(SpawnState state, boolean spawnEnemies, boolean spawnPersistent) {
      boolean persistent = spawnPersistent;
      if (this.blockclover$optimizingTick && this.blockclover$currentStride > 1) {
         persistent = NaturalSpawningOptimization.shouldSpawnPersistentThisTick(this.level.getGameTime(), this.blockclover$currentStride);
      }

      List<MobCategory> categories = NaturalSpawner.getFilteredSpawningCategories(state, spawnEnemies, persistent);
      if (this.blockclover$optimizingTick) {
         this.blockclover$currentSpawnState = state;
         this.blockclover$currentCategories = categories;
         this.blockclover$activeCategoryMask = NaturalSpawningOptimization.categoryMask(categories);
      }

      return categories;
   }

   @Redirect(
      method = {"tickChunks(Lnet/minecraft/util/profiling/ProfilerFiller;J)V"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/util/Util;shuffle(Ljava/util/List;Lnet/minecraft/util/RandomSource;)V"
      )
   )
   private <T> void blockclover$runOptimizedSpawningPass(List<T> rawList, RandomSource random) {
      if (!this.blockclover$optimizingTick) {
         Util.shuffle(rawList, random);
      } else {
         List<LevelChunk> spawningChunks = rawList;
         boolean thundering = this.level.isRaining() && this.level.isThundering();
         int activeMask = this.blockclover$activeCategoryMask;
         int stride = Math.max(1, this.blockclover$currentStride);
         long gameTime = this.level.getGameTime();
         long timeDiff = this.blockclover$currentTimeDiff;
         List<LevelChunk> slice = this.blockclover$sliceChunks;
         if (slice == null) {
            slice = new ArrayList<>();
            this.blockclover$sliceChunks = slice;
         }

         slice.clear();

         try {
            int i = 0;

            for (int n = spawningChunks.size(); i < n; i++) {
               LevelChunk chunk = spawningChunks.get(i);
               ChunkPos chunkPos = chunk.getPos();
               chunk.incrementInhabitedTime(timeDiff);
               if (thundering && this.distanceManager.inEntityTickingRange(chunkPos.pack())) {
                  this.level.tickThunder(chunk);
               }

               if (activeMask != 0
                  && NaturalSpawningOptimization.shouldSpawnChunkThisTick(chunkPos.x(), chunkPos.z(), gameTime, stride)
                  && this.level.canSpawnEntitiesInChunk(chunkPos)) {
                  int chunkMask = ((NaturalSpawningOptimization.SpawnMaskCache)chunk).blockclover$spawnableCategoryMask(this.level, gameTime);
                  if ((chunkMask & activeMask) != 0) {
                     slice.add(chunk);
                  }
               }
            }

            List<MobCategory> categories = this.blockclover$currentCategories;
            SpawnState spawnState = this.blockclover$currentSpawnState;
            if (!slice.isEmpty() && spawnState != null && categories != null) {
               Util.shuffle(slice, random);
               int ix = 0;

               for (int n = slice.size(); ix < n; ix++) {
                  LevelChunk chunkx = slice.get(ix);
                  int chunkMask = ((NaturalSpawningOptimization.SpawnMaskCache)chunkx).blockclover$spawnableCategoryMask(this.level, gameTime);
                  NaturalSpawningOptimization.setActiveChunkMask(chunkMask);

                  try {
                     NaturalSpawner.spawnForChunk(this.level, chunkx, spawnState, categories);
                  } finally {
                     NaturalSpawningOptimization.resetActiveChunkMask();
                  }
               }
            }
         } finally {
            slice.clear();
            spawningChunks.clear();
            ((NaturalSpawningOptimization.SpawningPlayerLookup)this.chunkMap).blockclover$endSpawningTick();
         }
      }
   }

   @Inject(
      method = {"tickChunks(Lnet/minecraft/util/profiling/ProfilerFiller;J)V"},
      at = {@At("RETURN")}
   )
   private void blockclover$endSpawningOptimization(ProfilerFiller profiler, long timeDiff, CallbackInfo ci) {
      this.blockclover$currentCategories = List.of();
      this.blockclover$currentSpawnState = null;
      this.blockclover$activeCategoryMask = 0;
      if (this.blockclover$optimizingTick) {
         ((NaturalSpawningOptimization.SpawningPlayerLookup)this.chunkMap).blockclover$endSpawningTick();
      }
   }

   @Override
   public int blockclover$lastSpawningStride() {
      return Math.max(1, this.blockclover$currentStride);
   }

   @Override
   public boolean blockclover$lastSpatialGridActive() {
      return this.blockclover$lastSpatialGridActive;
   }
}
