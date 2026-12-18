package com.blockclover.registry;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.VegetationBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.BlockBehaviour.Properties;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

final class CloverMeadowPlantBlock extends VegetationBlock {
   private final VoxelShape outline;
   private final MapCodec<CloverMeadowPlantBlock> codec;

   CloverMeadowPlantBlock(Properties properties, int height) {
      super(properties);
      this.outline = Block.column(14.0, 0.0, height);
      this.codec = simpleCodec(p -> new CloverMeadowPlantBlock(p, height));
   }

   protected MapCodec<CloverMeadowPlantBlock> codec() {
      return this.codec;
   }

   protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
      return this.outline;
   }
}
