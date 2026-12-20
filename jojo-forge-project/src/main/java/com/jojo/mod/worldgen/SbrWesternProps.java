package com.jojo.mod.worldgen;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/**
 * Reusable Wild West landmarks, street furniture, and warm night lighting props.
 */
public final class SbrWesternProps {
   private SbrWesternProps() {
   }

   // =========================================================================
   // 1. TOWN ENTRANCE / SBR RACE ARCHWAY (5-block rider clearance)
   // =========================================================================
   public static void buildTownEntranceArch(
      WorldGenLevel level,
      BoundingBox chunkBox,
      BlockPos origin,
      Rotation rot,
      int centerX,
      int groundY,
      int z,
      int halfWidth,
      boolean goldAccents,
      String line1,
      String line2
   ) {
      BlockState logY = SbrStructureBuilder.log(Blocks.STRIPPED_DARK_OAK_LOG, Direction.Axis.Y);
      BlockState logX = SbrStructureBuilder.log(Blocks.DARK_OAK_LOG, Direction.Axis.X);
      BlockState plinth = Blocks.MUD_BRICKS.defaultBlockState();

      int lxL = centerX - halfWidth;
      int lxR = centerX + halfWidth;

      // Grounded plinths & double-height timber columns
      SbrStructureBuilder.buildPillarToGround(level, chunkBox, origin, rot, lxL, groundY, z, plinth, 16);
      SbrStructureBuilder.buildPillarToGround(level, chunkBox, origin, rot, lxR, groundY, z, plinth, 16);
      SbrStructureBuilder.setBlock(level, chunkBox, origin, rot, lxL, groundY + 1, z, plinth);
      SbrStructureBuilder.setBlock(level, chunkBox, origin, rot, lxR, groundY + 1, z, plinth);
      SbrStructureBuilder.fill(level, chunkBox, origin, rot, lxL, groundY + 2, z, lxL, groundY + 6, z, logY);
      SbrStructureBuilder.fill(level, chunkBox, origin, rot, lxR, groundY + 2, z, lxR, groundY + 6, z, logY);

      // Diagonal timber braces
      SbrStructureBuilder.setBlock(
         level, chunkBox, origin, rot, lxL + 1, groundY + 6, z,
         SbrStructureBuilder.stair(Blocks.DARK_OAK_STAIRS, Direction.WEST, Half.TOP)
      );
      SbrStructureBuilder.setBlock(
         level, chunkBox, origin, rot, lxR - 1, groundY + 6, z,
         SbrStructureBuilder.stair(Blocks.DARK_OAK_STAIRS, Direction.EAST, Half.TOP)
      );

      // Overhead crossbeam & decorative crest
      SbrStructureBuilder.fill(level, chunkBox, origin, rot, lxL, groundY + 7, z, lxR, groundY + 7, z, logX);
      for (int x = lxL; x <= lxR; x++) {
         int dist = Math.abs(x - centerX);
         BlockState cap;
         if (goldAccents && dist <= 2) {
            cap = (dist % 2 == 0) ? Blocks.GOLD_BLOCK.defaultBlockState() : Blocks.RED_CONCRETE.defaultBlockState();
         } else {
            cap = SbrStructureBuilder.slab(Blocks.DARK_OAK_SLAB, SlabType.BOTTOM);
         }
         SbrStructureBuilder.setBlock(level, chunkBox, origin, rot, x, groundY + 8, z, cap);
      }

      // Hanging sign & lanterns
      SbrStructureBuilder.placeHangingSignWithText(
         level, chunkBox, origin, rot, centerX, groundY + 6, z, Blocks.DARK_OAK_HANGING_SIGN, 0, line1, line2
      );
      SbrStructureBuilder.setBlock(level, chunkBox, origin, rot, lxL + 2, groundY + 6, z, SbrStructureBuilder.hangingLantern());
      SbrStructureBuilder.setBlock(level, chunkBox, origin, rot, lxR - 2, groundY + 6, z, SbrStructureBuilder.hangingLantern());
      SbrStructureBuilder.setBlock(level, chunkBox, origin, rot, lxL, groundY + 8, z, SbrStructureBuilder.standingLantern());
      SbrStructureBuilder.setBlock(level, chunkBox, origin, rot, lxR, groundY + 8, z, SbrStructureBuilder.standingLantern());

      // Flanking frontier accents outside pillars
      SbrStructureBuilder.buildPillarToGround(level, chunkBox, origin, rot, lxL - 1, groundY, z, Blocks.RED_SANDSTONE.defaultBlockState(), 14);
      SbrStructureBuilder.buildPillarToGround(level, chunkBox, origin, rot, lxR + 1, groundY, z, Blocks.RED_SANDSTONE.defaultBlockState(), 14);
      SbrStructureBuilder.setBlock(level, chunkBox, origin, rot, lxL - 1, groundY + 1, z, Blocks.HAY_BLOCK.defaultBlockState());
      SbrStructureBuilder.setBlock(level, chunkBox, origin, rot, lxR + 1, groundY + 1, z, Blocks.BARREL.defaultBlockState());
      SbrStructureBuilder.setBlock(level, chunkBox, origin, rot, lxR + 1, groundY + 2, z, Blocks.POTTED_CACTUS.defaultBlockState());
   }

