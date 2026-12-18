package com.blockclover.mixin;

import com.blockclover.encounter.SoftWalls;
import net.minecraft.world.entity.player.Player;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin({Player.class})
abstract class FogGatePlayerMixin implements SoftWalls.Holder {
   @Unique
   @Nullable
   private SoftWalls.State blockclover$gateState;

   @Nullable
   @Override
   public SoftWalls.State blockclover$gates() {
      return this.blockclover$gateState;
   }

   @Override
   public void blockclover$gates(@Nullable SoftWalls.State state) {
      this.blockclover$gateState = state;
   }
}
