package com.blockclover.registry;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.VegetationBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.BlockBehaviour.Properties;
import net.minecraft.world.level.block.state.StateDefinition.Builder;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

public final class CloverFieldCropBlock extends VegetationBlock {
   public static final IntegerProperty AGE = BlockStateProperties.AGE_7;
   public static final BooleanProperty DETAIL = BooleanProperty.create("detail");
   private final MapCodec<CloverFieldCropBlock> codec;
   private final VoxelShape[] outlines = new VoxelShape[8];

   CloverFieldCropBlock(Properties properties, int height) {
      super(properties);

      for (int i = 0; i < 8; i++) {
         this.outlines[i] = Block.column(14.0, 0.0, Math.max(2, height * (i + 1) / 8));
      }

      this.codec = simpleCodec(p -> new CloverFieldCropBlock(p, height));
      this.registerDefaultState((BlockState)((BlockState)this.defaultBlockState().setValue(AGE, 7)).setValue(DETAIL, false));
   }

   protected MapCodec<CloverFieldCropBlock> codec() {
      return this.codec;
   }

   protected void createBlockStateDefinition(Builder<Block, BlockState> builder) {
      builder.add(new Property[]{AGE, DETAIL});
   }

   protected boolean mayPlaceOn(BlockState state, BlockGetter level, BlockPos pos) {
      return state.is(Blocks.FARMLAND) || super.mayPlaceOn(state, level, pos);
   }

   protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
      return this.outlines[state.getValue(AGE)];
   }
}
