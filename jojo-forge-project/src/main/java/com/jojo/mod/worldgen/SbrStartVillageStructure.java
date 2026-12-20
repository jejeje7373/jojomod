package com.jojo.mod.worldgen;

import com.jojo.mod.registry.ModStructures;
import com.mojang.serialization.Codec;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.NoiseColumn;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePiecesBuilder;

/** Race start town: the imported "Silverton" western map (silverton.nbt). */
public final class SbrStartVillageStructure extends Structure {
   public static final Codec<SbrStartVillageStructure> CODEC = simpleCodec(SbrStartVillageStructure::new);
   /** Maximum allowed height difference (maxY - minY) across the town's footprint before rejecting generation. */
   private static final int MAX_TERRAIN_DIFF = 8;
   /** Dense grid spacing (in blocks) used to guarantee zero rivers, lakes, or oceans anywhere under the town. */
   private static final int WATER_CHECK_STEP = 16;

   public SbrStartVillageStructure(Structure.StructureSettings settings) {
      super(settings);
   }

   @Override
   protected Optional<Structure.GenerationStub> findGenerationPoint(Structure.GenerationContext context) {
      ChunkPos chunkPos = context.chunkPos();
      ChunkGenerator gen = context.chunkGenerator();
      int seaLevel = gen.getSeaLevel();

      // Center both X (268) and Z (260) on the start chunk so 100% of blocks stay strictly inside
      // Minecraft 1.20.1's 8-chunk (272x272) STRUCTURE_REFERENCES radius.
      int originX = chunkPos.getMiddleBlockX() - SbrStartVillageCorePiece.SIZE_X / 2;
      int originZ = chunkPos.getMiddleBlockZ() - SbrStartVillageCorePiece.SIZE_Z / 2;
      int maxX = originX + SbrStartVillageCorePiece.SIZE_X - 1;
      int maxZ = originZ + SbrStartVillageCorePiece.SIZE_Z - 1;
      int midX = (originX + maxX) / 2;
      int midZ = (originZ + maxZ) / 2;

      // 1. Fast corner + midpoint flatness and elevation check (9 anchor points).
      int[][] samplePoints = new int[][]{
         {originX, originZ},
         {maxX, originZ},
         {originX, maxZ},
         {maxX, maxZ},
         {midX, midZ},
         {midX, originZ},
         {midX, maxZ},
         {originX, midZ},
         {maxX, midZ}
      };

      int minY = Integer.MAX_VALUE;
      int maxY = Integer.MIN_VALUE;
      int cornerSum = 0;

      for (int i = 0; i < samplePoints.length; i++) {
         int wx = samplePoints[i][0];
         int wz = samplePoints[i][1];
         int surfaceY = gen.getFirstOccupiedHeight(
            wx, wz, Heightmap.Types.WORLD_SURFACE_WG, context.heightAccessor(), context.randomState()
         );
         int solidY = gen.getFirstOccupiedHeight(
            wx, wz, Heightmap.Types.OCEAN_FLOOR_WG, context.heightAccessor(), context.randomState()
         );

         // Reject oceans, rivers, lakes, or shorelines right away.
         if (surfaceY <= seaLevel + 1 || surfaceY > solidY) {
            return Optional.empty();
         }

         if (surfaceY < minY) {
            minY = surfaceY;
         }
         if (surfaceY > maxY) {
            maxY = surfaceY;
         }
         if (i < 4) {
            cornerSum += surfaceY;
         }
      }

      if (maxY - minY > MAX_TERRAIN_DIFF) {
         return Optional.empty();
      }

      // 2. Dense 16-block grid water & river check across the ENTIRE footprint (+8 block outer margin).
      //    Prevents rivers or desert lakes from ever passing through the middle or edges of Silverton.
      for (int wx = originX - 8; wx <= maxX + 8; wx += WATER_CHECK_STEP) {
         for (int wz = originZ - 8; wz <= maxZ + 8; wz += WATER_CHECK_STEP) {
            int surfaceY = gen.getFirstOccupiedHeight(
               wx, wz, Heightmap.Types.WORLD_SURFACE_WG, context.heightAccessor(), context.randomState()
            );
            int solidY = gen.getFirstOccupiedHeight(
               wx, wz, Heightmap.Types.OCEAN_FLOOR_WG, context.heightAccessor(), context.randomState()
            );
            if (surfaceY <= seaLevel + 1 || surfaceY > solidY) {
               return Optional.empty();
            }
            NoiseColumn col = gen.getBaseColumn(wx, wz, context.heightAccessor(), context.randomState());
            for (int y = surfaceY - 1; y <= surfaceY + 1; y++) {
               if (!col.getBlock(y).getFluidState().isEmpty()) {
                  return Optional.empty();
               }
            }
         }
      }

      // Place street level at the average height of the 4 corners, shifted down by STREET_LOCAL_Y for the sub-street base.
      int ground = Math.max(seaLevel + 2, Math.round(cornerSum / 4.0F));
      BlockPos origin = new BlockPos(originX, ground - 1 - SbrStartVillageCorePiece.STREET_LOCAL_Y, originZ);

      return Optional.of(
         new Structure.GenerationStub(
            new BlockPos(midX, ground, midZ),
            (StructurePiecesBuilder builder) -> builder.addPiece(
               new SbrStartVillageCorePiece(context.structureTemplateManager(), origin, Rotation.NONE)
            )
         )
      );
   }

   @Override
   public StructureType<?> type() {
      return ModStructures.SBR_START_VILLAGE.get();
   }
}
