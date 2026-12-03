package net.arna.jcraft.forge.mixin;

import net.arna.jcraft.api.registry.JBlockRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.pathfinder.BlockPathTypes;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin({WalkNodeEvaluator.class})
public class WalkNodeEvaluatorMixin {
   @Inject(
      method = {"getBlockPathTypeRaw"},
      at = {@At("RETURN")},
      cancellable = true
   )
   private static void hackHotSandAvoidanceIn(BlockGetter level, BlockPos pos, CallbackInfoReturnable<BlockPathTypes> cir) {
      if (level.getBlockState(pos).is((Block)JBlockRegistry.HOT_SAND_BLOCK.get())) {
         cir.setReturnValue(BlockPathTypes.DAMAGE_OTHER);
      }
   }
}
