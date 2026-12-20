package com.jojo.mod.worldgen;

import com.jojo.mod.mob.BuildingType;
import com.jojo.mod.mob.HabitantEntity;
import com.jojo.mod.mob.HabitantRole;
import com.jojo.mod.mob.ModCustomMobs;
import java.util.Arrays;
import java.util.Optional;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CeilingHangingSignBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.LayeredCauldronBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.WallSignBlock;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

public final class SbrStructureBuilder {
   public record FlatPlacement(BlockPos origin, Rotation rotation) {
   }

   private SbrStructureBuilder() {
   }

   public static Optional<FlatPlacement> findFlatPlacement(
      Structure.GenerationContext context,
      int localMinX,
      int localMaxX,
      int localMinZ,
      int localMaxZ,
      int maxSpan,
      int floorLocalY
   ) {
      ChunkPos chunkPos = context.chunkPos();
      int baseX = chunkPos.getMiddleBlockX();
      int baseZ = chunkPos.getMiddleBlockZ();
      BlockPos basePos = new BlockPos(baseX, 0, baseZ);
      ChunkGenerator gen = context.chunkGenerator();
      int seaLevel = gen.getSeaLevel();

      Rotation[] allRots = Rotation.values();
      int startIdx = Rotation.getRandom(context.random()).ordinal();

      int sMinX = localMinX - 8;
      int sMaxX = localMaxX + 8;
      int sMinZ = localMinZ - 8;
      int sMaxZ = localMaxZ + 8;

      Rotation bestRot = null;
      int bestSpan = Integer.MAX_VALUE;
      int bestMaxY = 0;

      for (int r = 0; r < allRots.length; r++) {
         Rotation rot = allRots[(startIdx + r) % allRots.length];
         int[] heights = new int[25];
         int minY = Integer.MAX_VALUE;
         int maxY = Integer.MIN_VALUE;
         boolean valid = true;
         int idx = 0;

         for (int ix = 0; ix < 5 && valid; ix++) {
            int lx = sMinX + (sMaxX - sMinX) * ix / 4;
            for (int iz = 0; iz < 5; iz++) {
               int lz = sMinZ + (sMaxZ - sMinZ) * iz / 4;
               BlockPos sample = toWorld(basePos, lx, 0, lz, rot);
               int wx = sample.getX();
               int wz = sample.getZ();

               int surfaceY = gen.getFirstOccupiedHeight(
                  wx, wz, Heightmap.Types.WORLD_SURFACE_WG, context.heightAccessor(), context.randomState()
               );
               int solidY = gen.getFirstOccupiedHeight(
                  wx, wz, Heightmap.Types.OCEAN_FLOOR_WG, context.heightAccessor(), context.randomState()
               );

               if (surfaceY > solidY + 1 || solidY < seaLevel - 1 || solidY > seaLevel + 32) {
                  valid = false;
                  break;
               }
               heights[idx++] = solidY;
               if (solidY < minY) {
                  minY = solidY;
               }
               if (solidY > maxY) {
                  maxY = solidY;
               }
            }
         }

         if (!valid) {
            continue;
         }

         int span = maxY - minY;
         Arrays.sort(heights);
         int medianY = heights[12];
         if (span <= maxSpan && maxY - medianY <= 4 && span < bestSpan) {
            bestSpan = span;
            bestRot = rot;
            bestMaxY = maxY;
         }
      }

      if (bestRot == null) {
         return Optional.empty();
      }

      int originY = Math.max(seaLevel - floorLocalY, bestMaxY - floorLocalY);
      return Optional.of(new FlatPlacement(new BlockPos(baseX, originY, baseZ), bestRot));
   }

   public static int coordHash(int x, int y, int z) {
      int h = x * 374761393 + y * 668265263 + z * 1274126177;
      h = (h ^ (h >>> 13)) * 1274126177;
      return h ^ (h >>> 16);
   }

   public static BlockState pick(int x, int y, int z, BlockState... palette) {
      return palette[Math.floorMod(coordHash(x, y, z), palette.length)];
   }

