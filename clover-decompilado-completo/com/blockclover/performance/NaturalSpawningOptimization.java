package com.blockclover.performance;

import com.blockclover.config.CloverServerConfig;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongSet;
import it.unimi.dsi.fastutil.objects.ObjectIterator;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import java.util.function.Consumer;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainerRO;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureSpawnOverride;
import org.jspecify.annotations.Nullable;

public final class NaturalSpawningOptimization {
   public static final int CELL_SHIFT = 7;
   public static final double SPAWN_DISTANCE_SQR = 16384.0;
   public static final long PERSISTENT_INTERVAL_TICKS = 400L;
   public static final int SPATIAL_GRID_MIN_PLAYERS = 8;
   public static final long CHUNK_MASK_REFRESH_TICKS = 200L;
   private static final MobCategory[] SPAWN_CATEGORIES = buildSpawnCategories();
   public static final int ALL_CATEGORIES_MASK = buildAllCategoriesMask();
   private static int activeChunkMask = ALL_CATEGORIES_MASK;
   @Nullable
   private static volatile NaturalSpawningOptimization.QaOverride qaOverride;
   public static final NaturalSpawningOptimization.PositionAccess<ServerPlayer> SERVER_PLAYER_POS = new NaturalSpawningOptimization.PositionAccess<ServerPlayer>() {
      public double x(ServerPlayer player) {
         return player.getX();
      }

      public double y(ServerPlayer player) {
         return player.getY();
      }

      public double z(ServerPlayer player) {
         return player.getZ();
      }
   };

   private NaturalSpawningOptimization() {
   }

   public static void setQaOverride(@Nullable NaturalSpawningOptimization.QaOverride override) {
      qaOverride = override;
   }

   public static boolean isEnabled() {
      NaturalSpawningOptimization.QaOverride override = qaOverride;
      return override != null ? override.optimize() : CloverServerConfig.spawningOptimize();
   }

   public static int maxSliceDivisor() {
      NaturalSpawningOptimization.QaOverride override = qaOverride;
      return override != null ? override.maxSliceDivisor() : CloverServerConfig.spawningMaxSliceDivisor();
   }

   public static int sliceChunkThreshold() {
      NaturalSpawningOptimization.QaOverride override = qaOverride;
      return override != null ? override.sliceChunkThreshold() : CloverServerConfig.spawningSliceChunkThreshold();
   }

   public static int spatialGridMinPlayers() {
      NaturalSpawningOptimization.QaOverride override = qaOverride;
      return override != null ? override.spatialGridMinPlayers() : 8;
   }

   public static boolean shouldUseSpatialGrid(int playerCount) {
      return isEnabled() && playerCount > spatialGridMinPlayers();
   }

   public static int computeStride(int spawningChunkCount) {
      return computeStride(isEnabled(), spawningChunkCount, sliceChunkThreshold(), maxSliceDivisor());
   }

   public static int computeStride(boolean optimize, int spawningChunkCount, int sliceChunkThreshold, int maxSliceDivisor) {
      if (optimize && maxSliceDivisor > 1 && spawningChunkCount > sliceChunkThreshold) {
         int threshold = Math.max(1, sliceChunkThreshold);
         long raw = ((long)spawningChunkCount + threshold - 1L) / threshold;
         return (int)Math.min((long)maxSliceDivisor, Math.max(1L, raw));
      } else {
         return 1;
      }
   }

   public static int chunkSliceBucket(int chunkX, int chunkZ, int stride) {
      if (stride <= 1) {
         return 0;
      } else {
         long h = (long)chunkZ << 32 ^ chunkX & 4294967295L;
         h ^= h >>> 33;
         h *= -49064778989728563L;
         h ^= h >>> 33;
         h *= -4265267296055464877L;
         h ^= h >>> 33;
         return Math.floorMod((int)(h ^ h >>> 32), stride);
      }
   }

   public static boolean shouldSpawnChunkThisTick(int chunkX, int chunkZ, long gameTime, int stride) {
      return stride <= 1 ? true : chunkSliceBucket(chunkX, chunkZ, stride) == Math.floorMod(gameTime, stride);
   }

   public static boolean shouldSpawnPersistentThisTick(long gameTime, int stride) {
      int clamped = Math.max(1, Math.min(400, stride));
      return Math.floorMod(gameTime, 400L) < clamped;
   }

   public static int categoryBit(MobCategory category) {
      return 1 << category.ordinal();
   }

   public static int categoryMask(List<MobCategory> categories) {
      int mask = 0;
      int i = 0;

      for (int n = categories.size(); i < n; i++) {
         mask |= categoryBit(categories.get(i));
      }

      return mask;
   }

   public static int activeChunkMask() {
      return activeChunkMask;
   }

   public static void setActiveChunkMask(int mask) {
      activeChunkMask = mask;
   }

   public static void resetActiveChunkMask() {
      activeChunkMask = ALL_CATEGORIES_MASK;
   }

