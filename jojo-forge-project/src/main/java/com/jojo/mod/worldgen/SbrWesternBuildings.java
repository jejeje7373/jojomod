package com.jojo.mod.worldgen;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.WallBannerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/**
 * Procedural Wild West building generators with false fronts, covered boardwalks,
 * second-floor balconies, pitched gable roofs, chimneys, and detailed interiors.
 */
public final class SbrWesternBuildings {
   private SbrWesternBuildings() {
   }

   public record WesternPalette(
      BlockState wallPrimary,
      BlockState wallSecondary,
      BlockState wallAccent,
      BlockState masonryBase,
      Block frameLog,
      Block beamLog,
      BlockState floorPlanks,
      BlockState boardwalkPlanks,
      Block roofStair,
      Block roofTrimStair,
      Block roofSlab,
      Block roofTrimSlab,
      Block fence,
      Block trapdoor,
      Block door,
      BlockState[] supportPalette,
      Block wallSign,
      Block hangingSign
   ) {
      public static final WesternPalette BADLANDS_SALOON = new WesternPalette(
         Blocks.SPRUCE_PLANKS.defaultBlockState(),
         Blocks.DARK_OAK_PLANKS.defaultBlockState(),
         Blocks.RED_TERRACOTTA.defaultBlockState(),
         Blocks.MUD_BRICKS.defaultBlockState(),
         Blocks.STRIPPED_DARK_OAK_LOG,
         Blocks.DARK_OAK_LOG,
         Blocks.SPRUCE_PLANKS.defaultBlockState(),
         Blocks.DARK_OAK_PLANKS.defaultBlockState(),
         Blocks.DARK_OAK_STAIRS,
         Blocks.SPRUCE_STAIRS,
         Blocks.DARK_OAK_SLAB,
         Blocks.SPRUCE_SLAB,
         Blocks.DARK_OAK_FENCE,
         Blocks.DARK_OAK_TRAPDOOR,
         Blocks.DARK_OAK_DOOR,
         new BlockState[]{
            Blocks.RED_SANDSTONE.defaultBlockState(),
            Blocks.MUD_BRICKS.defaultBlockState(),
            Blocks.TERRACOTTA.defaultBlockState()
         },
         Blocks.DARK_OAK_WALL_SIGN,
         Blocks.DARK_OAK_HANGING_SIGN
      );

      public static final WesternPalette BADLANDS_HOTEL = new WesternPalette(
         Blocks.BROWN_TERRACOTTA.defaultBlockState(),
         Blocks.SPRUCE_PLANKS.defaultBlockState(),
         Blocks.ORANGE_TERRACOTTA.defaultBlockState(),
         Blocks.RED_SANDSTONE.defaultBlockState(),
         Blocks.STRIPPED_DARK_OAK_LOG,
         Blocks.SPRUCE_LOG,
         Blocks.OAK_PLANKS.defaultBlockState(),
         Blocks.SPRUCE_PLANKS.defaultBlockState(),
         Blocks.SPRUCE_STAIRS,
         Blocks.DARK_OAK_STAIRS,
         Blocks.SPRUCE_SLAB,
         Blocks.DARK_OAK_SLAB,
         Blocks.DARK_OAK_FENCE,
         Blocks.SPRUCE_TRAPDOOR,
         Blocks.DARK_OAK_DOOR,
         new BlockState[]{
            Blocks.RED_SANDSTONE.defaultBlockState(),
            Blocks.TERRACOTTA.defaultBlockState(),
            Blocks.MUD_BRICKS.defaultBlockState()
         },
         Blocks.SPRUCE_WALL_SIGN,
         Blocks.SPRUCE_HANGING_SIGN
      );

      public static final WesternPalette BADLANDS_STORE = new WesternPalette(
         Blocks.OAK_PLANKS.defaultBlockState(),
         Blocks.TERRACOTTA.defaultBlockState(),
         Blocks.PACKED_MUD.defaultBlockState(),
         Blocks.MUD_BRICKS.defaultBlockState(),
         Blocks.STRIPPED_SPRUCE_LOG,
         Blocks.DARK_OAK_LOG,
         Blocks.SPRUCE_PLANKS.defaultBlockState(),
         Blocks.OAK_PLANKS.defaultBlockState(),
         Blocks.SPRUCE_STAIRS,
         Blocks.DARK_OAK_STAIRS,
         Blocks.SPRUCE_SLAB,
         Blocks.DARK_OAK_SLAB,
         Blocks.SPRUCE_FENCE,
         Blocks.SPRUCE_TRAPDOOR,
         Blocks.SPRUCE_DOOR,
         new BlockState[]{
            Blocks.RED_SANDSTONE.defaultBlockState(),
            Blocks.MUD_BRICKS.defaultBlockState(),
            Blocks.PACKED_MUD.defaultBlockState()
         },
         Blocks.OAK_WALL_SIGN,
         Blocks.OAK_HANGING_SIGN
      );

      public static final WesternPalette BADLANDS_SHERIFF = new WesternPalette(
         Blocks.MUD_BRICKS.defaultBlockState(),
         Blocks.BROWN_TERRACOTTA.defaultBlockState(),
         Blocks.SMOOTH_RED_SANDSTONE.defaultBlockState(),
         Blocks.RED_SANDSTONE.defaultBlockState(),
         Blocks.DARK_OAK_LOG,
         Blocks.STRIPPED_DARK_OAK_LOG,
         Blocks.DARK_OAK_PLANKS.defaultBlockState(),
         Blocks.SPRUCE_PLANKS.defaultBlockState(),
         Blocks.DARK_OAK_STAIRS,
         Blocks.RED_SANDSTONE_STAIRS,
         Blocks.DARK_OAK_SLAB,
         Blocks.RED_SANDSTONE_SLAB,
         Blocks.DARK_OAK_FENCE,
         Blocks.DARK_OAK_TRAPDOOR,
         Blocks.DARK_OAK_DOOR,
         new BlockState[]{
            Blocks.RED_SANDSTONE.defaultBlockState(),
            Blocks.MUD_BRICKS.defaultBlockState(),
            Blocks.TERRACOTTA.defaultBlockState()
         },
         Blocks.OAK_WALL_SIGN,
         Blocks.DARK_OAK_HANGING_SIGN
      );

      public static final WesternPalette BADLANDS_HOUSE_A = new WesternPalette(
         Blocks.TERRACOTTA.defaultBlockState(),
         Blocks.SPRUCE_PLANKS.defaultBlockState(),
         Blocks.ORANGE_TERRACOTTA.defaultBlockState(),
         Blocks.MUD_BRICKS.defaultBlockState(),
         Blocks.STRIPPED_DARK_OAK_LOG,
         Blocks.SPRUCE_LOG,
         Blocks.SPRUCE_PLANKS.defaultBlockState(),
         Blocks.OAK_PLANKS.defaultBlockState(),
         Blocks.DARK_OAK_STAIRS,
         Blocks.SPRUCE_STAIRS,
         Blocks.DARK_OAK_SLAB,
         Blocks.SPRUCE_SLAB,
         Blocks.SPRUCE_FENCE,
         Blocks.SPRUCE_TRAPDOOR,
         Blocks.SPRUCE_DOOR,
         new BlockState[]{
            Blocks.RED_SANDSTONE.defaultBlockState(),
            Blocks.TERRACOTTA.defaultBlockState(),
            Blocks.MUD_BRICKS.defaultBlockState()
         },
         Blocks.SPRUCE_WALL_SIGN,
         Blocks.SPRUCE_HANGING_SIGN
      );

      public static final WesternPalette BADLANDS_HOUSE_B = new WesternPalette(
         Blocks.PACKED_MUD.defaultBlockState(),
         Blocks.OAK_PLANKS.defaultBlockState(),
         Blocks.BROWN_TERRACOTTA.defaultBlockState(),
         Blocks.RED_SANDSTONE.defaultBlockState(),
         Blocks.STRIPPED_SPRUCE_LOG,
         Blocks.DARK_OAK_LOG,
         Blocks.DARK_OAK_PLANKS.defaultBlockState(),
         Blocks.SPRUCE_PLANKS.defaultBlockState(),
         Blocks.SPRUCE_STAIRS,
         Blocks.DARK_OAK_STAIRS,
         Blocks.SPRUCE_SLAB,
         Blocks.DARK_OAK_SLAB,
         Blocks.DARK_OAK_FENCE,
         Blocks.OAK_TRAPDOOR,
         Blocks.DARK_OAK_DOOR,
         new BlockState[]{
            Blocks.RED_SANDSTONE.defaultBlockState(),
            Blocks.MUD_BRICKS.defaultBlockState(),
            Blocks.PACKED_MUD.defaultBlockState()
         },
         Blocks.OAK_WALL_SIGN,
         Blocks.OAK_HANGING_SIGN
      );

      public static final WesternPalette FRONTIER_HOTEL = new WesternPalette(
         Blocks.SPRUCE_PLANKS.defaultBlockState(),
         Blocks.OAK_PLANKS.defaultBlockState(),
         Blocks.BROWN_TERRACOTTA.defaultBlockState(),
         Blocks.MUD_BRICKS.defaultBlockState(),
         Blocks.STRIPPED_DARK_OAK_LOG,
         Blocks.DARK_OAK_LOG,
         Blocks.OAK_PLANKS.defaultBlockState(),
         Blocks.SPRUCE_PLANKS.defaultBlockState(),
         Blocks.DARK_OAK_STAIRS,
         Blocks.SPRUCE_STAIRS,
         Blocks.DARK_OAK_SLAB,
         Blocks.SPRUCE_SLAB,
         Blocks.DARK_OAK_FENCE,
         Blocks.SPRUCE_TRAPDOOR,
         Blocks.DARK_OAK_DOOR,
         new BlockState[]{
            Blocks.COBBLESTONE.defaultBlockState(),
            Blocks.MUD_BRICKS.defaultBlockState(),
            Blocks.STONE_BRICKS.defaultBlockState()
         },
         Blocks.SPRUCE_WALL_SIGN,
         Blocks.SPRUCE_HANGING_SIGN
      );

      public static final WesternPalette FRONTIER_SALOON = new WesternPalette(
         Blocks.DARK_OAK_PLANKS.defaultBlockState(),
         Blocks.SPRUCE_PLANKS.defaultBlockState(),
         Blocks.RED_TERRACOTTA.defaultBlockState(),
         Blocks.MUD_BRICKS.defaultBlockState(),
         Blocks.STRIPPED_DARK_OAK_LOG,
         Blocks.SPRUCE_LOG,
         Blocks.SPRUCE_PLANKS.defaultBlockState(),
         Blocks.DARK_OAK_PLANKS.defaultBlockState(),
         Blocks.SPRUCE_STAIRS,
         Blocks.DARK_OAK_STAIRS,
         Blocks.SPRUCE_SLAB,
         Blocks.DARK_OAK_SLAB,
         Blocks.DARK_OAK_FENCE,
         Blocks.DARK_OAK_TRAPDOOR,
         Blocks.DARK_OAK_DOOR,
         new BlockState[]{
            Blocks.COBBLESTONE.defaultBlockState(),
            Blocks.MUD_BRICKS.defaultBlockState(),
            Blocks.STONE_BRICKS.defaultBlockState()
         },
         Blocks.DARK_OAK_WALL_SIGN,
         Blocks.DARK_OAK_HANGING_SIGN
      );

      public static final WesternPalette FRONTIER_STORE = new WesternPalette(
         Blocks.OAK_PLANKS.defaultBlockState(),
         Blocks.PACKED_MUD.defaultBlockState(),
         Blocks.TERRACOTTA.defaultBlockState(),
         Blocks.COBBLESTONE.defaultBlockState(),
         Blocks.STRIPPED_SPRUCE_LOG,
         Blocks.DARK_OAK_LOG,
         Blocks.SPRUCE_PLANKS.defaultBlockState(),
         Blocks.OAK_PLANKS.defaultBlockState(),
         Blocks.SPRUCE_STAIRS,
         Blocks.DARK_OAK_STAIRS,
         Blocks.SPRUCE_SLAB,
         Blocks.DARK_OAK_SLAB,
         Blocks.OAK_FENCE,
         Blocks.SPRUCE_TRAPDOOR,
         Blocks.SPRUCE_DOOR,
         new BlockState[]{
            Blocks.COBBLESTONE.defaultBlockState(),
            Blocks.MUD_BRICKS.defaultBlockState(),
            Blocks.PACKED_MUD.defaultBlockState()
         },
         Blocks.OAK_WALL_SIGN,
         Blocks.OAK_HANGING_SIGN
      );

      public static final WesternPalette FRONTIER_SHERIFF = new WesternPalette(
         Blocks.MUD_BRICKS.defaultBlockState(),
         Blocks.STONE_BRICKS.defaultBlockState(),
         Blocks.BROWN_TERRACOTTA.defaultBlockState(),
         Blocks.COBBLESTONE.defaultBlockState(),
         Blocks.DARK_OAK_LOG,
         Blocks.STRIPPED_DARK_OAK_LOG,
         Blocks.DARK_OAK_PLANKS.defaultBlockState(),
         Blocks.SPRUCE_PLANKS.defaultBlockState(),
         Blocks.DARK_OAK_STAIRS,
         Blocks.COBBLESTONE_STAIRS,
         Blocks.DARK_OAK_SLAB,
         Blocks.COBBLESTONE_SLAB,
         Blocks.DARK_OAK_FENCE,
         Blocks.DARK_OAK_TRAPDOOR,
         Blocks.DARK_OAK_DOOR,
         new BlockState[]{
            Blocks.COBBLESTONE.defaultBlockState(),
            Blocks.STONE_BRICKS.defaultBlockState(),
            Blocks.MUD_BRICKS.defaultBlockState()
         },
         Blocks.OAK_WALL_SIGN,
         Blocks.DARK_OAK_HANGING_SIGN
      );

      public static final WesternPalette FRONTIER_HOUSE_A = new WesternPalette(
         Blocks.SPRUCE_PLANKS.defaultBlockState(),
         Blocks.TERRACOTTA.defaultBlockState(),
         Blocks.OAK_PLANKS.defaultBlockState(),
         Blocks.COBBLESTONE.defaultBlockState(),
         Blocks.STRIPPED_DARK_OAK_LOG,
         Blocks.OAK_LOG,
         Blocks.OAK_PLANKS.defaultBlockState(),
         Blocks.SPRUCE_PLANKS.defaultBlockState(),
         Blocks.DARK_OAK_STAIRS,
         Blocks.SPRUCE_STAIRS,
         Blocks.DARK_OAK_SLAB,
         Blocks.SPRUCE_SLAB,
         Blocks.OAK_FENCE,
         Blocks.SPRUCE_TRAPDOOR,
         Blocks.SPRUCE_DOOR,
         new BlockState[]{
            Blocks.COBBLESTONE.defaultBlockState(),
            Blocks.MUD_BRICKS.defaultBlockState(),
            Blocks.STONE_BRICKS.defaultBlockState()
         },
         Blocks.OAK_WALL_SIGN,
         Blocks.OAK_HANGING_SIGN
      );

      public static final WesternPalette FRONTIER_HOUSE_B = new WesternPalette(
         Blocks.PACKED_MUD.defaultBlockState(),
         Blocks.SPRUCE_PLANKS.defaultBlockState(),
         Blocks.BROWN_TERRACOTTA.defaultBlockState(),
         Blocks.MUD_BRICKS.defaultBlockState(),
         Blocks.STRIPPED_SPRUCE_LOG,
         Blocks.DARK_OAK_LOG,
         Blocks.SPRUCE_PLANKS.defaultBlockState(),
         Blocks.OAK_PLANKS.defaultBlockState(),
         Blocks.SPRUCE_STAIRS,
         Blocks.DARK_OAK_STAIRS,
         Blocks.SPRUCE_SLAB,
         Blocks.DARK_OAK_SLAB,
         Blocks.SPRUCE_FENCE,
         Blocks.OAK_TRAPDOOR,
         Blocks.DARK_OAK_DOOR,
         new BlockState[]{
            Blocks.COBBLESTONE.defaultBlockState(),
            Blocks.MUD_BRICKS.defaultBlockState(),
            Blocks.PACKED_MUD.defaultBlockState()
         },
         Blocks.SPRUCE_WALL_SIGN,
         Blocks.SPRUCE_HANGING_SIGN
      );

      public static final WesternPalette BADLANDS_BANK = new WesternPalette(
         Blocks.SMOOTH_RED_SANDSTONE.defaultBlockState(),
         Blocks.MUD_BRICKS.defaultBlockState(),
         Blocks.GOLD_BLOCK.defaultBlockState(),
         Blocks.STONE_BRICKS.defaultBlockState(),
         Blocks.DARK_OAK_LOG,
         Blocks.STRIPPED_DARK_OAK_LOG,
         Blocks.DARK_OAK_PLANKS.defaultBlockState(),
         Blocks.SPRUCE_PLANKS.defaultBlockState(),
         Blocks.DARK_OAK_STAIRS,
         Blocks.RED_SANDSTONE_STAIRS,
         Blocks.DARK_OAK_SLAB,
         Blocks.RED_SANDSTONE_SLAB,
         Blocks.DARK_OAK_FENCE,
         Blocks.DARK_OAK_TRAPDOOR,
         Blocks.DARK_OAK_DOOR,
         new BlockState[]{
            Blocks.STONE_BRICKS.defaultBlockState(),
            Blocks.RED_SANDSTONE.defaultBlockState(),
            Blocks.MUD_BRICKS.defaultBlockState()
         },
         Blocks.DARK_OAK_WALL_SIGN,
         Blocks.DARK_OAK_HANGING_SIGN
      );

      public static final WesternPalette FRONTIER_BANK = new WesternPalette(
         Blocks.STONE_BRICKS.defaultBlockState(),
         Blocks.DEEPSLATE_BRICKS.defaultBlockState(),
         Blocks.GOLD_BLOCK.defaultBlockState(),
         Blocks.COBBLESTONE.defaultBlockState(),
         Blocks.DARK_OAK_LOG,
         Blocks.STRIPPED_DARK_OAK_LOG,
         Blocks.SPRUCE_PLANKS.defaultBlockState(),
         Blocks.DARK_OAK_PLANKS.defaultBlockState(),
         Blocks.DARK_OAK_STAIRS,
         Blocks.STONE_BRICK_STAIRS,
         Blocks.DARK_OAK_SLAB,
         Blocks.STONE_BRICK_SLAB,
         Blocks.DARK_OAK_FENCE,
         Blocks.DARK_OAK_TRAPDOOR,
         Blocks.DARK_OAK_DOOR,
         new BlockState[]{
            Blocks.COBBLESTONE.defaultBlockState(),
            Blocks.STONE_BRICKS.defaultBlockState(),
            Blocks.MUD_BRICKS.defaultBlockState()
         },
         Blocks.OAK_WALL_SIGN,
         Blocks.DARK_OAK_HANGING_SIGN
      );
   }

