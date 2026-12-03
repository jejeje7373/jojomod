package net.samuel.softandwet.util;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BasePressurePlateBlock;
import net.minecraft.world.level.block.BellBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.BlockHitResult;

public final class PlunderBlockInteractions {
   private static PlunderBlockInteractions.UseHook useHook = (player, level, hit) -> InteractionResult.PASS;

   private PlunderBlockInteractions() {
   }

   public static void setUseHook(PlunderBlockInteractions.UseHook hook) {
      useHook = hook;
   }

   public static boolean mayInteract(ServerPlayer player, Level level, BlockPos pos) {
      return !player.isSpectator() && level.getWorldBorder().isWithinBounds(pos) && level.mayInteract(player, pos) && player.mayUseItemAt(pos, Direction.UP, ItemStack.EMPTY);
   }

   public static boolean isControl(BlockState state) {
      Block block = state.getBlock();
      return block instanceof ButtonBlock
         || block instanceof LeverBlock
         || block instanceof DoorBlock
         || block instanceof TrapDoorBlock
         || block instanceof BasePressurePlateBlock
         || block instanceof BellBlock
         || state.hasProperty(BlockStateProperties.OPEN);
   }

   public static boolean activate(ServerPlayer player, Level level, BlockHitResult hit) {
      BlockPos pos = hit.getBlockPos();
      if (!mayInteract(player, level, pos)) {
         return true;
      } else {
         InteractionResult hook = useHook.use(player, level, hit);
         if (hook != InteractionResult.PASS) {
            return true;
         } else {
            BlockState state = level.getBlockState(pos);
            Block block = state.getBlock();
            if (block instanceof BellBlock bell) {
               Direction direction = hit.getDirection().getAxis().isVertical() ? player.getDirection() : hit.getDirection();
               return bell.attemptToRing(player, level, pos, direction);
            } else if (block instanceof BasePressurePlateBlock) {
               if (state.hasProperty(BlockStateProperties.POWERED)) {
                  level.setBlock(pos, (BlockState)state.setValue(BlockStateProperties.POWERED, true), 3);
               } else if (state.hasProperty(BlockStateProperties.POWER)) {
                  level.setBlock(pos, (BlockState)state.setValue(BlockStateProperties.POWER, 15), 3);
               }

               level.updateNeighborsAt(pos, block);
               level.updateNeighborsAt(pos.below(), block);
               level.scheduleTick(pos, block, 20);
               level.playSound(null, pos, SoundEvents.STONE_PRESSURE_PLATE_CLICK_ON, SoundSource.BLOCKS, 0.3F, 0.6F);
               level.gameEvent(player, GameEvent.BLOCK_ACTIVATE, pos);
               return true;
            } else if (state.use(level, player, InteractionHand.MAIN_HAND, hit).consumesAction()) {
               return true;
            } else if (block instanceof DoorBlock door) {
               door.setOpen(player, level, state, pos, !(Boolean)state.getValue(DoorBlock.OPEN));
               return true;
            } else if (block instanceof TrapDoorBlock) {
               boolean open = !(Boolean)state.getValue(TrapDoorBlock.OPEN);
               level.setBlock(pos, (BlockState)state.setValue(TrapDoorBlock.OPEN, open), 3);
               level.playSound(null, pos, open ? SoundEvents.IRON_TRAPDOOR_OPEN : SoundEvents.IRON_TRAPDOOR_CLOSE, SoundSource.BLOCKS, 1.0F, 1.0F);
               level.gameEvent(player, open ? GameEvent.BLOCK_OPEN : GameEvent.BLOCK_CLOSE, pos);
               return true;
            } else {
               return false;
            }
         }
      }
   }

   @FunctionalInterface
   public interface UseHook {
      InteractionResult use(ServerPlayer var1, Level var2, BlockHitResult var3);
   }
}