   // =========================================================================
   // 2. WOODEN WATER TOWER (7x7 footprint, ladder, catwalk, tank, trough)
   // =========================================================================
   public static void buildWaterTower(
      WorldGenLevel level,
      BoundingBox chunkBox,
      BlockPos origin,
      Rotation rot,
      int x0,
      int groundY,
      int z0
   ) {
      int x1 = x0 + 6;
      int z1 = z0 + 6;
      SbrStructureBuilder.buildDeepFoundation(
         level, chunkBox, origin, rot, x0, z0, x1, z1, groundY,
         new BlockState[]{
            Blocks.COARSE_DIRT.defaultBlockState(),
            Blocks.PACKED_MUD.defaultBlockState(),
            Blocks.DIRT_PATH.defaultBlockState()
         },
         new BlockState[]{
            Blocks.RED_SANDSTONE.defaultBlockState(),
            Blocks.MUD_BRICKS.defaultBlockState(),
            Blocks.COBBLESTONE.defaultBlockState()
         },
         Blocks.MUD_BRICKS.defaultBlockState(),
         16
      );
      SbrStructureBuilder.clearAir(level, chunkBox, origin, rot, x0, groundY + 1, z0, x1, groundY + 14, z1);

      BlockState postLog = SbrStructureBuilder.log(Blocks.STRIPPED_DARK_OAK_LOG, Direction.Axis.Y);
      int[] stiltsX = {x0 + 1, x0 + 5};
      int[] stiltsZ = {z0 + 1, z0 + 5};
      for (int sx : stiltsX) {
         for (int sz : stiltsZ) {
            SbrStructureBuilder.setBlock(level, chunkBox, origin, rot, sx, groundY + 1, sz, Blocks.MUD_BRICKS.defaultBlockState());
            SbrStructureBuilder.fill(level, chunkBox, origin, rot, sx, groundY + 2, sz, sx, groundY + 5, sz, postLog);
         }
      }

      // Cross-braces & climbable ladder on front stilt
      for (int x = x0 + 2; x <= x0 + 4; x++) {
         SbrStructureBuilder.setConnectedBlock(level, chunkBox, origin, rot, x, groundY + 3, z0 + 1, Blocks.SPRUCE_FENCE.defaultBlockState());
         SbrStructureBuilder.setConnectedBlock(level, chunkBox, origin, rot, x, groundY + 3, z0 + 5, Blocks.SPRUCE_FENCE.defaultBlockState());
      }
      for (int z = z0 + 2; z <= z0 + 4; z++) {
         SbrStructureBuilder.setConnectedBlock(level, chunkBox, origin, rot, x0 + 1, groundY + 3, z, Blocks.SPRUCE_FENCE.defaultBlockState());
         SbrStructureBuilder.setConnectedBlock(level, chunkBox, origin, rot, x0 + 5, groundY + 3, z, Blocks.SPRUCE_FENCE.defaultBlockState());
      }
      for (int y = groundY + 1; y <= groundY + 6; y++) {
         SbrStructureBuilder.setBlock(level, chunkBox, origin, rot, x0 + 1, y, z0, SbrStructureBuilder.ladder(Direction.NORTH));
      }

      // Catwalk deck (groundY + 6)
      SbrStructureBuilder.fill(level, chunkBox, origin, rot, x0, groundY + 6, z0, x1, groundY + 6, z1, Blocks.SPRUCE_PLANKS.defaultBlockState());
      for (int i = 0; i <= 6; i++) {
         if (i != 1) {
            SbrStructureBuilder.setConnectedBlock(level, chunkBox, origin, rot, x0 + i, groundY + 7, z0, Blocks.DARK_OAK_FENCE.defaultBlockState());
         }
         SbrStructureBuilder.setConnectedBlock(level, chunkBox, origin, rot, x0 + i, groundY + 7, z1, Blocks.DARK_OAK_FENCE.defaultBlockState());
         SbrStructureBuilder.setConnectedBlock(level, chunkBox, origin, rot, x0, groundY + 7, z0 + i, Blocks.DARK_OAK_FENCE.defaultBlockState());
         SbrStructureBuilder.setConnectedBlock(level, chunkBox, origin, rot, x1, groundY + 7, z0 + i, Blocks.DARK_OAK_FENCE.defaultBlockState());
      }

      // Wooden Tank (5x5 rounded corners, y = groundY + 7..10)
      for (int y = groundY + 7; y <= groundY + 10; y++) {
         BlockState wall = (y == groundY + 7 || y == groundY + 10)
            ? Blocks.DARK_OAK_PLANKS.defaultBlockState()
            : Blocks.SPRUCE_PLANKS.defaultBlockState();
         for (int dx = 1; dx <= 5; dx++) {
            for (int dz = 1; dz <= 5; dz++) {
               boolean corner = (dx == 1 || dx == 5) && (dz == 1 || dz == 5);
               if (corner) {
                  continue;
               }
               boolean shell = dx == 1 || dx == 5 || dz == 1 || dz == 5;
               if (shell) {
                  SbrStructureBuilder.setBlock(level, chunkBox, origin, rot, x0 + dx, y, z0 + dz, wall);
               } else if (y <= groundY + 9) {
                  SbrStructureBuilder.setBlock(level, chunkBox, origin, rot, x0 + dx, y, z0 + dz, Blocks.WATER.defaultBlockState());
               }
            }
         }
      }

      // Conical roof & finial
      SbrStructureBuilder.fill(level, chunkBox, origin, rot, x0 + 1, groundY + 11, z0 + 1, x0 + 5, groundY + 11, z0 + 5, SbrStructureBuilder.slab(Blocks.DARK_OAK_SLAB, SlabType.BOTTOM));
      SbrStructureBuilder.fill(level, chunkBox, origin, rot, x0 + 2, groundY + 11, z0 + 2, x0 + 4, groundY + 11, z0 + 4, Blocks.DARK_OAK_PLANKS.defaultBlockState());
      SbrStructureBuilder.fill(level, chunkBox, origin, rot, x0 + 2, groundY + 12, z0 + 2, x0 + 4, groundY + 12, z0 + 4, SbrStructureBuilder.slab(Blocks.DARK_OAK_SLAB, SlabType.BOTTOM));
      SbrStructureBuilder.setBlock(level, chunkBox, origin, rot, x0 + 3, groundY + 12, z0 + 3, Blocks.SPRUCE_FENCE.defaultBlockState());
      SbrStructureBuilder.setBlock(level, chunkBox, origin, rot, x0 + 3, groundY + 13, z0 + 3, SbrStructureBuilder.standingLantern());

      // Ground spout trough & hanging lantern
      SbrStructureBuilder.setBlock(level, chunkBox, origin, rot, x0 + 3, groundY + 5, z0 + 1, SbrStructureBuilder.hangingLantern());
      SbrStructureBuilder.setBlock(level, chunkBox, origin, rot, x0 + 3, groundY + 1, z0 + 3, SbrStructureBuilder.waterCauldron());
      SbrStructureBuilder.setBlock(level, chunkBox, origin, rot, x0 + 4, groundY + 1, z0 + 3, Blocks.BARREL.defaultBlockState());
   }

