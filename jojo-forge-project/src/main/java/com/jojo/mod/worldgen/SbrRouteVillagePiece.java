package com.jojo.mod.worldgen;

import com.jojo.mod.mob.BuildingType;
import com.jojo.mod.mob.HabitantRole;
import com.jojo.mod.registry.ModStructures;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;

public final class SbrRouteVillagePiece extends StructurePiece {
   private final BlockPos origin;
   private final Rotation rotation;

   public SbrRouteVillagePiece(BlockPos origin, Rotation rotation) {
      super(ModStructures.SBR_ROUTE_VILLAGE_PIECE.get(), 0, computeBox(origin, rotation));
      this.origin = origin;
      this.rotation = rotation;
   }

   public SbrRouteVillagePiece(StructurePieceSerializationContext ctx, CompoundTag tag) {
      super(ModStructures.SBR_ROUTE_VILLAGE_PIECE.get(), tag);
      this.origin = new BlockPos(tag.getInt("OX"), tag.getInt("OY"), tag.getInt("OZ"));
      this.rotation = Rotation.valueOf(tag.getString("Rot"));
   }

   private static BoundingBox computeBox(BlockPos origin, Rotation rot) {
      BlockPos c1 = SbrStructureBuilder.toWorld(origin, -50, -20, -50, rot);
      BlockPos c2 = SbrStructureBuilder.toWorld(origin, 50, 36, 50, rot);
      return BoundingBox.fromCorners(c1, c2);
   }

