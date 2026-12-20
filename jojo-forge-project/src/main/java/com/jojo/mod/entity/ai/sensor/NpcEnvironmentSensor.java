package com.jojo.mod.entity.ai.sensor;

import com.google.common.collect.ImmutableList;
import com.jojo.mod.entity.ai.AbstractSmartNpcEntity;
import com.jojo.mod.entity.ai.ModSmartBrainRegistry;
import com.jojo.mod.mob.DioBossEntity;
import com.jojo.mod.mob.HabitantDialogueBank;
import com.jojo.mod.mob.HabitantEntity;
import com.jojo.mod.mob.HabitantRole;
import com.jojo.mod.mob.HumanStandUserEntity;
import com.jojo.mod.mob.YefriEntity;
import com.jojo.mod.stand.entity.AbstractStandEntity;
import java.util.List;
import net.arna.jcraft.api.stand.StandEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.sensing.SensorType;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.biome.Biome;
import net.tslat.smartbrainlib.api.core.sensor.ExtendedSensor;
import net.tslat.smartbrainlib.util.BrainUtils;

/**
 * Senses nearby smart NPCs, nearby threats, low-reputation players, weather, and day/night cycle.
 */
public class NpcEnvironmentSensor<E extends AbstractSmartNpcEntity> extends ExtendedSensor<E> {
   public NpcEnvironmentSensor() {
      this.setScanRate(entity -> 40);
   }

   @Override
   public List<MemoryModuleType<?>> memoriesUsed() {
      return ImmutableList.of(
         ModSmartBrainRegistry.NEARBY_SMART_NPCS.get(),
         ModSmartBrainRegistry.NEARBY_DANGER.get(),
         ModSmartBrainRegistry.LOW_REP_PLAYER.get(),
         ModSmartBrainRegistry.SEEK_SHELTER.get()
      );
   }

   @Override
   public SensorType<? extends ExtendedSensor<?>> type() {
      return ModSmartBrainRegistry.NPC_ENVIRONMENT_SENSOR.get();
   }

