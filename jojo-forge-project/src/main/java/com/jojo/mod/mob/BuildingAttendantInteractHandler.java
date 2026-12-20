package com.jojo.mod.mob;

import java.util.Comparator;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.LecternBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.player.PlayerInteractEvent.RightClickBlock;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus;

/**
 * Allows players to interact comfortably with building attendants (and the SBR registrar)
 * by right-clicking on the counter, lectern, or bank teller bars directly in front of them.
 */
@EventBusSubscriber(modid = "jojo", bus = Bus.FORGE)
public final class BuildingAttendantInteractHandler {
   private BuildingAttendantInteractHandler() {
   }

   @SubscribeEvent
   public static void onRightClickCounterBlock(RightClickBlock event) {
      if (event.getHand() != InteractionHand.MAIN_HAND) {
         return;
      }
      Player player = event.getEntity();
      Level level = event.getLevel();
      if (player == null || level.isClientSide() || player.isShiftKeyDown()) {
         return;
      }
      BlockPos clickedPos = event.getPos();
      BlockState state = level.getBlockState(clickedPos);
      if (!isCounterBlock(state.getBlock())) {
         return;
      }

      Vec3 blockCenter = Vec3.atCenterOf(clickedPos);
      if (player.distanceToSqr(blockCenter) > 30.0) {
         return;
      }

      AABB searchBox = new AABB(clickedPos).inflate(2.2, 2.0, 2.2);
      Mob target = level.getEntitiesOfClass(Mob.class, searchBox, BuildingAttendantInteractHandler::isCounterNpc)
         .stream()
         .min(Comparator.comparingDouble(m -> m.distanceToSqr(blockCenter)))
         .orElse(null);

      if (target != null && target.distanceToSqr(player) <= 36.0) {
         InteractionResult result = target.interact(player, InteractionHand.MAIN_HAND);
         if (result.consumesAction()) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
         }
      }
   }

   private static boolean isCounterBlock(Block block) {
      return block instanceof StairBlock
         || block instanceof SlabBlock
         || block instanceof IronBarsBlock
         || block instanceof LecternBlock
         || block instanceof TrapDoorBlock;
   }

   private static boolean isCounterNpc(Mob mob) {
      if (!mob.isAlive()) {
         return false;
      }
      if (mob instanceof SbrRegistrarEntity) {
         return true;
      }
      return mob instanceof HabitantEntity hab && hab.isBuildingAttendant();
   }
}
