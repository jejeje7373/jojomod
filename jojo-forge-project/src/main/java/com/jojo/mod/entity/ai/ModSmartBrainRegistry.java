package com.jojo.mod.entity.ai;

import com.jojo.mod.JojoMod;
import com.jojo.mod.entity.ai.sensor.NearbyRacerSensor;
import com.jojo.mod.entity.ai.sensor.NpcEnvironmentSensor;
import com.jojo.mod.entity.ai.social.ActiveMicroEventState;
import com.jojo.mod.entity.ai.social.NpcSocialSensor;
import java.util.List;
import java.util.Optional;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.sensing.SensorType;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/**
 * Registers custom SmartBrainLib MemoryModuleTypes and SensorTypes for JoJo smart NPCs.
 */
public final class ModSmartBrainRegistry {
   public static final DeferredRegister<MemoryModuleType<?>> MEMORY_MODULES =
      DeferredRegister.create(ForgeRegistries.MEMORY_MODULE_TYPES, JojoMod.MOD_ID);
   public static final DeferredRegister<SensorType<?>> SENSOR_TYPES =
      DeferredRegister.create(ForgeRegistries.SENSOR_TYPES, JojoMod.MOD_ID);

   public static final RegistryObject<MemoryModuleType<LivingEntity>> NEARBY_SBR_RACER =
      MEMORY_MODULES.register("nearby_sbr_racer", () -> new MemoryModuleType<>(Optional.empty()));

   public static final RegistryObject<MemoryModuleType<LivingEntity>> SBR_RACE_LEADER =
      MEMORY_MODULES.register("sbr_race_leader", () -> new MemoryModuleType<>(Optional.empty()));

   public static final RegistryObject<MemoryModuleType<List<AbstractSmartNpcEntity>>> NEARBY_SMART_NPCS =
      MEMORY_MODULES.register("nearby_smart_npcs", () -> new MemoryModuleType<>(Optional.empty()));

   public static final RegistryObject<MemoryModuleType<AbstractSmartNpcEntity>> SOCIAL_PARTNER =
      MEMORY_MODULES.register("social_partner", () -> new MemoryModuleType<>(Optional.empty()));

   public static final RegistryObject<MemoryModuleType<ActiveMicroEventState>> ACTIVE_MICRO_EVENT =
      MEMORY_MODULES.register("active_micro_event", () -> new MemoryModuleType<>(Optional.empty()));

   public static final RegistryObject<MemoryModuleType<Long>> SOCIAL_COOLDOWN =
      MEMORY_MODULES.register("social_cooldown", () -> new MemoryModuleType<>(Optional.empty()));

   public static final RegistryObject<MemoryModuleType<LivingEntity>> NEARBY_DANGER =
      MEMORY_MODULES.register("nearby_danger", () -> new MemoryModuleType<>(Optional.empty()));

   public static final RegistryObject<MemoryModuleType<Player>> LOW_REP_PLAYER =
      MEMORY_MODULES.register("low_rep_player", () -> new MemoryModuleType<>(Optional.empty()));

   public static final RegistryObject<MemoryModuleType<Boolean>> SEEK_SHELTER =
      MEMORY_MODULES.register("seek_shelter", () -> new MemoryModuleType<>(Optional.empty()));

   public static final RegistryObject<MemoryModuleType<Player>> CONVERSING_WITH_PLAYER =
      MEMORY_MODULES.register("conversing_with_player", () -> new MemoryModuleType<>(Optional.empty()));

   public static final RegistryObject<SensorType<NearbyRacerSensor<?>>> NEARBY_RACER_SENSOR =
      SENSOR_TYPES.register("nearby_racer_sensor", () -> new SensorType<>(NearbyRacerSensor::new));

   public static final RegistryObject<SensorType<NpcEnvironmentSensor<?>>> NPC_ENVIRONMENT_SENSOR =
      SENSOR_TYPES.register("npc_environment_sensor", () -> new SensorType<>(NpcEnvironmentSensor::new));

   public static final RegistryObject<SensorType<NpcSocialSensor<?>>> NPC_SOCIAL_SENSOR =
      SENSOR_TYPES.register("npc_social_sensor", () -> new SensorType<>(NpcSocialSensor::new));

   private ModSmartBrainRegistry() {
   }

   public static void register(IEventBus modEventBus) {
      MEMORY_MODULES.register(modEventBus);
      SENSOR_TYPES.register(modEventBus);
   }
}
