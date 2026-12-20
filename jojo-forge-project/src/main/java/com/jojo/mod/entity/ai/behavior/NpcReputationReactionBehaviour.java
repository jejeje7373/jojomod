package com.jojo.mod.entity.ai.behavior;

import com.google.common.collect.ImmutableList;
import com.jojo.mod.entity.ai.AbstractSmartNpcEntity;
import com.jojo.mod.entity.ai.ModSmartBrainRegistry;
import com.jojo.mod.entity.ai.NpcDialogueBankExtra;
import com.mojang.datafixers.util.Pair;
import java.util.List;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.behavior.EntityTracker;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.MemoryStatus;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.tslat.smartbrainlib.api.core.behaviour.ExtendedBehaviour;
import net.tslat.smartbrainlib.util.BrainUtils;

/**
 * Reacts to players with low reputation: glares at them, warns them verbally, and peaceful NPCs keep their distance.
 */
public class NpcReputationReactionBehaviour<E extends AbstractSmartNpcEntity> extends ExtendedBehaviour<E> {
   public NpcReputationReactionBehaviour() {
      this.runFor(entity -> 50);
      this.cooldownFor(entity -> 20);
   }

   @Override
   protected List<Pair<MemoryModuleType<?>, MemoryStatus>> getMemoryRequirements() {
      return ImmutableList.of(
         Pair.of(ModSmartBrainRegistry.LOW_REP_PLAYER.get(), MemoryStatus.VALUE_PRESENT),
         Pair.of(MemoryModuleType.WALK_TARGET, MemoryStatus.REGISTERED),
         Pair.of(MemoryModuleType.LOOK_TARGET, MemoryStatus.REGISTERED)
      );
   }

   @Override
   protected boolean checkExtraStartConditions(ServerLevel level, E entity) {
      if (entity.isCinematicFrozen() || entity.isSleeping() || entity.isConversingWithPlayer() || entity.isHostileToPlayers() || entity.getTarget() != null) {
         return false;
      }
      if (entity.getReputationReactCooldown() > 0 || entity.isBusyWithCompanion()) {
         return false;
      }
      Player badPlayer = BrainUtils.getMemory(entity, ModSmartBrainRegistry.LOW_REP_PLAYER.get());
      return badPlayer != null && badPlayer.isAlive() && entity.distanceToSqr(badPlayer) <= 100.0;
   }

   @Override
   protected boolean shouldKeepRunning(E entity) {
      if (entity.isCinematicFrozen() || entity.isSleeping() || entity.isConversingWithPlayer() || entity.isHostileToPlayers() || entity.getTarget() != null) {
         return false;
      }
      if (BrainUtils.hasMemory(entity, ModSmartBrainRegistry.NEARBY_SBR_RACER.get())) {
         return false;
      }
      Player badPlayer = BrainUtils.getMemory(entity, ModSmartBrainRegistry.LOW_REP_PLAYER.get());
      return badPlayer != null && badPlayer.isAlive() && entity.distanceToSqr(badPlayer) <= 144.0;
   }

   @Override
   protected void start(E entity) {
      Player badPlayer = BrainUtils.getMemory(entity, ModSmartBrainRegistry.LOW_REP_PLAYER.get());
      if (badPlayer == null) {
         return;
      }
      entity.setReputationReactCooldown(260);
      BrainUtils.setMemory(entity, MemoryModuleType.LOOK_TARGET, new EntityTracker(badPlayer, true));
      entity.speakSmartLine(NpcDialogueBankExtra.randomLowRepDirectWarning(entity.getRandom(), entity.getNpcIdentity()), 85, true);

      if (entity.shouldFleeDangers() && entity.distanceToSqr(badPlayer) < 36.0) {
         Vec3 away = DefaultRandomPos.getPosAway(entity, 8, 4, badPlayer.position());
         if (away != null) {
            BrainUtils.setMemory(entity, MemoryModuleType.WALK_TARGET, new WalkTarget(away, 1.05F, 1));
         }
      }
   }
}
