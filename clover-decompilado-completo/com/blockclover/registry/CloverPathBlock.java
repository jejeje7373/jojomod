package com.blockclover.registry;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.BlockBehaviour.Properties;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

public class CloverPathBlock extends Block {
   public static final MapCodec<CloverPathBlock> CODEC = simpleCodec(CloverPathBlock::new);
   private static final VoxelShape SHAPE = Block.column(16.0, 0.0, 15.0);

   public CloverPathBlock(Properties properties) {
      super(properties);
   }

   public MapCodec<CloverPathBlock> codec() {
      return CODEC;
   }

   protected boolean useShapeForLightOcclusion(BlockState state) {
      return true;
   }

   protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
      return SHAPE;
   }

   protected boolean isPathfindable(BlockState state, PathComputationType type) {
      return false;
   }
}