   /**
    * Transforms local building coordinates (u: left->right, v: height above groundY,
    * w: front->back where w=0 faces NORTH in local space) into piece-local coordinates.
    */
   public static final class BuildingFrame {
      private final WorldGenLevel level;
      private final BoundingBox chunkBox;
      private final BlockPos origin;
      private final Rotation pieceRot;
      private final int x0;
      private final int groundY;
      private final int z0;
      private final int width;
      private final int depth;
      private final Rotation bRot;

      public BuildingFrame(
         WorldGenLevel level,
         BoundingBox chunkBox,
         BlockPos origin,
         Rotation pieceRot,
         int x0,
         int groundY,
         int z0,
         int width,
         int depth,
         Direction frontFacing
      ) {
         this.level = level;
         this.chunkBox = chunkBox;
         this.origin = origin;
         this.pieceRot = pieceRot;
         this.x0 = x0;
         this.groundY = groundY;
         this.z0 = z0;
         this.width = width;
         this.depth = depth;
         this.bRot = switch (frontFacing) {
            case SOUTH -> Rotation.CLOCKWISE_180;
            case EAST -> Rotation.CLOCKWISE_90;
            case WEST -> Rotation.COUNTERCLOCKWISE_90;
            default -> Rotation.NONE;
         };
      }

      private int mapX(int u, int w) {
         return switch (this.bRot) {
            case CLOCKWISE_180 -> this.x0 + (this.width - 1 - u);
            case CLOCKWISE_90 -> this.x0 + (this.depth - 1 - w);
            case COUNTERCLOCKWISE_90 -> this.x0 + w;
            default -> this.x0 + u;
         };
      }

      private int mapZ(int u, int w) {
         return switch (this.bRot) {
            case CLOCKWISE_180 -> this.z0 + (this.depth - 1 - w);
            case CLOCKWISE_90 -> this.z0 + u;
            case COUNTERCLOCKWISE_90 -> this.z0 + (this.width - 1 - u);
            default -> this.z0 + w;
         };
      }

      public void set(int u, int v, int w, BlockState localState) {
         SbrStructureBuilder.setBlock(
            this.level, this.chunkBox, this.origin, this.pieceRot,
            this.mapX(u, w), this.groundY + v, this.mapZ(u, w), localState.rotate(this.bRot)
         );
      }

      public void setConnected(int u, int v, int w, BlockState localState) {
         SbrStructureBuilder.setConnectedBlock(
            this.level, this.chunkBox, this.origin, this.pieceRot,
            this.mapX(u, w), this.groundY + v, this.mapZ(u, w), localState.rotate(this.bRot)
         );
      }

      public void fill(int u0, int v0, int w0, int u1, int v1, int w1, BlockState localState) {
         int minU = Math.min(u0, u1);
         int maxU = Math.max(u0, u1);
         int minV = Math.min(v0, v1);
         int maxV = Math.max(v0, v1);
         int minW = Math.min(w0, w1);
         int maxW = Math.max(w0, w1);
         BlockState rotated = localState.rotate(this.bRot);
         for (int u = minU; u <= maxU; u++) {
            for (int v = minV; v <= maxV; v++) {
               for (int w = minW; w <= maxW; w++) {
                  SbrStructureBuilder.setBlock(
                     this.level, this.chunkBox, this.origin, this.pieceRot,
                     this.mapX(u, w), this.groundY + v, this.mapZ(u, w), rotated
                  );
               }
            }
         }
      }

      public void clear(int u0, int v0, int w0, int u1, int v1, int w1) {
         this.fill(u0, v0, w0, u1, v1, w1, Blocks.AIR.defaultBlockState());
      }

      public void door(int u, int v, int w, Direction localFacing, Block doorBlock) {
         SbrStructureBuilder.placeDoor(
            this.level, this.chunkBox, this.origin, this.pieceRot,
            this.mapX(u, w), this.groundY + v, this.mapZ(u, w), this.bRot.rotate(localFacing), doorBlock
         );
      }

      public void bed(int u, int v, int w, Direction localFacing, Block bedBlock) {
         SbrStructureBuilder.placeBed(
            this.level, this.chunkBox, this.origin, this.pieceRot,
            this.mapX(u, w), this.groundY + v, this.mapZ(u, w), this.bRot.rotate(localFacing), bedBlock
         );
      }

      public void wallSign(int u, int v, int w, Block wallSignBlock, Direction localFacing, String... lines) {
         SbrStructureBuilder.placeWallSignWithText(
            this.level, this.chunkBox, this.origin, this.pieceRot,
            this.mapX(u, w), this.groundY + v, this.mapZ(u, w), wallSignBlock, this.bRot.rotate(localFacing), lines
         );
      }

      public void deepFoundation(
         int u0, int w0, int u1, int w1, int floorV, BlockState[] floorPal, BlockState[] supportPal, BlockState pillar, int maxDepth
      ) {
         int lx0 = this.mapX(u0, w0);
         int lz0 = this.mapZ(u0, w0);
         int lx1 = this.mapX(u1, w1);
         int lz1 = this.mapZ(u1, w1);
         SbrStructureBuilder.buildDeepFoundation(
            this.level, this.chunkBox, this.origin, this.pieceRot,
            lx0, lz0, lx1, lz1, this.groundY + floorV, floorPal, supportPal, pillar, maxDepth
         );
      }

      public BlockState pickWall(int u, int v, int w, WesternPalette p) {
         if (v <= 2) {
            return SbrStructureBuilder.pick(u, v, w, p.masonryBase(), p.masonryBase(), p.wallSecondary(), p.wallAccent());
         }
         return SbrStructureBuilder.pick(u, v, w, p.wallPrimary(), p.wallPrimary(), p.wallSecondary(), p.wallAccent());
      }
   }

