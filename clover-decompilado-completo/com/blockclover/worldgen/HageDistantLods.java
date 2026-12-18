package com.blockclover.worldgen;

import com.blockclover.BlockClover;
import com.seibel.distanthorizons.api.DhApi;
import com.seibel.distanthorizons.api.DhApi.Delayed;
import com.seibel.distanthorizons.api.enums.worldGeneration.EDhApiDistantGeneratorMode;
import com.seibel.distanthorizons.api.enums.worldGeneration.EDhApiWorldGenerationStep;
import com.seibel.distanthorizons.api.enums.worldGeneration.EDhApiWorldGeneratorReturnType;
import com.seibel.distanthorizons.api.interfaces.block.IDhApiBiomeWrapper;
import com.seibel.distanthorizons.api.interfaces.block.IDhApiBlockStateWrapper;
import com.seibel.distanthorizons.api.interfaces.override.worldGenerator.IDhApiWorldGenerator;
import com.seibel.distanthorizons.api.interfaces.world.IDhApiLevelWrapper;
import com.seibel.distanthorizons.api.methods.events.abstractEvents.DhApiLevelLoadEvent;
import com.seibel.distanthorizons.api.methods.events.abstractEvents.DhApiLevelLoadEvent.EventParam;
import com.seibel.distanthorizons.api.methods.events.sharedParameterObjects.DhApiEventParam;
import com.seibel.distanthorizons.api.objects.DhApiResult;
import com.seibel.distanthorizons.api.objects.data.DhApiTerrainDataPoint;
import com.seibel.distanthorizons.api.objects.data.IDhApiFullDataSource;
import it.unimi.dsi.fastutil.ints.IntArrayFIFOQueue;
import java.lang.ref.SoftReference;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.function.Consumer;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Climate.Sampler;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

final class HageDistantLods implements IDhApiWorldGenerator {
   private static final int SIDE = 64;
   private static final int COLUMNS = 4096;
   private static final int MIN_Y = 0;
   private static final int HEIGHT = 656;
   private static final BlockState AIR = Blocks.AIR.defaultBlockState();
   private static final ThreadLocal<SoftReference<HageDistantLods.Tile>> TILES = new ThreadLocal<>();
   private static final Map<ServerLevel, IDhApiLevelWrapper> LEVELS = new ConcurrentHashMap<>();
   private final IDhApiLevelWrapper wrapper;
   private final ServerLevel level;
   private final Map<BlockState, IDhApiBlockStateWrapper> blocks = new ConcurrentHashMap<>();
   private final Map<Holder<Biome>, IDhApiBiomeWrapper> biomes = new ConcurrentHashMap<>();

   private HageDistantLods(IDhApiLevelWrapper wrapper, ServerLevel level) {
      this.wrapper = wrapper;
      this.level = level;
   }

   static void register() {
      NeoForge.EVENT_BUS.addListener(ServerStoppedEvent.class, event -> LEVELS.keySet().removeIf(level -> level.getServer() == event.getServer()));
      DhApi.events
         .bind(
            DhApiLevelLoadEvent.class,
            new DhApiLevelLoadEvent() {
               public void onLevelLoad(DhApiEventParam<EventParam> event) {
                  IDhApiLevelWrapper wrapper = ((EventParam)event.value).levelWrapper;
                  if (wrapper.getWrappedMcObject() instanceof ServerLevel level
                     && level.dimension() == HageWorld.LEVEL
                     && level.getChunkSource().getGenerator() instanceof HageChunkGenerator
                     && level.getMinY() == 0
                     && level.getHeight() == 656) {
                     HageDistantLods.LEVELS.put(level, wrapper);
                     DhApiResult<Void> result = DhApi.worldGenOverrides.registerWorldGeneratorOverride(wrapper, new HageDistantLods(wrapper, level));
                     BlockClover.LOGGER.info("Distant Horizons takes the Hage terrain from the baked map: {} {}", result.success, result.message);
                  }
               }
            }
         );
   }

