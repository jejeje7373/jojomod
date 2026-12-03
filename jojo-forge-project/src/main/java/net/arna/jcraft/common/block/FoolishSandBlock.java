package net.arna.jcraft.common.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.BlockBehaviour.Properties;
import net.minecraft.world.level.block.state.StateDefinition.Builder;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.ticks.TickPriority;

public class FoolishSandBlock extends FallingBlock {
   public static final int MAX_AGE = 250;
   public static final IntegerProperty AGE = IntegerProperty.create("age", 0, 250);

   public FoolishSandBlock(Properties settings) {
      super(settings);
      this.registerDefaultState((BlockState)((BlockState)this.stateDefinition.any()).setValue(AGE, 0));
   }

   public void tick(BlockState state, ServerLevel world, BlockPos pos, RandomSource random) {
      if (this.increaseAge(state, world, pos)) {
         world.scheduleTick(pos, this, 20, TickPriority.NORMAL);
      } else {
         super.tick(state, world, pos, random);
         MutableBlockPos blockPos = new MutableBlockPos();

         for (Direction direction : Direction.values()) {
            blockPos.setWithOffset(pos, direction);
            BlockState blockState = world.getBlockState(blockPos);
            if (blockState.is(this) && this.increaseAge(blockState, world, blockPos)) {
               world.scheduleTick(blockPos, this, 20);
            }
         }
      }
   }

   public int getDustColor(BlockState state, BlockGetter world, BlockPos pos) {
      return 16777216;
   }

   private boolean increaseAge(BlockState state, Level world, BlockPos pos) {
      int i = (Integer)state.getValue(AGE);
      if (i < 250) {
         world.setBlock(pos, (BlockState)state.setValue(AGE, i + 1), 2);
         return true;
      } else {
         world.removeBlock(pos, false);
         return false;
      }
   }

   protected void createBlockStateDefinition(Builder<Block, BlockState> builder) {
      builder.add(new Property[]{AGE});
   }

   public ItemStack getCloneItemStack(BlockGetter world, BlockPos pos, BlockState state) {
      return ItemStack.EMPTY;
   }
}
