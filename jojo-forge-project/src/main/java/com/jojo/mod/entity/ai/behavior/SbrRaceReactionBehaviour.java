package com.jojo.mod.entity.ai.behavior;

import com.google.common.collect.ImmutableList;
import com.jojo.mod.entity.ai.AbstractSmartNpcEntity;
import com.jojo.mod.entity.ai.ModSmartBrainRegistry;
import com.jojo.mod.entity.ai.NpcDialogueBankExtra;
import com.jojo.mod.entity.ai.social.NpcEventCoordinator;
import com.mojang.datafixers.util.Pair;
import java.util.List;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.behavior.EntityTracker;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.MemoryStatus;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.phys.Vec3;
import net.tslat.smartbrainlib.api.core.behaviour.ExtendedBehaviour;
import net.tslat.smartbrainlib.util.BrainUtils;

/**
 * High-priority Steel Ball Run race reaction: steps aside to a safe trackside distance,
 * tracks racers/leaders with gaze, cheers, and emits contextual dialogue based on racer state & NPC role.
 */
public class SbrRaceReactionBehaviour<E extends AbstractSmartNpcEntity> extends ExtendedBehaviour<E> {
   private int cheerTimer = 0;

   public SbrRaceReactionBehaviour() {
      this.runFor(entity -> 120);
      this.cooldownFor(entity -> 10);
   }

   @Override
   protected List<Pair<MemoryModuleType<?>, MemoryStatus>> getMemoryRequirements() {
      return ImmutableList.of(
         Pair.of(ModSmartBrainRegistry.NEARBY_SBR_RACER.get(), MemoryStatus.REGISTERED),
         Pair.of(ModSmartBrainRegistry.SBR_RACE_LEADER.get(), MemoryStatus.REGISTERED),
         Pair.of(MemoryModuleType.WALK_TARGET, MemoryStatus.REGISTERED),
         Pair.of(MemoryModuleType.LOOK_TARGET, MemoryStatus.REGISTERED)
      );
   }

   @Override
   protected boolean checkExtraStartConditions(ServerLevel level, E entity) {
      if (entity.isCinematicFrozen() || entity.isConversingWithPlayer() || entity.isHostileToPlayers() || entity.getTarget() != null || entity.isBusyWithCompanion()) {
         return false;
      }
      LivingEntity racer = BrainUtils.getMemory(entity, ModSmartBrainRegistry.NEARBY_SBR_RACER.get());
      if (racer != null && racer.isAlive() && entity.distanceToSqr(racer) <= 900.0) {
         return true;
      }
      return entity.isRaceCheerForced();
   }

   @Override
   protected boolean shouldKeepRunning(E entity) {
      if (entity.isCinematicFrozen() || entity.isConversingWithPlayer() || entity.isHostileToPlayers() || entity.getTarget() != null || entity.isBusyWithCompanion()) {
         return false;
      }
      LivingEntity racer = BrainUtils.getMemory(entity, ModSmartBrainRegistry.NEARBY_SBR_RACER.get());
      return (racer != null && racer.isAlive() && entity.distanceToSqr(racer) <= 1024.0) || entity.isRaceCheerForced();
   }

   @Override
   protected void start(E entity) {
      NpcEventCoordinator.cancelFor(entity);
      if (entity.isSleeping()) {
         entity.stopSleeping();
      }
      this.cheerTimer = entity.getRandom().nextInt(20);
   }

   @Override
   protected void tick(E entity) {
      LivingEntity racer = BrainUtils.getMemory(entity, ModSmartBrainRegistry.NEARBY_SBR_RACER.get());
      LivingEntity leader = BrainUtils.getMemory(entity, ModSmartBrainRegistry.SBR_RACE_LEADER.get());
      if (racer == null) {
         if (entity.level() instanceof ServerLevel sl) {
            racer = sl.getNearestPlayer(entity, 32.0);
         }
         if (racer == null) {
            return;
         }
      }

      LivingEntity lookTarget = (leader != null && leader.isAlive() && entity.distanceToSqr(leader) <= 900.0) ? leader : racer;
      BrainUtils.setMemory(entity, MemoryModuleType.LOOK_TARGET, new EntityTracker(lookTarget, true));

      // Keep a safe viewing distance beside the track without blocking riders.
      double distSq = entity.distanceToSqr(racer);
      Vec3 toNpc = entity.position().subtract(racer.position());
      Vec3 flatToNpc = new Vec3(toNpc.x, 0.0, toNpc.z);
      Vec3 vel = racer.getDeltaMovement();
      Vec3 flatVel = new Vec3(vel.x, 0.0, vel.z);

      if (distSq < 20.25) {
         // Too close to the galloping path -> step back perpendicular or away.
         Vec3 sideDir;
         if (flatVel.lengthSqr() > 0.002) {
            Vec3 right = new Vec3(-flatVel.z, 0.0, flatVel.x).normalize();
            double sideSign = flatToNpc.dot(right) >= 0.0 ? 1.0 : -1.0;
            sideDir = right.scale(sideSign);
         } else {
            sideDir = flatToNpc.lengthSqr() > 0.01 ? flatToNpc.normalize() : new Vec3(1.0, 0.0, 0.0);
         }
         Vec3 safePos = racer.position().add(sideDir.scale(6.8));
         BrainUtils.setMemory(entity, MemoryModuleType.WALK_TARGET, new WalkTarget(safePos, 1.12F, 1));
      } else if (distSq > 132.25) {
         // Approach within comfortable trackside viewing range (7 blocks offset from the racer).
         Vec3 sideDir;
         if (flatVel.lengthSqr() > 0.002) {
            Vec3 right = new Vec3(-flatVel.z, 0.0, flatVel.x).normalize();
            double sideSign = flatToNpc.dot(right) >= 0.0 ? 1.0 : -1.0;
            sideDir = right.scale(sideSign);
         } else {
            sideDir = flatToNpc.lengthSqr() > 0.01 ? flatToNpc.normalize() : new Vec3(1.0, 0.0, 0.0);
         }
         Vec3 viewSpot = racer.position().add(sideDir.scale(7.2));
         BrainUtils.setMemory(entity, MemoryModuleType.WALK_TARGET, new WalkTarget(viewSpot, 1.05F, 2));
      } else {
         BrainUtils.clearMemory(entity, MemoryModuleType.WALK_TARGET);
      }

      this.cheerTimer--;
      if (this.cheerTimer <= 0) {
         this.cheerTimer = 26 + entity.getRandom().nextInt(24);
         if (entity.onGround()) {
            entity.getJumpControl().jump();
         }
         entity.swing(InteractionHand.MAIN_HAND, true);
         if (entity.level() instanceof ServerLevel sl) {
            sl.sendParticles(ParticleTypes.HAPPY_VILLAGER, entity.getX(), entity.getY() + 1.9, entity.getZ(), 2, 0.25, 0.25, 0.25, 0.01);
         }

         if (entity.getRaceReactCooldown() <= 0) {
            entity.setRaceReactCooldown(95 + entity.getRandom().nextInt(45));
            boolean isLeader = leader != null && leader == lookTarget;
            boolean lowHp = lookTarget.getHealth() < lookTarget.getMaxHealth() * 0.40F;
            boolean mounted = lookTarget.getVehicle() instanceof AbstractHorse;
            String line = NpcDialogueBankExtra.randomRaceReaction(entity.getRandom(), entity, isLeader, lowHp, mounted);
            entity.speakSmartLine(line, 90, false);
         }
      }
   }
}
