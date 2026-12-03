package net.samuel.softandwet.util;

import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BucketPickup;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.Vec3;
import net.samuel.softandwet.common.BubbleKind;
import net.samuel.softandwet.common.entity.SoftAndWetBubbleEntity;

public final class PlunderFluids {
   private PlunderFluids() {
   }

   public static boolean collect(SoftAndWetBubbleEntity bubble, BlockPos pos) {
      if (bubble.getKind() == BubbleKind.COLLECT && !bubble.hasContent() && !bubble.isCaptureBubble() && bubble.getOwner() instanceof ServerPlayer player) {
         Level level = bubble.level();
         BlockState state = level.getBlockState(pos);
         FluidState fluidState = state.getFluidState();
         if (!fluidState.isEmpty()
            && fluidState.isSource()
            && state.getBlock() instanceof BucketPickup pickup
            && PlunderBlockInteractions.mayInteract(player, level, pos)
            && AbstractMove.mayBreak(level, player, pos, ignored -> true)) {
            Fluid fluid = fluidState.getType();
            ItemStack bucket = pickup.pickupBlock(level, pos, state);
            if (bucket.isEmpty()) {
               return false;
            } else {
               bubble.setStoredFluid(fluid);
               bubble.setMode(SoftAndWetBubbleEntity.Mode.ITEM_RETURN);
               bubble.setMaxAge(2147483647);
               bubble.setDeltaMovement(Vec3.ZERO);
               return true;
            }
         } else {
            return false;
         }
      } else {
         return false;
      }
   }

   public static void release(SoftAndWetBubbleEntity bubble) {
      Fluid fluid = bubble.getStoredFluid();
      if (fluid != Fluids.EMPTY) {
         bubble.setStoredFluid(Fluids.EMPTY);
         Level level = bubble.level();
         BlockPos pos = bubble.blockPosition();
         if (bubble.getOwner() instanceof ServerPlayer player && fluid.getBucket() instanceof BucketItem bucket) {
            for (BlockPos candidate : new BlockPos[]{pos, pos.above(), pos.north(), pos.south(), pos.east(), pos.west()}) {
               BlockState state = level.getBlockState(candidate);
               if (PlunderBlockInteractions.mayInteract(player, level, candidate)
                  && (state.isAir() || state.canBeReplaced(fluid) || state.getFluidState().getType().isSame(fluid))
                  && bucket.emptyContents(player, level, candidate, null)) {
                  return;
               }
            }
         }

         ItemEntity dropped = new ItemEntity(level, bubble.getX(), bubble.getY(), bubble.getZ(), new ItemStack(fluid.getBucket()));
         level.addFreshEntity(dropped);
      }
   }
}