   // =========================================================================
   // 3. COVERED PIONEER WAGON (3x6 along Z, or 6x3 along X)
   // =========================================================================
   public static void buildCoveredWagon(
      WorldGenLevel level,
      BoundingBox chunkBox,
      BlockPos origin,
      Rotation rot,
      int x0,
      int groundY,
      int z0,
      boolean alongX
   ) {
      int wX = alongX ? 6 : 3;
      int wZ = alongX ? 3 : 6;
      SbrStructureBuilder.buildDeepFoundation(
         level, chunkBox, origin, rot, x0, z0, x0 + wX - 1, z0 + wZ - 1, groundY,
         new BlockState[]{Blocks.COARSE_DIRT.defaultBlockState(), Blocks.DIRT_PATH.defaultBlockState()},
         new BlockState[]{Blocks.RED_SANDSTONE.defaultBlockState(), Blocks.COBBLESTONE.defaultBlockState()},
         Blocks.COARSE_DIRT.defaultBlockState(),
         12
      );
      SbrStructureBuilder.clearAir(level, chunkBox, origin, rot, x0, groundY + 1, z0, x0 + wX - 1, groundY + 5, z0 + wZ - 1);

      if (alongX) {
         // Wheels at x = x0+1, x0+4 on z = z0, z0+2
         for (int wx : new int[]{x0 + 1, x0 + 4}) {
            SbrStructureBuilder.setBlock(level, chunkBox, origin, rot, wx, groundY + 1, z0, SbrStructureBuilder.trapdoor(Blocks.DARK_OAK_TRAPDOOR, Direction.NORTH, Half.BOTTOM, true));
            SbrStructureBuilder.setBlock(level, chunkBox, origin, rot, wx, groundY + 1, z0 + 2, SbrStructureBuilder.trapdoor(Blocks.DARK_OAK_TRAPDOOR, Direction.SOUTH, Half.BOTTOM, true));
            SbrStructureBuilder.setBlock(level, chunkBox, origin, rot, wx, groundY + 1, z0 + 1, SbrStructureBuilder.log(Blocks.DARK_OAK_LOG, Direction.Axis.Z));
         }
         // Wagon bed
         for (int x = x0 + 1; x <= x0 + 4; x++) {
            SbrStructureBuilder.setBlock(level, chunkBox, origin, rot, x, groundY + 1, z0 + 1, SbrStructureBuilder.slab(Blocks.SPRUCE_SLAB, SlabType.TOP));
         }
         SbrStructureBuilder.setBlock(level, chunkBox, origin, rot, x0, groundY + 1, z0, Blocks.OAK_FENCE.defaultBlockState());
         SbrStructureBuilder.setBlock(level, chunkBox, origin, rot, x0, groundY + 1, z0 + 2, Blocks.OAK_FENCE.defaultBlockState());
         // Cargo
         SbrStructureBuilder.setBlock(level, chunkBox, origin, rot, x0 + 2, groundY + 2, z0 + 1, Blocks.BARREL.defaultBlockState());
         SbrStructureBuilder.setBlock(level, chunkBox, origin, rot, x0 + 3, groundY + 2, z0 + 1, Blocks.HAY_BLOCK.defaultBlockState());
         SbrStructureBuilder.setBlock(level, chunkBox, origin, rot, x0 + 4, groundY + 2, z0 + 1, Blocks.CHEST.defaultBlockState());
         SbrStructureBuilder.setBlock(level, chunkBox, origin, rot, x0 + 1, groundY + 2, z0 + 1, SbrStructureBuilder.stair(Blocks.SPRUCE_STAIRS, Direction.WEST, Half.BOTTOM));
         // White canvas canopy ribs
         for (int x = x0 + 2; x <= x0 + 4; x++) {
            BlockState wool = (x % 2 == 0) ? Blocks.WHITE_WOOL.defaultBlockState() : Blocks.BONE_BLOCK.defaultBlockState();
            SbrStructureBuilder.setBlock(level, chunkBox, origin, rot, x, groundY + 2, z0, wool);
            SbrStructureBuilder.setBlock(level, chunkBox, origin, rot, x, groundY + 2, z0 + 2, wool);
            SbrStructureBuilder.setBlock(level, chunkBox, origin, rot, x, groundY + 3, z0, wool);
            SbrStructureBuilder.setBlock(level, chunkBox, origin, rot, x, groundY + 3, z0 + 2, wool);
            SbrStructureBuilder.setBlock(level, chunkBox, origin, rot, x, groundY + 4, z0 + 1, wool);
         }
         SbrStructureBuilder.setBlock(level, chunkBox, origin, rot, x0 + 1, groundY + 3, z0, SbrStructureBuilder.standingLantern());
      } else {
         // Along Z (3 wide, 6 long; tongue facing SOUTH z0+5)
         for (int wz : new int[]{z0 + 1, z0 + 4}) {
            SbrStructureBuilder.setBlock(level, chunkBox, origin, rot, x0, groundY + 1, wz, SbrStructureBuilder.trapdoor(Blocks.DARK_OAK_TRAPDOOR, Direction.WEST, Half.BOTTOM, true));
            SbrStructureBuilder.setBlock(level, chunkBox, origin, rot, x0 + 2, groundY + 1, wz, SbrStructureBuilder.trapdoor(Blocks.DARK_OAK_TRAPDOOR, Direction.EAST, Half.BOTTOM, true));
            SbrStructureBuilder.setBlock(level, chunkBox, origin, rot, x0 + 1, groundY + 1, wz, SbrStructureBuilder.log(Blocks.DARK_OAK_LOG, Direction.Axis.X));
         }
         for (int z = z0 + 1; z <= z0 + 4; z++) {
            SbrStructureBuilder.setBlock(level, chunkBox, origin, rot, x0 + 1, groundY + 1, z, SbrStructureBuilder.slab(Blocks.SPRUCE_SLAB, SlabType.TOP));
         }
         SbrStructureBuilder.setBlock(level, chunkBox, origin, rot, x0, groundY + 1, z0 + 5, Blocks.OAK_FENCE.defaultBlockState());
         SbrStructureBuilder.setBlock(level, chunkBox, origin, rot, x0 + 2, groundY + 1, z0 + 5, Blocks.OAK_FENCE.defaultBlockState());
         SbrStructureBuilder.setBlock(level, chunkBox, origin, rot, x0 + 1, groundY + 2, z0 + 1, Blocks.CHEST.defaultBlockState());
         SbrStructureBuilder.setBlock(level, chunkBox, origin, rot, x0 + 1, groundY + 2, z0 + 2, Blocks.HAY_BLOCK.defaultBlockState());
         SbrStructureBuilder.setBlock(level, chunkBox, origin, rot, x0 + 1, groundY + 2, z0 + 3, Blocks.BARREL.defaultBlockState());
         SbrStructureBuilder.setBlock(level, chunkBox, origin, rot, x0 + 1, groundY + 2, z0 + 4, SbrStructureBuilder.stair(Blocks.SPRUCE_STAIRS, Direction.SOUTH, Half.BOTTOM));
         for (int z = z0 + 1; z <= z0 + 3; z++) {
            BlockState wool = (z % 2 == 0) ? Blocks.WHITE_WOOL.defaultBlockState() : Blocks.BONE_BLOCK.defaultBlockState();
            SbrStructureBuilder.setBlock(level, chunkBox, origin, rot, x0, groundY + 2, z, wool);
            SbrStructureBuilder.setBlock(level, chunkBox, origin, rot, x0 + 2, groundY + 2, z, wool);
            SbrStructureBuilder.setBlock(level, chunkBox, origin, rot, x0, groundY + 3, z, wool);
            SbrStructureBuilder.setBlock(level, chunkBox, origin, rot, x0 + 2, groundY + 3, z, wool);
            SbrStructureBuilder.setBlock(level, chunkBox, origin, rot, x0 + 1, groundY + 4, z, wool);
         }
         SbrStructureBuilder.setBlock(level, chunkBox, origin, rot, x0, groundY + 3, z0 + 4, SbrStructureBuilder.standingLantern());
      }
   }

