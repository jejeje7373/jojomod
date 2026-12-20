package com.jojo.mod.worldgen;

import com.jojo.mod.registry.ModStructures;
import com.mojang.serialization.Codec;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePiecesBuilder;

public final class SbrRouteVillageStructure extends Structure {
   public static final Codec<SbrRouteVillageStructure> CODEC = simpleCodec(SbrRouteVillageStructure::new);

   public SbrRouteVillageStructure(Structure.StructureSettings settings) {
      super(settings);
   }

   @Override
   protected Optional<Structure.GenerationStub> findGenerationPoint(Structure.GenerationContext context) {
      Optional<SbrStructureBuilder.FlatPlacement> placement = SbrStructureBuilder.findFlatPlacement(
         context, -44, 44, -44, 44, 9, 0
      );
      if (placement.isEmpty()) {
         return Optional.empty();
      }
      BlockPos origin = placement.get().origin();
      Rotation rotation = placement.get().rotation();
      return Optional.of(
         new Structure.GenerationStub(
            origin,
            (StructurePiecesBuilder builder) -> builder.addPiece(new SbrRouteVillagePiece(origin, rotation))
         )
      );
   }

   @Override
   public StructureType<?> type() {
      return ModStructures.SBR_ROUTE_VILLAGE.get();
   }
}