   // =========================================================================
   // 1. WESTERN GRAND HOTEL (W=13, D=13) — 2 real floors (4 clear blocks each), 4 upstairs private rooms
   // =========================================================================
   public static void buildWesternHotel(
      WorldGenLevel level,
      BoundingBox chunkBox,
      BlockPos origin,
      Rotation pieceRot,
      int x0,
      int groundY,
      int z0,
      Direction frontFacing,
      WesternPalette p,
      String titleLine1,
      String titleLine2
   ) {
      final int W = 13;
      final int D = 13;
      BuildingFrame f = new BuildingFrame(level, chunkBox, origin, pieceRot, x0, groundY, z0, W, D, frontFacing);

      f.clear(0, 1, 0, W - 1, 16, D - 1);
      f.deepFoundation(
         0, 0, W - 1, D - 1, 0,
         new BlockState[]{p.masonryBase(), p.supportPalette()[0], p.supportPalette()[1]},
         p.supportPalette(),
         p.masonryBase(),
         18
      );
      f.deepFoundation(
         0, 1, W - 1, 2, 1,
         new BlockState[]{p.boardwalkPlanks(), p.floorPlanks(), p.boardwalkPlanks()},
         p.supportPalette(),
         SbrStructureBuilder.log(p.beamLog(), Direction.Axis.Y),
         18
      );
      f.deepFoundation(
         0, 3, W - 1, D - 1, 1,
         new BlockState[]{p.floorPlanks(), p.floorPlanks(), p.boardwalkPlanks()},
         p.supportPalette(),
         p.masonryBase(),
         18
      );

      // Front boardwalk entry stairs (3 wide, facing street)
      for (int u = 0; u < W; u++) {
         if (u >= 5 && u <= 7) {
            f.set(u, 1, 0, SbrStructureBuilder.stair(p.roofTrimStair(), Direction.SOUTH, Half.BOTTOM));
         } else {
            f.set(u, 1, 0, SbrStructureBuilder.slab(p.roofTrimSlab(), SlabType.TOP));
         }
      }

      // Porch columns & 2nd floor balcony deck at v=6
      for (int pu : new int[]{0, 4, 8, 12}) {
         f.set(pu, 2, 1, SbrStructureBuilder.log(p.frameLog(), Direction.Axis.Y));
         f.setConnected(pu, 3, 1, p.fence().defaultBlockState());
         f.setConnected(pu, 4, 1, p.fence().defaultBlockState());
         f.setConnected(pu, 5, 1, p.fence().defaultBlockState());
      }
      f.fill(0, 6, 1, W - 1, 6, 1, SbrStructureBuilder.log(p.frameLog(), Direction.Axis.X));
      f.fill(0, 6, 2, W - 1, 6, 2, p.boardwalkPlanks());

      // Balcony railings & roof canopy at v=11
      for (int u = 0; u < W; u++) {
         if (u != 5 && u != 6) {
            f.setConnected(u, 7, 1, p.fence().defaultBlockState());
         }
      }
      f.setConnected(0, 7, 2, p.fence().defaultBlockState());
      f.setConnected(W - 1, 7, 2, p.fence().defaultBlockState());
      for (int bv = 8; bv <= 10; bv++) {
         f.setConnected(0, bv, 1, p.fence().defaultBlockState());
         f.setConnected(W - 1, bv, 1, p.fence().defaultBlockState());
      }
      f.fill(0, 11, 1, W - 1, 11, 1, SbrStructureBuilder.stair(p.roofStair(), Direction.SOUTH, Half.BOTTOM));
      f.fill(0, 11, 2, W - 1, 11, 2, p.boardwalkPlanks());

      // Main 2-story walls: ground v=2..5 (4 clear), deck v=6, 2nd floor v=7..10 (4 clear)
      for (int v = 2; v <= 10; v++) {
         for (int u = 0; u < W; u++) {
            for (int w = 3; w < D; w++) {
               boolean border = u == 0 || u == W - 1 || w == 3 || w == D - 1;
               if (!border) {
                  continue;
               }
               boolean pillar = ((u == 0 || u == W - 1) && (w == 3 || w == D - 1))
                  || (w == 3 && (u == 4 || u == 8))
                  || ((u == 0 || u == W - 1) && w == 7);
               BlockState use;
               if (pillar) {
                  use = SbrStructureBuilder.log(p.frameLog(), Direction.Axis.Y);
               } else if (v == 6 && w != 3) {
                  use = SbrStructureBuilder.log(p.beamLog(), (u == 0 || u == W - 1) ? Direction.Axis.Z : Direction.Axis.X);
               } else {
                  use = f.pickWall(u, v, w, p);
               }
               f.set(u, v, w, use);
            }
         }
      }

      // 2nd floor interior floor at v=6 (leaving open central stairwell at u=5..7, w=7..11)
      f.fill(1, 6, 4, W - 2, 6, D - 2, p.floorPlanks());
      f.clear(5, 6, 7, 7, 6, 11);

      // Front doors & windows
      f.door(5, 2, 3, Direction.NORTH, p.door());
      f.door(6, 2, 3, Direction.NORTH, p.door());
      f.set(5, 4, 3, SbrStructureBuilder.stair(p.roofTrimStair(), Direction.NORTH, Half.TOP));
      f.set(6, 4, 3, SbrStructureBuilder.stair(p.roofTrimStair(), Direction.NORTH, Half.TOP));
      f.door(5, 7, 3, Direction.NORTH, p.door());
      f.door(6, 7, 3, Direction.NORTH, p.door());

      for (int wu : new int[]{2, 10}) {
         f.set(wu, 2, 3, SbrStructureBuilder.stair(p.roofTrimStair(), Direction.NORTH, Half.TOP));
         f.setConnected(wu, 3, 3, Blocks.GLASS_PANE.defaultBlockState());
         f.setConnected(wu, 4, 3, Blocks.GLASS_PANE.defaultBlockState());
         f.set(wu - 1, 3, 2, SbrStructureBuilder.trapdoor(p.trapdoor(), Direction.WEST, Half.BOTTOM, true));
         f.set(wu + 1, 3, 2, SbrStructureBuilder.trapdoor(p.trapdoor(), Direction.EAST, Half.BOTTOM, true));
         f.set(wu, 2, 2, Blocks.POTTED_CACTUS.defaultBlockState());
         f.setConnected(wu, 8, 3, Blocks.GLASS_PANE.defaultBlockState());
         f.setConnected(wu, 9, 3, Blocks.GLASS_PANE.defaultBlockState());
      }
      for (int sw : new int[]{5, 9}) {
         f.setConnected(0, 3, sw, Blocks.GLASS_PANE.defaultBlockState());
         f.setConnected(0, 8, sw, Blocks.GLASS_PANE.defaultBlockState());
         f.setConnected(W - 1, 3, sw, Blocks.GLASS_PANE.defaultBlockState());
         f.setConnected(W - 1, 8, sw, Blocks.GLASS_PANE.defaultBlockState());
      }
      f.setConnected(2, 8, D - 1, Blocks.GLASS_PANE.defaultBlockState());
      f.setConnected(10, 8, D - 1, Blocks.GLASS_PANE.defaultBlockState());

      // Stepped Western False Front (w = 3, v = 11..13)
      f.fill(0, 11, 3, W - 1, 11, 3, SbrStructureBuilder.log(p.beamLog(), Direction.Axis.X));
      f.fill(1, 12, 3, W - 2, 12, 3, p.wallSecondary());
      f.fill(3, 13, 3, W - 4, 13, 3, p.wallAccent());
      f.set(0, 12, 3, SbrStructureBuilder.stair(p.roofTrimStair(), Direction.EAST, Half.BOTTOM));
      f.set(W - 1, 12, 3, SbrStructureBuilder.stair(p.roofTrimStair(), Direction.WEST, Half.BOTTOM));
      f.set(2, 13, 3, SbrStructureBuilder.stair(p.roofTrimStair(), Direction.EAST, Half.BOTTOM));
      f.set(W - 3, 13, 3, SbrStructureBuilder.stair(p.roofTrimStair(), Direction.WEST, Half.BOTTOM));
      f.fill(3, 14, 3, W - 4, 14, 3, SbrStructureBuilder.slab(p.roofTrimSlab(), SlabType.BOTTOM));

      // Sign & lanterns
      f.wallSign(6, 12, 2, p.wallSign(), Direction.NORTH, titleLine1, titleLine2);
      f.set(3, 12, 2, SbrStructureBuilder.standingLantern());
      f.set(9, 12, 2, SbrStructureBuilder.standingLantern());
      f.set(4, 5, 1, SbrStructureBuilder.hangingLantern());
      f.set(8, 5, 1, SbrStructureBuilder.hangingLantern());
      f.set(5, 10, 2, SbrStructureBuilder.hangingLantern());
      f.set(7, 10, 2, SbrStructureBuilder.hangingLantern());

      // Pitched Gable Roof behind false front (w = 4..12, ridge along u = 6)
      for (int w = 4; w < D; w++) {
         for (int u = 0; u < W; u++) {
            int dist = Math.abs(u - 6);
            int roofV = 13 - dist / 2;
            if (u < 6) {
               f.set(u, roofV, w, SbrStructureBuilder.stair(p.roofStair(), Direction.EAST, Half.BOTTOM));
            } else if (u > 6) {
               f.set(u, roofV, w, SbrStructureBuilder.stair(p.roofStair(), Direction.WEST, Half.BOTTOM));
            } else {
               f.set(u, 13, w, p.wallSecondary());
               f.set(u, 14, w, SbrStructureBuilder.slab(p.roofTrimSlab(), SlabType.BOTTOM));
            }
            if (w == D - 1) {
               for (int gv = 11; gv < roofV; gv++) {
                  f.set(u, gv, w, f.pickWall(u, gv, w, p));
               }
            }
         }
      }

      // Chimney (max v=15 inside bounds)
      f.fill(11, 2, 11, 11, 14, 11, Blocks.MUD_BRICKS.defaultBlockState());
      f.set(11, 15, 11, Blocks.COBBLESTONE_WALL.defaultBlockState());

      // Ground Floor Interior: Reception counter (u=1..4, w=6), lobby carpet, ground accessible bed, center stairs
      f.fill(5, 2, 4, 6, 2, 7, Blocks.RED_CARPET.defaultBlockState());
      for (int cu = 1; cu <= 4; cu++) {
         f.set(cu, 2, 6, SbrStructureBuilder.stair(p.roofTrimStair(), Direction.SOUTH, Half.TOP));
      }
      f.set(4, 2, 7, p.wallSecondary());
      f.set(2, 3, 6, Blocks.BELL.defaultBlockState());
      f.set(4, 3, 7, SbrStructureBuilder.standingLantern());
      f.set(1, 2, 8, Blocks.BARREL.defaultBlockState());
      f.set(1, 2, 9, Blocks.CRAFTING_TABLE.defaultBlockState());

      // Waiting bench & 1 quick-rest bed on ground floor right wing
      f.set(9, 2, 5, SbrStructureBuilder.stair(p.roofStair(), Direction.SOUTH, Half.BOTTOM));
      f.set(10, 2, 5, SbrStructureBuilder.stair(p.roofStair(), Direction.SOUTH, Half.BOTTOM));
      f.bed(10, 2, 9, Direction.EAST, Blocks.RED_BED);
      f.set(11, 2, 8, Blocks.BARREL.defaultBlockState());
      f.set(11, 3, 8, SbrStructureBuilder.standingLantern());
      f.set(6, 5, 6, SbrStructureBuilder.hangingLantern());

      // Walkable straight central staircase to 2nd floor (u=6, w=7..11 ascending south -> north? Wait: climbs south w=8..11 -> north w=6!)
      // Climbing south -> north (w=11 at v=2 up to w=7 at v=6 -> lands cleanly at u=6, w=6, v=7 in 2nd-floor central hallway!)
      f.set(6, 2, 11, SbrStructureBuilder.stair(p.roofStair(), Direction.NORTH, Half.BOTTOM));
      f.set(6, 3, 10, SbrStructureBuilder.stair(p.roofStair(), Direction.NORTH, Half.BOTTOM));
      f.set(6, 4, 9, SbrStructureBuilder.stair(p.roofStair(), Direction.NORTH, Half.BOTTOM));
      f.set(6, 5, 8, SbrStructureBuilder.stair(p.roofStair(), Direction.NORTH, Half.BOTTOM));
      f.set(6, 6, 7, SbrStructureBuilder.stair(p.roofStair(), Direction.NORTH, Half.BOTTOM));
      for (int w = 8; w <= 11; w++) {
         f.setConnected(5, 7, w, p.fence().defaultBlockState());
         f.setConnected(7, 7, w, p.fence().defaultBlockState());
      }

      // 2nd Floor: Central Hallway (u=5..7) & 4 Separated Private Guest Rooms with Accessible Beds
      f.fill(5, 7, 4, 7, 7, 6, Blocks.ORANGE_CARPET.defaultBlockState());
      for (int v = 7; v <= 10; v++) {
         for (int w = 4; w <= D - 2; w++) {
            boolean doorway = (v <= 8) && (w == 5 || w == 9);
            if (!doorway) {
               f.set(4, v, w, p.wallSecondary());
               f.set(8, v, w, p.wallSecondary());
            }
         }
         for (int u = 1; u <= 3; u++) {
            f.set(u, v, 7, p.wallSecondary());
         }
         for (int u = 9; u <= 11; u++) {
            f.set(u, v, 7, p.wallSecondary());
         }
      }
      // 4 upstairs rooms (1 bed + lantern + barrel each)
      f.bed(2, 7, 4, Direction.WEST, Blocks.RED_BED);
      f.set(1, 7, 6, Blocks.BARREL.defaultBlockState());
      f.set(2, 10, 5, SbrStructureBuilder.hangingLantern());

      f.bed(2, 7, 11, Direction.WEST, Blocks.ORANGE_BED);
      f.set(1, 7, 9, Blocks.BOOKSHELF.defaultBlockState());
      f.set(2, 10, 9, SbrStructureBuilder.hangingLantern());

      f.bed(10, 7, 4, Direction.EAST, Blocks.YELLOW_BED);
      f.set(11, 7, 6, Blocks.BARREL.defaultBlockState());
      f.set(10, 10, 5, SbrStructureBuilder.hangingLantern());

      f.bed(10, 7, 11, Direction.EAST, Blocks.WHITE_BED);
      f.set(11, 7, 9, Blocks.CHEST.defaultBlockState());
      f.set(10, 10, 9, SbrStructureBuilder.hangingLantern());

      f.set(6, 10, 5, SbrStructureBuilder.hangingLantern());
   }

