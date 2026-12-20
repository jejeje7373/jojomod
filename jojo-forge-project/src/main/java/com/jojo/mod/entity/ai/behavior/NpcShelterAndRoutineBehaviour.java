package com.jojo.mod.entity.ai.behavior;

import com.google.common.collect.ImmutableList;
import com.jojo.mod.entity.ai.AbstractSmartNpcEntity;
import com.jojo.mod.entity.ai.ModSmartBrainRegistry;
import com.jojo.mod.entity.ai.sensor.NpcEnvironmentSensor;
import com.jojo.mod.mob.HabitantEntity;
import com.jojo.mod.mob.HabitantRole;
import com.jojo.mod.registry.ModItems;
import com.mojang.datafixers.util.Pair;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.MemoryStatus;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.tslat.smartbrainlib.api.core.behaviour.ExtendedBehaviour;
import net.tslat.smartbrainlib.util.BrainUtils;

/**
 * Unified day/night routine and weather/night shelter behaviour for Habitantes, Yefri, Fuko, and Silas.
 * Preserves Habitante work tools, guard night watch, and bed sleeping while guiding all NPCs to shelter during rain/night.
 */
public class NpcShelterAndRoutineBehaviour<E extends AbstractSmartNpcEntity> extends ExtendedBehaviour<E> {
   private int repathTimer = 0;
   private int bedScanCooldown = 0;
   private boolean equippedWorkTool = false;

   public NpcShelterAndRoutineBehaviour() {
      this.runFor(entity -> 140);
      this.cooldownFor(entity -> 5);
   }

   @Override
   protected List<Pair<MemoryModuleType<?>, MemoryStatus>> getMemoryRequirements() {
      return ImmutableList.of(
         Pair.of(ModSmartBrainRegistry.SEEK_SHELTER.get(), MemoryStatus.REGISTERED),
         Pair.of(ModSmartBrainRegistry.SOCIAL_PARTNER.get(), MemoryStatus.REGISTERED),
         Pair.of(ModSmartBrainRegistry.ACTIVE_MICRO_EVENT.get(), MemoryStatus.REGISTERED),
         Pair.of(ModSmartBrainRegistry.NEARBY_SBR_RACER.get(), MemoryStatus.REGISTERED),
         Pair.of(MemoryModuleType.WALK_TARGET, MemoryStatus.REGISTERED)
      );
   }

   @Override
   protected boolean checkExtraStartConditions(ServerLevel level, E entity) {
      if (entity.isCinematicFrozen() || entity.isConversingWithPlayer() || entity.isHostileToPlayers() || entity.getTarget() != null || entity.isBusyWithCompanion()) {
         return false;
      }
      if (entity.isRaceCheerForced() || BrainUtils.hasMemory(entity, ModSmartBrainRegistry.NEARBY_SBR_RACER.get())
         || BrainUtils.hasMemory(entity, ModSmartBrainRegistry.SOCIAL_PARTNER.get())
         || BrainUtils.hasMemory(entity, ModSmartBrainRegistry.ACTIVE_MICRO_EVENT.get())) {
         return false;
      }
      if (entity instanceof HabitantEntity) {
         return true;
      }
      boolean needShelter = Boolean.TRUE.equals(BrainUtils.getMemory(entity, ModSmartBrainRegistry.SEEK_SHELTER.get()));
      BlockPos home = entity.getHomePos();
      return needShelter || (home != null && entity.blockPosition().distSqr(home) > 484.0);
   }

   @Override
   protected boolean shouldKeepRunning(E entity) {
      if (entity.isCinematicFrozen() || entity.isConversingWithPlayer() || entity.isHostileToPlayers() || entity.getTarget() != null || entity.isBusyWithCompanion()) {
         return false;
      }
      if (entity.isRaceCheerForced() || BrainUtils.hasMemory(entity, ModSmartBrainRegistry.NEARBY_SBR_RACER.get())
         || BrainUtils.hasMemory(entity, ModSmartBrainRegistry.SOCIAL_PARTNER.get())
         || BrainUtils.hasMemory(entity, ModSmartBrainRegistry.ACTIVE_MICRO_EVENT.get())) {
         return false;
      }
      return true;
   }

