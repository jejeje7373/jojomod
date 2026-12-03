package com.jojo.mod.registry;

import com.jojo.mod.worldgen.DevilsPalmPiece;
import com.jojo.mod.worldgen.DevilsPalmStructure;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;

public final class ModStructures {
   public static final DeferredRegister<StructureType<?>> STRUCTURE_TYPES = DeferredRegister.create(Registries.STRUCTURE_TYPE, "jojo");
   public static final DeferredRegister<StructurePieceType> STRUCTURE_PIECES = DeferredRegister.create(Registries.STRUCTURE_PIECE, "jojo");

   public static final ResourceKey<Structure> DEVILS_PALM_KEY = ResourceKey.create(
      Registries.STRUCTURE, new ResourceLocation("jojo", "devils_palm")
   );

   public static final RegistryObject<StructureType<DevilsPalmStructure>> DEVILS_PALM = STRUCTURE_TYPES.register(
      "devils_palm", () -> () -> DevilsPalmStructure.CODEC
   );

   public static final RegistryObject<StructurePieceType> DEVILS_PALM_PIECE = STRUCTURE_PIECES.register(
      "devils_palm_piece", () -> DevilsPalmPiece::new
   );

   private ModStructures() {
   }

   public static void register(IEventBus modEventBus) {
      STRUCTURE_TYPES.register(modEventBus);
      STRUCTURE_PIECES.register(modEventBus);
   }
}