   public static int blockToCell(double coord) {
      return (int)Math.floor(coord) >> 7;
   }

   public static int chunkCenterToCell(int chunkCoord) {
      return (chunkCoord << 4) + 8 >> 7;
   }

   public static long cellKey(int cellX, int cellZ) {
      return (long)cellX << 32 ^ cellZ & 4294967295L;
   }

   public static int computeChunkCategoryMask(LevelChunk chunk, ServerLevel level) {
      int mask = 0;
      Map<Structure, LongSet> references = chunk.getAllReferences();
      if (!references.isEmpty()) {
         if (level.dimension() == Level.NETHER) {
            mask |= categoryBit(MobCategory.MONSTER);
         }

         for (Structure structure : references.keySet()) {
            Map<MobCategory, StructureSpawnOverride> overrides = structure.spawnOverrides();
            if (!overrides.isEmpty()) {
               for (Entry<MobCategory, StructureSpawnOverride> entry : overrides.entrySet()) {
                  MobCategory category = entry.getKey();
                  if (category != MobCategory.MISC && !entry.getValue().spawns().isEmpty()) {
                     mask |= categoryBit(category);
                  }
               }
            }
         }

         if ((mask & ALL_CATEGORIES_MASK) == ALL_CATEGORIES_MASK) {
            return ALL_CATEGORIES_MASK;
         }
      }

      int[] maskBox = new int[]{mask};
      Consumer<Holder<Biome>> collector = holder -> {
         MobSpawnSettings settings = ((Biome)holder.value()).getMobSettings();
         int current = maskBox[0];

         for (MobCategory category : SPAWN_CATEGORIES) {
            int bit = categoryBit(category);
            if ((current & bit) == 0 && !settings.getMobs(category).isEmpty()) {
               current |= bit;
            }
         }

         maskBox[0] = current;
      };

      for (LevelChunkSection section : chunk.getSections()) {
         if (section != null) {
            PalettedContainerRO<Holder<Biome>> biomes = section.getBiomes();
            if (biomes.bitsPerEntry() == 0) {
               biomes.forEachInPalette(collector);
            } else {
               biomes.getAll(collector);
            }

            if ((maskBox[0] & ALL_CATEGORIES_MASK) == ALL_CATEGORIES_MASK) {
               return ALL_CATEGORIES_MASK;
            }
         }
      }

      return maskBox[0];
   }

   private static MobCategory[] buildSpawnCategories() {
      List<MobCategory> list = new ArrayList<>();

      for (MobCategory category : MobCategory.values()) {
         if (category != MobCategory.MISC) {
            list.add(category);
         }
      }

      return list.toArray(MobCategory[]::new);
   }

   private static int buildAllCategoriesMask() {
      int mask = 0;

      for (MobCategory category : SPAWN_CATEGORIES) {
         mask |= categoryBit(category);
      }

      return mask;
   }

   public interface PositionAccess<P> {
      double x(P var1);

      double y(P var1);

      double z(P var1);
   }

   public record QaOverride(boolean optimize, int maxSliceDivisor, int sliceChunkThreshold, int spatialGridMinPlayers) {
   }

   public static final class SpatialPlayerGrid<P> {
      private final Long2ObjectOpenHashMap<ArrayList<P>> cells = new Long2ObjectOpenHashMap();
      private final ArrayList<ArrayList<P>> pool = new ArrayList<>();
      private final ArrayList<P> cachedNearby = new ArrayList<>();
      private boolean cacheValid;
      private long cachedCellKey;
      private int count;

      public void reset() {
         if (!this.cells.isEmpty()) {
            ObjectIterator var1 = this.cells.values().iterator();

            while (var1.hasNext()) {
               ArrayList<P> bucket = (ArrayList<P>)var1.next();
               bucket.clear();
               this.pool.add(bucket);
            }

            this.cells.clear();
         }

         this.cachedNearby.clear();
         this.cacheValid = false;
         this.count = 0;
      }

      public void add(P player, double x, double z) {
         long key = NaturalSpawningOptimization.cellKey(NaturalSpawningOptimization.blockToCell(x), NaturalSpawningOptimization.blockToCell(z));
         ArrayList<P> bucket = (ArrayList<P>)this.cells.get(key);
         if (bucket == null) {
            bucket = this.pool.isEmpty() ? new ArrayList<>(4) : this.pool.remove(this.pool.size() - 1);
            this.cells.put(key, bucket);
         }

         bucket.add(player);
         this.count++;
         this.cacheValid = false;
      }

      public int size() {
         return this.count;
      }

