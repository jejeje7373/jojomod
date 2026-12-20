package com.jojo.mod.entity.ai.behavior;

import com.google.common.collect.ImmutableList;
import com.jojo.mod.entity.ai.AbstractSmartNpcEntity;
import com.mojang.datafixers.util.Pair;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.MemoryStatus;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.Path;
import net.tslat.smartbrainlib.api.core.behaviour.ExtendedBehaviour;

/**
 * Core SBL behaviour that opens wooden doors along the entity's active path and closes them once passed.
 */
public class NpcOpenDoorBehaviour<E extends AbstractSmartNpcEntity> extends ExtendedBehaviour<E> {
   private final Set<BlockPos> openedDoors = new HashSet<>();

   public NpcOpenDoorBehaviour() {
      this.noTimeout();
   }

   @Override
   protected List<Pair<MemoryModuleType<?>, MemoryStatus>> getMemoryRequirements() {
      return ImmutableList.of();
   }

   @Override
   protected boolean checkExtraStartConditions(ServerLevel level, E entity) {
      return !entity.isSleeping() && !entity.isCinematicFrozen();
   }

   @Override
   protected boolean shouldKeepRunning(E entity) {
      return !entity.isSleeping() && !entity.isCinematicFrozen();
   }

   @Override
   protected void tick(E entity) {
      if (!(entity.level() instanceof ServerLevel level)) {
         return;
      }

      Path path = entity.getNavigation().getPath();
      if (path != null && !path.isDone()) {
         int nextIdx = path.getNextNodeIndex();
         int maxIdx = Math.min(path.getNodeCount() - 1, nextIdx + 1);
         for (int i = Math.max(0, nextIdx - 1); i <= maxIdx; i++) {
            Node node = path.getNode(i);
            this.tryOpenDoorAt(level, entity, node.asBlockPos());
            this.tryOpenDoorAt(level, entity, node.asBlockPos().above());
         }
      }

      Iterator<BlockPos> it = this.openedDoors.iterator();
      while (it.hasNext()) {
         BlockPos doorPos = it.next();
         if (entity.blockPosition().distSqr(doorPos) > 9.0) {
            BlockState state = level.getBlockState(doorPos);
            if (state.getBlock() instanceof DoorBlock door && door.isOpen(state)) {
               door.setOpen(entity, level, state, doorPos, false);
            }
            it.remove();
         }
      }
   }

   @Override
   protected void stop(E entity) {
      if (entity.level() instanceof ServerLevel level) {
         for (BlockPos doorPos : this.openedDoors) {
            BlockState state = level.getBlockState(doorPos);
            if (state.getBlock() instanceof DoorBlock door && door.isOpen(state)) {
               door.setOpen(entity, level, state, doorPos, false);
            }
         }
      }
      this.openedDoors.clear();
   }

   private void tryOpenDoorAt(ServerLevel level, E entity, BlockPos pos) {
      BlockState state = level.getBlockState(pos);
      if (state.getBlock() instanceof DoorBlock door && !door.isOpen(state) && entity.blockPosition().distSqr(pos) <= 6.25) {
         door.setOpen(entity, level, state, pos, true);
         this.openedDoors.add(pos.immutable());
      }
   }
}
