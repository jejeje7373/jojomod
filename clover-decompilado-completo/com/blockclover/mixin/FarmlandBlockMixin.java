package com.blockclover.mixin;

import com.blockclover.worldgen.rules.HageRuleEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.FarmlandBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({FarmlandBlock.class})
public abstract class FarmlandBlockMixin {
   @Inject(
      method = {"randomTick", "tick"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void blockclover$freezeHageFarmland(BlockState state, ServerLevel level, BlockPos pos, RandomSource random, CallbackInfo ci) {
      if (HageRuleEvents.protectedAt(level, pos)) {
         ci.cancel();
      }
   }
}