   // =========================================================================
   // 1B. SALOON DE INSCRIPCIONES STEEL BALL RUN (W=13, D=12) — 2 floors, distinctive SBR banners
   // =========================================================================
   public static void buildSbrRegistrationSaloon(
      WorldGenLevel level,
      BoundingBox chunkBox,
      BlockPos origin,
      Rotation pieceRot,
      int x0,
      int groundY,
      int z0,
      Direction frontFacing,
      WesternPalette p
   ) {
      final int W = 13;
      final int D = 12;
      BuildingFrame f = new BuildingFrame(level, chunkBox, origin, pieceRot, x0, groundY, z0, W, D, frontFacing);

      f.clear(0, 1, 0, W - 1, 16, D - 1);
      f.deepFoundation(
         0, 0, W - 1, D - 1, 0,
         new BlockState[]{p.masonryBase(), p.supportPalette()[0], p.supportPalette()[1]},
         p.supportPalette(),
         p.masonryBase(),
         18
      );
      f.deepFoundation(
         0, 1, W - 1, 2, 1,
         new BlockState[]{p.boardwalkPlanks(), p.floorPlanks()},
         p.supportPalette(),
         SbrStructureBuilder.log(p.beamLog(), Direction.Axis.Y),
         18
      );
      f.deepFoundation(
         0, 3, W - 1, D - 1, 1,
         new BlockState[]{p.floorPlanks(), p.boardwalkPlanks()},
         p.supportPalette(),
         p.masonryBase(),
         18
      );

      // Front boardwalk stairs
      for (int u = 0; u < W; u++) {
         if (u >= 5 && u <= 7) {
            f.set(u, 1, 0, SbrStructureBuilder.stair(p.roofTrimStair(), Direction.SOUTH, Half.BOTTOM));
         } else {
            f.set(u, 1, 0, SbrStructureBuilder.slab(p.roofTrimSlab(), SlabType.TOP));
         }
      }
      for (int pu : new int[]{0, 4, 8, 12}) {
         f.set(pu, 2, 1, SbrStructureBuilder.log(p.frameLog(), Direction.Axis.Y));
         f.setConnected(pu, 3, 1, p.fence().defaultBlockState());
         f.setConnected(pu, 4, 1, p.fence().defaultBlockState());
         f.setConnected(pu, 5, 1, p.fence().defaultBlockState());
      }
      f.fill(0, 6, 1, W - 1, 6, 1, SbrStructureBuilder.log(p.beamLog(), Direction.Axis.X));
      f.fill(0, 6, 2, W - 1, 6, 2, p.boardwalkPlanks());

      // 2nd floor balcony & race banners
      for (int u = 0; u < W; u++) {
         if (u != 5 && u != 6) {
            f.setConnected(u, 7, 1, p.fence().defaultBlockState());
         }
      }
      f.setConnected(0, 7, 2, p.fence().defaultBlockState());
      f.setConnected(W - 1, 7, 2, p.fence().defaultBlockState());
      for (int bv = 8; bv <= 10; bv++) {
         f.setConnected(0, bv, 1, p.fence().defaultBlockState());
         f.setConnected(W - 1, bv, 1, p.fence().defaultBlockState());
      }
      f.fill(0, 11, 1, W - 1, 11, 1, SbrStructureBuilder.stair(p.roofStair(), Direction.SOUTH, Half.BOTTOM));
      f.fill(0, 11, 2, W - 1, 11, 2, p.boardwalkPlanks());

      // Walls: 4 clear blocks per floor (v=2..5, v=7..10)
      for (int v = 2; v <= 10; v++) {
         for (int u = 0; u < W; u++) {
            for (int w = 3; w < D; w++) {
               boolean border = u == 0 || u == W - 1 || w == 3 || w == D - 1;
               if (!border) {
                  continue;
               }
               boolean pillar = ((u == 0 || u == W - 1) && (w == 3 || w == D - 1))
                  || (w == 3 && (u == 4 || u == 8));
               BlockState use = pillar
                  ? SbrStructureBuilder.log(p.frameLog(), Direction.Axis.Y)
                  : f.pickWall(u, v, w, p);
               f.set(u, v, w, use);
            }
         }
      }

      // 2nd floor deck (open stairwell at u=7..11, w=9..10)
      f.fill(1, 6, 4, W - 2, 6, D - 2, p.floorPlanks());
      f.clear(7, 6, 9, 11, 6, 10);

      // Front double doors & golden-red stained windows
      f.door(5, 2, 3, Direction.NORTH, p.door());
      f.door(6, 2, 3, Direction.NORTH, p.door());
      f.door(5, 7, 3, Direction.NORTH, p.door());
      f.door(6, 7, 3, Direction.NORTH, p.door());
      for (int wu : new int[]{2, 10}) {
         f.set(wu, 2, 3, SbrStructureBuilder.stair(p.roofTrimStair(), Direction.NORTH, Half.TOP));
         f.setConnected(wu, 3, 3, Blocks.YELLOW_STAINED_GLASS_PANE.defaultBlockState());
         f.setConnected(wu, 4, 3, Blocks.RED_STAINED_GLASS_PANE.defaultBlockState());
         f.setConnected(wu, 8, 3, Blocks.YELLOW_STAINED_GLASS_PANE.defaultBlockState());
      }
      f.setConnected(0, 3, 6, Blocks.GLASS_PANE.defaultBlockState());
      f.setConnected(0, 8, 6, Blocks.GLASS_PANE.defaultBlockState());
      f.setConnected(W - 1, 3, 6, Blocks.GLASS_PANE.defaultBlockState());
      f.setConnected(W - 1, 8, 6, Blocks.GLASS_PANE.defaultBlockState());

      // Distinctive SBR Race False Front (gold + red/yellow race crest + banners)
      f.fill(0, 11, 3, W - 1, 11, 3, SbrStructureBuilder.log(p.beamLog(), Direction.Axis.X));
      f.fill(1, 12, 3, W - 2, 12, 3, Blocks.RED_WOOL.defaultBlockState());
      f.fill(3, 13, 3, W - 4, 13, 3, Blocks.YELLOW_WOOL.defaultBlockState());
      f.set(6, 13, 3, Blocks.GOLD_BLOCK.defaultBlockState());
      f.fill(4, 14, 3, W - 5, 14, 3, SbrStructureBuilder.slab(p.roofTrimSlab(), SlabType.BOTTOM));
      f.set(0, 12, 3, SbrStructureBuilder.stair(p.roofStair(), Direction.EAST, Half.BOTTOM));
      f.set(W - 1, 12, 3, SbrStructureBuilder.stair(p.roofStair(), Direction.WEST, Half.BOTTOM));
      f.wallSign(5, 12, 2, p.wallSign(), Direction.NORTH, "SALOON SBR", "INSCRIPCION");
      f.wallSign(7, 12, 2, p.wallSign(), Direction.NORTH, "STEEL BALL RUN", "32 ESMERALDAS");
      f.set(1, 9, 2, Blocks.RED_WALL_BANNER.defaultBlockState().setValue(WallBannerBlock.FACING, Direction.NORTH));
      f.set(11, 9, 2, Blocks.RED_WALL_BANNER.defaultBlockState().setValue(WallBannerBlock.FACING, Direction.NORTH));
      f.set(3, 4, 2, Blocks.YELLOW_WALL_BANNER.defaultBlockState().setValue(WallBannerBlock.FACING, Direction.NORTH));
      f.set(9, 4, 2, Blocks.YELLOW_WALL_BANNER.defaultBlockState().setValue(WallBannerBlock.FACING, Direction.NORTH));
      f.set(3, 12, 2, SbrStructureBuilder.standingLantern());
      f.set(9, 12, 2, SbrStructureBuilder.standingLantern());
      f.set(4, 5, 1, SbrStructureBuilder.hangingLantern());
      f.set(8, 5, 1, SbrStructureBuilder.hangingLantern());

      // Gable roof (w=4..11, ridge along u=6)
      for (int w = 4; w < D; w++) {
         for (int u = 0; u < W; u++) {
            int dist = Math.abs(u - 6);
            int roofV = 13 - dist / 2;
            if (u < 6) {
               f.set(u, roofV, w, SbrStructureBuilder.stair(p.roofStair(), Direction.EAST, Half.BOTTOM));
            } else if (u > 6) {
               f.set(u, roofV, w, SbrStructureBuilder.stair(p.roofStair(), Direction.WEST, Half.BOTTOM));
            } else {
               f.set(u, 13, w, p.wallSecondary());
               f.set(u, 14, w, SbrStructureBuilder.slab(p.roofTrimSlab(), SlabType.BOTTOM));
            }
            if (w == D - 1) {
               for (int gv = 11; gv < roofV; gv++) {
                  f.set(u, gv, w, f.pickWall(u, gv, w, p));
               }
            }
         }
      }

      // Ground Floor Interior: Central Official Registration Counter (u=4..8, w=7)
      f.fill(5, 2, 4, 7, 2, 6, Blocks.RED_CARPET.defaultBlockState());
      for (int cu = 4; cu <= 8; cu++) {
         if (cu == 6) {
            f.set(cu, 2, 7, Blocks.LECTERN.defaultBlockState());
         } else {
            f.set(cu, 2, 7, SbrStructureBuilder.stair(p.roofTrimStair(), Direction.SOUTH, Half.TOP));
         }
      }
      f.set(4, 3, 7, SbrStructureBuilder.standingLantern());
      f.set(8, 3, 7, SbrStructureBuilder.standingLantern());
      f.wallSign(6, 3, 6, p.wallSign(), Direction.NORTH, "REGISTRO SBR", "32 ESMERALDAS");

      // Route map / bulletin corner (u=10..11, w=7) & waiting benches (u=1, w=5..6)
      f.set(10, 2, 7, Blocks.CARTOGRAPHY_TABLE.defaultBlockState());
      f.set(11, 2, 7, Blocks.BARREL.defaultBlockState());
      f.set(11, 3, 7, SbrStructureBuilder.standingLantern());
      f.wallSign(11, 3, 6, p.wallSign(), Direction.WEST, "RUTA ETAPA 1", "AL PARTIDOR");
      f.set(1, 2, 5, SbrStructureBuilder.stair(p.roofStair(), Direction.EAST, Half.BOTTOM));
      f.set(1, 2, 6, SbrStructureBuilder.stair(p.roofStair(), Direction.EAST, Half.BOTTOM));
      f.set(2, 2, 9, Blocks.BOOKSHELF.defaultBlockState());
      f.set(3, 2, 9, Blocks.BARREL.defaultBlockState());
      f.set(6, 5, 5, Blocks.CHAIN.defaultBlockState());
      f.set(6, 4, 5, SbrStructureBuilder.hangingLantern());

      // Walkable stairs to 2nd floor along w=10 (u=7..11)
      f.set(7, 2, 10, SbrStructureBuilder.stair(p.roofStair(), Direction.EAST, Half.BOTTOM));
      f.set(8, 3, 10, SbrStructureBuilder.stair(p.roofStair(), Direction.EAST, Half.BOTTOM));
      f.set(9, 4, 10, SbrStructureBuilder.stair(p.roofStair(), Direction.EAST, Half.BOTTOM));
      f.set(10, 5, 10, SbrStructureBuilder.stair(p.roofStair(), Direction.EAST, Half.BOTTOM));
      f.set(11, 6, 10, SbrStructureBuilder.stair(p.roofStair(), Direction.EAST, Half.BOTTOM));
      for (int u = 7; u <= 10; u++) {
         f.setConnected(u, 7, 9, p.fence().defaultBlockState());
      }

      // 2nd Floor Race Briefing Lounge
      f.fill(4, 7, 5, 8, 7, 7, Blocks.YELLOW_CARPET.defaultBlockState());
      f.set(2, 7, 5, Blocks.BOOKSHELF.defaultBlockState());
      f.set(2, 8, 5, SbrStructureBuilder.standingLantern());
      f.set(6, 7, 6, Blocks.CARTOGRAPHY_TABLE.defaultBlockState());
      f.set(11, 7, 5, Blocks.BARREL.defaultBlockState());
      f.set(11, 8, 5, SbrStructureBuilder.standingLantern());
      f.set(6, 10, 6, SbrStructureBuilder.hangingLantern());
   }