   @Override
   protected void tick(E entity) {
      if (this.repathTimer > 0) {
         this.repathTimer--;
      }
      if (this.bedScanCooldown > 0) {
         this.bedScanCooldown--;
      }

      long dayTime = entity.level().getDayTime() % 24000L;
      boolean isNight = dayTime >= 12500L && dayTime <= 23500L;
      boolean raining = entity.level() instanceof ServerLevel sl && NpcEnvironmentSensor.hasVisibleRain(sl, entity.blockPosition());
      boolean thundering = entity.level() instanceof ServerLevel sl && NpcEnvironmentSensor.hasVisibleStorm(sl, entity.blockPosition());

      if (entity instanceof HabitantEntity hab) {
         this.tickHabitantRoutine(hab, dayTime, isNight, raining, thundering);
      } else {
         this.tickHeroShelterReturn(entity, isNight || raining || thundering);
      }
   }

   private void tickHeroShelterReturn(E entity, boolean shelteredMode) {
      BlockPos home = entity.getHomePos() != null ? entity.getHomePos() : entity.blockPosition();
      double maxDistSq = shelteredMode ? 12.0 : 400.0;
      if (entity.blockPosition().distSqr(home) > maxDistSq && this.repathTimer <= 0) {
         this.repathTimer = 30;
         BrainUtils.setMemory(entity, MemoryModuleType.WALK_TARGET, new WalkTarget(home, shelteredMode ? 1.02F : 0.88F, 2));
      }
   }

   private void tickHabitantRoutine(HabitantEntity hab, long dayTime, boolean isNight, boolean raining, boolean thundering) {
      if (hab.hasBuildingStation()) {
         this.tickBuildingStaffRoutine(hab, dayTime, isNight, raining, thundering);
         return;
      }

      if (!hab.getRole().isLawEnforcement() && hab.getSaloonPos() != null && hab.isSaloonHappyHour()) {
         this.tickSaloonVisit(hab, hab.getSaloonPos());
         return;
      }

      if (isNight) {
         if (hab.getRole().prefersNightWatch() && !thundering) {
            if (hab.isSleeping()) {
               hab.stopSleeping();
            }
            this.equipToolIfNeeded(hab, true);
            BlockPos watchCenter = hab.getGatherPos() != null ? hab.getGatherPos() : hab.blockPosition();
            this.patrolNear(hab, watchCenter, 12, 0.88F);
         } else {
            this.equipToolIfNeeded(hab, false);
            if (!hab.isSleeping()) {
               BlockPos bedPos = this.bedScanCooldown <= 0 ? this.findNearestFreeBed(hab, 14) : null;
               if (this.bedScanCooldown <= 0) {
                  this.bedScanCooldown = 40;
               }
               BlockPos targetHome = bedPos != null ? bedPos : (hab.getHomePos() != null ? hab.getHomePos() : hab.blockPosition());
               double distSqr = hab.blockPosition().distSqr(targetHome);
               if (bedPos != null && distSqr <= 4.5) {
                  BrainUtils.clearMemory(hab, MemoryModuleType.WALK_TARGET);
                  hab.getNavigation().stop();
                  hab.startSleeping(bedPos);
               } else if (this.repathTimer <= 0 && distSqr > 4.0) {
                  this.repathTimer = 25;
                  BrainUtils.setMemory(hab, MemoryModuleType.WALK_TARGET, new WalkTarget(targetHome, 0.94F, 1));
               }
            }
         }
         return;
      }

      if (hab.isSleeping()) {
         hab.stopSleeping();
      }

      if (raining || thundering) {
         this.equipToolIfNeeded(hab, false);
         BlockPos shelter = hab.getHomePos() != null ? hab.getHomePos() : hab.blockPosition();
         if (hab.blockPosition().distSqr(shelter) > 9.0 && this.repathTimer <= 0) {
            this.repathTimer = 30;
            BrainUtils.setMemory(hab, MemoryModuleType.WALK_TARGET, new WalkTarget(shelter, 1.02F, 2));
         }
         return;
      }

      if (dayTime >= 2000L && dayTime < 9000L) {
         this.equipToolIfNeeded(hab, true);
         BlockPos work = hab.getWorkPos() != null ? hab.getWorkPos() : hab.blockPosition();
         this.patrolNear(hab, work, 10, 0.84F);
      } else {
         this.equipToolIfNeeded(hab, dayTime >= 9000L && hab.getRole() == HabitantRole.MUSICIAN);
         BlockPos gather = hab.getGatherPos() != null ? hab.getGatherPos() : hab.blockPosition();
         this.patrolNear(hab, gather, 11, 0.82F);
      }
   }

