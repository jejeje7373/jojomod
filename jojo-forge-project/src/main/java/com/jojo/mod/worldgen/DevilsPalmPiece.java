package com.jojo.mod.worldgen;

import com.jojo.mod.registry.ModStructures;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;

public final class DevilsPalmPiece extends StructurePiece {
   private static final int HALF_RADIUS = 26;
   private final BlockPos center;
   private final int rotIndex;
   private final int[] spireGroundYs;

   private record SpireSpec(
      double baseX,
      double baseZ,
      double baseRadius,
      int height,
      double curveX,
      double curveZ,
      double ridgePhase
   ) {
   }

   // Five curved dark monoliths matching the Devil's Palm silhouette:
   // 4 finger spires along the left/back rim curving inward + 1 massive opposing thumb spire on the right curving left.
   private static final SpireSpec[] SPIRES = new SpireSpec[]{
      new SpireSpec(-17.5, -4.0, 3.9, 14, 4.6, 1.4, 0.4),   // Outer left curved claw spire
      new SpireSpec(-9.8, -11.0, 4.9, 23, 4.4, 2.0, 1.3),   // Tallest dominant index monolith
      new SpireSpec(-1.0, -14.2, 3.6, 16, 1.8, 1.8, 2.5),   // Sharp middle fang monolith
      new SpireSpec(7.2, -15.6, 2.9, 11, 1.2, 1.5, 3.7),    // Inner distant fourth spire
      new SpireSpec(15.2, -2.5, 5.3, 17, -6.6, 1.5, 5.1)    // Opposing curved thumb monolith on the right
   };

   public static int[] sampleSpireGroundHeights(
      BlockPos center, int rotIndex, ChunkGenerator generator, LevelHeightAccessor heightAccessor, RandomState randomState
   ) {
      int[] heights = new int[SPIRES.length];
      for (int i = 0; i < SPIRES.length; i++) {
         SpireSpec spire = SPIRES[i];
         double[] worldBase = toWorld(spire.baseX, spire.baseZ, rotIndex);
         int wx = Mth.floor((double)center.getX() + worldBase[0]);
         int wz = Mth.floor((double)center.getZ() + worldBase[1]);
         heights[i] = generator.getFirstOccupiedHeight(wx, wz, Types.WORLD_SURFACE_WG, heightAccessor, randomState);
      }

      return heights;
   }

   public DevilsPalmPiece(BlockPos center, Rotation rotation, int[] spireGroundYs) {
      super(
         ModStructures.DEVILS_PALM_PIECE.get(),
         0,
         new BoundingBox(
            center.getX() - HALF_RADIUS,
            center.getY() - 10,
            center.getZ() - HALF_RADIUS,
            center.getX() + HALF_RADIUS,
            center.getY() + 28,
            center.getZ() + HALF_RADIUS
         )
      );
      this.center = center;
      this.rotIndex = rotation.ordinal() & 3;
      this.spireGroundYs = spireGroundYs != null && spireGroundYs.length == SPIRES.length
         ? spireGroundYs.clone()
         : new int[]{center.getY(), center.getY(), center.getY(), center.getY(), center.getY()};
   }

   public DevilsPalmPiece(StructurePieceSerializationContext context, CompoundTag tag) {
      super(ModStructures.DEVILS_PALM_PIECE.get(), tag);
      this.center = new BlockPos(tag.getInt("CenterX"), tag.getInt("CenterY"), tag.getInt("CenterZ"));
      this.rotIndex = tag.getInt("RotIndex") & 3;
      int[] saved = tag.getIntArray("SpireGroundYs");
      this.spireGroundYs = saved.length == SPIRES.length
         ? saved
         : new int[]{this.center.getY(), this.center.getY(), this.center.getY(), this.center.getY(), this.center.getY()};
   }

