package com.jojo.mod.entity.ai.behavior;

import com.google.common.collect.ImmutableList;
import com.jojo.mod.dialogue.DialogueSessionManager;
import com.jojo.mod.entity.ai.AbstractSmartNpcEntity;
import com.jojo.mod.entity.ai.ModSmartBrainRegistry;
import com.mojang.datafixers.util.Pair;
import java.util.List;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.behavior.EntityTracker;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.MemoryStatus;
import net.minecraft.world.entity.player.Player;
import net.tslat.smartbrainlib.api.core.behaviour.ExtendedBehaviour;
import net.tslat.smartbrainlib.util.BrainUtils;

/**
 * Keeps a SmartBrainLib NPC stationary and looking at the conversing player while an interactive dialogue UI is open.
 * Automatically closes the dialogue session if the player walks too far away, disconnects, or combat starts.
 */
public class NpcConverseWithPlayerBehaviour<E extends AbstractSmartNpcEntity> extends ExtendedBehaviour<E> {
   private static final double MAX_DIALOGUE_DIST_SQ = 64.0; // 8.0 blocks

   public NpcConverseWithPlayerBehaviour() {
      this.noTimeout();
   }

   @Override
   protected List<Pair<MemoryModuleType<?>, MemoryStatus>> getMemoryRequirements() {
      return ImmutableList.of(
         Pair.of(ModSmartBrainRegistry.CONVERSING_WITH_PLAYER.get(), MemoryStatus.VALUE_PRESENT),
         Pair.of(MemoryModuleType.WALK_TARGET, MemoryStatus.REGISTERED),
         Pair.of(MemoryModuleType.LOOK_TARGET, MemoryStatus.REGISTERED)
      );
   }

   @Override
   protected boolean checkExtraStartConditions(ServerLevel level, E entity) {
      return isConversationStillValid(level, entity);
   }

   @Override
   protected boolean shouldKeepRunning(E entity) {
      if (!(entity.level() instanceof ServerLevel level)) {
         return false;
      }
      if (!isConversationStillValid(level, entity)) {
         DialogueSessionManager.endNpcSession(entity, true);
         return false;
      }
      return true;
   }

   @Override
   protected void start(E entity) {
      this.keepFocused(entity);
   }

   @Override
   protected void tick(E entity) {
      this.keepFocused(entity);
   }

   private void keepFocused(E entity) {
      if (entity.isSleeping()) {
         entity.stopSleeping();
      }
      BrainUtils.clearMemory(entity, MemoryModuleType.WALK_TARGET);
      entity.getNavigation().stop();
      Player player = BrainUtils.getMemory(entity, ModSmartBrainRegistry.CONVERSING_WITH_PLAYER.get());
      if (player != null && player.isAlive()) {
         BrainUtils.setMemory(entity, MemoryModuleType.LOOK_TARGET, new EntityTracker(player, true));
         entity.getLookControl().setLookAt(player, 30.0F, 30.0F);
      }
   }

   private static boolean isConversationStillValid(ServerLevel level, AbstractSmartNpcEntity entity) {
      if (!entity.isAlive() || entity.isCinematicFrozen() || entity.isHostileToPlayers() || entity.isFleeingNow() || entity.getTarget() != null) {
         return false;
      }
      if (!entity.isConversingWithPlayer()) {
         return false;
      }
      Player memPlayer = BrainUtils.getMemory(entity, ModSmartBrainRegistry.CONVERSING_WITH_PLAYER.get());
      if (!(memPlayer instanceof ServerPlayer sp) || !sp.isAlive() || sp.hasDisconnected() || sp.serverLevel() != level) {
         return false;
      }
      if (!sp.getUUID().equals(entity.getConversingPlayerUuid())) {
         return false;
      }
      return entity.distanceToSqr(sp) <= MAX_DIALOGUE_DIST_SQ;
   }
}
