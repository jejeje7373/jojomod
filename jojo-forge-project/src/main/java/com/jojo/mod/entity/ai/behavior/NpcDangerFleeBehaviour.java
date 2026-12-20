package com.jojo.mod.entity.ai.behavior;

import com.google.common.collect.ImmutableList;
import com.jojo.mod.dialogue.DialogueSessionManager;
import com.jojo.mod.entity.ai.AbstractSmartNpcEntity;
import com.jojo.mod.entity.ai.ModSmartBrainRegistry;
import com.jojo.mod.entity.ai.social.NpcEventCoordinator;
import com.jojo.mod.mob.HabitantDialogueBank;
import com.jojo.mod.mob.HabitantEntity;
import com.mojang.datafixers.util.Pair;
import java.util.List;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.behavior.EntityTracker;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.MemoryStatus;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.phys.Vec3;
import net.tslat.smartbrainlib.api.core.behaviour.ExtendedBehaviour;
import net.tslat.smartbrainlib.util.BrainUtils;

/**
 * Causes non-combatant NPCs to wake up and flee away from nearby dangers detected by NpcEnvironmentSensor.
 */
public class NpcDangerFleeBehaviour<E extends AbstractSmartNpcEntity> extends ExtendedBehaviour<E> {
   private int repathCooldown = 0;

   public NpcDangerFleeBehaviour() {
      this.runFor(entity -> 60);
      this.cooldownFor(entity -> 10);
   }

   @Override
   protected List<Pair<MemoryModuleType<?>, MemoryStatus>> getMemoryRequirements() {
      return ImmutableList.of(
         Pair.of(ModSmartBrainRegistry.NEARBY_DANGER.get(), MemoryStatus.VALUE_PRESENT),
         Pair.of(MemoryModuleType.WALK_TARGET, MemoryStatus.REGISTERED),
         Pair.of(MemoryModuleType.LOOK_TARGET, MemoryStatus.REGISTERED)
      );
   }

   @Override
   protected boolean checkExtraStartConditions(ServerLevel level, E entity) {
      if (entity.isCinematicFrozen() || (!entity.shouldFleeDangers() && !entity.isDialogueFleeing()) || entity.getTarget() != null) {
         return false;
      }
      LivingEntity danger = BrainUtils.getMemory(entity, ModSmartBrainRegistry.NEARBY_DANGER.get());
      return danger != null && danger.isAlive() && entity.distanceToSqr(danger) <= 169.0;
   }

   @Override
   protected boolean shouldKeepRunning(E entity) {
      if (entity.isCinematicFrozen() || (!entity.shouldFleeDangers() && !entity.isDialogueFleeing()) || entity.getTarget() != null) {
         return false;
      }
      LivingEntity danger = BrainUtils.getMemory(entity, ModSmartBrainRegistry.NEARBY_DANGER.get());
      return danger != null && danger.isAlive() && entity.distanceToSqr(danger) <= 225.0;
   }

   @Override
   protected void start(E entity) {
      NpcEventCoordinator.cancelFor(entity);
      if (entity.isConversingWithPlayer()) {
         DialogueSessionManager.endNpcSession(entity, true);
      }
      if (entity.isSleeping()) {
         entity.stopSleeping();
      }
      this.repathCooldown = 0;
      if (entity.getReactionCooldown() <= 0) {
         entity.setReactionCooldown(140);
         if (entity instanceof HabitantEntity hab && !hab.isSecretEnemy()) {
            hab.sayReaction(HabitantDialogueBank.ReactionCategory.MONSTER_FLEE, false);
         } else {
            entity.speakSmartLine(
               HabitantDialogueBank.randomReaction(entity.getRandom(), HabitantDialogueBank.ReactionCategory.MONSTER_FLEE),
               80,
               false
            );
         }
      }
   }

   @Override
   protected void tick(E entity) {
      LivingEntity danger = BrainUtils.getMemory(entity, ModSmartBrainRegistry.NEARBY_DANGER.get());
      if (danger == null) {
         return;
      }
      if (this.repathCooldown > 0) {
         this.repathCooldown--;
         return;
      }
      this.repathCooldown = 14;
      Vec3 away = DefaultRandomPos.getPosAway(entity, 14, 6, danger.position());
      if (away != null) {
         BrainUtils.setMemory(entity, MemoryModuleType.WALK_TARGET, new WalkTarget(away, 1.28F, 1));
      }
      BrainUtils.setMemory(entity, MemoryModuleType.LOOK_TARGET, new EntityTracker(danger, true));
   }
}
