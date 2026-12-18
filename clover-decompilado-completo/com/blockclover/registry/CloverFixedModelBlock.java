package com.blockclover.registry;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.BlockBehaviour.Properties;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

final class CloverFixedModelBlock extends Block {
   private final VoxelShape shape;
   private final MapCodec<CloverFixedModelBlock> codec;

   CloverFixedModelBlock(String id, Properties properties) {
      super(properties);
      this.shape = CloverModelShapes.sections(id).getFirst().get(Direction.NORTH);
      this.codec = simpleCodec(p -> new CloverFixedModelBlock(id, p));
   }

   protected MapCodec<CloverFixedModelBlock> codec() {
      return this.codec;
   }

   protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
      return this.shape;
   }

   protected boolean useShapeForLightOcclusion(BlockState state) {
      return true;
   }
}