   static void refresh(LevelChunk chunk) {
      IDhApiLevelWrapper wrapper = LEVELS.get(chunk.getLevel());
      if (wrapper != null && Delayed.terrainRepo != null) {
         try {
            DhApiResult<Void> result = Delayed.terrainRepo.overwriteChunkDataAsync(wrapper, new Object[]{chunk, chunk.getLevel()});
            if (!result.success) {
               BlockClover.LOGGER.warn("Distant Horizons declined Hage chunk {}: {}", chunk.getPos(), result.message);
            }
         } catch (RuntimeException var3) {
            BlockClover.LOGGER.warn("Distant Horizons could not refresh Hage chunk {}", chunk.getPos(), var3);
         }
      }
   }

   public EDhApiWorldGeneratorReturnType getReturnType() {
      return EDhApiWorldGeneratorReturnType.API_DATA_SOURCES;
   }

   public boolean runApiValidation() {
      return Boolean.getBoolean("blockclover.distantLodsValidate");
   }

   public CompletableFuture<Void> generateLod(
      int chunkX,
      int chunkZ,
      int lodX,
      int lodZ,
      byte detail,
      IDhApiFullDataSource out,
      EDhApiDistantGeneratorMode mode,
      ExecutorService executor,
      Consumer<IDhApiFullDataSource> result
   ) {
      return CompletableFuture.runAsync(() -> {
         HageBaked baked = HageWorldgen.baked().join();
         SoftReference<HageDistantLods.Tile> held = TILES.get();
         HageDistantLods.Tile tile = held == null ? null : held.get();
         if (tile == null) {
            tile = new HageDistantLods.Tile();
            TILES.set(new SoftReference<>(tile));
         }

         load(tile, baked, chunkX, chunkZ);
         light(tile);
         this.write(tile, chunkX, chunkZ, out);
         result.accept(out);
      }, executor);
   }

   private static void load(HageDistantLods.Tile tile, HageBaked baked, int chunkX, int chunkZ) {
      for (int c = 0; c < 4096; c++) {
         Arrays.fill(tile.cells, c * 656, c * 656 + tile.tops[c], null);
      }

      Arrays.fill(tile.tops, 656);
      boolean land = false;

      for (int cz = 0; cz < 4; cz++) {
         for (int cx = 0; cx < 4; cx++) {
            if (baked.continent.travel().anyPlayableChunk(chunkX + cx, chunkZ + cz)) {
               land = true;
               int x0 = cx * 16;
               int z0 = cz * 16;
               baked.fill(
                  chunkX + cx, chunkZ + cz, 0, 655, (x, yx, z, state) -> tile.cells[((z0 + z) * 64 + x0 + x) * 656 + yx - 0] = state == AIR ? null : state
               );
            }
         }
      }

      tile.top = 0;
      if (!land) {
         Arrays.fill(tile.tops, 0);
      } else {
         for (int c = 0; c < 4096; c++) {
            int y = 656;

            while (y > 0 && tile.cells[c * 656 + y - 1] == null) {
               y--;
            }

            tile.tops[c] = y;
            tile.top = Math.max(tile.top, y);
         }
      }
   }

   private static void light(HageDistantLods.Tile tile) {
      if (tile.top != 0) {
         Arrays.fill(tile.sky, (byte)0);
         Arrays.fill(tile.block, (byte)0);
         IntArrayFIFOQueue queue = tile.queue;

         for (int c = 0; c < 4096; c++) {
            int sky = 15;

            for (int y = tile.top - 1; y >= 0 && sky > 0; y--) {
               int cell = c * 656 + y;
               sky -= damping(tile.cells[cell]);
               if (sky > 0) {
                  tile.sky[cell] = (byte)sky;
               }
            }

            int x = c % 64;
            int z = c / 64;
            int high = tile.tops[c];
            if (x > 0) {
               high = Math.max(high, tile.tops[c - 1]);
            }

            if (x < 63) {
               high = Math.max(high, tile.tops[c + 1]);
            }

            if (z > 0) {
               high = Math.max(high, tile.tops[c - 64]);
            }

            if (z < 63) {
               high = Math.max(high, tile.tops[c + 64]);
            }

            for (int yx = 0; yx < high; yx++) {
               if (tile.sky[c * 656 + yx] > 1) {
                  queue.enqueue(c * 656 + yx);
               }
            }
         }

         flood(tile, tile.sky);

         for (int c = 0; c < 4096; c++) {
            int cell = c * 656;

            for (int end = cell + tile.tops[c]; cell < end; cell++) {
               BlockState state = tile.cells[cell];
               if (state != null && state.getLightEmission() > 0) {
                  tile.block[cell] = (byte)state.getLightEmission();
                  queue.enqueue(cell);
               }
            }
         }

         flood(tile, tile.block);
      }
   }

