package com.jojo.mod.entity.ai.sensor;

import com.google.common.collect.ImmutableList;
import com.jojo.mod.entity.ai.AbstractSmartNpcEntity;
import com.jojo.mod.entity.ai.ModSmartBrainRegistry;
import com.jojo.mod.mob.GyroZeppeliEntity;
import com.jojo.mod.mob.HabitantEntity;
import com.jojo.mod.mob.SbrRaceManager;
import java.util.List;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.sensing.SensorType;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.tslat.smartbrainlib.api.core.sensor.ExtendedSensor;
import net.tslat.smartbrainlib.util.BrainUtils;

/**
 * Detects Steel Ball Run racers (racing players, Diego racer, mounted Gyro) within range
 * and updates NEARBY_SBR_RACER and SBR_RACE_LEADER memories.
 */
public class NearbyRacerSensor<E extends AbstractSmartNpcEntity> extends ExtendedSensor<E> {
   private double radius = 28.0;

   public NearbyRacerSensor() {
      this.setScanRate(entity -> 20);
   }

   public NearbyRacerSensor<E> setRadius(double radius) {
      this.radius = Math.max(8.0, radius);
      return this;
   }

   @Override
   public List<MemoryModuleType<?>> memoriesUsed() {
      return ImmutableList.of(
         ModSmartBrainRegistry.NEARBY_SBR_RACER.get(),
         ModSmartBrainRegistry.SBR_RACE_LEADER.get()
      );
   }

   @Override
   public SensorType<? extends ExtendedSensor<?>> type() {
      return ModSmartBrainRegistry.NEARBY_RACER_SENSOR.get();
   }

   @Override
   protected void doTick(ServerLevel level, E entity) {
      if (entity.isCinematicFrozen() || entity.isHostileToPlayers()) {
         BrainUtils.clearMemory(entity, ModSmartBrainRegistry.NEARBY_SBR_RACER.get());
         BrainUtils.clearMemory(entity, ModSmartBrainRegistry.SBR_RACE_LEADER.get());
         return;
      }

      boolean activeRaceNearby = SbrRaceManager.isAnyRaceActiveNearby(level, entity.position(), 120.0);
      List<LivingEntity> candidates = level.getEntitiesOfClass(
         LivingEntity.class,
         entity.getBoundingBox().inflate(this.radius, 12.0, this.radius),
         target -> {
            if (target == null || target == entity || !target.isAlive() || target.isSpectator()) {
               return false;
            }
            if (target instanceof ServerPlayer sp) {
               if (SbrRaceManager.isPlayerRacing(sp)) {
                  return true;
               }
               if (sp.getVehicle() instanceof AbstractHorse && (activeRaceNearby || entity.isRaceCheerForced())) {
                  return true;
               }
               return false;
            }
            if (target instanceof HabitantEntity hab && hab.isDiegoRacer()) {
               return true;
            }
            return target instanceof GyroZeppeliEntity gyro && gyro.isPassenger() && (activeRaceNearby || entity.isRaceCheerForced());
         }
      );

      if (candidates.isEmpty()) {
         BrainUtils.clearMemory(entity, ModSmartBrainRegistry.NEARBY_SBR_RACER.get());
         BrainUtils.clearMemory(entity, ModSmartBrainRegistry.SBR_RACE_LEADER.get());
         return;
      }

      LivingEntity nearestRacer = null;
      double nearestDistSq = Double.MAX_VALUE;
      LivingEntity leader = null;

      for (LivingEntity racer : candidates) {
         double dSq = entity.distanceToSqr(racer);
         if (dSq < nearestDistSq) {
            nearestDistSq = dSq;
            nearestRacer = racer;
         }
         if (racer instanceof ServerPlayer sp && SbrRaceManager.isPlayerRaceLeader(sp)) {
            leader = sp;
         } else if (leader == null && racer instanceof HabitantEntity hab && hab.isDiegoRacer()) {
            leader = hab;
         }
      }

      if (leader == null) {
         leader = nearestRacer;
      }

      String leaderName = "";
      if (leader instanceof ServerPlayer sp) {
         leaderName = sp.getName().getString();
      } else if (leader instanceof HabitantEntity hab && hab.isDiegoRacer()) {
         leaderName = "Diego Brando";
      } else if (leader instanceof GyroZeppeliEntity) {
         leaderName = "Gyro Zeppeli";
      }
      entity.recordRacerSeen(level.getGameTime(), leaderName);

      BrainUtils.setMemory(entity, ModSmartBrainRegistry.NEARBY_SBR_RACER.get(), nearestRacer);
      BrainUtils.setMemory(entity, ModSmartBrainRegistry.SBR_RACE_LEADER.get(), leader);
   }
}
