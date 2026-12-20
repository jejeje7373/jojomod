package com.jojo.mod.entity.ai.social;

import com.google.common.collect.ImmutableList;
import com.jojo.mod.entity.ai.AbstractSmartNpcEntity;
import com.jojo.mod.entity.ai.ModSmartBrainRegistry;
import java.util.List;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.sensing.SensorType;
import net.tslat.smartbrainlib.api.core.sensor.ExtendedSensor;
import net.tslat.smartbrainlib.util.BrainUtils;

/**
 * Lightweight SmartBrainLib sensor maintaining social memory integrity and skipping checks when no player is within 32 blocks.
 */
public class NpcSocialSensor<E extends AbstractSmartNpcEntity> extends ExtendedSensor<E> {
   public NpcSocialSensor() {
      this.setScanRate(entity -> 30);
   }

   @Override
   public List<MemoryModuleType<?>> memoriesUsed() {
      return ImmutableList.of(
         ModSmartBrainRegistry.SOCIAL_PARTNER.get(),
         ModSmartBrainRegistry.ACTIVE_MICRO_EVENT.get(),
         ModSmartBrainRegistry.SOCIAL_COOLDOWN.get(),
         ModSmartBrainRegistry.NEARBY_SMART_NPCS.get()
      );
   }

   @Override
   public SensorType<? extends ExtendedSensor<?>> type() {
      return ModSmartBrainRegistry.NPC_SOCIAL_SENSOR.get();
   }

   @Override
   protected void doTick(ServerLevel level, E entity) {
      if (!NpcEventCoordinator.hasPlayerWithin(level, entity.position(), NpcEventCoordinator.PLAYER_ACTIVATION_RADIUS)) {
         return;
      }
      if (BrainUtils.hasMemory(entity, ModSmartBrainRegistry.ACTIVE_MICRO_EVENT.get()) && !NpcEventCoordinator.isLocked(entity)) {
         BrainUtils.clearMemory(entity, ModSmartBrainRegistry.ACTIVE_MICRO_EVENT.get());
         BrainUtils.clearMemory(entity, ModSmartBrainRegistry.SOCIAL_PARTNER.get());
      }
   }
}
