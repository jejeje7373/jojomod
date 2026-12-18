package com.blockclover.registry;

import com.blockclover.worldgen.CloverFirstDungeon;
import com.blockclover.worldgen.HageWorld;
import com.mojang.serialization.MapCodec;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.BlockBehaviour.Properties;
import net.minecraft.world.level.block.state.StateDefinition.Builder;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

public final class CloverTreasuryScrollBlock extends HorizontalDirectionalBlock {
   public static final int BASE = 0;
   public static final int ROLLED = 1;
   public static final int UNROLLED = 2;
   public static final IntegerProperty SECTION = IntegerProperty.create("section", 0, 2);
   private static final MapCodec<CloverTreasuryScrollBlock> CODEC = simpleCodec(CloverTreasuryScrollBlock::new);
   private final List<Map<Direction, VoxelShape>> shapes = CloverModelShapes.sections("dungeon_scroll_table");

   public CloverTreasuryScrollBlock(Properties properties) {
      super(properties);
      this.registerDefaultState((BlockState)((BlockState)this.defaultBlockState().setValue(FACING, Direction.NORTH)).setValue(SECTION, 0));
   }

   protected MapCodec<CloverTreasuryScrollBlock> codec() {
      return CODEC;
   }

   protected void createBlockStateDefinition(Builder<Block, BlockState> builder) {
      builder.add(new Property[]{FACING, SECTION});
   }

   public BlockState getStateForPlacement(BlockPlaceContext context) {
      return (BlockState)this.defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
   }

   protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
      return this.shapes.get((Integer)state.getValue(SECTION)).get(state.getValue(FACING));
   }

   protected boolean useShapeForLightOcclusion(BlockState state) {
      return true;
   }

   public static BlockPos standBase() {
      return CloverFirstDungeon.SCROLL;
   }

   public static boolean atStand(Level level, BlockPos pos) {
      if (level.dimension() != HageWorld.LEVEL) {
         return false;
      } else {
         BlockPos base = standBase();
         return pos.equals(base) || pos.equals(base.above());
      }
   }

   protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
      if (atStand(level, pos) && !player.isSpectator() && pos.equals(hit.getBlockPos())) {
         BlockPos base = standBase();
         Vec3 eye = player.getEyePosition();
         Vec3 center = Vec3.atBottomCenterOf(base).add(0.0, 1.25, 0.0);
         if (!(eye.distanceToSqr(center) > 25.0) && level.isLoaded(base)) {
            BlockPos upper = base.above();
            BlockState pedestal = level.getBlockState(base);
            BlockState scroll = level.getBlockState(upper);
            if (pedestal.is(this)
               && scroll.is(this)
               && (Integer)pedestal.getValue(SECTION) == 0
               && (Integer)scroll.getValue(SECTION) != 0
               && pedestal.getValue(FACING) == scroll.getValue(FACING)) {
               Vec3 contact = hit.getLocation();
               if (contact.distanceToSqr(Vec3.atCenterOf(pos)) > 4.0) {
                  return InteractionResult.PASS;
               } else {
                  Vec3 end = contact.add(contact.subtract(eye).normalize().scale(0.01));
                  BlockHitResult touch = state.getShape(level, pos).clip(eye, end, pos);
                  if (touch == null) {
                     return InteractionResult.PASS;
                  } else {
                     BlockHitResult sight = level.clip(new ClipContext(eye, end, net.minecraft.world.level.ClipContext.Block.OUTLINE, Fluid.NONE, player));
                     if (sight.getType() == Type.BLOCK
                        && !atStand(level, sight.getBlockPos())
                        && eye.distanceToSqr(sight.getLocation()) <= eye.distanceToSqr(touch.getLocation())) {
                        return InteractionResult.PASS;
                     } else {
                        if (level instanceof ServerLevel server) {
                           int next = scroll.getValue(SECTION) == 1 ? 2 : 1;
                           server.setBlockAndUpdate(upper, (BlockState)scroll.setValue(SECTION, next));
                        }

                        return InteractionResult.SUCCESS;
                     }
                  }
               }
            } else {
               return InteractionResult.PASS;
            }
         } else {
            return InteractionResult.PASS;
         }
      } else {
         return InteractionResult.PASS;
      }
   }
}
