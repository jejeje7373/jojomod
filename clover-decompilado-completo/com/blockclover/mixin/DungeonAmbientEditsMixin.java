package com.blockclover.mixin;

import com.blockclover.client.world.CloverDungeonAmbient;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({ClientLevel.class})
abstract class DungeonAmbientEditsMixin {
   @Inject(
      method = {"setBlocksDirty"},
      at = {@At("HEAD")}
   )
   private void blockclover$refreshDungeon(BlockPos pos, BlockState old, BlockState state, CallbackInfo ci) {
      if (old != state) {
         CloverDungeonAmbient.changed(pos);
      }
   }
}