   // =========================================================================
   // 2. WESTERN SALOON DEL PUEBLO (W=13, D=12) — 2 full floors, long bar, interior balcony, piano
   // =========================================================================
   public static void buildWesternSaloon(
      WorldGenLevel level,
      BoundingBox chunkBox,
      BlockPos origin,
      Rotation pieceRot,
      int x0,
      int groundY,
      int z0,
      Direction frontFacing,
      WesternPalette p,
      String titleLine1,
      String titleLine2
   ) {
      final int W = 13;
      final int D = 12;
      BuildingFrame f = new BuildingFrame(level, chunkBox, origin, pieceRot, x0, groundY, z0, W, D, frontFacing);

      f.clear(0, 1, 0, W - 1, 16, D - 1);
      f.deepFoundation(
         0, 0, W - 1, D - 1, 0,
         new BlockState[]{p.masonryBase(), p.supportPalette()[0], p.supportPalette()[1]},
         p.supportPalette(),
         p.masonryBase(),
         18
      );
      f.deepFoundation(
         0, 1, W - 1, 2, 1,
         new BlockState[]{p.boardwalkPlanks(), p.floorPlanks()},
         p.supportPalette(),
         SbrStructureBuilder.log(p.beamLog(), Direction.Axis.Y),
         18
      );
      f.deepFoundation(
         0, 3, W - 1, D - 1, 1,
         new BlockState[]{p.floorPlanks(), p.boardwalkPlanks()},
         p.supportPalette(),
         p.masonryBase(),
         18
      );

      // Front boardwalk stairs & porch
      for (int u = 0; u < W; u++) {
         if (u >= 5 && u <= 7) {
            f.set(u, 1, 0, SbrStructureBuilder.stair(p.roofTrimStair(), Direction.SOUTH, Half.BOTTOM));
         } else {
            f.set(u, 1, 0, SbrStructureBuilder.slab(p.roofTrimSlab(), SlabType.TOP));
         }
      }
      for (int pu : new int[]{0, 4, 8, 12}) {
         f.set(pu, 2, 1, SbrStructureBuilder.log(p.frameLog(), Direction.Axis.Y));
         f.setConnected(pu, 3, 1, p.fence().defaultBlockState());
         f.setConnected(pu, 4, 1, p.fence().defaultBlockState());
         f.setConnected(pu, 5, 1, p.fence().defaultBlockState());
      }
      f.fill(0, 6, 1, W - 1, 6, 1, SbrStructureBuilder.log(p.beamLog(), Direction.Axis.X));
      f.fill(0, 6, 2, W - 1, 6, 2, p.boardwalkPlanks());

      // Front balcony railings & roof canopy
      for (int u = 0; u < W; u++) {
         if (u != 5 && u != 6) {
            f.setConnected(u, 7, 1, p.fence().defaultBlockState());
         }
      }
      f.setConnected(0, 7, 2, p.fence().defaultBlockState());
      f.setConnected(W - 1, 7, 2, p.fence().defaultBlockState());
      for (int bv = 8; bv <= 10; bv++) {
         f.setConnected(0, bv, 1, p.fence().defaultBlockState());
         f.setConnected(W - 1, bv, 1, p.fence().defaultBlockState());
      }
      f.fill(0, 11, 1, W - 1, 11, 1, SbrStructureBuilder.stair(p.roofStair(), Direction.SOUTH, Half.BOTTOM));
      f.fill(0, 11, 2, W - 1, 11, 2, p.boardwalkPlanks());

      // Walls: 4 clear blocks per floor (v=2..5 and v=7..10)
      for (int v = 2; v <= 10; v++) {
         for (int u = 0; u < W; u++) {
            for (int w = 3; w < D; w++) {
               boolean border = u == 0 || u == W - 1 || w == 3 || w == D - 1;
               if (!border) {
                  continue;
               }
               boolean pillar = ((u == 0 || u == W - 1) && (w == 3 || w == D - 1))
                  || (w == 3 && (u == 4 || u == 8));
               BlockState use = pillar
                  ? SbrStructureBuilder.log(p.frameLog(), Direction.Axis.Y)
                  : f.pickWall(u, v, w, p);
               f.set(u, v, w, use);
            }
         }
      }

      // 2nd floor gallery deck overlooking central ground hall (open atrium u=4..8, w=5..8, plus stairs u=7..11, w=10)
      f.fill(1, 6, 4, W - 2, 6, D - 2, p.floorPlanks());
      f.clear(4, 6, 5, 8, 6, 8);
      f.clear(7, 6, 9, 11, 6, 10);

      // Front doors & windows
      f.door(5, 2, 3, Direction.NORTH, p.door());
      f.door(6, 2, 3, Direction.NORTH, p.door());
      f.door(5, 7, 3, Direction.NORTH, p.door());
      f.door(6, 7, 3, Direction.NORTH, p.door());
      for (int wu : new int[]{2, 10}) {
         f.set(wu, 2, 3, SbrStructureBuilder.stair(p.roofTrimStair(), Direction.NORTH, Half.TOP));
         f.setConnected(wu, 3, 3, Blocks.ORANGE_STAINED_GLASS_PANE.defaultBlockState());
         f.setConnected(wu, 4, 3, Blocks.ORANGE_STAINED_GLASS_PANE.defaultBlockState());
         f.setConnected(wu, 8, 3, Blocks.GLASS_PANE.defaultBlockState());
      }
      f.setConnected(0, 3, 6, Blocks.GLASS_PANE.defaultBlockState());
      f.setConnected(0, 8, 6, Blocks.GLASS_PANE.defaultBlockState());
      f.setConnected(W - 1, 3, 6, Blocks.GLASS_PANE.defaultBlockState());
      f.setConnected(W - 1, 8, 6, Blocks.GLASS_PANE.defaultBlockState());

      // Tall Stepped Saloon False Front (w=3, v=11..13)
      f.fill(0, 11, 3, W - 1, 11, 3, SbrStructureBuilder.log(p.beamLog(), Direction.Axis.X));
      f.fill(1, 12, 3, W - 2, 12, 3, p.wallAccent());
      f.fill(3, 13, 3, W - 4, 13, 3, p.wallSecondary());
      f.fill(4, 14, 3, W - 5, 14, 3, SbrStructureBuilder.slab(p.roofTrimSlab(), SlabType.BOTTOM));
      f.set(0, 12, 3, SbrStructureBuilder.stair(p.roofStair(), Direction.EAST, Half.BOTTOM));
      f.set(W - 1, 12, 3, SbrStructureBuilder.stair(p.roofStair(), Direction.WEST, Half.BOTTOM));
      f.wallSign(6, 12, 2, p.wallSign(), Direction.NORTH, titleLine1, titleLine2);
      f.set(3, 12, 2, SbrStructureBuilder.standingLantern());
      f.set(9, 12, 2, SbrStructureBuilder.standingLantern());
      f.set(4, 5, 1, SbrStructureBuilder.hangingLantern());
      f.set(8, 5, 1, SbrStructureBuilder.hangingLantern());

      // Gable Roof behind false front (w=4..11)
      for (int w = 4; w < D; w++) {
         for (int u = 0; u < W; u++) {
            int dist = Math.abs(u - 6);
            int roofV = 13 - dist / 2;
            if (u < 6) {
               f.set(u, roofV, w, SbrStructureBuilder.stair(p.roofStair(), Direction.EAST, Half.BOTTOM));
            } else if (u > 6) {
               f.set(u, roofV, w, SbrStructureBuilder.stair(p.roofStair(), Direction.WEST, Half.BOTTOM));
            } else {
               f.set(u, 13, w, p.wallSecondary());
               f.set(u, 14, w, SbrStructureBuilder.slab(p.roofTrimSlab(), SlabType.BOTTOM));
            }
            if (w == D - 1) {
               for (int gv = 11; gv < roofV; gv++) {
                  f.set(u, gv, w, f.pickWall(u, gv, w, p));
               }
            }
         }
      }
      f.fill(1, 2, 10, 1, 14, 10, Blocks.MUD_BRICKS.defaultBlockState());
      f.set(1, 15, 10, Blocks.COBBLESTONE_WALL.defaultBlockState());

      // Ground Floor: Long Wooden Bar (u=1..6, w=8), Back Bar Barrels (w=10), Multiple Tables, Piano, Chandelier
      f.fill(5, 2, 4, 6, 2, 7, Blocks.RED_CARPET.defaultBlockState());
      for (int bu = 1; bu <= 6; bu++) {
         f.set(bu, 2, 8, SbrStructureBuilder.stair(p.roofTrimStair(), Direction.SOUTH, Half.TOP));
      }
      f.set(2, 2, 10, Blocks.BARREL.defaultBlockState());
      f.set(3, 2, 10, Blocks.BREWING_STAND.defaultBlockState());
      f.set(4, 2, 10, Blocks.BARREL.defaultBlockState());
      f.set(5, 2, 10, Blocks.BARREL.defaultBlockState());
      f.set(2, 3, 10, SbrStructureBuilder.standingLantern());
      f.set(5, 3, 10, SbrStructureBuilder.standingLantern());

      // Multiple Saloon tables & chairs
      for (int[] t : new int[][]{{3, 5}, {9, 5}, {9, 8}}) {
         f.set(t[0], 2, t[1], p.fence().defaultBlockState());
         f.set(t[0], 3, t[1], Blocks.SPRUCE_PRESSURE_PLATE.defaultBlockState());
         f.set(t[0] - 1, 2, t[1], SbrStructureBuilder.stair(p.roofStair(), Direction.EAST, Half.BOTTOM));
         f.set(t[0] + 1, 2, t[1], SbrStructureBuilder.stair(p.roofStair(), Direction.WEST, Half.BOTTOM));
      }
      // Piano on right wall
      f.set(11, 2, 5, Blocks.NOTE_BLOCK.defaultBlockState());
      f.set(11, 2, 6, Blocks.JUKEBOX.defaultBlockState());
      f.set(10, 2, 6, SbrStructureBuilder.stair(p.roofStair(), Direction.EAST, Half.BOTTOM));

      // Hanging Chandelier in atrium
      f.fill(6, 6, 6, 6, 9, 6, Blocks.CHAIN.defaultBlockState());
      f.set(6, 5, 6, SbrStructureBuilder.hangingLantern());

      // Comfortable stairs along back-right w=10 (u=7..11 -> lands on 2nd floor at u=11, w=8..10, v=7)
      f.set(7, 2, 10, SbrStructureBuilder.stair(p.roofStair(), Direction.EAST, Half.BOTTOM));
      f.set(8, 3, 10, SbrStructureBuilder.stair(p.roofStair(), Direction.EAST, Half.BOTTOM));
      f.set(9, 4, 10, SbrStructureBuilder.stair(p.roofStair(), Direction.EAST, Half.BOTTOM));
      f.set(10, 5, 10, SbrStructureBuilder.stair(p.roofStair(), Direction.EAST, Half.BOTTOM));
      f.set(11, 6, 10, SbrStructureBuilder.stair(p.roofStair(), Direction.EAST, Half.BOTTOM));

      // 2nd Floor Interior Balcony Railings overlooking ground floor atrium
      for (int u = 4; u <= 8; u++) {
         f.setConnected(u, 7, 4, p.fence().defaultBlockState());
         f.setConnected(u, 7, 9, p.fence().defaultBlockState());
      }
      for (int w = 5; w <= 8; w++) {
         f.setConnected(3, 7, w, p.fence().defaultBlockState());
         f.setConnected(9, 7, w, p.fence().defaultBlockState());
      }
      for (int u = 9; u <= 10; u++) {
         f.setConnected(u, 7, 8, p.fence().defaultBlockState());
      }

      // 2nd Floor Lounge & Side Tables
      f.set(1, 7, 5, Blocks.BOOKSHELF.defaultBlockState());
      f.set(1, 8, 5, SbrStructureBuilder.standingLantern());
      f.set(1, 7, 9, Blocks.BARREL.defaultBlockState());
      f.set(2, 7, 10, SbrStructureBuilder.stair(p.roofStair(), Direction.NORTH, Half.BOTTOM));
      f.set(11, 7, 5, Blocks.BARREL.defaultBlockState());
      f.set(11, 8, 5, SbrStructureBuilder.standingLantern());
      f.set(6, 10, 6, SbrStructureBuilder.hangingLantern());
   }