   private static void flood(HageDistantLods.Tile tile, byte[] light) {
      while (!tile.queue.isEmpty()) {
         int cell = tile.queue.dequeueInt();
         int c = cell / 656;
         int x = c % 64;
         int z = c / 64;
         int y = cell % 656;
         int from = light[cell];
         if (x > 0) {
            spread(tile, light, cell - 656, from);
         }

         if (x < 63) {
            spread(tile, light, cell + 656, from);
         }

         if (z > 0) {
            spread(tile, light, cell - 41984, from);
         }

         if (z < 63) {
            spread(tile, light, cell + 41984, from);
         }

         if (y > 0) {
            spread(tile, light, cell - 1, from);
         }

         if (y < tile.top - 1) {
            spread(tile, light, cell + 1, from);
         }
      }
   }

   private static void spread(HageDistantLods.Tile tile, byte[] light, int cell, int from) {
      int next = from - Math.max(1, damping(tile.cells[cell]));
      if (next > light[cell]) {
         light[cell] = (byte)next;
         if (next > 1) {
            tile.queue.enqueue(cell);
         }
      }
   }

   private static int damping(BlockState state) {
      return state == null ? 0 : state.getLightDampening();
   }

   private void write(HageDistantLods.Tile tile, int chunkX, int chunkZ, IDhApiFullDataSource out) {
      BiomeSource biomeSource = this.level.getChunkSource().getGenerator().getBiomeSource();
      Sampler sampler = this.level.getChunkSource().randomState().sampler();
      IDhApiBiomeWrapper[] quarts = new IDhApiBiomeWrapper[256];
      List<DhApiTerrainDataPoint> column = new ArrayList<>();
      IDhApiBlockStateWrapper air = Delayed.wrapperFactory.getAirBlockStateWrapper();

      for (int c = 0; c < 4096; c++) {
         int x = c % 64;
         int z = c / 64;
         int quart = (z >> 2) * 16 + (x >> 2);
         if (quarts[quart] == null) {
            quarts[quart] = this.biomes
               .computeIfAbsent(
                  biomeSource.getNoiseBiome((chunkX << 2) + (x >> 2), 0, (chunkZ << 2) + (z >> 2), sampler),
                  holder -> Delayed.wrapperFactory.getBiomeWrapper(new Object[]{holder}, this.wrapper)
               );
         }

         IDhApiBiomeWrapper biome = quarts[quart];
         column.clear();
         if (tile.top < 656) {
            column.add(point(0, 15, tile.top, 656, air, biome));
         }

         int high = tile.top;

         while (high > 0) {
            int cell = c * 656 + high - 1;

            int low;
            for (low = high - 1; low > 0; low--) {
               int next = c * 656 + low - 1;
               if (tile.cells[next] != tile.cells[cell] || tile.sky[next] != tile.sky[cell] || tile.block[next] != tile.block[cell]) {
                  break;
               }
            }

            BlockState state = tile.cells[cell];
            IDhApiBlockStateWrapper block = state == null
               ? air
               : this.blocks.computeIfAbsent(state, s -> Delayed.wrapperFactory.getBlockStateWrapper(new Object[]{s}, this.wrapper));
            column.add(point(tile.block[cell], tile.sky[cell], low, high, block, biome));
            high = low;
         }

         out.setApiDataPointColumn(x, z, EDhApiWorldGenerationStep.FEATURES, column);
      }
   }

   private static DhApiTerrainDataPoint point(int block, int sky, int low, int high, IDhApiBlockStateWrapper state, IDhApiBiomeWrapper biome) {
      return DhApiTerrainDataPoint.create((byte)0, block, sky, 0 + low, 0 + high, state, biome);
   }

   public void preGeneratorTaskStart() {
   }

   public void close() {
   }

   private static final class Tile {
      final BlockState[] cells = new BlockState[2686976];
      final byte[] sky = new byte[2686976];
      final byte[] block = new byte[2686976];
      final int[] tops = new int[4096];
      final IntArrayFIFOQueue queue = new IntArrayFIFOQueue();
      int top;
   }
}
