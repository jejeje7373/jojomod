package com.jojo.mod.entity.ai.behavior;

import com.google.common.collect.ImmutableList;
import com.jojo.mod.entity.ai.AbstractSmartNpcEntity;
import com.jojo.mod.mob.FukoEntity;
import com.jojo.mod.mob.HabitantEntity;
import com.jojo.mod.mob.YefriEntity;
import com.mojang.datafixers.util.Pair;
import java.util.List;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.behavior.EntityTracker;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.MemoryStatus;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.entity.player.Player;
import net.tslat.smartbrainlib.api.core.behaviour.ExtendedBehaviour;
import net.tslat.smartbrainlib.util.BrainUtils;

/**
 * Handles companion following & teleportation inside SmartBrainLib for Fuko, Yefri, and pre-betrayal Silas.
 */
public class CompanionSupportBehaviour<E extends AbstractSmartNpcEntity> extends ExtendedBehaviour<E> {
   private int repathTimer = 0;

   public CompanionSupportBehaviour() {
      this.runFor(entity -> 100);
      this.cooldownFor(entity -> 5);
   }

   @Override
   protected List<Pair<MemoryModuleType<?>, MemoryStatus>> getMemoryRequirements() {
      return ImmutableList.of(
         Pair.of(MemoryModuleType.WALK_TARGET, MemoryStatus.REGISTERED),
         Pair.of(MemoryModuleType.LOOK_TARGET, MemoryStatus.REGISTERED)
      );
   }

   @Override
   protected boolean checkExtraStartConditions(ServerLevel level, E entity) {
      if (entity.isCinematicFrozen() || entity.isSleeping() || entity.isConversingWithPlayer() || entity.getTarget() != null
         || (!entity.isBusyWithCompanion() && !entity.isTemporaryFollowing())) {
         return false;
      }
      Player owner = resolveFollowingOwner(entity);
      return owner != null && owner.isAlive() && entity.distanceToSqr(owner) > 9.0;
   }

   @Override
   protected boolean shouldKeepRunning(E entity) {
      if (entity.isCinematicFrozen() || entity.isSleeping() || entity.isConversingWithPlayer() || entity.getTarget() != null
         || (!entity.isBusyWithCompanion() && !entity.isTemporaryFollowing())) {
         return false;
      }
      Player owner = resolveFollowingOwner(entity);
      return owner != null && owner.isAlive() && entity.distanceToSqr(owner) > 6.25;
   }

   @Override
   protected void start(E entity) {
      this.repathTimer = 0;
   }

   @Override
   protected void tick(E entity) {
      Player owner = resolveFollowingOwner(entity);
      if (owner == null || !owner.isAlive()) {
         return;
      }

      double d2 = entity.distanceToSqr(owner);
      if (d2 > 576.0) {
         double ox = entity instanceof YefriEntity ? -1.5 : 1.5;
         double oz = entity instanceof HabitantEntity ? -1.5 : 1.5;
         entity.teleportTo(owner.getX() + ox, owner.getY(), owner.getZ() + oz);
         BrainUtils.clearMemory(entity, MemoryModuleType.WALK_TARGET);
         entity.getNavigation().stop();
         entity.setHomePos(owner.blockPosition());
      } else if (d2 > 30.0) {
         if (this.repathTimer <= 0) {
            this.repathTimer = 10;
            float speed = entity instanceof YefriEntity ? 1.20F : (entity instanceof HabitantEntity ? 1.18F : 1.15F);
            BrainUtils.setMemory(entity, MemoryModuleType.WALK_TARGET, new WalkTarget(owner, speed, 3));
         } else {
            this.repathTimer--;
         }
         BrainUtils.setMemory(entity, MemoryModuleType.LOOK_TARGET, new EntityTracker(owner, true));
      } else if (d2 < 9.0) {
         BrainUtils.clearMemory(entity, MemoryModuleType.WALK_TARGET);
         entity.getNavigation().stop();
      }
   }

   @Nullable
   private static Player resolveFollowingOwner(AbstractSmartNpcEntity entity) {
      UUID ownerId = null;
      if (entity instanceof FukoEntity fuko && fuko.allyFollowing) {
         ownerId = fuko.allyUuid;
      } else if (entity instanceof YefriEntity yefri && !yefri.isViolent() && yefri.allyFollowing) {
         ownerId = yefri.allyUuid;
      } else if (entity instanceof HabitantEntity hab && hab.isSecretEnemy() && !hab.isBetrayed() && hab.companionFollowing) {
         ownerId = hab.companionOwnerUuid;
      } else if (entity.isTemporaryFollowing()) {
         ownerId = entity.getTemporaryFollowUuid();
      }
      if (ownerId == null) {
         return null;
      }
      return entity.level().getPlayerByUUID(ownerId);
   }
}