   // =========================================================================
   // 4. SMALL WESTERN WINDMILL (5x5 footprint, sails facing SOUTH)
   // =========================================================================
   public static void buildWindmill(
      WorldGenLevel level,
      BoundingBox chunkBox,
      BlockPos origin,
      Rotation rot,
      int x0,
      int groundY,
      int z0
   ) {
      int cx = x0 + 2;
      int cz = z0 + 2;
      SbrStructureBuilder.buildDeepFoundation(
         level, chunkBox, origin, rot, x0, z0, x0 + 4, z0 + 4, groundY,
         new BlockState[]{Blocks.COARSE_DIRT.defaultBlockState(), Blocks.MUD_BRICKS.defaultBlockState()},
         new BlockState[]{Blocks.RED_SANDSTONE.defaultBlockState(), Blocks.COBBLESTONE.defaultBlockState()},
         Blocks.MUD_BRICKS.defaultBlockState(),
         16
      );
      SbrStructureBuilder.clearAir(level, chunkBox, origin, rot, x0 - 1, groundY + 1, z0, x0 + 5, groundY + 14, z0 + 5);

      BlockState post = SbrStructureBuilder.log(Blocks.STRIPPED_DARK_OAK_LOG, Direction.Axis.Y);
      // Tapered tower stilts
      for (int y = groundY + 1; y <= groundY + 4; y++) {
         SbrStructureBuilder.setBlock(level, chunkBox, origin, rot, x0, y, z0, post);
         SbrStructureBuilder.setBlock(level, chunkBox, origin, rot, x0 + 4, y, z0, post);
         SbrStructureBuilder.setBlock(level, chunkBox, origin, rot, x0, y, z0 + 4, post);
         SbrStructureBuilder.setBlock(level, chunkBox, origin, rot, x0 + 4, y, z0 + 4, post);
      }
      for (int y = groundY + 5; y <= groundY + 8; y++) {
         SbrStructureBuilder.setBlock(level, chunkBox, origin, rot, x0 + 1, y, z0 + 1, post);
         SbrStructureBuilder.setBlock(level, chunkBox, origin, rot, x0 + 3, y, z0 + 1, post);
         SbrStructureBuilder.setBlock(level, chunkBox, origin, rot, x0 + 1, y, z0 + 3, post);
         SbrStructureBuilder.setBlock(level, chunkBox, origin, rot, x0 + 3, y, z0 + 3, post);
      }
      // Cross braces & gearhouse
      SbrStructureBuilder.setConnectedBlock(level, chunkBox, origin, rot, cx, groundY + 3, z0, Blocks.SPRUCE_FENCE.defaultBlockState());
      SbrStructureBuilder.setConnectedBlock(level, chunkBox, origin, rot, cx, groundY + 3, z0 + 4, Blocks.SPRUCE_FENCE.defaultBlockState());
      SbrStructureBuilder.fill(level, chunkBox, origin, rot, x0 + 1, groundY + 9, z0 + 1, x0 + 3, groundY + 10, z0 + 3, Blocks.SPRUCE_PLANKS.defaultBlockState());
      SbrStructureBuilder.fill(level, chunkBox, origin, rot, x0 + 1, groundY + 11, z0 + 1, x0 + 3, groundY + 11, z0 + 3, SbrStructureBuilder.slab(Blocks.DARK_OAK_SLAB, SlabType.BOTTOM));

      // Windmill axle & 4 wooden/wool blades on south face (z = z0 + 4)
      int hubY = groundY + 9;
      int sailZ = z0 + 4;
      SbrStructureBuilder.setBlock(level, chunkBox, origin, rot, cx, hubY, sailZ, SbrStructureBuilder.log(Blocks.DARK_OAK_LOG, Direction.Axis.Z));
      for (int i = 1; i <= 3; i++) {
         SbrStructureBuilder.setConnectedBlock(level, chunkBox, origin, rot, cx, hubY + i, sailZ, Blocks.OAK_FENCE.defaultBlockState());
         SbrStructureBuilder.setBlock(level, chunkBox, origin, rot, cx + 1, hubY + i, sailZ, Blocks.WHITE_WOOL.defaultBlockState());
         SbrStructureBuilder.setConnectedBlock(level, chunkBox, origin, rot, cx, hubY - i, sailZ, Blocks.OAK_FENCE.defaultBlockState());
         SbrStructureBuilder.setBlock(level, chunkBox, origin, rot, cx - 1, hubY - i, sailZ, Blocks.WHITE_WOOL.defaultBlockState());
         SbrStructureBuilder.setConnectedBlock(level, chunkBox, origin, rot, cx + i, hubY, sailZ, Blocks.OAK_FENCE.defaultBlockState());
         SbrStructureBuilder.setBlock(level, chunkBox, origin, rot, cx + i, hubY - 1, sailZ, Blocks.WHITE_WOOL.defaultBlockState());
         SbrStructureBuilder.setConnectedBlock(level, chunkBox, origin, rot, cx - i, hubY, sailZ, Blocks.OAK_FENCE.defaultBlockState());
         SbrStructureBuilder.setBlock(level, chunkBox, origin, rot, cx - i, hubY + 1, sailZ, Blocks.WHITE_WOOL.defaultBlockState());
      }

      // Ground water trough & lantern
      SbrStructureBuilder.setBlock(level, chunkBox, origin, rot, cx, groundY + 1, cz, SbrStructureBuilder.waterCauldron());
      SbrStructureBuilder.setBlock(level, chunkBox, origin, rot, cx + 1, groundY + 1, cz, Blocks.HAY_BLOCK.defaultBlockState());
      SbrStructureBuilder.setBlock(level, chunkBox, origin, rot, cx, groundY + 5, cz, SbrStructureBuilder.hangingLantern());
   }

