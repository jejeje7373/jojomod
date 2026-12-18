package com.blockclover.worldgen;

import com.blockclover.BlockClover;
import com.blockclover.worldgen.map.CloverMapUpdates;
import com.mojang.serialization.MapCodec;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicLong;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.util.Util;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.NoiseColumn;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;

public final class HageChunkGenerator extends ChunkGenerator {
   public static final MapCodec<HageChunkGenerator> CODEC = ContinentalBiomes.generatorCodec();
   public static final int MIN_Y = 0;
   public static final int HEIGHT = 656;
   private static final int TIMING_CHUNKS = 256;
   private static final boolean TIMING = Boolean.getBoolean("blockclover.hageTiming");
   private static final AtomicLong TIMED = new AtomicLong();
   private static final AtomicLong TIMED_NANOS = new AtomicLong();
   private static final AtomicLong TIMED_MAX = new AtomicLong();

   public HageChunkGenerator(BiomeSource biomeSource) {
      super(biomeSource);
   }

   protected MapCodec<? extends ChunkGenerator> codec() {
      return CODEC;
   }

   public CompletableFuture<ChunkAccess> fillFromNoise(Blender blender, RandomState randomState, StructureManager structureManager, ChunkAccess chunk) {
      return HageWorldgen.baked().thenApplyAsync(baked -> {
         long t0 = System.nanoTime();
         LevelChunkSection[] sections = chunk.getSections();

         for (LevelChunkSection s : sections) {
            s.acquire();
         }

         boolean var15 = false /* VF: Semaphore variable */;

         try {
            var15 = true;
            baked.fill(chunk);
            LegacyMapCompatibility.markPhysicalGeneration(baked, chunk);
            CloverMapUpdates.markGenerated(chunk);
            var15 = false;
         } finally {
            if (var15) {
               for (LevelChunkSection s : sections) {
                  s.release();
               }
            }
         }

         for (LevelChunkSection s : sections) {
            s.release();
         }

         if (TIMING) {
            time(System.nanoTime() - t0);
         }

         return chunk;
      }, Util.backgroundExecutor().forName("hage_fill"));
   }

   private static void time(long nanos) {
      long n = TIMED.incrementAndGet();
      if (n <= 256L) {
         long sum = TIMED_NANOS.addAndGet(nanos);
         long max = TIMED_MAX.accumulateAndGet(nanos, Math::max);
         if (n == 256L) {
            BlockClover.LOGGER
               .info(
                  "Hage worldgen timing: {} chunks, average {} ms, max {} ms per chunk fill",
                  new Object[]{n, String.format("%.3f", sum / 1000000.0 / n), String.format("%.3f", max / 1000000.0)}
               );
         }
      }
   }

   public int getBaseHeight(int x, int z, Types type, LevelHeightAccessor level, RandomState randomState) {
      HageBaked baked = HageWorldgen.baked().getNow(null);
      if (baked == null) {
         return HageWorld.SPAWN_Y;
      } else {
         HageBaked.Ground ground = baked.ground(baked.continent.page(x, z), x, z, level.getMinY(), false);

         for (int y = Math.min(ground.queryTop(), level.getMaxY()); y >= level.getMinY(); y--) {
            if (type.isOpaque().test(ground.queryState(y))) {
               return y + 1;
            }
         }

         return level.getMinY();
      }
   }

   public NoiseColumn getBaseColumn(int x, int z, LevelHeightAccessor level, RandomState randomState) {
      HageBaked baked = HageWorldgen.baked().getNow(null);
      BlockState[] states = new BlockState[level.getHeight()];
      int minY = level.getMinY();
      Arrays.fill(states, Blocks.AIR.defaultBlockState());
      if (baked != null) {
         HageBaked.Ground ground = baked.ground(baked.continent.page(x, z), x, z, minY, false);

         for (int y = minY; y <= Math.min(ground.queryTop(), level.getMaxY()); y++) {
            states[y - minY] = ground.queryState(y);
         }
      }

      return new NoiseColumn(minY, states);
   }

   public void applyCarvers(
      WorldGenRegion region, long seed, RandomState randomState, BiomeManager biomeManager, StructureManager structureManager, ChunkAccess chunk
   ) {
   }

   public void buildSurface(WorldGenRegion level, StructureManager structureManager, RandomState randomState, ChunkAccess chunk) {
   }

   public void applyBiomeDecoration(WorldGenLevel level, ChunkAccess chunk, StructureManager structureManager) {
   }

   public void createStructures(
      RegistryAccess registryAccess,
      ChunkGeneratorStructureState state,
      StructureManager structureManager,
      ChunkAccess chunk,
      StructureTemplateManager templates,
      ResourceKey<Level> level
   ) {
   }

   public void createReferences(WorldGenLevel level, StructureManager structureManager, ChunkAccess chunk) {
   }

   public void spawnOriginalMobs(WorldGenRegion region) {
   }

   public int getGenDepth() {
      return 656;
   }

   public int getSeaLevel() {
      return 63;
   }

   public int getMinY() {
      return 0;
   }

   public void addDebugScreenInfo(List<String> result, RandomState randomState, BlockPos feetPos) {
   }
}