   @Override
   protected void doTick(ServerLevel level, E entity) {
      if (entity.isCinematicFrozen()) {
         BrainUtils.clearMemories(
            entity,
            ModSmartBrainRegistry.NEARBY_SMART_NPCS.get(),
            ModSmartBrainRegistry.NEARBY_DANGER.get(),
            ModSmartBrainRegistry.LOW_REP_PLAYER.get(),
            ModSmartBrainRegistry.SEEK_SHELTER.get()
         );
         return;
      }

      List<AbstractSmartNpcEntity> nearbyNpcs = level.getEntitiesOfClass(
         AbstractSmartNpcEntity.class,
         entity.getBoundingBox().inflate(16.0, 6.0, 16.0),
         other -> other != entity
            && other.isAlive()
            && !other.isCinematicFrozen()
            && !other.isHostileToPlayers()
            && !other.isSleeping()
      );
      if (nearbyNpcs.isEmpty()) {
         BrainUtils.clearMemory(entity, ModSmartBrainRegistry.NEARBY_SMART_NPCS.get());
      } else {
         BrainUtils.setMemory(entity, ModSmartBrainRegistry.NEARBY_SMART_NPCS.get(), nearbyNpcs);
      }

      List<LivingEntity> threats = level.getEntitiesOfClass(
         LivingEntity.class,
         entity.getBoundingBox().inflate(14.0, 6.0, 14.0),
         target -> isThreatTo(entity, target)
      );
      if (threats.isEmpty()) {
         BrainUtils.clearMemory(entity, ModSmartBrainRegistry.NEARBY_DANGER.get());
      } else {
         LivingEntity nearestThreat = threats.get(0);
         double bestDistSq = entity.distanceToSqr(nearestThreat);
         for (int i = 1; i < threats.size(); i++) {
            LivingEntity cand = threats.get(i);
            double dSq = entity.distanceToSqr(cand);
            if (dSq < bestDistSq) {
               bestDistSq = dSq;
               nearestThreat = cand;
            }
         }
         BrainUtils.setMemory(entity, ModSmartBrainRegistry.NEARBY_DANGER.get(), nearestThreat);
      }

      Player lowRepPlayer = null;
      if (!entity.isHostileToPlayers()) {
         double bestDistSq = Double.MAX_VALUE;
         for (Player player : level.getEntitiesOfClass(Player.class, entity.getBoundingBox().inflate(12.0, 6.0, 12.0))) {
            if (player.isAlive() && !player.isCreative() && !player.isSpectator() && entity.hasLowReputation(player)) {
               double dSq = entity.distanceToSqr(player);
               if (dSq < bestDistSq) {
                  bestDistSq = dSq;
                  lowRepPlayer = player;
               }
            }
         }
      }
      if (lowRepPlayer == null) {
         BrainUtils.clearMemory(entity, ModSmartBrainRegistry.LOW_REP_PLAYER.get());
      } else {
         BrainUtils.setMemory(entity, ModSmartBrainRegistry.LOW_REP_PLAYER.get(), lowRepPlayer);
      }

      boolean raining = hasVisibleRain(level, entity.blockPosition());
      boolean thundering = hasVisibleStorm(level, entity.blockPosition());
      if (entity.consumeWeatherTransitionThunder(thundering) && !entity.isSleeping() && !entity.isHostileToPlayers()) {
         if (entity instanceof HabitantEntity hab && !hab.isSecretEnemy()) {
            hab.sayReaction(HabitantDialogueBank.ReactionCategory.THUNDER, false);
         } else {
            entity.speakSmartLine(HabitantDialogueBank.randomReaction(entity.getRandom(), HabitantDialogueBank.ReactionCategory.THUNDER), 80, false);
         }
      } else if (entity.consumeWeatherTransitionRain(raining) && !entity.isSleeping() && !entity.isHostileToPlayers()) {
         if (entity instanceof HabitantEntity hab && !hab.isSecretEnemy()) {
            hab.sayReaction(HabitantDialogueBank.ReactionCategory.RAIN, false);
         } else {
            entity.speakSmartLine(HabitantDialogueBank.randomReaction(entity.getRandom(), HabitantDialogueBank.ReactionCategory.RAIN), 80, false);
         }
      }

      long dayTime = level.getDayTime() % 24000L;
      boolean isNight = dayTime >= 12500L && dayTime <= 23500L;
      boolean nightGuardAwake = entity instanceof HabitantEntity hab && hab.getRole().isLawEnforcement() && !thundering;
      boolean needShelter = (thundering || raining || (isNight && !nightGuardAwake)) && !entity.isHostileToPlayers();
      if (needShelter) {
         BrainUtils.setMemory(entity, ModSmartBrainRegistry.SEEK_SHELTER.get(), Boolean.TRUE);
      } else {
         BrainUtils.clearMemory(entity, ModSmartBrainRegistry.SEEK_SHELTER.get());
      }
   }

   public static boolean hasVisibleRain(ServerLevel level, BlockPos pos) {
      return level.isRaining() && level.getBiome(pos).value().getPrecipitationAt(pos) == Biome.Precipitation.RAIN;
   }

   public static boolean hasVisibleStorm(ServerLevel level, BlockPos pos) {
      return level.isThundering() && level.getBiome(pos).value().getPrecipitationAt(pos) == Biome.Precipitation.RAIN;
   }

   private static boolean isThreatTo(AbstractSmartNpcEntity self, LivingEntity candidate) {
      if (candidate == null || candidate == self || !candidate.isAlive()) {
         return false;
      }
      if (candidate instanceof AbstractStandEntity || candidate instanceof StandEntity) {
         return false;
      }
      if (candidate instanceof DioBossEntity) {
         return true;
      }
      if (candidate instanceof HumanStandUserEntity standUser) {
         return standUser.isSbrHunter() || standUser.getTarget() == self;
      }
      if (candidate instanceof HabitantEntity hab && hab.isSecretEnemy() && hab.isBetrayed()) {
         return true;
      }
      if (candidate instanceof YefriEntity yefri && yefri.isViolent()) {
         return true;
      }
      return candidate instanceof Monster;
   }
}