   // =========================================================================
   // 5. WESTERN COVERED GRANDSTAND
   // =========================================================================
   public static void buildWesternGrandstand(
      WorldGenLevel level,
      BoundingBox chunkBox,
      BlockPos origin,
      Rotation rot,
      int x0,
      int groundY,
      int z0,
      int x1,
      int z1,
      Direction seatFacing
   ) {
      int minX = Math.min(x0, x1);
      int maxX = Math.max(x0, x1);
      int minZ = Math.min(z0, z1);
      int maxZ = Math.max(z0, z1);
      SbrStructureBuilder.buildDeepFoundation(
         level, chunkBox, origin, rot, minX, minZ, maxX, maxZ, groundY,
         new BlockState[]{Blocks.SPRUCE_PLANKS.defaultBlockState(), Blocks.DARK_OAK_PLANKS.defaultBlockState()},
         new BlockState[]{Blocks.RED_SANDSTONE.defaultBlockState(), Blocks.MUD_BRICKS.defaultBlockState()},
         Blocks.DARK_OAK_LOG.defaultBlockState(),
         16
      );
      SbrStructureBuilder.clearAir(level, chunkBox, origin, rot, minX, groundY + 1, minZ, maxX, groundY + 7, maxZ);

      for (int z = minZ; z <= maxZ; z++) {
         for (int x = minX; x <= maxX; x++) {
            int tier = (seatFacing == Direction.EAST) ? (maxX - x) : (x - minX);
            if (tier >= 2) {
               SbrStructureBuilder.setBlock(level, chunkBox, origin, rot, x, groundY + 1, z, Blocks.DARK_OAK_PLANKS.defaultBlockState());
               SbrStructureBuilder.setBlock(level, chunkBox, origin, rot, x, groundY + 2, z, SbrStructureBuilder.stair(Blocks.SPRUCE_STAIRS, seatFacing, Half.BOTTOM));
            } else if (tier >= 1) {
               SbrStructureBuilder.setBlock(level, chunkBox, origin, rot, x, groundY + 1, z, SbrStructureBuilder.stair(Blocks.SPRUCE_STAIRS, seatFacing, Half.BOTTOM));
            }
            // Striped sunshade canopy
            BlockState canopy = ((x + z) % 2 == 0) ? Blocks.RED_WOOL.defaultBlockState() : Blocks.WHITE_WOOL.defaultBlockState();
            int roofY = groundY + 5 + (tier >= 3 ? 1 : 0);
            SbrStructureBuilder.setBlock(level, chunkBox, origin, rot, x, roofY, z, canopy);
         }
      }

      // Canopy support posts, back guardrails & hanging lanterns
      int backX = (seatFacing == Direction.EAST) ? minX : maxX;
      int frontX = (seatFacing == Direction.EAST) ? maxX : minX;
      for (int z = minZ; z <= maxZ; z++) {
         SbrStructureBuilder.setConnectedBlock(level, chunkBox, origin, rot, backX, groundY + 3, z, Blocks.DARK_OAK_FENCE.defaultBlockState());
         if (z == minZ || z == maxZ || (z - minZ) % 4 == 0) {
            SbrStructureBuilder.fill(level, chunkBox, origin, rot, backX, groundY + 2, z, backX, groundY + 5, z, Blocks.STRIPPED_DARK_OAK_LOG.defaultBlockState());
            SbrStructureBuilder.fill(level, chunkBox, origin, rot, frontX, groundY + 1, z, frontX, groundY + 4, z, Blocks.DARK_OAK_FENCE.defaultBlockState());
         }
      }
      SbrStructureBuilder.setBlock(level, chunkBox, origin, rot, frontX, groundY + 4, minZ + 1, SbrStructureBuilder.hangingLantern());
      SbrStructureBuilder.setBlock(level, chunkBox, origin, rot, frontX, groundY + 4, maxZ - 1, SbrStructureBuilder.hangingLantern());
   }

