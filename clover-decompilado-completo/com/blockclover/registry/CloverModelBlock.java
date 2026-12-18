package com.blockclover.registry;

import com.mojang.serialization.MapCodec;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.BlockBehaviour.Properties;
import net.minecraft.world.level.block.state.StateDefinition.Builder;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.EntityCollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

final class CloverModelBlock extends HorizontalDirectionalBlock {
   private static final Map<Direction, VoxelShape> OAK_RIDGE_BACKING = Shapes.rotateHorizontal(Block.box(0.0, 0.0, 4.0, 16.0, 16.0, 16.0));
   private final List<Map<Direction, VoxelShape>> shapes;
   private final CloverTreeCollision[] treeCollision;
   private final IntegerProperty section;
   private final boolean foliage;
   private final boolean glazed;
   private final boolean hearth;
   private final boolean oakRidge;
   private final MapCodec<CloverModelBlock> codec;

   CloverModelBlock(CloverBlockList.Entry entry, Properties properties) {
      this(entry, properties, CloverModelShapes.sections(entry.id()));
   }

   private CloverModelBlock(CloverBlockList.Entry entry, Properties properties, List<Map<Direction, VoxelShape>> shapes) {
      this.section = shapes.size() > 1 ? IntegerProperty.create("section", 0, shapes.size() - 1) : null;
      this.shapes = shapes;
      this.treeCollision = CloverTreeCollision.sections(entry, shapes.size());
      this.foliage = entry.kind() == CloverBlockList.Kind.FOLIAGE;
      this.glazed = entry.kind() == CloverBlockList.Kind.GLAZED_MODEL;
      this.hearth = entry.kind() == CloverBlockList.Kind.HEARTH;
      this.oakRidge = entry.id().equals("demon_oak_ridge");
      super(properties);
      this.codec = simpleCodec(p -> new CloverModelBlock(entry, p, shapes));
      BlockState state = (BlockState)this.defaultBlockState().setValue(FACING, Direction.NORTH);
      if (this.hearth) {
         state = (BlockState)state.setValue(BlockStateProperties.LIT, false);
      }

      this.registerDefaultState(this.section == null ? state : (BlockState)state.setValue(this.section, 0));
   }

   protected MapCodec<CloverModelBlock> codec() {
      return this.codec;
   }

   protected void createBlockStateDefinition(Builder<Block, BlockState> builder) {
      builder.add(new Property[]{FACING});
      if (this.hearth) {
         builder.add(new Property[]{BlockStateProperties.LIT});
      }

      if (this.section != null) {
         builder.add(new Property[]{this.section});
      }
   }

   public BlockState getStateForPlacement(BlockPlaceContext context) {
      return (BlockState)this.defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
   }

   protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
      return this.shapes.get(this.section == null ? 0 : (Integer)state.getValue(this.section)).get(state.getValue(FACING));
   }

   protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
      if (context instanceof EntityCollisionContext entity && entity.getEntity() instanceof Player) {
         CloverTreeCollision part = this.treeCollision[this.section == null ? 0 : state.getValue(this.section)];
         if (part != CloverTreeCollision.NONE) {
            return part.playerShape(context, pos);
         }
      }

      return super.getCollisionShape(state, level, pos, context);
   }

   protected VoxelShape getVisualShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
      return super.getCollisionShape(state, level, pos, context);
   }

   protected VoxelShape getOcclusionShape(BlockState state) {
      return this.oakRidge ? OAK_RIDGE_BACKING.get(state.getValue(FACING)) : super.getOcclusionShape(state);
   }

   protected boolean useShapeForLightOcclusion(BlockState state) {
      return !this.foliage && !this.glazed;
   }

   protected int getLightDampening(BlockState state) {
      return this.glazed ? 0 : (this.foliage ? 1 : super.getLightDampening(state));
   }
}
