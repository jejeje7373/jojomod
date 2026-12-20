package com.jojo.mod.entity.ai.social;

import com.google.common.collect.ImmutableList;
import com.jojo.mod.entity.ai.AbstractSmartNpcEntity;
import com.jojo.mod.entity.ai.ModSmartBrainRegistry;
import com.jojo.mod.mob.HabitantEntity;
import com.mojang.datafixers.util.Pair;
import java.util.List;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.MemoryStatus;
import net.tslat.smartbrainlib.api.core.behaviour.ExtendedBehaviour;
import net.tslat.smartbrainlib.util.BrainUtils;

/**
 * SmartBrainLib Idle behaviour that initiates or participates in coordinated NPC micro-events.
 * Both the initiator and invited partners occupy this Idle task while NpcEventCoordinator locks them.
 */
public class NpcSocialEventBehaviour<E extends AbstractSmartNpcEntity> extends ExtendedBehaviour<E> {
   public NpcSocialEventBehaviour() {
      this.noTimeout();
      this.cooldownFor(entity -> 30);
   }

   @Override
   protected List<Pair<MemoryModuleType<?>, MemoryStatus>> getMemoryRequirements() {
      return ImmutableList.of(
         Pair.of(ModSmartBrainRegistry.SOCIAL_PARTNER.get(), MemoryStatus.REGISTERED),
         Pair.of(ModSmartBrainRegistry.ACTIVE_MICRO_EVENT.get(), MemoryStatus.REGISTERED),
         Pair.of(ModSmartBrainRegistry.SOCIAL_COOLDOWN.get(), MemoryStatus.REGISTERED),
         Pair.of(ModSmartBrainRegistry.NEARBY_SMART_NPCS.get(), MemoryStatus.REGISTERED),
         Pair.of(ModSmartBrainRegistry.NEARBY_SBR_RACER.get(), MemoryStatus.REGISTERED),
         Pair.of(ModSmartBrainRegistry.SBR_RACE_LEADER.get(), MemoryStatus.REGISTERED),
         Pair.of(ModSmartBrainRegistry.LOW_REP_PLAYER.get(), MemoryStatus.REGISTERED),
         Pair.of(ModSmartBrainRegistry.SEEK_SHELTER.get(), MemoryStatus.REGISTERED),
         Pair.of(MemoryModuleType.WALK_TARGET, MemoryStatus.REGISTERED),
         Pair.of(MemoryModuleType.LOOK_TARGET, MemoryStatus.REGISTERED)
      );
   }

   @Override
   protected boolean checkExtraStartConditions(ServerLevel level, E entity) {
      if (entity instanceof HabitantEntity h && h.isStationLockedNow()) {
         return false;
      }
      if (NpcEventCoordinator.isLocked(entity)) {
         return true;
      }
      if (!NpcEventCoordinator.hasPlayerWithin(level, entity.position(), NpcEventCoordinator.PLAYER_ACTIVATION_RADIUS)) {
         return false;
      }
      if (!NpcEventCoordinator.isAvailableForSocial(entity, level)) {
         return false;
      }
      return NpcEventCoordinator.tryStartEvent(level, entity);
   }

   @Override
   protected boolean shouldKeepRunning(E entity) {
      if (!NpcEventCoordinator.isLocked(entity)) {
         return false;
      }
      return !entity.isConversingWithPlayer()
         && !entity.isFleeingNow()
         && !entity.isCinematicFrozen()
         && !entity.isHostileToPlayers()
         && entity.getTarget() == null
         && !BrainUtils.hasMemory(entity, ModSmartBrainRegistry.NEARBY_SBR_RACER.get());
   }

   @Override
   protected void stop(E entity) {
      if (NpcEventCoordinator.isLocked(entity)) {
         NpcEventCoordinator.cancelFor(entity);
      }
   }
}