   // =========================================================================
   // 6. WESTERN MARKET STALL (5x6)
   // =========================================================================
   public static void buildWesternMarketStall(
      WorldGenLevel level,
      BoundingBox chunkBox,
      BlockPos origin,
      Rotation rot,
      int x0,
      int groundY,
      int z0,
      BlockState woolA,
      BlockState woolB
   ) {
      SbrStructureBuilder.buildDeepFoundation(
         level, chunkBox, origin, rot, x0, z0, x0 + 4, z0 + 5, groundY,
         new BlockState[]{Blocks.OAK_PLANKS.defaultBlockState(), Blocks.SPRUCE_PLANKS.defaultBlockState()},
         new BlockState[]{Blocks.RED_SANDSTONE.defaultBlockState(), Blocks.MUD_BRICKS.defaultBlockState()},
         Blocks.DARK_OAK_LOG.defaultBlockState(),
         14
      );
      SbrStructureBuilder.clearAir(level, chunkBox, origin, rot, x0, groundY + 1, z0, x0 + 4, groundY + 6, z0 + 5);

      for (int y = groundY + 1; y <= groundY + 3; y++) {
         SbrStructureBuilder.setConnectedBlock(level, chunkBox, origin, rot, x0, y, z0, Blocks.DARK_OAK_FENCE.defaultBlockState());
         SbrStructureBuilder.setConnectedBlock(level, chunkBox, origin, rot, x0 + 4, y, z0, Blocks.DARK_OAK_FENCE.defaultBlockState());
         SbrStructureBuilder.setConnectedBlock(level, chunkBox, origin, rot, x0, y, z0 + 5, Blocks.DARK_OAK_FENCE.defaultBlockState());
         SbrStructureBuilder.setConnectedBlock(level, chunkBox, origin, rot, x0 + 4, y, z0 + 5, Blocks.DARK_OAK_FENCE.defaultBlockState());
      }
      for (int x = x0; x <= x0 + 4; x++) {
         for (int z = z0; z <= z0 + 5; z++) {
            int roofY = groundY + 4 + ((z <= z0 + 2) ? 1 : 0);
            SbrStructureBuilder.setBlock(level, chunkBox, origin, rot, x, roofY, z, ((x + z) % 2 == 0) ? woolA : woolB);
         }
      }
      SbrStructureBuilder.setBlock(level, chunkBox, origin, rot, x0 + 1, groundY + 1, z0 + 2, Blocks.BARREL.defaultBlockState());
      SbrStructureBuilder.setBlock(level, chunkBox, origin, rot, x0 + 2, groundY + 1, z0 + 2, SbrStructureBuilder.slab(Blocks.SPRUCE_SLAB, SlabType.TOP));
      SbrStructureBuilder.setBlock(level, chunkBox, origin, rot, x0 + 3, groundY + 1, z0 + 2, Blocks.COMPOSTER.defaultBlockState());
      SbrStructureBuilder.setBlock(level, chunkBox, origin, rot, x0 + 2, groundY + 2, z0 + 2, SbrStructureBuilder.standingLantern());
      SbrStructureBuilder.setBlock(level, chunkBox, origin, rot, x0 + 1, groundY + 2, z0 + 2, Blocks.POTTED_CACTUS.defaultBlockState());
   }

