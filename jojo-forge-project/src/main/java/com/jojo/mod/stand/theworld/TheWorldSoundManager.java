package com.jojo.mod.stand.theworld;

import com.jojo.mod.network.ModNetwork;
import com.jojo.mod.registry.ModSounds;
import com.jojo.mod.stand.StandActionState;
import com.jojo.mod.stand.StandManager;
import com.jojo.mod.stand.entity.AbstractStandEntity;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.registries.RegistryObject;

public final class TheWorldSoundManager {
   private static final float DEFAULT_PITCH = 1.0F;
   private static final float SUMMON_VOLUME = 0.52F;
   private static final float BASIC_ATTACK_1_VOLUME = 0.34F;
   private static final float BASIC_ATTACK_2_VOLUME = 0.31F;
   private static final float BASIC_ATTACK_3_VOLUME = 0.27F;
   private static final float BASIC_ATTACK_4_VOLUME = 0.35F;
   private static final float BASIC_ATTACK_5_VOLUME = 0.38F;
   private static final float TELEPORT_VOLUME = 0.25F;
   private static final float CHECKMATE_READY_VOLUME = 0.23F;
   private static final float CHECKMATE_TIME_STOP_VOLUME = 0.28F;
   private static final float CHECKMATE_KNIVES_VOLUME = 0.95F;
   private static final float PUNCH_RUSH_VOLUME = 0.53F;
   private static final float KICK_RUSH_VOLUME = 0.58F;
   private static final float TIME_STOP_PRESS_VOLUME = 0.33F;
   private static final float TIME_STOP_HOLD_VOLUME = 1.0F;
   private static final float TIME_STOP_VOLUME = 0.9F;
   private static final float TIME_STOP_CLOCK_VOLUME = 1.0F;
   private static final float TIME_RESUME_VOLUME = 1.0F;
   private static final float STRONG_ATTACK_VOLUME = 0.45F;
   private static final float TIME_STOP_KNIVES_VOLUME = 0.95F;
   private static final float ROAD_ROLLER_VOLUME = 0.95F;
   private static final double ROAD_ROLLER_RADIUS = 192.0;

   private TheWorldSoundManager() {
   }

   public static void playSummon(ServerPlayer player) {
      playUninterrupted(player, ModSounds.THE_WORLD_SUMMON, 0.52F);
   }

   public static void playBasicAttack(ServerPlayer player, StandActionState action) {
      if (action != null) {
         RegistryObject<SoundEvent> sound;
         float volume;
         switch (action) {
            case ATTACK_1:
               sound = ModSounds.THE_WORLD_BASIC_ATTACK_1;
               volume = 0.34F;
               break;
            case ATTACK_2:
               sound = ModSounds.THE_WORLD_BASIC_ATTACK_2;
               volume = 0.31F;
               break;
            case ATTACK_3:
               sound = ModSounds.THE_WORLD_BASIC_ATTACK_3;
               volume = 0.27F;
               break;
            case ATTACK_4:
               sound = ModSounds.THE_WORLD_BASIC_ATTACK_4;
               volume = 0.35F;
               break;
            case ATTACK_5:
               sound = ModSounds.THE_WORLD_BASIC_ATTACK_5;
               volume = 0.38F;
               break;
            default:
               return;
         }

         playUninterrupted(player, sound, volume);
      }
   }

   public static void playTeleport(ServerPlayer player) {
      playUninterrupted(player, ModSounds.THE_WORLD_TELEPORT, 0.25F);
   }

   public static void playCheckmateReady(ServerPlayer player) {
      playUninterrupted(player, ModSounds.THE_WORLD_CHECKMATE_READY, 0.23F);
   }

   public static void playCheckmateTimeStop(ServerPlayer player) {
      playUninterrupted(player, ModSounds.THE_WORLD_CHECKMATE_TIME_STOP, 0.28F);
   }

   public static void playCheckmateKnives(ServerPlayer player) {
      playUninterrupted(player, ModSounds.THE_WORLD_CHECKMATE_KNIVES, 0.95F);
   }

   public static void startRush(ServerPlayer player, int rushType) {
      if (rushType == 1) {
         startControlled(player, ModSounds.THE_WORLD_PUNCH_RUSH, 0.53F);
      } else if (rushType == 2) {
         startControlled(player, ModSounds.THE_WORLD_KICK_RUSH, 0.58F);
      }
   }

   public static void stopRush(ServerPlayer player, int rushType) {
      if (rushType == 1) {
         stopControlled(player, ModSounds.THE_WORLD_PUNCH_RUSH, 0.53F);
      } else if (rushType == 2) {
         stopControlled(player, ModSounds.THE_WORLD_KICK_RUSH, 0.58F);
      }
   }

   public static void playTimeStopPress(ServerPlayer player) {
      playUninterrupted(player, ModSounds.THE_WORLD_TIME_STOP_PRESS, 0.33F);
   }

   public static void startTimeStopHold(ServerPlayer player) {
      startControlled(player, ModSounds.THE_WORLD_TIME_STOP_HOLD, 1.0F);
   }

   public static void stopTimeStopHold(ServerPlayer player) {
      stopControlled(player, ModSounds.THE_WORLD_TIME_STOP_HOLD, 1.0F);
   }

   public static void playTimeStop(ServerPlayer player) {
      playUninterrupted(player, ModSounds.THE_WORLD_TIME_STOP, 0.9F);
   }

   public static void playTimeStopClock(ServerPlayer player) {
      playUninterrupted(player, ModSounds.THE_WORLD_TIME_STOP_CLOCK, 1.0F);
   }

   public static void playTimeResume(ServerPlayer player) {
      playUninterrupted(player, ModSounds.THE_WORLD_TIME_RESUME, 1.0F);
   }

   public static void playStrongAttack(ServerPlayer player) {
      playUninterrupted(player, ModSounds.THE_WORLD_STRONG_ATTACK, 0.45F);
   }

   public static void playTimeStopKnives(ServerPlayer player) {
      playUninterrupted(player, ModSounds.THE_WORLD_TIME_STOP_KNIVES, 0.95F);
   }

   public static void playRoadRoller(ServerPlayer player) {
      if (player != null) {
         ModNetwork.sendTuskFlatSoundNear(
            player.serverLevel(), player.position(), player.getId(), id(ModSounds.THE_WORLD_ROAD_ROLLER), (byte)0, 0.95F, 1.0F, 192.0, player
         );
      }
   }

   private static void playUninterrupted(ServerPlayer player, RegistryObject<SoundEvent> sound, float volume) {
      if (player != null && sound != null) {
         ModNetwork.sendTuskSoundToTracking(player, followingSource(player), id(sound), (byte)0, volume, 1.0F);
      }
   }

   private static void startControlled(ServerPlayer player, RegistryObject<SoundEvent> sound, float volume) {
      if (player != null && sound != null) {
         ModNetwork.sendTuskSoundToTracking(player, followingSource(player), id(sound), (byte)2, volume, 1.0F);
      }
   }

   private static void stopControlled(ServerPlayer player, RegistryObject<SoundEvent> sound, float volume) {
      if (player != null && sound != null) {
         ModNetwork.sendTuskFlatSoundToLevel(player.serverLevel(), player.getId(), id(sound), (byte)3, volume, 1.0F);
      }
   }

   private static Entity followingSource(ServerPlayer player) {
      AbstractStandEntity stand = StandManager.findOwnedStand(player);
      return (Entity)(stand == null ? player : stand);
   }

   private static ResourceLocation id(RegistryObject<SoundEvent> sound) {
      return sound.getId();
   }
}