   @Override
   protected void addAdditionalSaveData(StructurePieceSerializationContext ctx, CompoundTag tag) {
      tag.putInt("OX", this.origin.getX());
      tag.putInt("OY", this.origin.getY());
      tag.putInt("OZ", this.origin.getZ());
      tag.putString("Rot", this.rotation.name());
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
      BlockState[] roadPalette = new BlockState[]{
         Blocks.DIRT_PATH.defaultBlockState(),
         Blocks.DIRT_PATH.defaultBlockState(),
         Blocks.PACKED_MUD.defaultBlockState(),
         Blocks.SMOOTH_RED_SANDSTONE.defaultBlockState(),
         Blocks.GRAVEL.defaultBlockState()
      };
      BlockState[] supportPalette = new BlockState[]{
         Blocks.COBBLESTONE.defaultBlockState(),
         Blocks.MUD_BRICKS.defaultBlockState(),
         Blocks.STONE_BRICKS.defaultBlockState()
      };
      BlockState[] blendPalette = new BlockState[]{
         Blocks.PACKED_MUD.defaultBlockState(),
         Blocks.SMOOTH_RED_SANDSTONE.defaultBlockState(),
         Blocks.COBBLESTONE.defaultBlockState(),
         Blocks.GRAVEL.defaultBlockState()
      };
      BlockState[] plateauPalette = new BlockState[]{
         Blocks.PACKED_MUD.defaultBlockState(),
         Blocks.DIRT_PATH.defaultBlockState(),
         Blocks.SMOOTH_RED_SANDSTONE.defaultBlockState(),
         Blocks.MUD_BRICKS.defaultBlockState()
      };

      int groundY = 0;

      // 0. Flatten the entire Route Village plateau so no terrain bumps or bushes block roads
      SbrStructureBuilder.flattenTerrainPlate(
         level, chunkBox, this.origin, this.rotation, -32, -42, 32, 42, groundY, 24, plateauPalette, supportPalette
      );

      // 1. Main Boulevard, Cross Roads & Frontier Side Lanes
      SbrStructureBuilder.buildTexturedRoad(
         level, chunkBox, this.origin, this.rotation, -4, -40, 4, 40, groundY,
         roadPalette, supportPalette, blendPalette, 24
      );
      SbrStructureBuilder.buildTexturedRoad(
         level, chunkBox, this.origin, this.rotation, -36, -4, 36, 4, groundY,
         roadPalette, supportPalette, blendPalette, 24
      );
      SbrStructureBuilder.buildTexturedRoad(
         level, chunkBox, this.origin, this.rotation, -18, -38, -5, 36, groundY,
         roadPalette, supportPalette, blendPalette, 24
      );
      SbrStructureBuilder.buildTexturedRoad(
         level, chunkBox, this.origin, this.rotation, 5, -35, 12, 41, groundY,
         roadPalette, supportPalette, blendPalette, 24
      );

      // 2. Central Town Square (-11..11, -11..11) with Roofed Well, Bell, Campfire & Flowerbeds
      SbrStructureBuilder.buildDeepFoundation(
         level, chunkBox, this.origin, this.rotation, -11, -11, 11, 11, groundY,
         new BlockState[]{
            Blocks.STONE_BRICKS.defaultBlockState(),
            Blocks.MUD_BRICKS.defaultBlockState(),
            Blocks.PACKED_MUD.defaultBlockState(),
            Blocks.COARSE_DIRT.defaultBlockState()
         },
         supportPalette,
         Blocks.STONE_BRICKS.defaultBlockState(),
         16
      );
      SbrStructureBuilder.clearAir(level, chunkBox, this.origin, this.rotation, -11, 1, -11, 11, 10, 11);

      // Central Roofed Western Water Fountain / Well (-3..3, -3..3)
      SbrStructureBuilder.fill(level, chunkBox, this.origin, this.rotation, -3, 1, -3, 3, 1, 3, Blocks.MUD_BRICKS.defaultBlockState());
      SbrStructureBuilder.fill(level, chunkBox, this.origin, this.rotation, -2, 1, -2, 2, 1, 2, Blocks.WATER.defaultBlockState());
      SbrStructureBuilder.fill(level, chunkBox, this.origin, this.rotation, 0, 1, 0, 0, 3, 0, Blocks.STONE_BRICKS.defaultBlockState());
      SbrStructureBuilder.setBlock(level, chunkBox, this.origin, this.rotation, 0, 4, 0, Blocks.WATER.defaultBlockState());
      for (int cx : new int[]{-3, 3}) {
         for (int cz : new int[]{-3, 3}) {
            SbrStructureBuilder.fill(level, chunkBox, this.origin, this.rotation, cx, 2, cz, cx, 4, cz, SbrStructureBuilder.log(Blocks.DARK_OAK_LOG, Direction.Axis.Y));
         }
      }
      SbrStructureBuilder.fill(level, chunkBox, this.origin, this.rotation, -3, 5, -3, 3, 5, 3, SbrStructureBuilder.slab(Blocks.SPRUCE_SLAB, SlabType.BOTTOM));
      SbrStructureBuilder.fill(level, chunkBox, this.origin, this.rotation, -2, 5, -2, 2, 5, 2, Blocks.DARK_OAK_PLANKS.defaultBlockState());
      SbrStructureBuilder.setBlock(level, chunkBox, this.origin, this.rotation, 0, 6, 0, SbrStructureBuilder.standingLantern());

      // Town Bell Post & Campfire Gathering
      SbrStructureBuilder.fill(level, chunkBox, this.origin, this.rotation, 6, 1, 0, 6, 3, 0, Blocks.STRIPPED_DARK_OAK_LOG.defaultBlockState());
      SbrStructureBuilder.setBlock(level, chunkBox, this.origin, this.rotation, 6, 4, 0, SbrStructureBuilder.slab(Blocks.DARK_OAK_SLAB, SlabType.BOTTOM));
      SbrStructureBuilder.setBlock(level, chunkBox, this.origin, this.rotation, 5, 3, 0, Blocks.BELL.defaultBlockState());
      SbrWesternProps.placeCampfireArea(level, chunkBox, this.origin, this.rotation, -6, groundY, 0);
      SbrWesternProps.placeWantedBoard(level, chunkBox, this.origin, this.rotation, -6, groundY, -6, Direction.SOUTH);

      BlockState grass = Blocks.GRASS_BLOCK.defaultBlockState();
      buildFlowerbed(level, chunkBox, -10, -10, grass);
      buildFlowerbed(level, chunkBox, 7, -10, grass);
      buildFlowerbed(level, chunkBox, -10, 7, grass);
      buildFlowerbed(level, chunkBox, 7, 7, grass);

      // 3. Entrance Arches (South SBR Checkpoint 1 & North Frontier Arch)
      SbrWesternProps.buildTownEntranceArch(
         level, chunkBox, this.origin, this.rotation, 0, groundY, 36, 5, true, "STEEL BALL RUN", "CHECKPOINT 1"
      );
      SbrWesternProps.buildTownEntranceArch(
         level, chunkBox, this.origin, this.rotation, 0, groundY, -36, 4, false, "WEST TRAIL", "STAGE 1"
      );

      // 4. East Side Western Buildings (frontFacing WEST)
      // Sheriff's Office & Jail + Watchtower (13..23, z=-34..-24)
      SbrWesternBuildings.buildSheriffOffice(
         level, chunkBox, this.origin, this.rotation, 13, groundY, -34, Direction.WEST,
         SbrWesternBuildings.WesternPalette.FRONTIER_SHERIFF
      );
      // Runners' Grand Hotel (13..25, z=-20..-7) — 2 real floors, 4 private upstairs rooms + accessible beds!
      SbrWesternBuildings.buildWesternHotel(
         level, chunkBox, this.origin, this.rotation, 13, groundY, -20, Direction.WEST,
         SbrWesternBuildings.WesternPalette.FRONTIER_HOTEL, "RUNNERS HOTEL", "DESCANSO SBR"
      );
      // Frontier Saloon del Pueblo (13..24, z=7..21)
      SbrWesternBuildings.buildWesternSaloon(
         level, chunkBox, this.origin, this.rotation, 13, groundY, 7, Direction.WEST,
         SbrWesternBuildings.WesternPalette.FRONTIER_SALOON, "SALOON DEL PUEBLO", "CANTINA"
      );
      // Route Grand Stables & Corral (13..27, z=26..39)
      SbrWesternBuildings.buildWesternStable(
         level, chunkBox, this.origin, this.rotation, 13, groundY, 26, 14, 15, Direction.WEST,
         SbrWesternBuildings.WesternPalette.FRONTIER_HOUSE_A
      );

      // 5. West Side Western Buildings (frontFacing EAST)
      // Secondary Frontier House B (-27..-19, z=-40..-32)
      SbrWesternBuildings.buildWesternHouse(
         level, chunkBox, this.origin, this.rotation, -27, groundY, -40, 9, 9, Direction.EAST,
         SbrWesternBuildings.WesternPalette.FRONTIER_HOUSE_B, Blocks.ORANGE_BED, true
      );
      // Western Smithy / Forge (-28..-19, z=-29..-20)
      SbrWesternBuildings.buildWesternSmithy(
         level, chunkBox, this.origin, this.rotation, -28, groundY, -29, Direction.EAST,
         SbrWesternBuildings.WesternPalette.FRONTIER_SHERIFF
      );
      // Frontier Bank (-29..-19, z=-17..-7)
      SbrWesternBuildings.buildWesternBank(
         level, chunkBox, this.origin, this.rotation, -29, groundY, -17, Direction.EAST,
         SbrWesternBuildings.WesternPalette.FRONTIER_BANK
      );
      // General Store & Bakery (-29..-19, z=7..17)
      SbrWesternBuildings.buildGeneralStore(
         level, chunkBox, this.origin, this.rotation, -29, groundY, 7, Direction.EAST,
         SbrWesternBuildings.WesternPalette.FRONTIER_STORE, "BAKERY & STORE", "PROVISIONES", true
      );
      // Secondary Frontier House A (-27..-19, z=22..30)
      SbrWesternBuildings.buildWesternHouse(
         level, chunkBox, this.origin, this.rotation, -27, groundY, 22, 9, 9, Direction.EAST,
         SbrWesternBuildings.WesternPalette.FRONTIER_HOUSE_A, Blocks.RED_BED, true
      );

      // 6. Iconic Wild West Landmarks & Street Props
      SbrWesternProps.buildWaterTower(level, chunkBox, this.origin, this.rotation, -13, groundY, -24);
      SbrWesternProps.buildCoveredWagon(level, chunkBox, this.origin, this.rotation, -12, groundY, 26, false);
      SbrWesternProps.buildWindmill(level, chunkBox, this.origin, this.rotation, 27, groundY, -23);

      SbrWesternProps.placeHitchingPost(level, chunkBox, this.origin, this.rotation, 12, groundY, -4, false);
      SbrWesternProps.placeHitchingPost(level, chunkBox, this.origin, this.rotation, 12, groundY, 18, false);
      SbrWesternProps.placeHitchingPost(level, chunkBox, this.origin, this.rotation, -18, groundY, 18, false);
      SbrWesternProps.placeCrateCluster(level, chunkBox, this.origin, this.rotation, 11, groundY, -14);
      SbrWesternProps.placeCrateCluster(level, chunkBox, this.origin, this.rotation, -18, groundY, -10);

      for (int z : new int[]{-30, -18, 18, 30}) {
         SbrWesternProps.placeWesternLampPost(level, chunkBox, this.origin, this.rotation, -5, groundY, z, Direction.EAST);
         SbrWesternProps.placeWesternLampPost(level, chunkBox, this.origin, this.rotation, 5, groundY, z, Direction.WEST);
      }

      // 7. Silas's Upgraded Western Lookout Porch (x=-14..-9, z=11..16)
      buildSilasLookoutPorch(level, chunkBox, supportPalette);

      // Spawn Silas Vance on the lookout porch (exact preserved coordinate!)
      BlockPos plazaGather = SbrStructureBuilder.toWorld(this.origin, 0, 1, 0, this.rotation);
      SbrStructureBuilder.spawnSilas(level, chunkBox, this.origin, this.rotation, -11, 1, 12, plazaGather);

      // Spawn 3 Horses inside Route Stables stalls/corral
      SbrStructureBuilder.spawnHorse(level, chunkBox, this.origin, this.rotation, 22, 1, 33);
      SbrStructureBuilder.spawnHorse(level, chunkBox, this.origin, this.rotation, 22, 1, 29);
      SbrStructureBuilder.spawnHorse(level, chunkBox, this.origin, this.rotation, 17, 1, 31);

      // Spawn Dedicated Building Attendants (elevated interiors y=2, stable y=1)
      BlockPos hotelPos = SbrStructureBuilder.toWorld(this.origin, 20, 2, -10, this.rotation);
      BlockPos smithyPos = SbrStructureBuilder.toWorld(this.origin, -22, 2, -26, this.rotation);
      BlockPos bankPos = SbrStructureBuilder.toWorld(this.origin, -26, 2, -12, this.rotation);
      BlockPos storePos = SbrStructureBuilder.toWorld(this.origin, -26, 2, 12, this.rotation);
      BlockPos sheriffPos = SbrStructureBuilder.toWorld(this.origin, 19, 2, -26, this.rotation);
      BlockPos deputyPos = SbrStructureBuilder.toWorld(this.origin, 17, 2, -27, this.rotation);
      BlockPos saloonCenter = SbrStructureBuilder.toWorld(this.origin, 19, 2, 13, this.rotation);
      BlockPos stablePos = SbrStructureBuilder.toWorld(this.origin, 20, 1, 37, this.rotation);

      SbrStructureBuilder.spawnBuildingAttendant(level, chunkBox, this.origin, this.rotation, 20, 2, -10, hotelPos, plazaGather, saloonCenter, BuildingType.HOTEL, Direction.WEST, HabitantRole.INNKEEPER, "Elena");
      SbrStructureBuilder.spawnBuildingAttendant(level, chunkBox, this.origin, this.rotation, -22, 2, -26, smithyPos, plazaGather, saloonCenter, BuildingType.SMITHY, Direction.EAST, HabitantRole.BLACKSMITH, "Garrick");
      SbrStructureBuilder.spawnBuildingAttendant(level, chunkBox, this.origin, this.rotation, -26, 2, -12, bankPos, plazaGather, saloonCenter, BuildingType.BANK, Direction.EAST, HabitantRole.BANKER, "Hector");
      SbrStructureBuilder.spawnBuildingAttendant(level, chunkBox, this.origin, this.rotation, -26, 2, 12, storePos, plazaGather, saloonCenter, BuildingType.STORE, Direction.EAST, HabitantRole.MERCHANT, "Martha");
      SbrStructureBuilder.spawnBuildingAttendant(level, chunkBox, this.origin, this.rotation, 19, 2, -26, sheriffPos, plazaGather, saloonCenter, BuildingType.JAIL, Direction.WEST, HabitantRole.SHERIFF, "Morgan");
      SbrStructureBuilder.spawnBuildingNpc(level, chunkBox, this.origin, this.rotation, 17, 2, -27, sheriffPos, deputyPos, plazaGather, saloonCenter, HabitantRole.DEPUTY, "deputy", "Jesse");
      SbrStructureBuilder.spawnBuildingAttendant(level, chunkBox, this.origin, this.rotation, 22, 2, 16, saloonCenter, plazaGather, saloonCenter, BuildingType.SALOON, Direction.WEST, HabitantRole.BARTENDER, "Burt");
      SbrStructureBuilder.spawnBuildingAttendant(level, chunkBox, this.origin, this.rotation, 20, 1, 37, stablePos, plazaGather, saloonCenter, BuildingType.STABLE, Direction.WEST, HabitantRole.STABLEHAND, "Mateo");

      // Spawn Habitants across the village (visiting the Saloon to drink & dance!)
      int[][] spots = new int[][]{
         {19, 2, -15}, {-23, 2, 26}, {19, 2, 13}, {16, 1, 33}, {-5, 1, 18},
         {5, 1, 18}, {-6, 1, 28}, {6, 1, 28}, {-6, 1, 6}, {6, 1, 6},
         {0, 1, -14}, {8, 1, -6}, {-8, 1, -6}, {2, 1, 22}
      };
      HabitantRole[] roles = new HabitantRole[]{
         HabitantRole.INNKEEPER, HabitantRole.HERBALIST, HabitantRole.MUSICIAN, HabitantRole.RANCHER, HabitantRole.GUARD,
         HabitantRole.GUARD, HabitantRole.TRAVELER, HabitantRole.MUSICIAN, HabitantRole.MERCHANT, HabitantRole.HERBALIST,
         HabitantRole.GUARD, HabitantRole.MUSICIAN, HabitantRole.RANCHER, HabitantRole.TRAVELER
      };
      for (int i = 0; i < spots.length; i++) {
         int[] s = spots[i];
         BlockPos home = SbrStructureBuilder.toWorld(this.origin, s[0], s[1], s[2], this.rotation);
         SbrStructureBuilder.spawnHabitant(level, chunkBox, this.origin, this.rotation, s[0], s[1], s[2], home, home, plazaGather, saloonCenter, roles[i]);
      }
   }