   // =========================================================================
   // 7. STREET LIGHTING & WILD WEST PROPS
   // =========================================================================
   public static void placeWesternLampPost(
      WorldGenLevel level,
      BoundingBox chunkBox,
      BlockPos origin,
      Rotation rot,
      int lx,
      int groundY,
      int lz,
      Direction armDir
   ) {
      SbrStructureBuilder.buildPillarToGround(level, chunkBox, origin, rot, lx, groundY, lz, Blocks.MUD_BRICKS.defaultBlockState(), 12);
      SbrStructureBuilder.setConnectedBlock(level, chunkBox, origin, rot, lx, groundY + 1, lz, Blocks.COBBLESTONE_WALL.defaultBlockState());
      SbrStructureBuilder.setConnectedBlock(level, chunkBox, origin, rot, lx, groundY + 2, lz, Blocks.DARK_OAK_FENCE.defaultBlockState());
      SbrStructureBuilder.setConnectedBlock(level, chunkBox, origin, rot, lx, groundY + 3, lz, Blocks.DARK_OAK_FENCE.defaultBlockState());
      SbrStructureBuilder.setConnectedBlock(level, chunkBox, origin, rot, lx, groundY + 4, lz, Blocks.DARK_OAK_FENCE.defaultBlockState());
      int ax = lx + armDir.getStepX();
      int az = lz + armDir.getStepZ();
      SbrStructureBuilder.setConnectedBlock(level, chunkBox, origin, rot, ax, groundY + 4, az, Blocks.DARK_OAK_FENCE.defaultBlockState());
      SbrStructureBuilder.setBlock(level, chunkBox, origin, rot, ax, groundY + 3, az, SbrStructureBuilder.hangingLantern());
   }

   public static void placeHitchingPost(
      WorldGenLevel level,
      BoundingBox chunkBox,
      BlockPos origin,
      Rotation rot,
      int lx,
      int groundY,
      int lz,
      boolean alongX
   ) {
      BlockState base = Blocks.COARSE_DIRT.defaultBlockState();
      if (alongX) {
         for (int x = lx - 1; x <= lx + 3; x++) {
            SbrStructureBuilder.buildPillarToGround(level, chunkBox, origin, rot, x, groundY, lz, base, 12);
         }
         SbrStructureBuilder.setConnectedBlock(level, chunkBox, origin, rot, lx, groundY + 1, lz, Blocks.SPRUCE_FENCE.defaultBlockState());
         SbrStructureBuilder.setConnectedBlock(level, chunkBox, origin, rot, lx + 1, groundY + 1, lz, Blocks.SPRUCE_FENCE.defaultBlockState());
         SbrStructureBuilder.setConnectedBlock(level, chunkBox, origin, rot, lx + 2, groundY + 1, lz, Blocks.SPRUCE_FENCE.defaultBlockState());
         SbrStructureBuilder.setBlock(level, chunkBox, origin, rot, lx + 3, groundY + 1, lz, SbrStructureBuilder.waterCauldron());
         SbrStructureBuilder.setBlock(level, chunkBox, origin, rot, lx - 1, groundY + 1, lz, Blocks.HAY_BLOCK.defaultBlockState());
      } else {
         for (int z = lz - 1; z <= lz + 3; z++) {
            SbrStructureBuilder.buildPillarToGround(level, chunkBox, origin, rot, lx, groundY, z, base, 12);
         }
         SbrStructureBuilder.setConnectedBlock(level, chunkBox, origin, rot, lx, groundY + 1, lz, Blocks.SPRUCE_FENCE.defaultBlockState());
         SbrStructureBuilder.setConnectedBlock(level, chunkBox, origin, rot, lx, groundY + 1, lz + 1, Blocks.SPRUCE_FENCE.defaultBlockState());
         SbrStructureBuilder.setConnectedBlock(level, chunkBox, origin, rot, lx, groundY + 1, lz + 2, Blocks.SPRUCE_FENCE.defaultBlockState());
         SbrStructureBuilder.setBlock(level, chunkBox, origin, rot, lx, groundY + 1, lz + 3, SbrStructureBuilder.waterCauldron());
         SbrStructureBuilder.setBlock(level, chunkBox, origin, rot, lx, groundY + 1, lz - 1, Blocks.HAY_BLOCK.defaultBlockState());
      }
   }

