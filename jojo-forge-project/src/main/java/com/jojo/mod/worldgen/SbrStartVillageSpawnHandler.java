package com.jojo.mod.worldgen;

import com.jojo.mod.JojoMod;
import com.mojang.datafixers.util.Pair;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.NoiseColumn;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Hooks world creation (LevelEvent.CreateSpawnPosition) so every new Overworld
 * generates SbrStartVillageStructure (Silverton) directly in a dry, flat minecraft:desert
 * biome and sets the native world spawn right in Silverton's central plaza
 * — before any player joins and without any post-login teleportation.
 */
@Mod.EventBusSubscriber(modid = JojoMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class SbrStartVillageSpawnHandler {
   private static final int DESERT_SEARCH_RADIUS_BLOCKS = 12800;
   private static final int DRY_BUFFER_BLOCKS = 16;
   private static final int WATER_GRID_STEP = 8;

   private SbrStartVillageSpawnHandler() {
   }

   @SubscribeEvent
   public static void onCreateSpawnPosition(LevelEvent.CreateSpawnPosition event) {
      if (!(event.getLevel() instanceof ServerLevel overworld)) {
         return;
      }
      if (!overworld.dimension().equals(Level.OVERWORLD)) {
         return;
      }

      try {
         BlockPos plazaPos = generateDesertSilvertonAtSpawn(overworld);
         if (plazaPos != null) {
            event.getSettings().setSpawn(plazaPos, 0.0F);
            overworld.setDefaultSpawnPos(plazaPos, 0.0F);
            overworld.getGameRules().getRule(GameRules.RULE_SPAWN_RADIUS).set(0, overworld.getServer());
            event.setCanceled(true);
            JojoMod.LOGGER.info("Generated dry flat desert Silverton at world creation; native world spawn set to {}", plazaPos);
         }
      } catch (Exception e) {
         JojoMod.LOGGER.error("Failed to generate desert Silverton during CreateSpawnPosition", e);
      }
   }

   private static BlockPos generateDesertSilvertonAtSpawn(ServerLevel overworld) {
      ChunkGenerator gen = overworld.getChunkSource().getGenerator();
      RandomState randomState = overworld.getChunkSource().randomState();
      int seaLevel = gen.getSeaLevel();

      // 1. Collect candidate desert regions (starting near (0,0), plus fallback quadrants if the first desert is cut by rivers).
      List<BlockPos> desertCenters = new ArrayList<>();
      BlockPos[] anchors = new BlockPos[]{
         BlockPos.ZERO,
         new BlockPos(2400, seaLevel, 0),
         new BlockPos(-2400, seaLevel, 0),
         new BlockPos(0, seaLevel, 2400),
         new BlockPos(0, seaLevel, -2400)
      };

      for (BlockPos anchor : anchors) {
         if (isDesertAt(gen, randomState, anchor.getX(), seaLevel, anchor.getZ())) {
            addDistinctCenter(desertCenters, anchor);
         } else {
            Pair<BlockPos, Holder<Biome>> desert = overworld.findClosestBiome3d(
               b -> b.is(Biomes.DESERT), anchor, DESERT_SEARCH_RADIUS_BLOCKS, 64, 64
            );
            if (desert != null) {
               addDistinctCenter(desertCenters, desert.getFirst());
            }
         }
         // Fast-path: try to find a strictly dry, flat desert spot right away in the first desert found.
         if (!desertCenters.isEmpty()) {
            BlockPos found = findBestDesertOrigin(overworld, gen, randomState, seaLevel, desertCenters.get(desertCenters.size() - 1), true, 8);
            if (found != null) {
               return placeAndSealSilverton(overworld, gen, found);
            }
         }
      }

      // 2. Relax flatness slightly (still 100% dry on dense 8-block grid + 16-block buffer, no rivers/water/aquifers).
      for (BlockPos center : desertCenters) {
         BlockPos found = findBestDesertOrigin(overworld, gen, randomState, seaLevel, center, true, 12);
         if (found != null) {
            return placeAndSealSilverton(overworld, gen, found);
         }
      }
      for (BlockPos center : desertCenters) {
         BlockPos found = findBestDesertOrigin(overworld, gen, randomState, seaLevel, center, false, 14);
         if (found != null) {
            return placeAndSealSilverton(overworld, gen, found);
         }
      }

      // 3. Final safety fallback (still enforces no surface water on the dense grid).
      BlockPos fallbackCenter = desertCenters.isEmpty() ? BlockPos.ZERO : desertCenters.get(0);
      BlockPos dryFallback = findBestDesertOrigin(overworld, gen, randomState, seaLevel, fallbackCenter, false, 24);
      if (dryFallback != null) {
         return placeAndSealSilverton(overworld, gen, dryFallback);
      }

      int sy = gen.getFirstOccupiedHeight(
         fallbackCenter.getX(), fallbackCenter.getZ(), Heightmap.Types.WORLD_SURFACE_WG, overworld, randomState
      );
      int ground = Math.max(seaLevel + 8, sy);
      BlockPos lastResort = new BlockPos(
         fallbackCenter.getX() - SbrStartVillageCorePiece.SIZE_X / 2,
         ground - 1 - SbrStartVillageCorePiece.STREET_LOCAL_Y,
         fallbackCenter.getZ() - SbrStartVillageCorePiece.SIZE_Z / 2
      );
      return placeAndSealSilverton(overworld, gen, lastResort);
   }

   private static void addDistinctCenter(List<BlockPos> centers, BlockPos candidate) {
      for (BlockPos existing : centers) {
         long dx = (long)existing.getX() - candidate.getX();
         long dz = (long)existing.getZ() - candidate.getZ();
         if (dx * dx + dz * dz < 600L * 600L) {
            return;
         }
      }
      centers.add(candidate);
   }

   private static BlockPos findBestDesertOrigin(
      ServerLevel overworld,
      ChunkGenerator gen,
      RandomState randomState,
      int seaLevel,
      BlockPos desertCenter,
      boolean requireAllCornersDesert,
      int maxTerrainDiff
   ) {
      BlockPos bestOrigin = null;
      int bestDiff = Integer.MAX_VALUE;

      // Spiral outward up to +/- 768 blocks in 64-block steps.
      for (int ring = 0; ring <= 12; ring++) {
         int step = ring * 64;
         for (int ox = -step; ox <= step; ox += 64) {
            for (int oz = -step; oz <= step; oz += 64) {
               if (ring > 0 && Math.abs(ox) != step && Math.abs(oz) != step) {
                  continue;
               }
               int cx = desertCenter.getX() + ox;
               int cz = desertCenter.getZ() + oz;
               if (!isDesertAt(gen, randomState, cx, seaLevel, cz)) {
                  continue;
               }

               int originX = cx - SbrStartVillageCorePiece.SIZE_X / 2;
               int originZ = cz - SbrStartVillageCorePiece.SIZE_Z / 2;
               int maxX = originX + SbrStartVillageCorePiece.SIZE_X - 1;
               int maxZ = originZ + SbrStartVillageCorePiece.SIZE_Z - 1;

               int[][] corners = new int[][]{{originX, originZ}, {maxX, originZ}, {originX, maxZ}, {maxX, maxZ}};
               if (requireAllCornersDesert) {
                  boolean allDesert = true;
                  for (int[] c : corners) {
                     if (!isDesertAt(gen, randomState, c[0], seaLevel, c[1])) {
                        allDesert = false;
                        break;
                     }
                  }
                  if (!allDesert) {
                     continue;
                  }
               }

               // 1. Check flatness & biome across corners + 32-block interior grid.
               boolean rejected = false;
               int minY = Integer.MAX_VALUE;
               int maxY = Integer.MIN_VALUE;
               int sumY = 0;
               int countY = 0;

               for (int wx = originX; wx <= maxX && !rejected; wx += 32) {
                  for (int wz = originZ; wz <= maxZ; wz += 32) {
                     if (isWetBiomeAt(gen, randomState, wx, seaLevel, wz)) {
                        rejected = true;
                        break;
                     }
                     int sy = gen.getFirstOccupiedHeight(wx, wz, Heightmap.Types.WORLD_SURFACE_WG, overworld, randomState);
                     int oy = gen.getFirstOccupiedHeight(wx, wz, Heightmap.Types.OCEAN_FLOOR_WG, overworld, randomState);
                     if (sy <= seaLevel + 2 || sy > oy) {
                        rejected = true;
                        break;
                     }
                     minY = Math.min(minY, sy);
                     maxY = Math.max(maxY, sy);
                     sumY += sy;
                     countY++;
                     if (maxY - minY > maxTerrainDiff) {
                        rejected = true;
                        break;
                     }
                  }
               }
               if (rejected || countY == 0) {
                  continue;
               }

               int ground = Math.max(seaLevel + 4, Math.round((float)sumY / (float)countY));
               int baseOriginY = ground - 1 - SbrStartVillageCorePiece.STREET_LOCAL_Y;

               // 2. Dense 8-block anti-water & anti-river check across footprint + 16-block exterior buffer.
               int checkMinX = originX - DRY_BUFFER_BLOCKS;
               int checkMaxX = maxX + DRY_BUFFER_BLOCKS;
               int checkMinZ = originZ - DRY_BUFFER_BLOCKS;
               int checkMaxZ = maxZ + DRY_BUFFER_BLOCKS;

               for (int wx = checkMinX; wx <= checkMaxX && !rejected; wx += WATER_GRID_STEP) {
                  for (int wz = checkMinZ; wz <= checkMaxZ; wz += WATER_GRID_STEP) {
                     if (isWetBiomeAt(gen, randomState, wx, seaLevel, wz)) {
                        rejected = true;
                        break;
                     }
                     int sy = gen.getFirstOccupiedHeight(wx, wz, Heightmap.Types.WORLD_SURFACE_WG, overworld, randomState);
                     int oy = gen.getFirstOccupiedHeight(wx, wz, Heightmap.Types.OCEAN_FLOOR_WG, overworld, randomState);
                     if (sy <= seaLevel + 2 || sy > oy) {
                        rejected = true;
                        break;
                     }
                     if (hasFluidInRange(gen, overworld, randomState, wx, wz, Math.min(baseOriginY, seaLevel - 2), sy + 1)) {
                        rejected = true;
                        break;
                     }
                  }
               }

               if (!rejected) {
                  int diff = maxY - minY;
                  if (diff < bestDiff) {
                     bestDiff = diff;
                     bestOrigin = new BlockPos(originX, baseOriginY, originZ);
                     // Early exit as soon as we find an exceptionally flat dry desert plain.
                     if (bestDiff <= 4) {
                        return bestOrigin;
                     }
                  }
               }
            }
         }
         if (bestOrigin != null) {
            return bestOrigin;
         }
      }

      return bestOrigin;
   }

   private static BlockPos placeAndSealSilverton(ServerLevel overworld, ChunkGenerator gen, BlockPos bestOrigin) {
      SbrStartVillageCorePiece piece = new SbrStartVillageCorePiece(overworld.getStructureManager(), bestOrigin, Rotation.NONE);
      BoundingBox bb = piece.getBoundingBox();
      int minCx = bb.minX() >> 4;
      int maxCx = bb.maxX() >> 4;
      int minCz = bb.minZ() >> 4;
      int maxCz = bb.maxZ() >> 4;

      for (int cx = minCx; cx <= maxCx; cx++) {
         for (int cz = minCz; cz <= maxCz; cz++) {
            overworld.getChunk(cx, cz);
            BoundingBox chunkBox = new BoundingBox(
               cx << 4, overworld.getMinBuildHeight(), cz << 4,
               (cx << 4) + 15, overworld.getMaxBuildHeight() - 1, (cz << 4) + 15
            );
            piece.postProcess(
               overworld,
               overworld.structureManager(),
               gen,
               overworld.getRandom(),
               chunkBox,
               new ChunkPos(cx, cz),
               bestOrigin
            );
         }
      }

      // Final anti-aquifer perimeter seal: remove/plug any fluid within 4 blocks of the bounding box.
      sealPerimeterFluids(overworld, bb, bestOrigin.getY() + SbrStartVillageCorePiece.STREET_LOCAL_Y);

      return findSafeStandingPos(overworld, piece.getPlazaWorldPos());
   }

   private static void sealPerimeterFluids(ServerLevel level, BoundingBox bb, int streetWorldY) {
      int minX = bb.minX() - 4;
      int maxX = bb.maxX() + 4;
      int minZ = bb.minZ() - 4;
      int maxZ = bb.maxZ() + 4;
      int minY = Math.max(level.getMinBuildHeight() + 1, bb.minY() - 2);
      int maxY = Math.min(level.getMaxBuildHeight() - 1, bb.maxY() + 8);
      BlockState sandstone = Blocks.SANDSTONE.defaultBlockState();
      BlockState air = Blocks.AIR.defaultBlockState();
      BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();

      for (int x = minX; x <= maxX; x++) {
         boolean onBorderX = x < bb.minX() || x > bb.maxX();
         for (int z = minZ; z <= maxZ; z++) {
            boolean onBorder = onBorderX || z < bb.minZ() || z > bb.maxZ();
            for (int y = maxY; y >= minY; y--) {
               pos.set(x, y, z);
               BlockState state = level.getBlockState(pos);
               if (!state.getFluidState().isEmpty()) {
                  if (onBorder || y < streetWorldY) {
                     level.setBlock(pos, sandstone, 2);
                  } else {
                     level.setBlock(pos, air, 2);
                  }
               }
            }
         }
      }
   }

   private static boolean isDesertAt(ChunkGenerator gen, RandomState randomState, int wx, int wy, int wz) {
      Holder<Biome> biome = gen.getBiomeSource().getNoiseBiome(wx >> 2, wy >> 2, wz >> 2, randomState.sampler());
      return biome.is(Biomes.DESERT);
   }

   private static boolean isWetBiomeAt(ChunkGenerator gen, RandomState randomState, int wx, int wy, int wz) {
      Holder<Biome> biome = gen.getBiomeSource().getNoiseBiome(wx >> 2, wy >> 2, wz >> 2, randomState.sampler());
      return biome.is(BiomeTags.IS_RIVER) || biome.is(BiomeTags.IS_OCEAN) || biome.is(BiomeTags.IS_BEACH);
   }

   private static boolean hasFluidInRange(
      ChunkGenerator gen, ServerLevel overworld, RandomState randomState, int wx, int wz, int minY, int maxY
   ) {
      NoiseColumn col = gen.getBaseColumn(wx, wz, overworld, randomState);
      for (int y = maxY; y >= minY; y -= 2) {
         if (!col.getBlock(y).getFluidState().isEmpty()) {
            return true;
         }
      }
      return !col.getBlock(minY).getFluidState().isEmpty();
   }

   private static BlockPos findSafeStandingPos(ServerLevel level, BlockPos preferred) {
      if (isSafeFeet(level, preferred)) {
         return preferred;
      }
      for (int dy = 1; dy <= 6; dy++) {
         BlockPos up = preferred.above(dy);
         if (isSafeFeet(level, up)) {
            return up;
         }
         BlockPos down = preferred.below(dy);
         if (isSafeFeet(level, down)) {
            return down;
         }
      }
      int topY = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, preferred.getX(), preferred.getZ());
      return new BlockPos(preferred.getX(), Math.max(level.getSeaLevel() + 1, topY), preferred.getZ());
   }

   private static boolean isSafeFeet(ServerLevel level, BlockPos pos) {
      return level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()
         && level.getBlockState(pos.above()).getCollisionShape(level, pos.above()).isEmpty()
         && level.getBlockState(pos).getFluidState().isEmpty()
         && !level.getBlockState(pos.below()).getCollisionShape(level, pos.below()).isEmpty();
   }
}