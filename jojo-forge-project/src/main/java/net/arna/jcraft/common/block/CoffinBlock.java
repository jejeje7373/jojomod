package net.arna.jcraft.common.block;

import com.mojang.datafixers.util.Either;
import java.util.Collections;
import java.util.List;
import lombok.NonNull;
import net.arna.jcraft.api.registry.JBlockEntityTypeRegistry;
import net.arna.jcraft.api.registry.JItemRegistry;
import net.arna.jcraft.common.block.tile.CoffinTileEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Unit;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.player.Player.BedSleepingProblem;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.Level.ExplosionInteraction;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.BlockBehaviour.Properties;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.storage.loot.LootParams.Builder;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

public final class CoffinBlock extends BedBlock {
   private static final VoxelShape NORTH_SHAPE = Shapes.or(
      Block.box(-1.0, 0.0, 0.0, 17.0, 1.0, 16.0),
      new VoxelShape[]{
         Block.box(-1.0, 0.0, 0.0, 0.0, 5.0, 16.0),
         Block.box(0.0, 0.0, 0.0, 1.0, 6.0, 15.0),
         Block.box(1.0, 0.0, 0.0, 2.0, 5.0, 14.0),
         Block.box(16.0, 0.0, 0.0, 17.0, 5.0, 16.0),
         Block.box(15.0, 0.0, 0.0, 16.0, 6.0, 15.0),
         Block.box(14.0, 0.0, 0.0, 15.0, 5.0, 14.0),
         Block.box(0.0, 1.0, 15.0, 16.0, 6.0, 16.0),
         Block.box(1.0, 1.0, 14.0, 15.0, 5.0, 15.0)
      }
   );
   private static final VoxelShape SOUTH_SHAPE = Shapes.or(
      Block.box(-1.0, 0.0, 0.0, 17.0, 1.0, 16.0),
      new VoxelShape[]{
         Block.box(-1.0, 0.0, 0.0, 0.0, 5.0, 16.0),
         Block.box(0.0, 0.0, 1.0, 1.0, 6.0, 16.0),
         Block.box(1.0, 0.0, 2.0, 2.0, 5.0, 16.0),
         Block.box(16.0, 0.0, 0.0, 17.0, 5.0, 16.0),
         Block.box(15.0, 0.0, 1.0, 16.0, 6.0, 16.0),
         Block.box(14.0, 0.0, 2.0, 15.0, 5.0, 16.0),
         Block.box(0.0, 1.0, 0.0, 16.0, 6.0, 1.0),
         Block.box(1.0, 1.0, 1.0, 15.0, 5.0, 2.0)
      }
   );
   private static final VoxelShape WEST_SHAPE = Shapes.or(
      Block.box(0.0, 0.0, -1.0, 16.0, 1.0, 17.0),
      new VoxelShape[]{
         Block.box(0.0, 0.0, -1.0, 16.0, 5.0, 0.0),
         Block.box(0.0, 0.0, 0.0, 15.0, 6.0, 1.0),
         Block.box(0.0, 0.0, 1.0, 14.0, 5.0, 2.0),
         Block.box(0.0, 0.0, 16.0, 16.0, 5.0, 17.0),
         Block.box(0.0, 0.0, 15.0, 14.0, 6.0, 16.0),
         Block.box(0.0, 0.0, 14.0, 14.0, 5.0, 15.0),
         Block.box(14.0, 1.0, 0.0, 15.0, 6.0, 16.0),
         Block.box(15.0, 1.0, 1.0, 16.0, 5.0, 15.0)
      }
   );
   private static final VoxelShape EAST_SHAPE = Shapes.or(
      Block.box(0.0, 0.0, -1.0, 16.0, 1.0, 17.0),
      new VoxelShape[]{
         Block.box(0.0, 0.0, -1.0, 16.0, 5.0, 0.0),
         Block.box(1.0, 0.0, 0.0, 16.0, 6.0, 1.0),
         Block.box(2.0, 0.0, 1.0, 16.0, 5.0, 2.0),
         Block.box(0.0, 0.0, 16.0, 16.0, 5.0, 17.0),
         Block.box(1.0, 0.0, 15.0, 16.0, 6.0, 16.0),
         Block.box(2.0, 0.0, 14.0, 16.0, 5.0, 15.0),
         Block.box(0.0, 1.0, 0.0, 1.0, 6.0, 16.0),
         Block.box(1.0, 1.0, 1.0, 2.0, 5.0, 15.0)
      }
   );
   private static List<ItemStack> DROP_LIST;

   public CoffinBlock(Properties settings) {
      super(DyeColor.RED, settings);
   }

   public static void init() {
      DROP_LIST = List.of(new ItemStack((ItemLike)JItemRegistry.COFFIN_BLOCK.get()));
   }