   // =========================================================================
   // 3. WESTERN GENERAL STORE (W=11, D=11) — 4 blocks clear ceiling, wide counter, stocked shelves
   // =========================================================================
   public static void buildGeneralStore(
      WorldGenLevel level,
      BoundingBox chunkBox,
      BlockPos origin,
      Rotation pieceRot,
      int x0,
      int groundY,
      int z0,
      Direction frontFacing,
      WesternPalette p,
      String titleLine1,
      String titleLine2,
      boolean includeSmoker
   ) {
      final int W = 11;
      final int D = 11;
      BuildingFrame f = new BuildingFrame(level, chunkBox, origin, pieceRot, x0, groundY, z0, W, D, frontFacing);

      f.clear(0, 1, 0, W - 1, 13, D - 1);
      f.deepFoundation(
         0, 0, W - 1, D - 1, 0,
         new BlockState[]{p.masonryBase(), p.supportPalette()[0]},
         p.supportPalette(),
         p.masonryBase(),
         18
      );
      f.deepFoundation(
         0, 1, W - 1, 2, 1,
         new BlockState[]{p.boardwalkPlanks(), p.floorPlanks()},
         p.supportPalette(),
         SbrStructureBuilder.log(p.beamLog(), Direction.Axis.Y),
         18
      );
      f.deepFoundation(
         0, 3, W - 1, D - 1, 1,
         new BlockState[]{p.floorPlanks(), p.boardwalkPlanks()},
         p.supportPalette(),
         p.masonryBase(),
         18
      );

      // Front boardwalk stairs
      for (int u = 0; u < W; u++) {
         if (u >= 4 && u <= 6) {
            f.set(u, 1, 0, SbrStructureBuilder.stair(p.roofTrimStair(), Direction.SOUTH, Half.BOTTOM));
         } else {
            f.set(u, 1, 0, SbrStructureBuilder.slab(p.roofTrimSlab(), SlabType.TOP));
         }
      }
      for (int pu : new int[]{0, 3, 7, 10}) {
         f.set(pu, 2, 1, SbrStructureBuilder.log(p.frameLog(), Direction.Axis.Y));
         f.setConnected(pu, 3, 1, p.fence().defaultBlockState());
         f.setConnected(pu, 4, 1, p.fence().defaultBlockState());
      }
      // Slanted striped awning
      for (int u = 0; u < W; u++) {
         BlockState stripe = (u % 2 == 0) ? Blocks.RED_WOOL.defaultBlockState() : Blocks.WHITE_WOOL.defaultBlockState();
         f.set(u, 6, 2, stripe);
         f.set(u, 5, 1, stripe);
         f.set(u, 5, 0, SbrStructureBuilder.slab(p.roofTrimSlab(), SlabType.BOTTOM));
      }

      // Walls (v = 2..5 -> full 4 clear blocks!)
      for (int v = 2; v <= 5; v++) {
         for (int u = 0; u < W; u++) {
            for (int w = 3; w < D; w++) {
               boolean border = u == 0 || u == W - 1 || w == 3 || w == D - 1;
               if (!border) {
                  continue;
               }
               boolean pillar = (u == 0 || u == W - 1) && (w == 3 || w == D - 1);
               BlockState use = pillar
                  ? SbrStructureBuilder.log(p.frameLog(), Direction.Axis.Y)
                  : f.pickWall(u, v, w, p);
               f.set(u, v, w, use);
            }
         }
      }

      // Storefront door & display windows
      f.door(5, 2, 3, Direction.NORTH, p.door());
      for (int wu : new int[]{2, 8}) {
         f.setConnected(wu, 3, 3, Blocks.GLASS_PANE.defaultBlockState());
         f.setConnected(wu, 4, 3, Blocks.GLASS_PANE.defaultBlockState());
      }
      f.setConnected(0, 3, 6, Blocks.GLASS_PANE.defaultBlockState());
      f.setConnected(W - 1, 3, 6, Blocks.GLASS_PANE.defaultBlockState());

      // Square Stepped False Front (w = 3, v = 6..10)
      f.fill(0, 6, 3, W - 1, 6, 3, SbrStructureBuilder.log(p.beamLog(), Direction.Axis.X));
      f.fill(0, 7, 3, W - 1, 8, 3, p.wallSecondary());
      f.fill(2, 9, 3, W - 3, 9, 3, p.wallAccent());
      f.fill(2, 10, 3, W - 3, 10, 3, SbrStructureBuilder.slab(p.roofTrimSlab(), SlabType.BOTTOM));
      f.wallSign(5, 8, 2, p.wallSign(), Direction.NORTH, titleLine1, titleLine2);
      f.set(2, 7, 2, SbrStructureBuilder.standingLantern());
      f.set(8, 7, 2, SbrStructureBuilder.standingLantern());

      // Porch goods & lighting
      f.set(1, 2, 2, Blocks.BARREL.defaultBlockState());
      f.set(9, 2, 2, Blocks.COMPOSTER.defaultBlockState());
      f.set(3, 5, 2, SbrStructureBuilder.hangingLantern());
      f.set(7, 5, 2, SbrStructureBuilder.hangingLantern());

      // Gable roof behind false front (w = 4..10, v = 6..9 -> full 4 clear blocks!)
      for (int w = 4; w < D; w++) {
         for (int u = 0; u < W; u++) {
            int dist = Math.abs(u - 5);
            int roofV = 9 - dist / 2;
            if (u < 5) {
               f.set(u, roofV, w, SbrStructureBuilder.stair(p.roofStair(), Direction.EAST, Half.BOTTOM));
            } else if (u > 5) {
               f.set(u, roofV, w, SbrStructureBuilder.stair(p.roofStair(), Direction.WEST, Half.BOTTOM));
            } else {
               f.set(u, 9, w, p.wallSecondary());
               f.set(u, 10, w, SbrStructureBuilder.slab(p.roofTrimSlab(), SlabType.BOTTOM));
            }
            if (w == D - 1) {
               for (int gv = 6; gv < roofV; gv++) {
                  f.set(u, gv, w, f.pickWall(u, gv, w, p));
               }
            }
         }
      }

      // Interior: Wide Counter (u=2..8, w=6), Stocked Shelves with barrels/chests/trapdoors & lanterns
      for (int cu = 2; cu <= 8; cu++) {
         f.set(cu, 2, 6, SbrStructureBuilder.stair(p.roofTrimStair(), Direction.SOUTH, Half.TOP));
      }
      f.set(2, 3, 6, SbrStructureBuilder.standingLantern());
      f.set(8, 3, 6, SbrStructureBuilder.standingLantern());
      f.set(1, 2, 9, Blocks.BARREL.defaultBlockState());
      f.set(2, 2, 9, Blocks.CHEST.defaultBlockState());
      f.set(3, 2, 9, includeSmoker ? Blocks.SMOKER.defaultBlockState() : Blocks.CRAFTING_TABLE.defaultBlockState());
      f.set(4, 2, 9, Blocks.HAY_BLOCK.defaultBlockState());
      f.set(5, 2, 9, Blocks.BARREL.defaultBlockState());
      f.set(6, 2, 9, Blocks.CHEST.defaultBlockState());
      f.set(8, 2, 9, Blocks.BARREL.defaultBlockState());
      f.set(9, 2, 9, Blocks.BARREL.defaultBlockState());
      for (int su = 1; su <= 6; su++) {
         f.set(su, 3, 9, SbrStructureBuilder.trapdoor(p.trapdoor(), Direction.NORTH, Half.BOTTOM, false));
      }
      f.set(5, 4, 9, SbrStructureBuilder.standingLantern());
      f.set(1, 2, 5, Blocks.CHEST.defaultBlockState());
      f.set(9, 2, 5, Blocks.BARREL.defaultBlockState());
      f.set(5, 5, 5, SbrStructureBuilder.hangingLantern());
      f.set(5, 5, 8, SbrStructureBuilder.hangingLantern());
   }

   // =========================================================================
   // 3B. WESTERN BANK (W=11, D=11) — Wide lobby, iron_bars teller windows, closed rear vault
   // =========================================================================
   public static void buildWesternBank(
      WorldGenLevel level,
      BoundingBox chunkBox,
      BlockPos origin,
      Rotation pieceRot,
      int x0,
      int groundY,
      int z0,
      Direction frontFacing,
      WesternPalette p
   ) {
      final int W = 11;
      final int D = 11;
      BuildingFrame f = new BuildingFrame(level, chunkBox, origin, pieceRot, x0, groundY, z0, W, D, frontFacing);

      f.clear(0, 1, 0, W - 1, 13, D - 1);
      f.deepFoundation(
         0, 0, W - 1, D - 1, 0,
         new BlockState[]{p.masonryBase(), p.supportPalette()[0]},
         p.supportPalette(),
         p.masonryBase(),
         18
      );
      f.deepFoundation(
         0, 1, W - 1, 2, 1,
         new BlockState[]{p.boardwalkPlanks(), p.floorPlanks()},
         p.supportPalette(),
         SbrStructureBuilder.log(p.beamLog(), Direction.Axis.Y),
         18
      );
      f.deepFoundation(
         0, 3, W - 1, D - 1, 1,
         new BlockState[]{Blocks.STONE_BRICKS.defaultBlockState(), p.floorPlanks()},
         p.supportPalette(),
         p.masonryBase(),
         18
      );

      // Front stairs & stone/timber porch
      for (int u = 0; u < W; u++) {
         if (u >= 4 && u <= 6) {
            f.set(u, 1, 0, SbrStructureBuilder.stair(p.roofTrimStair(), Direction.SOUTH, Half.BOTTOM));
         } else {
            f.set(u, 1, 0, SbrStructureBuilder.slab(p.roofTrimSlab(), SlabType.TOP));
         }
      }
      for (int pu : new int[]{0, 3, 7, 10}) {
         f.set(pu, 2, 1, SbrStructureBuilder.log(p.frameLog(), Direction.Axis.Y));
         f.setConnected(pu, 3, 1, p.fence().defaultBlockState());
         f.setConnected(pu, 4, 1, p.fence().defaultBlockState());
      }
      f.fill(0, 5, 1, W - 1, 5, 2, SbrStructureBuilder.slab(p.roofTrimSlab(), SlabType.TOP));

      // Main walls (v=2..5 -> 4 clear interior blocks)
      for (int v = 2; v <= 5; v++) {
         for (int u = 0; u < W; u++) {
            for (int w = 3; w < D; w++) {
               boolean border = u == 0 || u == W - 1 || w == 3 || w == D - 1;
               if (!border) {
                  continue;
               }
               boolean pillar = (u == 0 || u == W - 1) && (w == 3 || w == D - 1);
               f.set(u, v, w, pillar ? SbrStructureBuilder.log(p.frameLog(), Direction.Axis.Y) : f.pickWall(u, v, w, p));
            }
         }
      }

      // Bank door & barred windows
      f.door(5, 2, 3, Direction.NORTH, p.door());
      for (int wu : new int[]{2, 8}) {
         f.setConnected(wu, 3, 3, Blocks.IRON_BARS.defaultBlockState());
         f.setConnected(wu, 4, 3, Blocks.GLASS_PANE.defaultBlockState());
      }
      f.setConnected(0, 3, 5, Blocks.IRON_BARS.defaultBlockState());
      f.setConnected(W - 1, 3, 5, Blocks.IRON_BARS.defaultBlockState());

      // Grand Bank False Front (v=6..10)
      f.fill(0, 6, 3, W - 1, 6, 3, SbrStructureBuilder.log(p.beamLog(), Direction.Axis.X));
      f.fill(0, 7, 3, W - 1, 8, 3, p.wallPrimary());
      f.fill(2, 9, 3, W - 3, 9, 3, Blocks.DEEPSLATE_BRICKS.defaultBlockState());
      f.set(5, 9, 3, Blocks.GOLD_BLOCK.defaultBlockState());
      f.fill(2, 10, 3, W - 3, 10, 3, SbrStructureBuilder.slab(p.roofTrimSlab(), SlabType.BOTTOM));
      f.wallSign(5, 8, 2, p.wallSign(), Direction.NORTH, "BANK", "SBR GOLD");
      f.set(2, 7, 2, SbrStructureBuilder.standingLantern());
      f.set(8, 7, 2, SbrStructureBuilder.standingLantern());
      f.set(5, 4, 2, SbrStructureBuilder.hangingLantern());

      // Roof (v=6..9)
      for (int w = 4; w < D; w++) {
         for (int u = 0; u < W; u++) {
            int dist = Math.abs(u - 5);
            int roofV = 9 - dist / 2;
            if (u < 5) {
               f.set(u, roofV, w, SbrStructureBuilder.stair(p.roofStair(), Direction.EAST, Half.BOTTOM));
            } else if (u > 5) {
               f.set(u, roofV, w, SbrStructureBuilder.stair(p.roofStair(), Direction.WEST, Half.BOTTOM));
            } else {
               f.set(u, 9, w, p.wallSecondary());
               f.set(u, 10, w, SbrStructureBuilder.slab(p.roofTrimSlab(), SlabType.BOTTOM));
            }
            if (w == D - 1) {
               for (int gv = 6; gv < roofV; gv++) {
                  f.set(u, gv, w, f.pickWall(u, gv, w, p));
               }
            }
         }
      }

      // Interior Lobby Carpet + Teller Counter (w=6) with iron_bars windows
      f.fill(4, 2, 4, 6, 2, 5, Blocks.RED_CARPET.defaultBlockState());
      for (int cu = 1; cu <= 9; cu++) {
         f.set(cu, 2, 6, p.wallSecondary());
         if (cu == 1 || cu == 9) {
            f.fill(cu, 3, 6, cu, 5, 6, p.wallSecondary());
         } else if (cu == 5) {
            // Central teller speaking window
            f.setConnected(cu, 4, 6, Blocks.IRON_BARS.defaultBlockState());
            f.set(cu, 5, 6, p.wallSecondary());
         } else {
            f.setConnected(cu, 3, 6, Blocks.IRON_BARS.defaultBlockState());
            f.setConnected(cu, 4, 6, Blocks.IRON_BARS.defaultBlockState());
            f.set(cu, 5, 6, p.wallSecondary());
         }
      }
      f.set(5, 3, 7, SbrStructureBuilder.standingLantern());

      // Closed Rear Vault (u=2..8, w=8..10)
      for (int v = 2; v <= 5; v++) {
         for (int u = 2; u <= 8; u++) {
            f.set(u, v, 8, Blocks.DEEPSLATE_BRICKS.defaultBlockState());
         }
         f.set(2, v, 9, Blocks.DEEPSLATE_BRICKS.defaultBlockState());
         f.set(8, v, 9, Blocks.DEEPSLATE_BRICKS.defaultBlockState());
      }
      f.door(5, 2, 8, Direction.NORTH, Blocks.IRON_DOOR);
      f.set(4, 3, 7, Blocks.STONE_BUTTON.defaultBlockState().setValue(ButtonBlock.FACE, AttachFace.WALL).setValue(ButtonBlock.FACING, Direction.NORTH));
      f.set(3, 2, 9, Blocks.GOLD_BLOCK.defaultBlockState());
      f.set(4, 2, 9, Blocks.CHEST.defaultBlockState());
      f.set(6, 2, 9, Blocks.CHEST.defaultBlockState());
      f.set(7, 2, 9, Blocks.GOLD_BLOCK.defaultBlockState());
      f.set(7, 3, 9, Blocks.GOLD_BLOCK.defaultBlockState());
      f.set(5, 5, 5, SbrStructureBuilder.hangingLantern());
      f.set(5, 5, 9, SbrStructureBuilder.hangingLantern());
   }

