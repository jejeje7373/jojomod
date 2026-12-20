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
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;

public final class SbrStartVillageExpansionPiece extends StructurePiece {
   private final BlockPos origin;
   private final Rotation rotation;

   public SbrStartVillageExpansionPiece(BlockPos origin, Rotation rotation) {
      super(ModStructures.SBR_START_EXPANSION_PIECE.get(), 0, computeBox(origin, rotation));
      this.origin = origin;
      this.rotation = rotation;
   }

   public SbrStartVillageExpansionPiece(StructurePieceSerializationContext ctx, CompoundTag tag) {
      super(ModStructures.SBR_START_EXPANSION_PIECE.get(), tag);
      this.origin = new BlockPos(tag.getInt("OX"), tag.getInt("OY"), tag.getInt("OZ"));
      this.rotation = Rotation.valueOf(tag.getString("Rot"));
   }

   private static BoundingBox computeBox(BlockPos origin, Rotation rot) {
      BlockPos c1 = SbrStructureBuilder.toWorld(origin, -42, -20, -36, rot);
      BlockPos c2 = SbrStructureBuilder.toWorld(origin, 78, 36, 96, rot);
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
      BlockState[] badlandsRoad = new BlockState[]{
         Blocks.DIRT_PATH.defaultBlockState(),
         Blocks.DIRT_PATH.defaultBlockState(),
         Blocks.PACKED_MUD.defaultBlockState(),
         Blocks.SMOOTH_RED_SANDSTONE.defaultBlockState(),
         Blocks.GRAVEL.defaultBlockState()
      };
      BlockState[] badlandsSupport = new BlockState[]{
         Blocks.RED_SANDSTONE.defaultBlockState(),
         Blocks.TERRACOTTA.defaultBlockState(),
         Blocks.MUD_BRICKS.defaultBlockState()
      };
      BlockState[] badlandsBlend = new BlockState[]{
         Blocks.PACKED_MUD.defaultBlockState(),
         Blocks.SMOOTH_RED_SANDSTONE.defaultBlockState(),
         Blocks.RED_SANDSTONE.defaultBlockState(),
         Blocks.GRAVEL.defaultBlockState()
      };
      BlockState[] lotGroundPalette = new BlockState[]{
         Blocks.PACKED_MUD.defaultBlockState(),
         Blocks.SMOOTH_RED_SANDSTONE.defaultBlockState(),
         Blocks.RED_SANDSTONE.defaultBlockState(),
         Blocks.DIRT_PATH.defaultBlockState()
      };

      int groundY = 1; // ground surface of sbrvillage_core is y=2 (blocks at y=1, air at y=2)
      BlockPos gather = SbrStructureBuilder.toWorld(this.origin, 19, 2, 35, this.rotation);

      // 0. Flatten all 4 outer village districts so no terrain mounds or bushes obstruct roads or lots
      SbrStructureBuilder.flattenTerrainPlate(
         level, chunkBox, this.origin, this.rotation, -8, 68, 44, 90, groundY, 24, lotGroundPalette, badlandsSupport
      );
      SbrStructureBuilder.flattenTerrainPlate(
         level, chunkBox, this.origin, this.rotation, -30, -10, -1, 67, groundY, 24, lotGroundPalette, badlandsSupport
      );
      SbrStructureBuilder.flattenTerrainPlate(
         level, chunkBox, this.origin, this.rotation, 39, -10, 64, 67, groundY, 24, lotGroundPalette, badlandsSupport
      );
      SbrStructureBuilder.flattenTerrainPlate(
         level, chunkBox, this.origin, this.rotation, -4, -28, 42, -1, groundY, 24, lotGroundPalette, badlandsSupport
      );

      // 1. SOUTH ZONE: Starting Line Road, Arches, Covered Grandstands & Pioneer Wagon
      SbrStructureBuilder.buildTexturedRoad(
         level, chunkBox, this.origin, this.rotation, 12, 68, 26, 88, groundY,
         badlandsRoad, badlandsSupport, badlandsBlend, 24
      );
      for (int x = 13; x <= 25; x++) {
         BlockState stripe = (x % 2 == 0) ? Blocks.WHITE_CONCRETE.defaultBlockState() : Blocks.RED_CONCRETE.defaultBlockState();
         SbrStructureBuilder.setBlock(level, chunkBox, this.origin, this.rotation, x, groundY, 69, stripe);
      }
      SbrWesternProps.buildTownEntranceArch(
         level, chunkBox, this.origin, this.rotation, 19, groundY, 69, 6, true, "STEEL BALL RUN", "STAGE 1 START"
      );
      SbrWesternProps.buildTownEntranceArch(
         level, chunkBox, this.origin, this.rotation, 19, groundY, 85, 6, false, "SAN DIEGO", "SBR TOWN"
      );
      SbrWesternProps.buildWesternGrandstand(
         level, chunkBox, this.origin, this.rotation, 4, groundY, 68, 10, 81, Direction.EAST
      );
      SbrWesternProps.buildWesternGrandstand(
         level, chunkBox, this.origin, this.rotation, 28, groundY, 68, 34, 81, Direction.WEST
      );
      SbrWesternProps.buildCoveredWagon(level, chunkBox, this.origin, this.rotation, -3, groundY, 74, true);
      SbrWesternProps.placeCrateCluster(level, chunkBox, this.origin, this.rotation, 11, groundY, 78);
      SbrWesternProps.placeWesternLampPost(level, chunkBox, this.origin, this.rotation, 11, groundY, 74, Direction.EAST);
      SbrWesternProps.placeWesternLampPost(level, chunkBox, this.origin, this.rotation, 27, groundY, 74, Direction.WEST);
      SbrWesternProps.placeWesternLampPost(level, chunkBox, this.origin, this.rotation, 11, groundY, 82, Direction.EAST);
      SbrWesternProps.placeWesternLampPost(level, chunkBox, this.origin, this.rotation, 27, groundY, 82, Direction.WEST);

      // 2. WEST DISTRICT: Bank, Desert Hotel, Smithy, General Store & Market Stalls
      SbrStructureBuilder.buildTexturedRoad(
         level, chunkBox, this.origin, this.rotation, -14, 28, -1, 35, groundY,
         badlandsRoad, badlandsSupport, badlandsBlend, 24
      );
      SbrStructureBuilder.buildTexturedRoad(
         level, chunkBox, this.origin, this.rotation, -14, -7, -5, 60, groundY,
         badlandsRoad, badlandsSupport, badlandsBlend, 24
      );

      SbrWesternBuildings.buildWesternBank(
         level, chunkBox, this.origin, this.rotation, -25, groundY, -5, Direction.EAST,
         SbrWesternBuildings.WesternPalette.BADLANDS_BANK
      );
      SbrWesternBuildings.buildWesternHotel(
         level, chunkBox, this.origin, this.rotation, -27, groundY, 9, Direction.EAST,
         SbrWesternBuildings.WesternPalette.BADLANDS_HOTEL, "DESERT HOTEL", "SBR STAGE 1"
      );
      SbrWesternBuildings.buildWesternSmithy(
         level, chunkBox, this.origin, this.rotation, -24, groundY, 26, Direction.EAST,
         SbrWesternBuildings.WesternPalette.BADLANDS_HOUSE_A
      );
      SbrWesternBuildings.buildGeneralStore(
         level, chunkBox, this.origin, this.rotation, -25, groundY, 40, Direction.EAST,
         SbrWesternBuildings.WesternPalette.BADLANDS_STORE, "GENERAL STORE", "PROVISIONES", false
      );
      SbrWesternProps.buildWesternMarketStall(
         level, chunkBox, this.origin, this.rotation, -25, groundY, 54,
         Blocks.RED_WOOL.defaultBlockState(), Blocks.WHITE_WOOL.defaultBlockState()
      );
      SbrWesternProps.buildWesternMarketStall(
         level, chunkBox, this.origin, this.rotation, -19, groundY, 54,
         Blocks.YELLOW_WOOL.defaultBlockState(), Blocks.WHITE_WOOL.defaultBlockState()
      );

      SbrWesternProps.placeHitchingPost(level, chunkBox, this.origin, this.rotation, -14, groundY, 20, false);
      SbrWesternProps.placeCrateCluster(level, chunkBox, this.origin, this.rotation, -14, groundY, 37);
      SbrWesternProps.placeWantedBoard(level, chunkBox, this.origin, this.rotation, -14, groundY, 41, Direction.EAST);
      SbrWesternProps.placeWesternLampPost(level, chunkBox, this.origin, this.rotation, -5, groundY, 14, Direction.WEST);
      SbrWesternProps.placeWesternLampPost(level, chunkBox, this.origin, this.rotation, -5, groundY, 26, Direction.WEST);
      SbrWesternProps.placeWesternLampPost(level, chunkBox, this.origin, this.rotation, -5, groundY, 38, Direction.WEST);
      SbrWesternProps.placeWesternLampPost(level, chunkBox, this.origin, this.rotation, -5, groundY, 50, Direction.WEST);
      SbrWesternProps.placeWesternLampPost(level, chunkBox, this.origin, this.rotation, -14, groundY, 26, Direction.EAST);
      SbrWesternProps.placeWesternLampPost(level, chunkBox, this.origin, this.rotation, -14, groundY, 52, Direction.EAST);

      // 3. EAST DISTRICT: Saloon del Pueblo, Sheriff Watchtower, Large Stables & Water Tower
      SbrStructureBuilder.buildTexturedRoad(
         level, chunkBox, this.origin, this.rotation, 39, 30, 46, 37, groundY,
         badlandsRoad, badlandsSupport, badlandsBlend, 24
      );
      SbrStructureBuilder.buildTexturedRoad(
         level, chunkBox, this.origin, this.rotation, 40, -7, 46, 55, groundY,
         badlandsRoad, badlandsSupport, badlandsBlend, 24
      );

      SbrWesternBuildings.buildWesternSaloon(
         level, chunkBox, this.origin, this.rotation, 47, groundY, -6, Direction.WEST,
         SbrWesternBuildings.WesternPalette.BADLANDS_SALOON, "SALOON DEL PUEBLO", "CANTINA"
      );
      SbrWesternBuildings.buildSheriffOffice(
         level, chunkBox, this.origin, this.rotation, 47, groundY, 12, Direction.WEST,
         SbrWesternBuildings.WesternPalette.BADLANDS_SHERIFF
      );
      SbrWesternBuildings.buildWesternStable(
         level, chunkBox, this.origin, this.rotation, 47, groundY, 27, 14, 15, Direction.WEST,
         SbrWesternBuildings.WesternPalette.BADLANDS_HOUSE_B
      );
      SbrWesternProps.buildWaterTower(level, chunkBox, this.origin, this.rotation, 49, groundY, 46);

      SbrWesternProps.placeHitchingPost(level, chunkBox, this.origin, this.rotation, 46, groundY, 6, false);
      SbrWesternProps.placeCrateCluster(level, chunkBox, this.origin, this.rotation, 46, groundY, 24);
      SbrWesternProps.placeWesternLampPost(level, chunkBox, this.origin, this.rotation, 40, groundY, 2, Direction.EAST);
      SbrWesternProps.placeWesternLampPost(level, chunkBox, this.origin, this.rotation, 40, groundY, 16, Direction.EAST);
      SbrWesternProps.placeWesternLampPost(level, chunkBox, this.origin, this.rotation, 40, groundY, 28, Direction.EAST);
      SbrWesternProps.placeWesternLampPost(level, chunkBox, this.origin, this.rotation, 40, groundY, 44, Direction.EAST);
      SbrWesternProps.placeWesternLampPost(level, chunkBox, this.origin, this.rotation, 46, groundY, 10, Direction.WEST);
      SbrWesternProps.placeWesternLampPost(level, chunkBox, this.origin, this.rotation, 46, groundY, 26, Direction.WEST);
      SbrWesternProps.placeWesternLampPost(level, chunkBox, this.origin, this.rotation, 46, groundY, 44, Direction.WEST);

      // 4. NORTH DISTRICT: Frontier Houses, Windmill & Campfire Plaza
      SbrStructureBuilder.buildTexturedRoad(
         level, chunkBox, this.origin, this.rotation, 14, -14, 23, -1, groundY,
         badlandsRoad, badlandsSupport, badlandsBlend, 24
      );
      SbrStructureBuilder.buildTexturedRoad(
         level, chunkBox, this.origin, this.rotation, 2, -14, 36, -4, groundY,
         badlandsRoad, badlandsSupport, badlandsBlend, 24
      );

      SbrWesternBuildings.buildWesternHouse(
         level, chunkBox, this.origin, this.rotation, 2, groundY, -23, 9, 9, Direction.SOUTH,
         SbrWesternBuildings.WesternPalette.BADLANDS_HOUSE_A, Blocks.RED_BED, true
      );
      SbrWesternProps.buildWindmill(level, chunkBox, this.origin, this.rotation, 16, groundY, -24);
      SbrWesternBuildings.buildWesternHouse(
         level, chunkBox, this.origin, this.rotation, 26, groundY, -23, 10, 9, Direction.SOUTH,
         SbrWesternBuildings.WesternPalette.BADLANDS_HOUSE_B, Blocks.ORANGE_BED, true
      );

      SbrWesternProps.placeCampfireArea(level, chunkBox, this.origin, this.rotation, 18, groundY, -7);
      SbrWesternProps.placeWantedBoard(level, chunkBox, this.origin, this.rotation, 12, groundY, -12, Direction.SOUTH);
      SbrWesternProps.placeCrateCluster(level, chunkBox, this.origin, this.rotation, 23, groundY, -13);
      SbrWesternProps.placeWesternLampPost(level, chunkBox, this.origin, this.rotation, 13, groundY, -4, Direction.EAST);
      SbrWesternProps.placeWesternLampPost(level, chunkBox, this.origin, this.rotation, 23, groundY, -4, Direction.WEST);
      SbrWesternProps.placeWesternLampPost(level, chunkBox, this.origin, this.rotation, 4, groundY, -13, Direction.SOUTH);
      SbrWesternProps.placeWesternLampPost(level, chunkBox, this.origin, this.rotation, 33, groundY, -13, Direction.SOUTH);

      // 5. Spawn Dedicated Building Attendants & Village Habitants (interior elevated floor y=3, street/corral y=2)
      BlockPos bankWork = SbrStructureBuilder.toWorld(this.origin, -22, 3, 0, this.rotation);
      BlockPos westHome = SbrStructureBuilder.toWorld(this.origin, -21, 3, 15, this.rotation);
      BlockPos smithWork = SbrStructureBuilder.toWorld(this.origin, -19, 3, 28, this.rotation);
      BlockPos storeWork = SbrStructureBuilder.toWorld(this.origin, -22, 3, 45, this.rotation);
      BlockPos sheriffWork = SbrStructureBuilder.toWorld(this.origin, 53, 3, 20, this.rotation);
      BlockPos deputyWork = SbrStructureBuilder.toWorld(this.origin, 51, 3, 19, this.rotation);
      BlockPos saloonCenter = SbrStructureBuilder.toWorld(this.origin, 53, 3, 0, this.rotation);
      BlockPos stableWork = SbrStructureBuilder.toWorld(this.origin, 54, 2, 38, this.rotation);
      BlockPos northHome1 = SbrStructureBuilder.toWorld(this.origin, 6, 3, -19, this.rotation);
      BlockPos northHome2 = SbrStructureBuilder.toWorld(this.origin, 30, 3, -19, this.rotation);
      BlockPos startPlaza = SbrStructureBuilder.toWorld(this.origin, 19, 2, 72, this.rotation);

      // Fixed BuildingAttendants stationed behind their counters
      SbrStructureBuilder.spawnBuildingAttendant(level, chunkBox, this.origin, this.rotation, -22, 3, 0, bankWork, gather, saloonCenter, BuildingType.BANK, Direction.EAST, HabitantRole.BANKER, "Victor");
      SbrStructureBuilder.spawnBuildingAttendant(level, chunkBox, this.origin, this.rotation, -22, 3, 11, westHome, gather, saloonCenter, BuildingType.HOTEL, Direction.EAST, HabitantRole.INNKEEPER, "Clara");
      SbrStructureBuilder.spawnBuildingAttendant(level, chunkBox, this.origin, this.rotation, -19, 3, 28, westHome, gather, saloonCenter, BuildingType.SMITHY, Direction.EAST, HabitantRole.BLACKSMITH, "Hank");
      SbrStructureBuilder.spawnBuildingAttendant(level, chunkBox, this.origin, this.rotation, -22, 3, 45, storeWork, gather, saloonCenter, BuildingType.STORE, Direction.EAST, HabitantRole.MERCHANT, "Arthur");
      SbrStructureBuilder.spawnBuildingAttendant(level, chunkBox, this.origin, this.rotation, 53, 3, 20, sheriffWork, gather, saloonCenter, BuildingType.JAIL, Direction.WEST, HabitantRole.SHERIFF, "Wyatt");
      SbrStructureBuilder.spawnBuildingNpc(level, chunkBox, this.origin, this.rotation, 51, 3, 19, sheriffWork, deputyWork, gather, saloonCenter, HabitantRole.DEPUTY, "deputy", "Cole");
      SbrStructureBuilder.spawnBuildingAttendant(level, chunkBox, this.origin, this.rotation, 56, 3, 3, saloonCenter, gather, saloonCenter, BuildingType.SALOON, Direction.WEST, HabitantRole.BARTENDER, "Sam");
      SbrStructureBuilder.spawnBuildingAttendant(level, chunkBox, this.origin, this.rotation, 54, 2, 38, stableWork, gather, saloonCenter, BuildingType.STABLE, Direction.WEST, HabitantRole.STABLEHAND, "Diego");

      // Village Habitants (visit the Saloon to drink & dance!)
      SbrStructureBuilder.spawnHabitant(level, chunkBox, this.origin, this.rotation, 11, 2, 73, northHome1, startPlaza, gather, saloonCenter, HabitantRole.TRAVELER);
      SbrStructureBuilder.spawnHabitant(level, chunkBox, this.origin, this.rotation, 27, 2, 73, northHome2, startPlaza, gather, saloonCenter, HabitantRole.MUSICIAN);
      SbrStructureBuilder.spawnHabitant(level, chunkBox, this.origin, this.rotation, 11, 2, 68, westHome, startPlaza, gather, saloonCenter, HabitantRole.GUARD);

      SbrStructureBuilder.spawnHabitant(level, chunkBox, this.origin, this.rotation, -9, 2, 26, westHome, smithWork, gather, saloonCenter, HabitantRole.HERBALIST);
      SbrStructureBuilder.spawnHabitant(level, chunkBox, this.origin, this.rotation, 53, 3, 0, saloonCenter, saloonCenter, gather, saloonCenter, HabitantRole.MUSICIAN);
      SbrStructureBuilder.spawnHabitant(level, chunkBox, this.origin, this.rotation, 49, 2, 34, sheriffWork, stableWork, gather, saloonCenter, HabitantRole.RANCHER);
      SbrStructureBuilder.spawnHabitant(level, chunkBox, this.origin, this.rotation, 43, 2, 34, sheriffWork, stableWork, gather, saloonCenter, HabitantRole.RANCHER);

      SbrStructureBuilder.spawnHabitant(level, chunkBox, this.origin, this.rotation, 6, 3, -19, northHome1, northHome1, gather, saloonCenter, HabitantRole.TRAVELER);
      SbrStructureBuilder.spawnHabitant(level, chunkBox, this.origin, this.rotation, 30, 3, -19, northHome2, northHome2, gather, saloonCenter, HabitantRole.HERBALIST);
      SbrStructureBuilder.spawnHabitant(level, chunkBox, this.origin, this.rotation, 16, 2, -5, northHome1, gather, gather, saloonCenter, HabitantRole.MUSICIAN);
      SbrStructureBuilder.spawnHabitant(level, chunkBox, this.origin, this.rotation, 20, 2, -9, northHome2, gather, gather, saloonCenter, HabitantRole.MERCHANT);

      // Extra Horses inside open Eastern Stables Corral & Stalls
      SbrStructureBuilder.spawnHorse(level, chunkBox, this.origin, this.rotation, 56, 2, 34);
      SbrStructureBuilder.spawnHorse(level, chunkBox, this.origin, this.rotation, 56, 2, 30);
   }
}