   private void buildSilasLookoutPorch(WorldGenLevel level, BoundingBox chunkBox, BlockState[] supportPalette) {
      SbrStructureBuilder.buildDeepFoundation(
         level, chunkBox, this.origin, this.rotation, -14, 11, -9, 16, 0,
         new BlockState[]{Blocks.DARK_OAK_PLANKS.defaultBlockState(), Blocks.SPRUCE_PLANKS.defaultBlockState()},
         supportPalette,
         Blocks.MUD_BRICKS.defaultBlockState(),
         16
      );
      SbrStructureBuilder.clearAir(level, chunkBox, this.origin, this.rotation, -14, 1, 11, -9, 6, 16);

      BlockState logY = SbrStructureBuilder.log(Blocks.STRIPPED_DARK_OAK_LOG, Direction.Axis.Y);
      SbrStructureBuilder.fill(level, chunkBox, this.origin, this.rotation, -14, 1, 11, -14, 3, 11, logY);
      SbrStructureBuilder.fill(level, chunkBox, this.origin, this.rotation, -14, 1, 16, -14, 3, 16, logY);
      SbrStructureBuilder.fill(level, chunkBox, this.origin, this.rotation, -9, 1, 11, -9, 3, 11, logY);
      SbrStructureBuilder.fill(level, chunkBox, this.origin, this.rotation, -9, 1, 16, -9, 3, 16, logY);

      // Connected fence railings on North, South, West (East open to boulevard)
      for (int x = -13; x <= -10; x++) {
         SbrStructureBuilder.setConnectedBlock(level, chunkBox, this.origin, this.rotation, x, 1, 11, Blocks.DARK_OAK_FENCE.defaultBlockState());
         SbrStructureBuilder.setConnectedBlock(level, chunkBox, this.origin, this.rotation, x, 1, 16, Blocks.DARK_OAK_FENCE.defaultBlockState());
      }
      for (int z = 12; z <= 15; z++) {
         SbrStructureBuilder.setConnectedBlock(level, chunkBox, this.origin, this.rotation, -14, 1, z, Blocks.DARK_OAK_FENCE.defaultBlockState());
      }

      // Overhanging pitched timber roof & porch accents
      SbrStructureBuilder.fill(
         level, chunkBox, this.origin, this.rotation, -14, 4, 11, -9, 4, 16,
         SbrStructureBuilder.slab(Blocks.DARK_OAK_SLAB, SlabType.TOP)
      );
      SbrStructureBuilder.fill(
         level, chunkBox, this.origin, this.rotation, -13, 5, 12, -10, 5, 15,
         SbrStructureBuilder.slab(Blocks.SPRUCE_SLAB, SlabType.BOTTOM)
      );
      SbrStructureBuilder.setBlock(level, chunkBox, this.origin, this.rotation, -10, 3, 13, SbrStructureBuilder.hangingLantern());
      SbrStructureBuilder.setBlock(level, chunkBox, this.origin, this.rotation, -13, 1, 15, Blocks.BARREL.defaultBlockState());
      SbrStructureBuilder.setBlock(level, chunkBox, this.origin, this.rotation, -13, 1, 12, SbrStructureBuilder.stair(Blocks.SPRUCE_STAIRS, Direction.WEST, Half.BOTTOM));
   }