   // =========================================================================
   // 4. WESTERN SHERIFF & JAIL + WATCHTOWER (W=11, D=11)
   // =========================================================================
   public static void buildSheriffOffice(
      WorldGenLevel level,
      BoundingBox chunkBox,
      BlockPos origin,
      Rotation pieceRot,
      int x0,
      int groundY,
      int z0,
      Direction frontFacing,
      WesternPalette p
   ) {
      final int W = 11;
      final int D = 11;
      BuildingFrame f = new BuildingFrame(level, chunkBox, origin, pieceRot, x0, groundY, z0, W, D, frontFacing);

      f.clear(0, 1, 0, W - 1, 14, D - 1);
      f.deepFoundation(
         0, 0, W - 1, D - 1, 0,
         new BlockState[]{p.masonryBase(), p.supportPalette()[0]},
         p.supportPalette(),
         p.masonryBase(),
         18
      );
      f.deepFoundation(
         0, 1, W - 1, 2, 1,
         new BlockState[]{p.boardwalkPlanks(), p.floorPlanks()},
         p.supportPalette(),
         SbrStructureBuilder.log(p.beamLog(), Direction.Axis.Y),
         18
      );
      f.deepFoundation(
         0, 3, W - 1, D - 1, 1,
         new BlockState[]{p.floorPlanks(), p.masonryBase()},
         p.supportPalette(),
         p.masonryBase(),
         18
      );

      // Front stairs & porch
      for (int u = 0; u < W; u++) {
         if (u >= 3 && u <= 5) {
            f.set(u, 1, 0, SbrStructureBuilder.stair(p.roofTrimStair(), Direction.SOUTH, Half.BOTTOM));
         } else {
            f.set(u, 1, 0, SbrStructureBuilder.slab(p.roofTrimSlab(), SlabType.TOP));
         }
      }
      for (int pu : new int[]{0, 3, 6, 10}) {
         f.set(pu, 2, 1, SbrStructureBuilder.log(p.frameLog(), Direction.Axis.Y));
         f.setConnected(pu, 3, 1, p.fence().defaultBlockState());
      }
      f.fill(0, 4, 1, W - 1, 4, 2, SbrStructureBuilder.slab(p.roofSlab(), SlabType.TOP));

      // Walls (v = 2..5)
      for (int v = 2; v <= 5; v++) {
         for (int u = 0; u < W; u++) {
            for (int w = 3; w < D; w++) {
               boolean border = u == 0 || u == W - 1 || w == 3 || w == D - 1;
               if (!border) {
                  continue;
               }
               boolean pillar = (u == 0 || u == W - 1) && (w == 3 || w == D - 1);
               BlockState use = pillar
                  ? SbrStructureBuilder.log(p.frameLog(), Direction.Axis.Y)
                  : f.pickWall(u, v, w, p);
               f.set(u, v, w, use);
            }
         }
      }

      // Door, windows & Iron-Bar jail windows
      f.door(4, 2, 3, Direction.NORTH, p.door());
      f.setConnected(2, 3, 3, Blocks.GLASS_PANE.defaultBlockState());
      f.setConnected(8, 3, 3, Blocks.IRON_BARS.defaultBlockState());
      f.setConnected(W - 1, 3, 5, Blocks.IRON_BARS.defaultBlockState());
      f.setConnected(W - 1, 3, 8, Blocks.IRON_BARS.defaultBlockState());

      // False front parapet & Wanted sign
      f.fill(0, 6, 3, W - 1, 6, 3, SbrStructureBuilder.log(p.beamLog(), Direction.Axis.X));
      f.fill(1, 7, 3, W - 2, 7, 3, p.wallSecondary());
      f.fill(3, 8, 3, W - 4, 8, 3, p.wallAccent());
      f.fill(3, 9, 3, W - 4, 9, 3, SbrStructureBuilder.slab(p.roofTrimSlab(), SlabType.BOTTOM));
      f.wallSign(4, 7, 2, p.wallSign(), Direction.NORTH, "SHERIFF", "SBR TOWN");
      f.wallSign(2, 3, 2, p.wallSign(), Direction.NORTH, "SE BUSCA", "RECOMPENSA");
      f.set(4, 4, 1, SbrStructureBuilder.hangingLantern());
      f.set(8, 7, 2, SbrStructureBuilder.standingLantern());

      // Flat timber roof deck on left + Gable/Watchtower on back-right
      f.fill(0, 6, 4, W - 1, 6, D - 1, p.boardwalkPlanks());

      // Wooden Watchtower Belfry (u = 7..10, w = 7..10, v = 7..12)
      for (int vu = 7; vu <= 10; vu += 3) {
         for (int vw = 7; vw <= 10; vw += 3) {
            f.fill(vu, 7, vw, vu, 10, vw, SbrStructureBuilder.log(p.frameLog(), Direction.Axis.Y));
         }
      }
      for (int i = 7; i <= 10; i++) {
         f.setConnected(i, 7, 7, p.fence().defaultBlockState());
         f.setConnected(i, 7, 10, p.fence().defaultBlockState());
         f.setConnected(7, 7, i, p.fence().defaultBlockState());
         f.setConnected(10, 7, i, p.fence().defaultBlockState());
      }
      f.fill(6, 11, 6, 10, 11, 10, SbrStructureBuilder.slab(p.roofSlab(), SlabType.BOTTOM));
      f.fill(7, 12, 7, 9, 12, 9, p.boardwalkPlanks());
      f.set(8, 13, 8, SbrStructureBuilder.standingLantern());
      f.set(8, 10, 8, Blocks.BELL.defaultBlockState());

      // Interior: Sheriff desk up front (u=1..3, w=5), Wanted board, 2 Barred Jail Cells at back
      f.set(1, 2, 5, Blocks.LECTERN.defaultBlockState());
      f.set(2, 2, 5, SbrStructureBuilder.stair(p.roofTrimStair(), Direction.SOUTH, Half.TOP));
      f.set(3, 2, 5, p.wallSecondary());
      f.set(3, 3, 5, SbrStructureBuilder.standingLantern());
      f.set(1, 2, 7, Blocks.BARREL.defaultBlockState());
      f.wallSign(1, 4, 4, p.wallSign(), Direction.EAST, "SE BUSCA", "VIVO O MUERTO");
      f.bed(2, 2, 9, Direction.WEST, Blocks.BLUE_BED);

      // Jail cell partition (u = 5, open doorways at w = 5 and w = 9)
      for (int w = 4; w <= 9; w++) {
         if (w == 5 || w == 9) {
            f.setConnected(5, 4, w, Blocks.IRON_BARS.defaultBlockState());
            f.setConnected(5, 5, w, Blocks.IRON_BARS.defaultBlockState());
         } else {
            f.setConnected(5, 2, w, Blocks.IRON_BARS.defaultBlockState());
            f.setConnected(5, 3, w, Blocks.IRON_BARS.defaultBlockState());
            f.setConnected(5, 4, w, Blocks.IRON_BARS.defaultBlockState());
         }
      }
      f.fill(6, 2, 7, 9, 5, 7, p.masonryBase());
      f.bed(8, 2, 5, Direction.EAST, Blocks.WHITE_BED);
      f.bed(8, 2, 9, Direction.EAST, Blocks.WHITE_BED);
      f.set(4, 5, 6, SbrStructureBuilder.hangingLantern());
      f.set(8, 5, 5, SbrStructureBuilder.hangingLantern());
      f.set(8, 5, 9, SbrStructureBuilder.hangingLantern());
   }

   // =========================================================================
   // 5. WESTERN SMITHY / FORGE (W=10, D=10) — Open forge, smoking chimney, cabin
   // =========================================================================
   public static void buildWesternSmithy(
      WorldGenLevel level,
      BoundingBox chunkBox,
      BlockPos origin,
      Rotation pieceRot,
      int x0,
      int groundY,
      int z0,
      Direction frontFacing,
      WesternPalette p
   ) {
      final int W = 10;
      final int D = 10;
      BuildingFrame f = new BuildingFrame(level, chunkBox, origin, pieceRot, x0, groundY, z0, W, D, frontFacing);

      f.clear(0, 1, 0, W - 1, 13, D - 1);
      f.deepFoundation(
         0, 0, W - 1, D - 1, 0,
         new BlockState[]{p.masonryBase(), p.supportPalette()[0]},
         p.supportPalette(),
         p.masonryBase(),
         18
      );
      f.deepFoundation(
         0, 1, 4, D - 1, 1,
         new BlockState[]{Blocks.COBBLESTONE.defaultBlockState(), Blocks.STONE_BRICKS.defaultBlockState(), Blocks.GRAVEL.defaultBlockState()},
         p.supportPalette(),
         p.masonryBase(),
         18
      );
      f.deepFoundation(
         5, 1, W - 1, D - 1, 1,
         new BlockState[]{p.floorPlanks(), p.boardwalkPlanks()},
         p.supportPalette(),
         p.masonryBase(),
         18
      );

      // Front stairs to forge & cabin
      for (int u = 0; u < W; u++) {
         if ((u >= 1 && u <= 3) || (u >= 6 && u <= 8)) {
            f.set(u, 1, 0, SbrStructureBuilder.stair(p.roofTrimStair(), Direction.SOUTH, Half.BOTTOM));
         } else {
            f.set(u, 1, 0, SbrStructureBuilder.slab(p.roofTrimSlab(), SlabType.TOP));
         }
      }

      // Open Forge Porch (left side u=0..4, w=1..5)
      f.fill(0, 2, 1, 0, 4, 1, SbrStructureBuilder.log(p.frameLog(), Direction.Axis.Y));
      f.fill(4, 2, 1, 4, 4, 1, SbrStructureBuilder.log(p.frameLog(), Direction.Axis.Y));
      f.fill(0, 5, 1, 4, 5, 5, SbrStructureBuilder.slab(p.roofSlab(), SlabType.BOTTOM));
      f.set(1, 2, 3, Blocks.ANVIL.defaultBlockState());
      f.set(3, 2, 2, Blocks.GRINDSTONE.defaultBlockState());
      f.set(3, 2, 4, SbrStructureBuilder.waterCauldron());
      f.set(0, 2, 3, Blocks.BARREL.defaultBlockState());
      f.set(2, 4, 2, SbrStructureBuilder.hangingLantern());

      // Tall Forge Chimney (u=1..2, w=5, rising to v=11 with campfire smoke)
      f.fill(1, 2, 5, 2, 9, 5, Blocks.MUD_BRICKS.defaultBlockState());
      f.set(1, 2, 4, Blocks.BLAST_FURNACE.defaultBlockState());
      f.set(2, 2, 4, Blocks.COAL_BLOCK.defaultBlockState());
      f.set(1, 10, 5, Blocks.CAMPFIRE.defaultBlockState());
      f.set(1, 11, 5, Blocks.COBBLESTONE_WALL.defaultBlockState());

      // Enclosed Cabin (u=5..9, w=2..9 & back-left u=0..4, w=6..9)
      for (int v = 2; v <= 5; v++) {
         for (int u = 0; u < W; u++) {
            for (int w = 2; w < D; w++) {
               boolean inLeftBack = u <= 4 && w >= 6;
               boolean inRightCabin = u >= 5 && w >= 2;
               if (!inLeftBack && !inRightCabin) {
                  continue;
               }
               boolean border = u == 0 || u == W - 1 || w == D - 1
                  || (u == 5 && w >= 2 && w <= 5)
                  || (w == 2 && u >= 5)
                  || (w == 6 && u <= 4);
               if (!border) {
                  continue;
               }
               boolean pillar = (u == 0 || u == 5 || u == W - 1) && (w == 2 || w == 6 || w == D - 1);
               f.set(u, v, w, pillar ? SbrStructureBuilder.log(p.frameLog(), Direction.Axis.Y) : f.pickWall(u, v, w, p));
            }
         }
      }
      f.door(7, 2, 2, Direction.NORTH, p.door());
      f.setConnected(7, 3, D - 1, Blocks.GLASS_PANE.defaultBlockState());
      f.setConnected(W - 1, 3, 5, Blocks.GLASS_PANE.defaultBlockState());
      f.set(7, 4, 1, SbrStructureBuilder.hangingLantern());

      // Pitched Roof over enclosed cabin
      for (int w = 2; w < D; w++) {
         int startU = w < 6 ? 5 : 0;
         int midU = w < 6 ? 7 : 5;
         for (int u = startU; u < W; u++) {
            int dist = Math.abs(u - midU);
            int roofV = 8 - dist / 2;
            if (u < midU) {
               f.set(u, roofV, w, SbrStructureBuilder.stair(p.roofStair(), Direction.EAST, Half.BOTTOM));
            } else if (u > midU) {
               f.set(u, roofV, w, SbrStructureBuilder.stair(p.roofStair(), Direction.WEST, Half.BOTTOM));
            } else {
               f.set(u, 8, w, SbrStructureBuilder.slab(p.roofTrimSlab(), SlabType.BOTTOM));
            }
         }
      }

      // Interior Forge Living Room
      f.bed(8, 2, 7, Direction.EAST, Blocks.BROWN_BED);
      f.set(6, 2, 8, Blocks.CRAFTING_TABLE.defaultBlockState());
      f.set(1, 2, 8, Blocks.BARREL.defaultBlockState());
      f.set(2, 2, 8, Blocks.CHEST.defaultBlockState());
      f.set(2, 3, 8, SbrStructureBuilder.standingLantern());
      f.set(7, 5, 5, SbrStructureBuilder.hangingLantern());
   }