      public boolean anyPlayerCloseEnoughForSpawning(int chunkX, int chunkZ, NaturalSpawningOptimization.PositionAccess<P> pos) {
         if (this.count == 0) {
            return false;
         } else {
            double centerX = (chunkX << 4) + 8.0;
            double centerZ = (chunkZ << 4) + 8.0;
            int cellX = NaturalSpawningOptimization.chunkCenterToCell(chunkX);
            int cellZ = NaturalSpawningOptimization.chunkCenterToCell(chunkZ);
            ArrayList<P> center = (ArrayList<P>)this.cells.get(NaturalSpawningOptimization.cellKey(cellX, cellZ));
            if (center != null && anyWithinHorizontalSpawnRange(center, centerX, centerZ, pos)) {
               return true;
            } else {
               for (int dx = -1; dx <= 1; dx++) {
                  for (int dz = -1; dz <= 1; dz++) {
                     if (dx != 0 || dz != 0) {
                        ArrayList<P> bucket = (ArrayList<P>)this.cells.get(NaturalSpawningOptimization.cellKey(cellX + dx, cellZ + dz));
                        if (bucket != null && anyWithinHorizontalSpawnRange(bucket, centerX, centerZ, pos)) {
                           return true;
                        }
                     }
                  }
               }

               return false;
            }
         }
      }

      public List<P> playersCloseForSpawning(int chunkX, int chunkZ, NaturalSpawningOptimization.PositionAccess<P> pos) {
         if (this.count == 0) {
            return List.of();
         } else {
            double centerX = (chunkX << 4) + 8.0;
            double centerZ = (chunkZ << 4) + 8.0;
            int cellX = NaturalSpawningOptimization.chunkCenterToCell(chunkX);
            int cellZ = NaturalSpawningOptimization.chunkCenterToCell(chunkZ);
            P single = null;
            ArrayList<P> many = null;

            for (int dx = -1; dx <= 1; dx++) {
               for (int dz = -1; dz <= 1; dz++) {
                  ArrayList<P> bucket = (ArrayList<P>)this.cells.get(NaturalSpawningOptimization.cellKey(cellX + dx, cellZ + dz));
                  if (bucket != null) {
                     int i = 0;

                     for (int n = bucket.size(); i < n; i++) {
                        P player = bucket.get(i);
                        double xd = centerX - pos.x(player);
                        double zd = centerZ - pos.z(player);
                        if (xd * xd + zd * zd < 16384.0) {
                           if (single == null) {
                              single = player;
                           } else {
                              if (many == null) {
                                 many = new ArrayList<>(4);
                                 many.add(single);
                              }

                              many.add(player);
                           }
                        }
                     }
                  }
               }
            }

            if (many != null) {
               return many;
            } else {
               return single != null ? List.of(single) : List.of();
            }
         }
      }

      @Nullable
      public P findNearestWithinSpawnRange(double x, double y, double z, NaturalSpawningOptimization.PositionAccess<P> pos) {
         if (this.count == 0) {
            return null;
         } else {
            int cellX = NaturalSpawningOptimization.blockToCell(x);
            int cellZ = NaturalSpawningOptimization.blockToCell(z);
            long key = NaturalSpawningOptimization.cellKey(cellX, cellZ);
            if (!this.cacheValid || this.cachedCellKey != key) {
               this.cachedNearby.clear();

               for (int dx = -1; dx <= 1; dx++) {
                  for (int dz = -1; dz <= 1; dz++) {
                     ArrayList<P> bucket = (ArrayList<P>)this.cells.get(NaturalSpawningOptimization.cellKey(cellX + dx, cellZ + dz));
                     if (bucket != null) {
                        this.cachedNearby.addAll(bucket);
                     }
                  }
               }

               this.cachedCellKey = key;
               this.cacheValid = true;
            }

            P best = null;
            double bestDistSqr = Double.MAX_VALUE;
            int i = 0;

            for (int n = this.cachedNearby.size(); i < n; i++) {
               P player = this.cachedNearby.get(i);
               double dx = pos.x(player) - x;
               double dy = pos.y(player) - y;
               double dzx = pos.z(player) - z;
               double distSqr = dx * dx + dy * dy + dzx * dzx;
               if (distSqr < bestDistSqr) {
                  bestDistSqr = distSqr;
                  best = player;
               }
            }

            return best != null && bestDistSqr <= 16384.0 ? best : null;
         }
      }

      private static <P> boolean anyWithinHorizontalSpawnRange(
         ArrayList<P> bucket, double centerX, double centerZ, NaturalSpawningOptimization.PositionAccess<P> pos
      ) {
         int i = 0;

         for (int n = bucket.size(); i < n; i++) {
            P player = bucket.get(i);
            double xd = centerX - pos.x(player);
            double zd = centerZ - pos.z(player);
            if (xd * xd + zd * zd < 16384.0) {
               return true;
            }
         }

         return false;
      }
   }

   public interface SpawnMaskCache {
      int blockclover$spawnableCategoryMask(ServerLevel var1, long var2);
   }

   public interface SpawningPlayerLookup {
      boolean blockclover$beginSpawningTick(ServerLevel var1);

      void blockclover$endSpawningTick();

      @Nullable
      ServerPlayer blockclover$findNearestSpawningPlayer(double var1, double var3, double var5);
   }

   public interface SpawningStats {
      int blockclover$lastSpawningStride();

      boolean blockclover$lastSpatialGridActive();
   }
}
