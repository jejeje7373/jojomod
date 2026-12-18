package com.blockclover.aim;

import com.blockclover.registry.CloverWideDoorBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import org.jspecify.annotations.Nullable;

public final class CloverDoorUse {
   private CloverDoorUse() {
   }

   public static boolean isDoor(BlockState state) {
      return state.getBlock() instanceof DoorBlock || state.getBlock() instanceof CloverWideDoorBlock;
   }

   public static boolean opensByHand(BlockState state) {
      return state.getBlock() instanceof DoorBlock door && door.type().canOpenByHand() || state.getBlock() instanceof CloverWideDoorBlock;
   }

   @Nullable
   public static BlockHitResult visibleHit(Player player, BlockPos pos, Vec3 point) {
      if (player.isWithinBlockInteractionRange(pos, 0.0) && player.level().isLoaded(pos)) {
         Vec3 eye = player.getEyePosition();
         Vec3 end = point.add(point.subtract(eye).normalize().scale(0.002));
         BlockHitResult hit = player.level().clip(new ClipContext(eye, end, Block.OUTLINE, Fluid.NONE, player));
         return hit.getType() == Type.BLOCK && pos.equals(hit.getBlockPos()) && hit.getLocation().closerThan(eye, player.blockInteractionRange()) ? hit : null;
      } else {
         return null;
      }
   }
}