   @NonNull
   public InteractionResult use(
      @NonNull BlockState state, Level world, @NonNull BlockPos pos, @NonNull Player player, @NonNull InteractionHand hand, @NonNull BlockHitResult hit
   ) {
      if (state == null) {
         throw new NullPointerException("state is marked non-null but is null");
      } else if (pos == null) {
         throw new NullPointerException("pos is marked non-null but is null");
      } else if (player == null) {
         throw new NullPointerException("player is marked non-null but is null");
      } else if (hand == null) {
         throw new NullPointerException("hand is marked non-null but is null");
      } else if (hit == null) {
         throw new NullPointerException("hit is marked non-null but is null");
      } else if (world.isClientSide) {
         return InteractionResult.CONSUME;
      } else {
         if (state.getValue(PART) != BedPart.HEAD) {
            pos = pos.relative((Direction)state.getValue(FACING));
            state = world.getBlockState(pos);
            if (!state.is(this)) {
               return InteractionResult.CONSUME;
            }
         }

         Direction facing = (Direction)state.getValue(FACING);
         if (!canSetSpawn(world)) {
            world.removeBlock(pos, false);
            BlockPos blockPos = pos.relative(facing.getOpposite());
            if (world.getBlockState(blockPos).is(this)) {
               world.removeBlock(blockPos, false);
            }

            Vec3 vec3d = pos.getCenter();
            world.explode(
               null,
               world.damageSources().badRespawnPointExplosion(vec3d),
               null,
               (double)pos.getX() + 0.5,
               (double)pos.getY() + 0.5,
               (double)pos.getZ() + 0.5,
               5.0F,
               true,
               ExplosionInteraction.BLOCK
            );
         } else if ((Boolean)state.getValue(OCCUPIED)) {
            if (!this.kickVillagerOutOfBed(world, pos)) {
               player.displayClientMessage(Component.translatable("block.minecraft.bed.occupied"), true);
            }
         } else {
            Either<BedSleepingProblem, Unit> sleep = player.startSleepInBed(pos);
            sleep.ifRight(unit -> {
               Vec3 bedPos = player.position().add(0.0, -0.2, 0.0);
               player.teleportTo(bedPos.x, bedPos.y, bedPos.z);
            });
            sleep.ifLeft(problem -> {
               if (problem.getMessage() != null) {
                  player.displayClientMessage(problem.getMessage(), true);
               }
            });
         }

         return InteractionResult.SUCCESS;
      }
   }

   public BlockState getStateForPlacement(@NonNull BlockPlaceContext context) {
      if (context == null) {
         throw new NullPointerException("context is marked non-null but is null");
      } else {
         BlockState state = super.getStateForPlacement(context);
         if (state != null) {
            state.setValue(OCCUPIED, false);
         }

         return state;
      }
   }

   @NonNull
   public BlockEntity newBlockEntity(@NonNull BlockPos pos, @NonNull BlockState state) {
      if (pos == null) {
         throw new NullPointerException("pos is marked non-null but is null");
      } else if (state == null) {
         throw new NullPointerException("state is marked non-null but is null");
      } else {
         return ((BlockEntityType)JBlockEntityTypeRegistry.COFFIN_TILE.get()).create(pos, state);
      }
   }

   @NonNull
   public List<ItemStack> getDrops(@NonNull BlockState state, @NonNull Builder params) {
      if (state == null) {
         throw new NullPointerException("state is marked non-null but is null");
      } else if (params == null) {
         throw new NullPointerException("params is marked non-null but is null");
      } else {
         return state.getValue(PART) == BedPart.FOOT ? DROP_LIST : Collections.emptyList();
      }
   }

   @NonNull
   public VoxelShape getShape(@NonNull BlockState state, @NonNull BlockGetter world, @NonNull BlockPos pos, @NonNull CollisionContext context) {
      if (state == null) {
         throw new NullPointerException("state is marked non-null but is null");
      } else if (world == null) {
         throw new NullPointerException("world is marked non-null but is null");
      } else if (pos == null) {
         throw new NullPointerException("pos is marked non-null but is null");
      } else if (context == null) {
         throw new NullPointerException("context is marked non-null but is null");
      } else {
         VoxelShape var10000;
         if (BedPart.FOOT == state.getValue(BedBlock.PART)) {
            switch ((Direction)state.getValue(FACING)) {
               case NORTH:
                  var10000 = NORTH_SHAPE;
                  break;
               case SOUTH:
                  var10000 = SOUTH_SHAPE;
                  break;
               case WEST:
                  var10000 = WEST_SHAPE;
                  break;
               case EAST:
                  var10000 = EAST_SHAPE;
                  break;
               default:
                  var10000 = Shapes.block();
            }
         } else {
            switch ((Direction)state.getValue(FACING)) {
               case NORTH:
                  var10000 = SOUTH_SHAPE;
                  break;
               case SOUTH:
                  var10000 = NORTH_SHAPE;
                  break;
               case WEST:
                  var10000 = EAST_SHAPE;
                  break;
               case EAST:
                  var10000 = WEST_SHAPE;
                  break;
               default:
                  var10000 = Shapes.block();
            }
         }

         return var10000;
      }
   }

   @Nullable
   public <T extends BlockEntity> BlockEntityTicker<T> getTicker(@NonNull Level level, @NonNull BlockState state, @NonNull BlockEntityType<T> type) {
      if (level == null) {
         throw new NullPointerException("level is marked non-null but is null");
      } else if (state == null) {
         throw new NullPointerException("state is marked non-null but is null");
      } else if (type == null) {
         throw new NullPointerException("type is marked non-null but is null");
      } else {
         return level.isClientSide() && type == JBlockEntityTypeRegistry.COFFIN_TILE.get()
            ? (l, p, s, e) -> CoffinTileEntity.tickClient(l, p, s, (CoffinTileEntity)e)
            : null;
      }
   }
}
