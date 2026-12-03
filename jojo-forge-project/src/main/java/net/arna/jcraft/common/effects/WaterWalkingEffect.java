package net.arna.jcraft.common.effects;

import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;

public class WaterWalkingEffect extends AbstractFluidWalkingEffect {
   public WaterWalkingEffect() {
      super(6013148);
   }

   @Override
   public boolean supports(Fluid fluid) {
      return Fluids.WATER.isSame(fluid);
   }
}
