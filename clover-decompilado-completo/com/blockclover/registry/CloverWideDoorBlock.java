package com.blockclover.registry;

import com.mojang.serialization.MapCodec;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.BlockBehaviour.Properties;
import net.minecraft.world.level.block.state.StateDefinition.Builder;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

public final class CloverWideDoorBlock extends HorizontalDirectionalBlock {
   public static final BooleanProperty OPEN = BlockStateProperties.OPEN;
   private static final Map<Direction, VoxelShape> OPEN_LEFT = Shapes.rotateHorizontal(Block.box(12.2, 0.0, 6.0, 16.0, 16.0, 16.0));
   private static final Map<Direction, VoxelShape> OPEN_RIGHT = Shapes.rotateHorizontal(Block.box(0.0, 0.0, 6.0, 3.8, 16.0, 16.0));
   private static final Map<Direction, VoxelShape> OPEN_MID_BOT_OUTLINE = Shapes.rotateHorizontal(Block.box(0.0, 0.0, 6.0, 16.0, 1.5, 10.0));
   private static final Map<Direction, VoxelShape> OPEN_MID_TOP_OUTLINE = Shapes.rotateHorizontal(Block.box(0.0, 14.5, 6.0, 16.0, 16.0, 10.0));
   private final List<Map<Direction, VoxelShape>> closedShapes;
   private final IntegerProperty section;
   private final MapCodec<CloverWideDoorBlock> codec;

   CloverWideDoorBlock(CloverBlockList.Entry entry, Properties properties) {
      this(entry, properties, CloverModelShapes.sections(entry.id()));
   }

   private CloverWideDoorBlock(CloverBlockList.Entry entry, Properties properties, List<Map<Direction, VoxelShape>> closedShapes) {
      this.section = IntegerProperty.create("section", 0, closedShapes.size() - 1);
      this.closedShapes = closedShapes;
      super(properties);
      this.codec = simpleCodec(p -> new CloverWideDoorBlock(entry, p, closedShapes));
      this.registerDefaultState(
         (BlockState)((BlockState)((BlockState)this.defaultBlockState().setValue(FACING, Direction.NORTH)).setValue(OPEN, false)).setValue(this.section, 0)
      );
   }

   public IntegerProperty sectionProperty() {
      return this.section;
   }

   protected MapCodec<CloverWideDoorBlock> codec() {
      return this.codec;
   }

   protected void createBlockStateDefinition(Builder<Block, BlockState> builder) {
      builder.add(new Property[]{FACING, OPEN, this.section});
   }

   public BlockState getStateForPlacement(BlockPlaceContext context) {
      return (BlockState)this.defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
   }

   protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
      int sec = (Integer)state.getValue(this.section);
      Direction facing = (Direction)state.getValue(FACING);
      if (!(Boolean)state.getValue(OPEN)) {
         return this.closedShapes.get(sec).get(facing);
      } else {
         int local = sec % 6;
         int col = local % 3;
         if (col == 0) {
            return OPEN_LEFT.get(facing);
         } else {
            return col == 2 ? OPEN_RIGHT.get(facing) : (local / 3 == 0 ? OPEN_MID_BOT_OUTLINE : OPEN_MID_TOP_OUTLINE).get(facing);
         }
      }
   }

   protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
      int sec = (Integer)state.getValue(this.section);
      Direction facing = (Direction)state.getValue(FACING);
      if (!(Boolean)state.getValue(OPEN)) {
         return this.closedShapes.get(sec).get(facing);
      } else {
         int col = sec % 6 % 3;
         if (col == 0) {
            return OPEN_LEFT.get(facing);
         } else {
            return col == 2 ? OPEN_RIGHT.get(facing) : Shapes.empty();
         }
      }
   }

   protected boolean useShapeForLightOcclusion(BlockState state) {
      return false;
   }

   protected int getLightDampening(BlockState state) {
      return 0;
   }

   protected boolean isPathfindable(BlockState state, PathComputationType type) {
      return type == PathComputationType.LAND && (Boolean)state.getValue(OPEN);
   }

   public static boolean isOpen(BlockState state) {
      return state.getBlock() instanceof CloverWideDoorBlock && (Boolean)state.getValue(OPEN);
   }

   public BlockPos canonicalBottom(BlockPos pos, BlockState state) {
      Direction facing = (Direction)state.getValue(FACING);
      int local = (Integer)state.getValue(this.section) % 6;
      int row = local / 3;
      int col = local % 3;
      return pos.below(row).relative(facing.getClockWise(), col - 1).immutable();
   }

   public static AABB doorwayBox(BlockPos midBot, Direction facing) {
      Direction leftDir = facing.getClockWise();
      return AABB.encapsulatingFullBlocks(midBot.relative(leftDir, -1), midBot.relative(leftDir, 1).above());
   }

   public static boolean hasNeighborSignal(Level level, BlockPos midBot, Direction facing) {
      Direction leftDir = facing.getClockWise();

      for (int r = 0; r <= 1; r++) {
         for (int c = 0; c <= 2; c++) {
            BlockPos cell = midBot.above(r).relative(leftDir, 1 - c);
            if (level.isLoaded(cell) && level.hasNeighborSignal(cell)) {
               return true;
            }
         }
      }

      return false;
   }

   public boolean setOpen(@Nullable Entity source, Level level, BlockState state, BlockPos pos, boolean open) {
      if (state.is(this) && (Boolean)state.getValue(OPEN) != open) {
         Direction facing = (Direction)state.getValue(FACING);
         int sec = (Integer)state.getValue(this.section);
         int styleBase = sec / 6 * 6;
         Direction leftDir = facing.getClockWise();
         BlockPos midBot = this.canonicalBottom(pos, state);
         if (!level.isClientSide()) {
            for (int r = 0; r <= 1; r++) {
               for (int c = 0; c <= 2; c++) {
                  BlockPos cell = midBot.above(r).relative(leftDir, 1 - c);
                  if (level.isLoaded(cell)) {
                     BlockState existing = level.getBlockState(cell);
                     int wantSec = styleBase + r * 3 + c;
                     if (existing.is(this) && existing.getValue(FACING) == facing && (Integer)existing.getValue(this.section) == wantSec) {
                        level.setBlock(cell, (BlockState)existing.setValue(OPEN, open), 10);
                     }
                  }
               }
            }

            level.playSound(
               null,
               midBot,
               open ? SoundEvents.WOODEN_DOOR_OPEN : SoundEvents.WOODEN_DOOR_CLOSE,
               SoundSource.BLOCKS,
               1.0F,
               level.getRandom().nextFloat() * 0.1F + 0.9F
            );
            level.gameEvent(source, open ? GameEvent.BLOCK_OPEN : GameEvent.BLOCK_CLOSE, midBot);
         }

         return true;
      } else {
         return false;
      }
   }

   protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
      if (player.isSpectator()) {
         return InteractionResult.PASS;
      } else {
         this.setOpen(player, level, state, pos, !(Boolean)state.getValue(OPEN));
         return InteractionResult.SUCCESS;
      }
   }
}
