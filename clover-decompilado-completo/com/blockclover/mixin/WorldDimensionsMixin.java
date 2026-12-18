package com.blockclover.mixin;

import com.mojang.serialization.Lifecycle;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.WorldDimensions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin({WorldDimensions.class})
public abstract class WorldDimensionsMixin {
   @Inject(
      method = {"checkStability"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private static void blockclover$stableOwnDimensions(ResourceKey<LevelStem> key, LevelStem dimension, CallbackInfoReturnable<Lifecycle> cir) {
      if ("blockclover".equals(key.identifier().getNamespace())) {
         cir.setReturnValue(Lifecycle.stable());
      }
   }
}
