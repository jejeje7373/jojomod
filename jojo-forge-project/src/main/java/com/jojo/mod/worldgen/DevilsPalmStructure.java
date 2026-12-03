package com.jojo.mod.worldgen;

import com.jojo.mod.registry.ModStructures;
import com.mojang.serialization.Codec;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePiecesBuilder;

public final class DevilsPalmStructure extends Structure {
   public static final Codec<DevilsPalmStructure> CODEC = simpleCodec(DevilsPalmStructure::new);

   public DevilsPalmStructure(Structure.StructureSettings settings) {
      super(settings);
   }

   @Override
   protected Optional<Structure.GenerationStub> findGenerationPoint(Structure.GenerationContext context) {
      ChunkPos chunkPos = context.chunkPos();
      int centerX = chunkPos.getMiddleBlockX();
      int centerZ = chunkPos.getMiddleBlockZ();
      int surfaceY = context.chunkGenerator()
         .getFirstOccupiedHeight(centerX, centerZ, Types.WORLD_SURFACE_WG, context.heightAccessor(), context.randomState());
      if (surfaceY < context.chunkGenerator().getSeaLevel() - 4) {
         return Optional.empty();
      } else {
         BlockPos origin = new BlockPos(centerX, surfaceY, centerZ);
         Rotation rotation = Rotation.getRandom(context.random());
         int rotIndex = rotation.ordinal() & 3;
         int[] spireGroundYs = DevilsPalmPiece.sampleSpireGroundHeights(
            origin, rotIndex, context.chunkGenerator(), context.heightAccessor(), context.randomState()
         );
         return Optional.of(
            new Structure.GenerationStub(
               origin,
               (StructurePiecesBuilder builder) -> builder.addPiece(new DevilsPalmPiece(origin, rotation, spireGroundYs))
            )
         );
      }
   }

   @Override
   public StructureType<?> type() {
      return ModStructures.DEVILS_PALM.get();
   }
}
