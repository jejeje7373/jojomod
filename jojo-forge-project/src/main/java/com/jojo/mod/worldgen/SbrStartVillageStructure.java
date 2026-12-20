package com.jojo.mod.worldgen;

import com.jojo.mod.registry.ModStructures;
import com.mojang.serialization.Codec;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePiecesBuilder;

/** Race start town: the imported "Silverton" western map (silverton.nbt). */
public final class SbrStartVillageStructure extends Structure {
   public static final Codec<SbrStartVillageStructure> CODEC = simpleCodec(SbrStartVillageStructure::new);

   public SbrStartVillageStructure(Structure.StructureSettings settings) {
      super(settings);
   }

   @Override
   protected Optional<Structure.GenerationStub> findGenerationPoint(Structure.GenerationContext context) {
      ChunkPos chunkPos = context.chunkPos();
      ChunkGenerator gen = context.chunkGenerator();
      int cx = chunkPos.getMiddleBlockX();
      int cz = chunkPos.getMiddleBlockZ();
      int seaLevel = gen.getSeaLevel();
      int[] heights = new int[9];
      int idx = 0;
      for (int dx = -1; dx <= 1; dx++) {
         for (int dz = -1; dz <= 1; dz++) {
            int h = gen.getFirstOccupiedHeight(
               cx + dx * 48, cz + dz * 48, Heightmap.Types.OCEAN_FLOOR_WG, context.heightAccessor(), context.randomState()
            );
            if (h < seaLevel) {
               return Optional.empty();
            }
            heights[idx++] = h;
         }
      }
      java.util.Arrays.sort(heights);
      int ground = heights[4];
      // Centre the 192x272 template on the start chunk so every piece stays inside the 8-chunk generation reach.
      BlockPos origin = new BlockPos(
         cx - SbrStartVillageCorePiece.SIZE_X / 2, ground - 1 - SbrStartVillageCorePiece.STREET_LOCAL_Y, cz - SbrStartVillageCorePiece.SIZE_Z / 2
      );
      return Optional.of(
         new Structure.GenerationStub(
            new BlockPos(cx, ground, cz),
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