   public static void placeWantedBoard(
      WorldGenLevel level,
      BoundingBox chunkBox,
      BlockPos origin,
      Rotation rot,
      int lx,
      int groundY,
      int lz,
      Direction facing
   ) {
      SbrStructureBuilder.buildPillarToGround(level, chunkBox, origin, rot, lx, groundY, lz, Blocks.COARSE_DIRT.defaultBlockState(), 12);
      SbrStructureBuilder.setConnectedBlock(level, chunkBox, origin, rot, lx, groundY + 1, lz, Blocks.DARK_OAK_FENCE.defaultBlockState());
      SbrStructureBuilder.setBlock(level, chunkBox, origin, rot, lx, groundY + 2, lz, Blocks.STRIPPED_SPRUCE_LOG.defaultBlockState());
      SbrStructureBuilder.setBlock(level, chunkBox, origin, rot, lx, groundY + 3, lz, SbrStructureBuilder.slab(Blocks.DARK_OAK_SLAB, SlabType.BOTTOM));
      SbrStructureBuilder.placeWallSignWithText(
         level, chunkBox, origin, rot,
         lx + facing.getStepX(), groundY + 2, lz + facing.getStepZ(),
         Blocks.OAK_WALL_SIGN, facing, "SE BUSCA", "DIO BRANDO", "$5000 ORO"
      );
      SbrStructureBuilder.setBlock(level, chunkBox, origin, rot, lx, groundY + 4, lz, SbrStructureBuilder.standingLantern());
   }

   public static void placeCrateCluster(
      WorldGenLevel level,
      BoundingBox chunkBox,
      BlockPos origin,
      Rotation rot,
      int lx,
      int groundY,
      int lz
   ) {
      BlockState base = Blocks.COARSE_DIRT.defaultBlockState();
      SbrStructureBuilder.buildPillarToGround(level, chunkBox, origin, rot, lx, groundY, lz, base, 12);
      SbrStructureBuilder.buildPillarToGround(level, chunkBox, origin, rot, lx + 1, groundY, lz, base, 12);
      SbrStructureBuilder.buildPillarToGround(level, chunkBox, origin, rot, lx, groundY, lz + 1, base, 12);
      SbrStructureBuilder.setBlock(level, chunkBox, origin, rot, lx, groundY + 1, lz, Blocks.BARREL.defaultBlockState());
      SbrStructureBuilder.setBlock(level, chunkBox, origin, rot, lx + 1, groundY + 1, lz, Blocks.COMPOSTER.defaultBlockState());
      SbrStructureBuilder.setBlock(level, chunkBox, origin, rot, lx, groundY + 1, lz + 1, Blocks.HAY_BLOCK.defaultBlockState());
      SbrStructureBuilder.setBlock(level, chunkBox, origin, rot, lx, groundY + 2, lz, Blocks.POTTED_DEAD_BUSH.defaultBlockState());
   }

   public static void placeCampfireArea(
      WorldGenLevel level,
      BoundingBox chunkBox,
      BlockPos origin,
      Rotation rot,
      int cx,
      int groundY,
      int cz
   ) {
      SbrStructureBuilder.setBlock(level, chunkBox, origin, rot, cx, groundY, cz, Blocks.COBBLESTONE.defaultBlockState());
      SbrStructureBuilder.setBlock(level, chunkBox, origin, rot, cx, groundY + 1, cz, Blocks.CAMPFIRE.defaultBlockState());
      SbrStructureBuilder.setBlock(level, chunkBox, origin, rot, cx - 2, groundY + 1, cz, SbrStructureBuilder.stair(Blocks.DARK_OAK_STAIRS, Direction.WEST, Half.BOTTOM));
      SbrStructureBuilder.setBlock(level, chunkBox, origin, rot, cx + 2, groundY + 1, cz, SbrStructureBuilder.stair(Blocks.DARK_OAK_STAIRS, Direction.EAST, Half.BOTTOM));
      SbrStructureBuilder.setBlock(level, chunkBox, origin, rot, cx, groundY + 1, cz - 2, SbrStructureBuilder.stair(Blocks.DARK_OAK_STAIRS, Direction.NORTH, Half.BOTTOM));
      SbrStructureBuilder.setBlock(level, chunkBox, origin, rot, cx + 2, groundY + 1, cz + 2, Blocks.BARREL.defaultBlockState());
      SbrStructureBuilder.setBlock(level, chunkBox, origin, rot, cx + 2, groundY + 2, cz + 2, SbrStructureBuilder.standingLantern());
   }
}
