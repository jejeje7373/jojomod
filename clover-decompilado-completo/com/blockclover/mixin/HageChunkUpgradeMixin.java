package com.blockclover.mixin;

import com.blockclover.worldgen.CloverCapitalUpgrade;
import com.blockclover.worldgen.HageChunkGenerator;
import com.blockclover.worldgen.HageWorld;
import com.blockclover.worldgen.map.CloverMapUpdates;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.chunk.PalettedContainerFactory;
import net.minecraft.world.level.chunk.storage.SerializableChunkData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin({SerializableChunkData.class})
public abstract class HageChunkUpgradeMixin {
   @Inject(
      method = {"parse"},
      at = {@At("HEAD")}
   )
   private static void blockclover$readFormerHeight(
      LevelHeightAccessor height, PalettedContainerFactory factory, CompoundTag tag, CallbackInfoReturnable<SerializableChunkData> result
   ) {
      if (height instanceof ServerLevel level && level.dimension() == HageWorld.LEVEL && level.getChunkSource().getGenerator() instanceof HageChunkGenerator) {
         CloverMapUpdates.recognizeFormerVoid(tag);
         CloverCapitalUpgrade.prepare(level, tag);
      }
   }
}