   @Override
   protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
      tag.putInt("CenterX", this.center.getX());
      tag.putInt("CenterY", this.center.getY());
      tag.putInt("CenterZ", this.center.getZ());
      tag.putInt("RotIndex", this.rotIndex);
      tag.putIntArray("SpireGroundYs", this.spireGroundYs);
   }

   @Override
   public void postProcess(
      WorldGenLevel level,
      StructureManager structureManager,
      ChunkGenerator generator,
      RandomSource random,
      BoundingBox chunkBox,
      ChunkPos chunkPos,
      BlockPos pivot
   ) {
      int minX = Math.max(this.boundingBox.minX(), chunkBox.minX());
      int maxX = Math.min(this.boundingBox.maxX(), chunkBox.maxX());
      int minZ = Math.max(this.boundingBox.minZ(), chunkBox.minZ());
      int maxZ = Math.min(this.boundingBox.maxZ(), chunkBox.maxZ());

      BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();

      // Pass 1: Sculpt the sunken sandy Devil's Palm crater & wind-swept dune ridges blended into natural desert height
      for (int wx = minX; wx <= maxX; wx++) {
         for (int wz = minZ; wz <= maxZ; wz++) {
            double dx = (double)(wx - this.center.getX());
            double dz = (double)(wz - this.center.getZ());
            double dist = Math.hypot(dx, dz);
            if (dist <= 23.5) {
               double[] local = toLocal(dx, dz, this.rotIndex);
               double lx = local[0];
               double lz = local[1];
               int surfaceY = level.getHeight(Types.OCEAN_FLOOR_WG, wx, wz) - 1;
               if (surfaceY > level.getMinBuildHeight() + 8) {
                  double normR = dist / 23.5;
                  double craterBowl = -3.2 * Math.pow(1.0 - Mth.clamp(normR / 0.72, 0.0, 1.0), 1.6);
                  double rimWave = 1.35 * Math.exp(-Math.pow((normR - 0.68) / 0.16, 2.0));
                  double sandRipples = 0.45 * Math.sin(lx * 0.42 + Math.cos(lz * 0.31) * 1.4) * (1.0 - smoothStep((float)((normR - 0.78) / 0.22)));
                  double edgeFade = 1.0 - smoothStep((float)((normR - 0.80) / 0.20));
                  int deltaY = (int)Math.round((craterBowl + rimWave + sandRipples) * edgeFade);
                  int targetY = Math.max(level.getMinBuildHeight() + 6, surfaceY + deltaY);

                  for (int y = targetY + 1; y <= surfaceY + 4; y++) {
                     cursor.set(wx, y, wz);
                     BlockState existing = level.getBlockState(cursor);
                     if (!existing.isAir() && existing.getFluidState().isEmpty()) {
                        level.setBlock(cursor, Blocks.AIR.defaultBlockState(), 2);
                     }
                  }

                  for (int y = Math.min(surfaceY - 3, targetY - 3); y <= targetY; y++) {
                     cursor.set(wx, y, wz);
                     if (y == targetY) {
                        boolean centerSacredSand = dist < 3.6 && ((wx + wz) & 3) == 0;
                        level.setBlock(
                           cursor,
                           centerSacredSand ? Blocks.CHISELED_SANDSTONE.defaultBlockState() : Blocks.SAND.defaultBlockState(),
                           2
                        );
                     } else if (y >= targetY - 1) {
                        level.setBlock(cursor, Blocks.SAND.defaultBlockState(), 2);
                     } else {
                        level.setBlock(cursor, Blocks.SMOOTH_SANDSTONE.defaultBlockState(), 2);
                     }
                  }

                  if (dist > 5.0 && dist < 17.5 && ((wx * 31 + wz * 17) & 63) == 0) {
                     cursor.set(wx, targetY + 1, wz);
                     if (level.getBlockState(cursor).isAir()) {
                        level.setBlock(cursor, Blocks.DEAD_BUSH.defaultBlockState(), 2);
                     }
                  }
               }
            }
         }
      }

      // Pass 2: Build the 5 curved, jagged dark stone monoliths rising like a giant hand out of the desert
      for (int i = 0; i < SPIRES.length; i++) {
         buildSpire(level, chunkBox, cursor, SPIRES[i], this.spireGroundYs[i]);
      }
   }

   private void buildSpire(WorldGenLevel level, BoundingBox chunkBox, BlockPos.MutableBlockPos cursor, SpireSpec spire, int groundY) {
      int totalSteps = (spire.height + 5) * 2;
      for (int step = 0; step <= totalSteps; step++) {
         double dy = -5.0 + (double)step * 0.5;
         double t = Mth.clamp(dy / (double)spire.height, 0.0, 1.0);
         double curveFactor = Math.pow(t, 1.65);
         double localCenterX = spire.baseX + spire.curveX * curveFactor;
         double localCenterZ = spire.baseZ + spire.curveZ * curveFactor;
         double[] worldOffset = toWorld(localCenterX, localCenterZ, this.rotIndex);
         double cx = (double)this.center.getX() + worldOffset[0];
         double cz = (double)this.center.getZ() + worldOffset[1];
         int wy = groundY + Mth.floor(dy);
         if (wy < this.boundingBox.minY() || wy > this.boundingBox.maxY()) {
            continue;
         }

         double skirtBoost = dy < 0.0 ? 1.0 + (-dy) * 0.16 : 1.0;
         double radius = Math.max(0.52, spire.baseRadius * Math.pow(1.0 - t * 0.92, 1.28) * skirtBoost);
         int scan = Mth.ceil(radius + 1.5);

         int minX = Math.max(chunkBox.minX(), Mth.floor(cx) - scan);
         int maxX = Math.min(chunkBox.maxX(), Mth.floor(cx) + scan);
         int minZ = Math.max(chunkBox.minZ(), Mth.floor(cz) - scan);
         int maxZ = Math.min(chunkBox.maxZ(), Mth.floor(cz) + scan);

         for (int wx = minX; wx <= maxX; wx++) {
            for (int wz = minZ; wz <= maxZ; wz++) {
               double ox = (double)wx + 0.5 - cx;
               double oz = (double)wz + 0.5 - cz;
               double dist = Math.hypot(ox, oz);
               double angle = Math.atan2(oz, ox);
               double facet = 1.0
                  + 0.22 * Math.cos(3.0 * angle + spire.ridgePhase)
                  + 0.12 * Math.sin(5.0 * angle - t * 3.5);
               double ledge = 1.0 + 0.08 * Math.sin(dy * 1.15 + spire.ridgePhase);
               double effectiveRadius = radius * facet * ledge;
               if (dist <= effectiveRadius) {
                  cursor.set(wx, wy, wz);
                  BlockState block = pickMonolithBlock(wx, wy, wz, t, dist / Math.max(0.01, effectiveRadius));
                  level.setBlock(cursor, block, 2);
               } else if (dy <= 1.5 && dy >= -2.0 && dist <= effectiveRadius + 1.15) {
                  int localGround = level.getHeight(Types.OCEAN_FLOOR_WG, wx, wz) - 1;
                  if (wy <= localGround + 1) {
                     cursor.set(wx, wy, wz);
                     level.setBlock(cursor, wy == localGround + 1 ? Blocks.SAND.defaultBlockState() : Blocks.SMOOTH_SANDSTONE.defaultBlockState(), 2);
                  }
               }
            }
         }
      }
   }

   private static BlockState pickMonolithBlock(int x, int y, int z, double heightRatio, double radialRatio) {
      int hash = (x * 73428767 ^ y * 912931 ^ z * 433494437) & 31;
      if (heightRatio > 0.08 && heightRatio < 0.45 && radialRatio > 0.72 && hash == 0) {
         return Blocks.GILDED_BLACKSTONE.defaultBlockState();
      }
      if (heightRatio > 0.72) {
         return (hash & 3) == 0 ? Blocks.POLISHED_BLACKSTONE.defaultBlockState() : Blocks.BLACKSTONE.defaultBlockState();
      }
      if (heightRatio > 0.22) {
         return switch (hash & 7) {
            case 0, 1 -> Blocks.POLISHED_BLACKSTONE.defaultBlockState();
            case 2, 3 -> Blocks.COBBLED_DEEPSLATE.defaultBlockState();
            case 4 -> Blocks.SMOOTH_BASALT.defaultBlockState();
            case 5 -> Blocks.TUFF.defaultBlockState();
            default -> Blocks.BLACKSTONE.defaultBlockState();
         };
      }
      return switch (hash & 7) {
         case 0 -> Blocks.SMOOTH_SANDSTONE.defaultBlockState();
         case 1 -> Blocks.TUFF.defaultBlockState();
         case 2, 3 -> Blocks.COBBLED_DEEPSLATE.defaultBlockState();
         default -> Blocks.BLACKSTONE.defaultBlockState();
      };
   }

   private static double[] toWorld(double lx, double lz, int rot) {
      return switch (rot & 3) {
         case 1 -> new double[]{-lz, lx};
         case 2 -> new double[]{-lx, -lz};
         case 3 -> new double[]{lz, -lx};
         default -> new double[]{lx, lz};
      };
   }

   private static double[] toLocal(double wx, double wz, int rot) {
      return switch (rot & 3) {
         case 1 -> new double[]{wz, -wx};
         case 2 -> new double[]{-wx, -wz};
         case 3 -> new double[]{-wz, wx};
         default -> new double[]{wx, wz};
      };
   }

   private static float smoothStep(float value) {
      float t = Mth.clamp(value, 0.0F, 1.0F);
      return t * t * (3.0F - 2.0F * t);
   }
}