   private void tickSaloonVisit(HabitantEntity hab, BlockPos saloon) {
      if (hab.isSleeping()) {
         hab.stopSleeping();
      }
      double distSq = hab.blockPosition().distSqr(saloon);
      if (distSq > 25.0) {
         if (this.repathTimer <= 0) {
            this.repathTimer = 35;
            BrainUtils.setMemory(hab, MemoryModuleType.WALK_TARGET, new WalkTarget(saloon, 0.90F, 2));
         }
      } else {
         hab.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(ModItems.BEER.get()));
         hab.setDropChance(EquipmentSlot.MAINHAND, 0.0F);
         this.equippedWorkTool = false;
         if (!hab.isDancing() && !hab.isDrinking() && this.repathTimer <= 0) {
            int roll = hab.getRandom().nextInt(10);
            if (roll <= 4) {
               hab.setDancing(true, 120 + hab.getRandom().nextInt(100));
               this.repathTimer = 100;
            } else if (roll <= 7) {
               hab.setDrinking(true, 70 + hab.getRandom().nextInt(50));
               this.repathTimer = 70;
            } else {
               this.patrolNear(hab, saloon, 3, 0.72F);
            }
         }
      }
   }

   private void tickBuildingStaffRoutine(HabitantEntity hab, long dayTime, boolean isNight, boolean raining, boolean thundering) {
      if (hab.isBuildingAttendant()) {
         return;
      }
      if (!"saloon".equals(hab.getBuildingStation()) && hab.getSaloonPos() != null && hab.isSaloonHappyHour()) {
         this.tickSaloonVisit(hab, hab.getSaloonPos());
         return;
      }

      if (hab.isSleeping()) {
         hab.stopSleeping();
      }
      this.equipToolIfNeeded(hab, true);
      BlockPos station = hab.getWorkPos() != null ? hab.getWorkPos() : (hab.getHomePos() != null ? hab.getHomePos() : hab.blockPosition());
      double distSq = hab.blockPosition().distSqr(station);
      if (distSq > 2.25) {
         if (this.repathTimer <= 0) {
            this.repathTimer = 20;
            BrainUtils.setMemory(hab, MemoryModuleType.WALK_TARGET, new WalkTarget(station, 0.85F, 0));
         }
      } else {
         BrainUtils.clearMemory(hab, MemoryModuleType.WALK_TARGET);
         hab.getNavigation().stop();
      }
   }

   private void equipToolIfNeeded(HabitantEntity hab, boolean equip) {
      if (hab.isSecretEnemy() || (hab.hasLoreProfile() && !hab.hasBuildingStation())) {
         return;
      }
      if (equip && !this.equippedWorkTool) {
         ItemStack tool = hab.getRole().createWorkTool();
         hab.setItemSlot(EquipmentSlot.MAINHAND, tool);
         hab.setDropChance(EquipmentSlot.MAINHAND, 0.0F);
         this.equippedWorkTool = true;
      } else if (!equip && this.equippedWorkTool) {
         hab.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
         this.equippedWorkTool = false;
      }
   }

   private void patrolNear(HabitantEntity hab, BlockPos center, int radius, float speed) {
      if (this.repathTimer > 0) {
         return;
      }
      if (hab.blockPosition().distSqr(center) > (double)(radius * radius) || (!BrainUtils.hasMemory(hab, MemoryModuleType.WALK_TARGET) && hab.getNavigation().isDone())) {
         this.repathTimer = 50 + hab.getRandom().nextInt(50);
         int ox = hab.getRandom().nextInt(radius * 2 + 1) - radius;
         int oz = hab.getRandom().nextInt(radius * 2 + 1) - radius;
         BlockPos dest = new BlockPos(center.getX() + ox, center.getY(), center.getZ() + oz);
         BrainUtils.setMemory(hab, MemoryModuleType.WALK_TARGET, new WalkTarget(dest, speed, 1));
      }
   }

   @Nullable
   private BlockPos findNearestFreeBed(HabitantEntity hab, int radius) {
      BlockPos origin = hab.getHomePos() != null ? hab.getHomePos() : hab.blockPosition();
      BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
      BlockPos best = null;
      double bestDist = Double.MAX_VALUE;
      for (int dx = -radius; dx <= radius; dx++) {
         for (int dz = -radius; dz <= radius; dz++) {
            for (int dy = -4; dy <= 6; dy++) {
               cursor.set(origin.getX() + dx, origin.getY() + dy, origin.getZ() + dz);
               BlockState state = hab.level().getBlockState(cursor);
               if (state.getBlock() instanceof BedBlock
                  && state.hasProperty(BedBlock.PART)
                  && state.getValue(BedBlock.PART) == BedPart.HEAD
                  && state.hasProperty(BedBlock.OCCUPIED)
                  && !state.getValue(BedBlock.OCCUPIED)) {
                  double d = hab.blockPosition().distSqr(cursor);
                  if (d < bestDist) {
                     bestDist = d;
                     best = cursor.immutable();
                  }
               }
            }
         }
      }
      return best;
   }
}