   // =========================================================================
   // 6. WESTERN FRONTIER HOUSE (W=9..10, D=9..10) — Porch, gable roof, chimney
   // =========================================================================
   public static void buildWesternHouse(
      WorldGenLevel level,
      BoundingBox chunkBox,
      BlockPos origin,
      Rotation pieceRot,
      int x0,
      int groundY,
      int z0,
      int width,
      int depth,
      Direction frontFacing,
      WesternPalette p,
      Block bedBlock,
      boolean twoBeds
   ) {
      BuildingFrame f = new BuildingFrame(level, chunkBox, origin, pieceRot, x0, groundY, z0, width, depth, frontFacing);
      int midU = width / 2;

      f.clear(0, 1, 0, width - 1, 11, depth - 1);
      f.deepFoundation(
         0, 0, width - 1, depth - 1, 0,
         new BlockState[]{p.masonryBase(), p.supportPalette()[0]},
         p.supportPalette(),
         p.masonryBase(),
         18
      );
      f.deepFoundation(
         0, 1, width - 1, 1, 1,
         new BlockState[]{p.boardwalkPlanks(), p.floorPlanks()},
         p.supportPalette(),
         SbrStructureBuilder.log(p.beamLog(), Direction.Axis.Y),
         18
      );
      f.deepFoundation(
         0, 2, width - 1, depth - 1, 1,
         new BlockState[]{p.floorPlanks(), p.boardwalkPlanks()},
         p.supportPalette(),
         p.masonryBase(),
         18
      );

      // Front boardwalk entry stairs & covered porch
      for (int u = 0; u < width; u++) {
         if (u >= midU - 1 && u <= midU + 1) {
            f.set(u, 1, 0, SbrStructureBuilder.stair(p.roofTrimStair(), Direction.SOUTH, Half.BOTTOM));
         } else {
            f.set(u, 1, 0, SbrStructureBuilder.slab(p.roofTrimSlab(), SlabType.TOP));
         }
      }
      f.set(0, 2, 1, SbrStructureBuilder.log(p.frameLog(), Direction.Axis.Y));
      f.setConnected(0, 3, 1, p.fence().defaultBlockState());
      f.set(width - 1, 2, 1, SbrStructureBuilder.log(p.frameLog(), Direction.Axis.Y));
      f.setConnected(width - 1, 3, 1, p.fence().defaultBlockState());
      f.fill(0, 4, 1, width - 1, 4, 1, SbrStructureBuilder.slab(p.roofTrimSlab(), SlabType.TOP));
      f.set(1, 2, 1, Blocks.POTTED_CACTUS.defaultBlockState());
      f.set(width - 2, 2, 1, Blocks.BARREL.defaultBlockState());

      // Walls (w = 2..depth-1, v = 2..5)
      for (int v = 2; v <= 5; v++) {
         for (int u = 0; u < width; u++) {
            for (int w = 2; w < depth; w++) {
               boolean border = u == 0 || u == width - 1 || w == 2 || w == depth - 1;
               if (!border) {
                  continue;
               }
               boolean corner = (u == 0 || u == width - 1) && (w == 2 || w == depth - 1);
               f.set(u, v, w, corner ? SbrStructureBuilder.log(p.frameLog(), Direction.Axis.Y) : f.pickWall(u, v, w, p));
            }
         }
      }

      // Door & shuttered windows
      f.door(midU, 2, 2, Direction.NORTH, p.door());
      f.set(midU, 4, 1, SbrStructureBuilder.hangingLantern());
      if (width >= 9) {
         f.setConnected(2, 3, 2, Blocks.GLASS_PANE.defaultBlockState());
         f.setConnected(width - 3, 3, 2, Blocks.GLASS_PANE.defaultBlockState());
      }
      f.setConnected(0, 3, depth / 2 + 1, Blocks.GLASS_PANE.defaultBlockState());
      f.setConnected(width - 1, 3, depth / 2 + 1, Blocks.GLASS_PANE.defaultBlockState());

      // Pitched Gable Roof (w = 2..depth-1)
      for (int w = 2; w < depth; w++) {
         for (int u = 0; u < width; u++) {
            int dist = Math.abs(u - midU);
            int roofV = 8 - dist / 2;
            if (u < midU) {
               f.set(u, roofV, w, SbrStructureBuilder.stair(p.roofStair(), Direction.EAST, Half.BOTTOM));
            } else if (u > midU) {
               f.set(u, roofV, w, SbrStructureBuilder.stair(p.roofStair(), Direction.WEST, Half.BOTTOM));
            } else {
               f.set(u, 8, w, p.wallSecondary());
               f.set(u, 9, w, SbrStructureBuilder.slab(p.roofTrimSlab(), SlabType.BOTTOM));
            }
            if (w == 2 || w == depth - 1) {
               for (int gv = 6; gv < roofV; gv++) {
                  f.set(u, gv, w, f.pickWall(u, gv, w, p));
               }
            }
         }
      }
      // Small brick chimney
      f.fill(width - 2, 2, depth - 2, width - 2, 9, depth - 2, Blocks.MUD_BRICKS.defaultBlockState());
      f.set(width - 2, 10, depth - 2, Blocks.COBBLESTONE_WALL.defaultBlockState());

      // Interior furniture & beds
      f.bed(2, 2, depth - 3, Direction.WEST, bedBlock);
      if (twoBeds && width >= 9) {
         f.bed(width - 3, 2, depth - 3, Direction.EAST, bedBlock);
      }
      f.set(1, 2, 4, Blocks.BARREL.defaultBlockState());
      f.set(1, 3, 4, SbrStructureBuilder.standingLantern());
      f.set(width - 2, 2, 4, Blocks.CRAFTING_TABLE.defaultBlockState());
      f.set(midU, 2, 5, Blocks.ORANGE_CARPET.defaultBlockState());
      f.set(midU, 6, depth / 2 + 1, SbrStructureBuilder.hangingLantern());
   }

   // =========================================================================
   // 7. WESTERN STABLE & CORRAL (W=12..16, D=15) — Open corral, 3 stalls, hayloft
   // =========================================================================
   public static void buildWesternStable(
      WorldGenLevel level,
      BoundingBox chunkBox,
      BlockPos origin,
      Rotation pieceRot,
      int x0,
      int groundY,
      int z0,
      int width,
      int depth,
      Direction frontFacing,
      WesternPalette p
   ) {
      BuildingFrame f = new BuildingFrame(level, chunkBox, origin, pieceRot, x0, groundY, z0, width, depth, frontFacing);
      int midU = width / 2;
      int barnStartW = Math.max(6, depth - 8);

      f.clear(0, 1, 0, width - 1, 11, depth - 1);
      f.deepFoundation(
         0, 0, width - 1, depth - 1, 0,
         new BlockState[]{
            Blocks.COARSE_DIRT.defaultBlockState(),
            Blocks.PACKED_MUD.defaultBlockState(),
            Blocks.DIRT_PATH.defaultBlockState()
         },
         p.supportPalette(),
         p.masonryBase(),
         18
      );

      // Corral Fence Perimeter (w = 0..barnStartW) with 4-block open gate at front (horse riding friendly)
      for (int u = 0; u < width; u++) {
         if (u < midU - 2 || u > midU + 1) {
            f.setConnected(u, 1, 0, p.fence().defaultBlockState());
         }
      }
      f.fill(midU - 3, 1, 0, midU - 3, 3, 0, SbrStructureBuilder.log(p.frameLog(), Direction.Axis.Y));
      f.set(midU - 3, 4, 0, SbrStructureBuilder.standingLantern());
      f.fill(midU + 2, 1, 0, midU + 2, 3, 0, SbrStructureBuilder.log(p.frameLog(), Direction.Axis.Y));
      f.set(midU + 2, 4, 0, SbrStructureBuilder.standingLantern());
      for (int w = 1; w < barnStartW; w++) {
         f.setConnected(0, 1, w, p.fence().defaultBlockState());
         f.setConnected(width - 1, 1, w, p.fence().defaultBlockState());
      }
      // Corral hay & water trough + tack counter for stablehand (u=1..3, w=barnStartW-1)
      f.set(1, 1, 2, Blocks.HAY_BLOCK.defaultBlockState());
      f.set(1, 1, 3, Blocks.HAY_BLOCK.defaultBlockState());
      f.set(width - 2, 1, 2, SbrStructureBuilder.waterCauldron());
      f.set(width - 2, 1, 3, SbrStructureBuilder.waterCauldron());
      for (int cu = 1; cu <= 3; cu++) {
         f.set(cu, 1, barnStartW - 1, SbrStructureBuilder.stair(p.roofTrimStair(), Direction.SOUTH, Half.TOP));
      }
      f.set(1, 2, barnStartW - 1, SbrStructureBuilder.standingLantern());

      // Timber Stable Barn (w = barnStartW..depth-1, high 4-block entrance clearance v=1..4)
      for (int v = 1; v <= 5; v++) {
         f.set(0, v, barnStartW, SbrStructureBuilder.log(p.frameLog(), Direction.Axis.Y));
         f.set(width - 1, v, barnStartW, SbrStructureBuilder.log(p.frameLog(), Direction.Axis.Y));
         f.set(0, v, depth - 1, SbrStructureBuilder.log(p.frameLog(), Direction.Axis.Y));
         f.set(width - 1, v, depth - 1, SbrStructureBuilder.log(p.frameLog(), Direction.Axis.Y));
      }
      // Back & side barn walls (v = 1..5)
      for (int v = 1; v <= 5; v++) {
         for (int u = 1; u < width - 1; u++) {
            f.set(u, v, depth - 1, f.pickWall(u, v, depth - 1, p));
         }
         for (int w = barnStartW + 1; w < depth - 1; w++) {
            f.set(0, v, w, f.pickWall(0, v, w, p));
            f.set(width - 1, v, w, f.pickWall(width - 1, v, w, p));
         }
      }
      f.fill(0, 5, barnStartW, width - 1, 5, barnStartW, SbrStructureBuilder.log(p.beamLog(), Direction.Axis.X));

      // 3 Open Horse Stalls inside barn (leaving left side u=1..3 tack space clear)
      int div1 = width / 3;
      int div2 = (width * 2) / 3;
      for (int w = barnStartW + 2; w < depth - 1; w++) {
         f.setConnected(div1, 1, w, p.fence().defaultBlockState());
         f.setConnected(div1, 2, w, p.fence().defaultBlockState());
         f.setConnected(div2, 1, w, p.fence().defaultBlockState());
         f.setConnected(div2, 2, w, p.fence().defaultBlockState());
      }
      for (int su : new int[]{2, midU, width - 3}) {
         f.set(su, 1, depth - 2, Blocks.HAY_BLOCK.defaultBlockState());
         f.set(su + 1, 1, depth - 2, SbrStructureBuilder.waterCauldron());
         f.set(su, 4, barnStartW + 1, SbrStructureBuilder.hangingLantern());
      }

      // Partial Hayloft in back half of barn (v = 5, stacked hay at v = 6)
      f.fill(1, 5, depth - 4, width - 2, 5, depth - 2, p.floorPlanks());
      f.set(2, 6, depth - 3, Blocks.HAY_BLOCK.defaultBlockState());
      f.set(3, 6, depth - 3, Blocks.HAY_BLOCK.defaultBlockState());
      f.set(width - 3, 6, depth - 3, Blocks.HAY_BLOCK.defaultBlockState());

      // Pitched Barn Roof (w = barnStartW..depth-1)
      for (int w = barnStartW; w < depth; w++) {
         for (int u = 0; u < width; u++) {
            int dist = Math.abs(u - midU);
            int roofV = 9 - dist / 2;
            if (u < midU) {
               f.set(u, roofV, w, SbrStructureBuilder.stair(p.roofStair(), Direction.EAST, Half.BOTTOM));
            } else if (u > midU) {
               f.set(u, roofV, w, SbrStructureBuilder.stair(p.roofStair(), Direction.WEST, Half.BOTTOM));
            } else {
               f.set(u, 9, w, p.wallSecondary());
               f.set(u, 10, w, SbrStructureBuilder.slab(p.roofTrimSlab(), SlabType.BOTTOM));
            }
            if (w == barnStartW || w == depth - 1) {
               for (int gv = 6; gv < roofV; gv++) {
                  if (w == barnStartW && gv == 6 && Math.abs(u - midU) <= 1) {
                     continue; // hayloft opening
                  }
                  f.set(u, gv, w, f.pickWall(u, gv, w, p));
               }
            }
         }
      }
      f.wallSign(midU, 6, barnStartW - 1, p.wallSign(), Direction.NORTH, "ESTABLO", "STEEL BALL RUN");
   }
}