   private void buildFlowerbed(WorldGenLevel level, BoundingBox chunkBox, int x0, int z0, BlockState grass) {
      for (int dx = 0; dx < 4; dx++) {
         for (int dz = 0; dz < 4; dz++) {
            int lx = x0 + dx;
            int lz = z0 + dz;
            if (dx == 0 || dx == 3 || dz == 0 || dz == 3) {
               SbrStructureBuilder.setBlock(level, chunkBox, this.origin, this.rotation, lx, 0, lz, Blocks.STRIPPED_SPRUCE_LOG.defaultBlockState());
            } else {
               SbrStructureBuilder.setBlock(level, chunkBox, this.origin, this.rotation, lx, 0, lz, grass);
               if ((dx + dz) % 2 == 0) {
                  BlockState flower = ((dx + dz) % 4 == 0)
                     ? Blocks.POPPY.defaultBlockState()
                     : Blocks.RED_TULIP.defaultBlockState();
                  SbrStructureBuilder.setBlock(level, chunkBox, this.origin, this.rotation, lx, 1, lz, flower);
               } else if (dx == 1 && dz == 2) {
                  BlockState sunflower = Blocks.SUNFLOWER.defaultBlockState();
                  SbrStructureBuilder.setBlock(level, chunkBox, this.origin, this.rotation, lx, 1, lz, sunflower.setValue(DoublePlantBlock.HALF, DoubleBlockHalf.LOWER));
                  SbrStructureBuilder.setBlock(level, chunkBox, this.origin, this.rotation, lx, 2, lz, sunflower.setValue(DoublePlantBlock.HALF, DoubleBlockHalf.UPPER));
               }
            }
         }
      }
   }
}