   public static int roll(int x, int y, int z, int bound) {
      return Math.floorMod(coordHash(x, y, z), bound);
   }

   public static BlockState stair(Block block, Direction facing, Half half) {
      return block.defaultBlockState().setValue(StairBlock.FACING, facing).setValue(StairBlock.HALF, half);
   }

   public static BlockState slab(Block block, SlabType type) {
      return block.defaultBlockState().setValue(SlabBlock.TYPE, type);
   }

   public static BlockState log(Block block, Direction.Axis axis) {
      return block.defaultBlockState().setValue(RotatedPillarBlock.AXIS, axis);
   }

   public static BlockState trapdoor(Block block, Direction facing, Half half, boolean open) {
      return block.defaultBlockState()
         .setValue(TrapDoorBlock.FACING, facing)
         .setValue(TrapDoorBlock.HALF, half)
         .setValue(TrapDoorBlock.OPEN, open);
   }

   public static BlockState hangingLantern() {
      return Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true);
   }

   public static BlockState standingLantern() {
      return Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, false);
   }

   public static BlockState waterCauldron() {
      return Blocks.WATER_CAULDRON.defaultBlockState().setValue(LayeredCauldronBlock.LEVEL, 3);
   }

   public static BlockState ladder(Direction facing) {
      return Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, facing);
   }

   public static BlockState wallSign(Block signBlock, Direction facing) {
      return signBlock.defaultBlockState().setValue(WallSignBlock.FACING, facing);
   }

   public static BlockState hangingSign(Block signBlock, int rotationSegment) {
      return signBlock.defaultBlockState()
         .setValue(CeilingHangingSignBlock.ROTATION, rotationSegment & 15)
         .setValue(CeilingHangingSignBlock.ATTACHED, false);
   }

   public static BlockPos toWorld(BlockPos origin, int lx, int ly, int lz, Rotation rot) {
      return StructureTemplate.transform(new BlockPos(lx, ly, lz), Mirror.NONE, rot, BlockPos.ZERO).offset(origin);
   }

   public static void setBlock(WorldGenLevel level, BoundingBox chunkBox, BlockPos origin, Rotation rot, int lx, int ly, int lz, BlockState state) {
      BlockPos pos = toWorld(origin, lx, ly, lz, rot);
      if (chunkBox.isInside(pos)) {
         level.setBlock(pos, state.rotate(rot), 2);
      }
   }

   public static void setConnectedBlock(
      WorldGenLevel level, BoundingBox chunkBox, BlockPos origin, Rotation rot, int lx, int ly, int lz, BlockState state
   ) {
      BlockPos pos = toWorld(origin, lx, ly, lz, rot);
      if (!chunkBox.isInside(pos)) {
         return;
      }
      BlockState rotated = state.rotate(rot);
      for (Direction dir : Direction.Plane.HORIZONTAL) {
         BlockPos neighborPos = pos.relative(dir);
         BlockState neighborState = level.getBlockState(neighborPos);
         rotated = rotated.updateShape(dir, neighborState, level, pos, neighborPos);
      }
      level.setBlock(pos, rotated, 2);

      for (Direction dir : Direction.Plane.HORIZONTAL) {
         BlockPos neighborPos = pos.relative(dir);
         if (chunkBox.isInside(neighborPos)) {
            BlockState neighborState = level.getBlockState(neighborPos);
            Block nb = neighborState.getBlock();
            if (nb instanceof FenceBlock || nb instanceof IronBarsBlock || nb instanceof WallBlock) {
               BlockState updated = neighborState.updateShape(dir.getOpposite(), rotated, level, neighborPos, pos);
               if (!updated.equals(neighborState)) {
                  level.setBlock(neighborPos, updated, 2);
               }
            }
         }
      }
   }

   public static void placeWallSignWithText(
      WorldGenLevel level,
      BoundingBox chunkBox,
      BlockPos origin,
      Rotation rot,
      int lx,
      int ly,
      int lz,
      Block wallSignBlock,
      Direction localFacing,
      String... lines
   ) {
      BlockPos pos = toWorld(origin, lx, ly, lz, rot);
      if (!chunkBox.isInside(pos)) {
         return;
      }
      level.setBlock(pos, wallSign(wallSignBlock, localFacing).rotate(rot), 2);
      writeSignLines(level, pos, false, lines);
   }

   public static void placeHangingSignWithText(
      WorldGenLevel level,
      BoundingBox chunkBox,
      BlockPos origin,
      Rotation rot,
      int lx,
      int ly,
      int lz,
      Block hangingSignBlock,
      int rotationSegment,
      String... lines
   ) {
      BlockPos pos = toWorld(origin, lx, ly, lz, rot);
      if (!chunkBox.isInside(pos)) {
         return;
      }
      level.setBlock(pos, hangingSign(hangingSignBlock, rotationSegment).rotate(rot), 2);
      writeSignLines(level, pos, true, lines);
   }

   private static void writeSignLines(WorldGenLevel level, BlockPos pos, boolean bothSides, String... lines) {
      if (lines == null || lines.length == 0) {
         return;
      }
      try {
         if (level.getBlockEntity(pos) instanceof SignBlockEntity sign) {
            SignText front = sign.getFrontText();
            int max = Math.min(4, lines.length);
            for (int i = 0; i < max; i++) {
               if (lines[i] != null) {
                  front = front.setMessage(i, Component.literal(lines[i]));
               }
            }
            if (sign.hasLevel()) {
               sign.setText(front, true);
               if (bothSides) {
                  sign.setText(front, false);
               }
               sign.setChanged();
            } else {
               SignText finalFront = front;
               CompoundTag tag = sign.saveWithoutMetadata();
               SignText.DIRECT_CODEC.encodeStart(NbtOps.INSTANCE, finalFront).result().ifPresent(encoded -> {
                  tag.put("front_text", encoded);
                  if (bothSides) {
                     tag.put("back_text", encoded.copy());
                  }
               });
               sign.load(tag);
            }
         }
      } catch (Exception ignored) {
      }
   }

   public static boolean isSolidNaturalGround(BlockState state) {
      return state.blocksMotion()
         && state.getFluidState().isEmpty()
         && !state.is(BlockTags.LEAVES)
         && !state.is(BlockTags.LOGS)
         && !state.is(Blocks.CACTUS);
   }

   public static void buildPillarToGround(
      WorldGenLevel level,
      BoundingBox chunkBox,
      BlockPos origin,
      Rotation rot,
      int lx,
      int topY,
      int lz,
      BlockState pillarState,
      int maxDepth
   ) {
      BlockPos top = toWorld(origin, lx, topY, lz, rot);
      if (!chunkBox.isInside(top)) {
         return;
      }
      BlockState rotated = pillarState.rotate(rot);
      for (int dy = 0; dy <= maxDepth; dy++) {
         BlockPos target = top.below(dy);
         if (dy > 0 && isSolidNaturalGround(level.getBlockState(target))) {
            break;
         }
         level.setBlock(target, rotated, 2);
      }
   }

   public static void buildDeepFoundation(
      WorldGenLevel level,
      BoundingBox chunkBox,
      BlockPos origin,
      Rotation rot,
      int x0,
      int z0,
      int x1,
      int z1,
      int floorY,
      BlockState[] floorPalette,
      BlockState[] supportPalette,
      BlockState pillarBlock,
      int maxDepth
   ) {
      int minX = Math.min(x0, x1);
      int maxX = Math.max(x0, x1);
      int minZ = Math.min(z0, z1);
      int maxZ = Math.max(z0, z1);
      BlockState rotatedPillar = pillarBlock.rotate(rot);
      for (int x = minX; x <= maxX; x++) {
         for (int z = minZ; z <= maxZ; z++) {
            BlockPos top = toWorld(origin, x, floorY, z, rot);
            if (!chunkBox.isInside(top)) {
               continue;
            }
            level.setBlock(top, pick(x, floorY, z, floorPalette).rotate(rot), 2);
            boolean onX = x == minX || x == maxX;
            boolean onZ = z == minZ || z == maxZ;
            boolean isPillar = (onX && onZ)
               || (onX && Math.floorMod(z - minZ, 4) == 0)
               || (onZ && Math.floorMod(x - minX, 4) == 0);
            for (int dy = 1; dy <= maxDepth; dy++) {
               BlockPos below = top.below(dy);
               if (isSolidNaturalGround(level.getBlockState(below))) {
                  break;
               }
               BlockState fillState = isPillar
                  ? rotatedPillar
                  : pick(x, floorY - dy, z, supportPalette).rotate(rot);
               level.setBlock(below, fillState, 2);
            }
         }
      }
   }

   public static void buildTexturedRoad(
      WorldGenLevel level,
      BoundingBox chunkBox,
      BlockPos origin,
      Rotation rot,
      int x0,
      int z0,
      int x1,
      int z1,
      int groundY,
      BlockState[] roadPalette,
      BlockState[] supportPalette,
      BlockState[] borderBlendPalette,
      int clearHeight
   ) {
      int minX = Math.min(x0, x1);
      int maxX = Math.max(x0, x1);
      int minZ = Math.min(z0, z1);
      int maxZ = Math.max(z0, z1);
      buildDeepFoundation(level, chunkBox, origin, rot, minX, minZ, maxX, maxZ, groundY, roadPalette, supportPalette, supportPalette[0], 14);
      clearAir(level, chunkBox, origin, rot, minX, groundY + 1, minZ, maxX, groundY + clearHeight, maxZ);

      // Soften 2-block outer perimeter into surrounding terrain without overwriting buildings
      for (int x = minX - 2; x <= maxX + 2; x++) {
         for (int z = minZ - 2; z <= maxZ + 2; z++) {
            if (x >= minX && x <= maxX && z >= minZ && z <= maxZ) {
               continue;
            }
            int dist = Math.max(Math.max(minX - x, x - maxX), Math.max(minZ - z, z - maxZ));
            if (roll(x, groundY, z, dist == 1 ? 3 : 5) > 1) {
               continue;
            }
            BlockPos surfacePos = toWorld(origin, x, groundY, z, rot);
            if (!chunkBox.isInside(surfacePos)) {
               continue;
            }
            BlockState existing = level.getBlockState(surfacePos);
            if (isProtectedStructureBlock(existing)) {
               continue;
            }
            BlockState above = level.getBlockState(surfacePos.above());
            if (isProtectedStructureBlock(above)) {
               continue;
            }
            // Only blend if terrain is roughly near road height (not inside a tall cliff)
            if (!level.getBlockState(surfacePos.above(3)).isAir()) {
               continue;
            }
            if (dist == 1 || existing.isAir() || existing.is(BlockTags.SAND) || existing.is(BlockTags.DIRT) || existing.is(BlockTags.TERRACOTTA)) {
               level.setBlock(surfacePos, pick(x, groundY, z, borderBlendPalette).rotate(rot), 2);
               if (!isProtectedStructureBlock(above) && !above.isAir() && !above.is(BlockTags.LOGS)) {
                  level.setBlock(surfacePos.above(), Blocks.AIR.defaultBlockState(), 2);
               }
               for (int dy = 1; dy <= 3; dy++) {
                  BlockPos below = surfacePos.below(dy);
                  if (isSolidNaturalGround(level.getBlockState(below))) {
                     break;
                  }
                  level.setBlock(below, pick(x, groundY - dy, z, supportPalette).rotate(rot), 2);
               }
            }
         }
      }
   }

   private static boolean isProtectedStructureBlock(BlockState state) {
      if (state.isAir()) {
         return false;
      }
      return state.is(BlockTags.PLANKS)
         || state.is(BlockTags.LOGS)
         || state.is(BlockTags.WOODEN_DOORS)
         || state.is(BlockTags.WOODEN_STAIRS)
         || state.is(BlockTags.WOODEN_SLABS)
         || state.is(BlockTags.FENCES)
         || state.is(BlockTags.FENCE_GATES)
         || state.is(BlockTags.BEDS)
         || state.is(BlockTags.SIGNS)
         || state.is(BlockTags.BANNERS)
         || state.is(BlockTags.WOOL)
         || state.is(Blocks.LANTERN)
         || state.is(Blocks.WATER_CAULDRON)
         || state.is(Blocks.BARREL)
         || state.is(Blocks.CHEST)
         || state.is(Blocks.HAY_BLOCK)
         || state.is(Blocks.MUD_BRICKS)
         || state.is(Blocks.STONE_BRICKS)
         || state.is(Blocks.COBBLESTONE)
         || state.is(Blocks.RED_SANDSTONE)
         || state.is(Blocks.SMOOTH_RED_SANDSTONE)
         || state.is(Blocks.WHITE_CONCRETE)
         || state.is(Blocks.RED_CONCRETE)
         || state.is(Blocks.BLACK_CONCRETE)
         || state.is(Blocks.POLISHED_BLACKSTONE_BRICKS)
         || state.is(Blocks.GOLD_BLOCK);
   }

   public static void flattenTerrainPlate(
      WorldGenLevel level,
      BoundingBox chunkBox,
      BlockPos origin,
      Rotation rot,
      int x0,
      int z0,
      int x1,
      int z1,
      int groundY,
      int clearHeight,
      BlockState[] surfacePalette,
      BlockState[] supportPalette
   ) {
      buildDeepFoundation(level, chunkBox, origin, rot, x0, z0, x1, z1, groundY, surfacePalette, supportPalette, supportPalette[0], 18);
      clearAir(level, chunkBox, origin, rot, x0, groundY + 1, z0, x1, groundY + clearHeight, z1);
   }

   public static void clearNaturalTerrainAbove(
      WorldGenLevel level,
      BoundingBox chunkBox,
      BlockPos origin,
      Rotation rot,
      int x0,
      int y0,
      int z0,
      int x1,
      int y1,
      int z1
   ) {
      int minX = Math.min(x0, x1);
      int maxX = Math.max(x0, x1);
      int minY = Math.min(y0, y1);
      int maxY = Math.max(y0, y1);
      int minZ = Math.min(z0, z1);
      int maxZ = Math.max(z0, z1);
      for (int x = minX; x <= maxX; x++) {
         for (int y = minY; y <= maxY; y++) {
            for (int z = minZ; z <= maxZ; z++) {
               BlockPos pos = toWorld(origin, x, y, z, rot);
               if (!chunkBox.isInside(pos)) {
                  continue;
               }
               BlockState existing = level.getBlockState(pos);
               if (!existing.isAir() && !isProtectedStructureBlock(existing)) {
                  level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
               }
            }
         }
      }
   }

   public static void setRawBlock(WorldGenLevel level, BoundingBox chunkBox, BlockPos pos, BlockState state) {
      if (chunkBox.isInside(pos)) {
         level.setBlock(pos, state, 2);
      }
   }

   public static void fill(
      WorldGenLevel level, BoundingBox chunkBox, BlockPos origin, Rotation rot,
      int x0, int y0, int z0, int x1, int y1, int z1, BlockState state
   ) {
      int minX = Math.min(x0, x1);
      int maxX = Math.max(x0, x1);
      int minY = Math.min(y0, y1);
      int maxY = Math.max(y0, y1);
      int minZ = Math.min(z0, z1);
      int maxZ = Math.max(z0, z1);
      BlockState rotated = state.rotate(rot);
      for (int x = minX; x <= maxX; x++) {
         for (int y = minY; y <= maxY; y++) {
            for (int z = minZ; z <= maxZ; z++) {
               BlockPos pos = toWorld(origin, x, y, z, rot);
               if (chunkBox.isInside(pos)) {
                  level.setBlock(pos, rotated, 2);
               }
            }
         }
      }
   }

   public static void buildFoundationAndFloor(
      WorldGenLevel level, BoundingBox chunkBox, BlockPos origin, Rotation rot,
      int x0, int z0, int x1, int z1, int floorY, BlockState floorBlock, BlockState supportBlock
   ) {
      int minX = Math.min(x0, x1);
      int maxX = Math.max(x0, x1);
      int minZ = Math.min(z0, z1);
      int maxZ = Math.max(z0, z1);
      for (int x = minX; x <= maxX; x++) {
         for (int z = minZ; z <= maxZ; z++) {
            BlockPos top = toWorld(origin, x, floorY, z, rot);
            if (!chunkBox.isInside(top)) {
               continue;
            }
            level.setBlock(top, floorBlock, 2);
            for (int dy = 1; dy <= 10; dy++) {
               BlockPos below = top.below(dy);
               if (!level.getBlockState(below).blocksMotion() || !level.getBlockState(below).getFluidState().isEmpty()) {
                  level.setBlock(below, supportBlock, 2);
               } else {
                  break;
               }
            }
         }
      }
   }

   public static void clearAir(
      WorldGenLevel level, BoundingBox chunkBox, BlockPos origin, Rotation rot,
      int x0, int y0, int z0, int x1, int y1, int z1
   ) {
      fill(level, chunkBox, origin, rot, x0, y0, z0, x1, y1, z1, Blocks.AIR.defaultBlockState());
   }

   public static void placeBed(
      WorldGenLevel level, BoundingBox chunkBox, BlockPos origin, Rotation rot,
      int lx, int ly, int lz, Direction localFacing, Block bedBlock
   ) {
      Direction worldFacing = rot.rotate(localFacing);
      BlockPos footPos = toWorld(origin, lx, ly, lz, rot);
      BlockPos headPos = footPos.relative(worldFacing);
      BlockState base = bedBlock.defaultBlockState().setValue(BedBlock.FACING, worldFacing);
      if (chunkBox.isInside(footPos)) {
         level.setBlock(footPos, base.setValue(BedBlock.PART, BedPart.FOOT), 2);
      }
      if (chunkBox.isInside(headPos)) {
         level.setBlock(headPos, base.setValue(BedBlock.PART, BedPart.HEAD), 2);
      }
   }

   public static void placeDoor(
      WorldGenLevel level, BoundingBox chunkBox, BlockPos origin, Rotation rot,
      int lx, int ly, int lz, Direction localFacing, Block doorBlock
   ) {
      Direction worldFacing = rot.rotate(localFacing);
      BlockPos lower = toWorld(origin, lx, ly, lz, rot);
      BlockPos upper = lower.above();
      BlockState state = doorBlock.defaultBlockState().setValue(DoorBlock.FACING, worldFacing);
      if (chunkBox.isInside(lower)) {
         level.setBlock(lower, state.setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER), 2);
      }
      if (chunkBox.isInside(upper)) {
         level.setBlock(upper, state.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER), 2);
      }
   }

   public static void buildSimpleHouse(
      WorldGenLevel level, BoundingBox chunkBox, BlockPos origin, Rotation rot,
      int x0, int y0, int z0, int width, int depth, int wallHeight,
      Direction doorSide, BlockState wallBlock, BlockState trimBlock, BlockState floorBlock,
      BlockState roofBlock, BlockState supportBlock, Block bedBlock, boolean twoBeds
   ) {
      int x1 = x0 + width - 1;
      int z1 = z0 + depth - 1;
      buildFoundationAndFloor(level, chunkBox, origin, rot, x0, z0, x1, z1, y0, floorBlock, supportBlock);
      clearAir(level, chunkBox, origin, rot, x0, y0 + 1, z0, x1, y0 + wallHeight + 2, z1);

      // Walls
      for (int y = y0 + 1; y <= y0 + wallHeight; y++) {
         for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) {
               boolean border = x == x0 || x == x1 || z == z0 || z == z1;
               if (!border) {
                  continue;
               }
               boolean corner = (x == x0 || x == x1) && (z == z0 || z == z1);
               BlockState use = corner ? trimBlock : wallBlock;
               if (y == y0 + 2 && !corner) {
                  boolean winX = (z == z0 || z == z1) && (x == x0 + width / 2);
                  boolean winZ = (x == x0 || x == x1) && (z == z0 + depth / 2);
                  if (winX || winZ) {
                     use = Blocks.GLASS_PANE.defaultBlockState();
                  }
               }
               setBlock(level, chunkBox, origin, rot, x, y, z, use);
            }
         }
      }

      // Roof
      fill(level, chunkBox, origin, rot, x0 - 1, y0 + wallHeight + 1, z0 - 1, x1 + 1, y0 + wallHeight + 1, z1 + 1, roofBlock);
      fill(level, chunkBox, origin, rot, x0, y0 + wallHeight + 2, z0, x1, y0 + wallHeight + 2, z1, roofBlock);

      // Door + lantern
      int midX = x0 + width / 2;
      int midZ = z0 + depth / 2;
      switch (doorSide) {
         case NORTH -> {
            placeDoor(level, chunkBox, origin, rot, midX, y0 + 1, z0, Direction.SOUTH, Blocks.DARK_OAK_DOOR);
            setBlock(level, chunkBox, origin, rot, midX, y0 + 3, z0 - 1, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
         }
         case SOUTH -> {
            placeDoor(level, chunkBox, origin, rot, midX, y0 + 1, z1, Direction.NORTH, Blocks.DARK_OAK_DOOR);
            setBlock(level, chunkBox, origin, rot, midX, y0 + 3, z1 + 1, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
         }
         case WEST -> {
            placeDoor(level, chunkBox, origin, rot, x0, y0 + 1, midZ, Direction.EAST, Blocks.DARK_OAK_DOOR);
            setBlock(level, chunkBox, origin, rot, x0 - 1, y0 + 3, midZ, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
         }
         default -> {
            placeDoor(level, chunkBox, origin, rot, x1, y0 + 1, midZ, Direction.WEST, Blocks.DARK_OAK_DOOR);
            setBlock(level, chunkBox, origin, rot, x1 + 1, y0 + 3, midZ, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
         }
      }

      // Interior furniture & beds
      placeBed(level, chunkBox, origin, rot, x0 + 1, y0 + 1, z0 + 1, Direction.EAST, bedBlock);
      if (twoBeds && depth >= 6) {
         placeBed(level, chunkBox, origin, rot, x0 + 1, y0 + 1, z1 - 1, Direction.EAST, bedBlock);
      }
      setBlock(level, chunkBox, origin, rot, x1 - 1, y0 + 1, z0 + 1, Blocks.BARREL.defaultBlockState());
      setBlock(level, chunkBox, origin, rot, x1 - 1, y0 + 2, z0 + 1, Blocks.LANTERN.defaultBlockState());
      setBlock(level, chunkBox, origin, rot, midX, y0 + 1, midZ, Blocks.CRAFTING_TABLE.defaultBlockState());
   }

   public static void spawnHabitant(
      ServerLevelAccessor level, BoundingBox chunkBox, BlockPos origin, Rotation rot,
      int lx, int ly, int lz, BlockPos homeWorld, BlockPos workWorld, BlockPos gatherWorld, @Nullable HabitantRole fixedRole
   ) {
      spawnHabitant(level, chunkBox, origin, rot, lx, ly, lz, homeWorld, workWorld, gatherWorld, null, fixedRole);
   }

   public static void spawnHabitant(
      ServerLevelAccessor level, BoundingBox chunkBox, BlockPos origin, Rotation rot,
      int lx, int ly, int lz, BlockPos homeWorld, BlockPos workWorld, BlockPos gatherWorld, @Nullable BlockPos saloonWorld, @Nullable HabitantRole fixedRole
   ) {
      BlockPos pos = toWorld(origin, lx, ly, lz, rot);
      if (!chunkBox.isInside(pos)) {
         return;
      }
      HabitantEntity hab = ModCustomMobs.HABITANT.get().create(level.getLevel());
      if (hab == null) {
         return;
      }
      hab.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 0.0F, 0.0F);
      hab.setVillageAnchors(homeWorld, workWorld, gatherWorld);
      hab.setSaloonPos(saloonWorld);
      hab.finalizeSpawn(level, level.getCurrentDifficultyAt(pos), MobSpawnType.STRUCTURE, null, null);
      if (fixedRole != null) {
         hab.setRole(fixedRole);
      }
      level.addFreshEntityWithPassengers(hab);
   }

   public static void spawnBuildingNpc(
      ServerLevelAccessor level, BoundingBox chunkBox, BlockPos origin, Rotation rot,
      int lx, int ly, int lz, BlockPos homeWorld, BlockPos workWorld, BlockPos gatherWorld, @Nullable BlockPos saloonWorld,
      HabitantRole role, String buildingStation, @Nullable String customName
   ) {
      BlockPos pos = toWorld(origin, lx, ly, lz, rot);
      if (!chunkBox.isInside(pos)) {
         return;
      }
      HabitantEntity hab = ModCustomMobs.HABITANT.get().create(level.getLevel());
      if (hab == null) {
         return;
      }
      hab.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 0.0F, 0.0F);
      hab.setVillageAnchors(homeWorld, workWorld, gatherWorld);
      hab.setSaloonPos(saloonWorld);
      hab.finalizeSpawn(level, level.getCurrentDifficultyAt(pos), MobSpawnType.STRUCTURE, null, null);
      hab.configureBuildingStation(buildingStation, role, customName);
      level.addFreshEntityWithPassengers(hab);
   }

   public static void spawnBuildingAttendant(
      ServerLevelAccessor level, BoundingBox chunkBox, BlockPos origin, Rotation rot,
      int lx, int ly, int lz, BlockPos homeWorld, BlockPos gatherWorld, @Nullable BlockPos saloonWorld,
      BuildingType buildingType, Direction localCounterFacing, HabitantRole role, @Nullable String customName
   ) {
      BlockPos pos = toWorld(origin, lx, ly, lz, rot);
      if (!chunkBox.isInside(pos)) {
         return;
      }
      HabitantEntity hab = ModCustomMobs.HABITANT.get().create(level.getLevel());
      if (hab == null) {
         return;
      }
      hab.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 0.0F, 0.0F);
      hab.setVillageAnchors(homeWorld, pos, gatherWorld);
      hab.setSaloonPos(saloonWorld);
      hab.finalizeSpawn(level, level.getCurrentDifficultyAt(pos), MobSpawnType.STRUCTURE, null, null);
      hab.configureBuildingAttendant(buildingType, pos, rot.rotate(localCounterFacing), role, customName);
      level.addFreshEntityWithPassengers(hab);
   }

   public static void spawnSilas(
      ServerLevelAccessor level, BoundingBox chunkBox, BlockPos origin, Rotation rot,
      int lx, int ly, int lz, BlockPos anchorWorld
   ) {
      BlockPos pos = toWorld(origin, lx, ly, lz, rot);
      if (!chunkBox.isInside(pos)) {
         return;
      }
      HabitantEntity silas = ModCustomMobs.HABITANT.get().create(level.getLevel());
      if (silas == null) {
         return;
      }
      silas.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 0.0F, 0.0F);
      silas.configureAsSilas(anchorWorld);
      level.addFreshEntityWithPassengers(silas);
   }

   public static void spawnHorse(
      ServerLevelAccessor level, BoundingBox chunkBox, BlockPos origin, Rotation rot, int lx, int ly, int lz
   ) {
      BlockPos pos = toWorld(origin, lx, ly, lz, rot);
      if (!chunkBox.isInside(pos)) {
         return;
      }
      Horse horse = EntityType.HORSE.create(level.getLevel());
      if (horse == null) {
         return;
      }
      horse.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 0.0F, 0.0F);
      horse.setTamed(true);
      horse.equipSaddle((SoundSource)null);
      horse.finalizeSpawn(level, level.getCurrentDifficultyAt(pos), MobSpawnType.STRUCTURE, null, null);
      level.addFreshEntityWithPassengers(horse);
   }
}
