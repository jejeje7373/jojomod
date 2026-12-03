package com.jojo.mod.stand.tusk;

import com.jojo.mod.network.ModNetwork;
import com.jojo.mod.registry.ModSounds;
import com.jojo.mod.stand.entity.TuskStandEntity;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.registries.RegistryObject;

public final class TuskSoundManager {
   private static final float DEFAULT_PITCH = 1.0F;
   private static final float SUMMON_VOLUME = 0.9F;
   private static final float ACT_CALL_VOLUME = 0.7F;
   private static final float NAIL_CUE_VOLUME = 0.7F;
   private static final float NAIL_SHOT_VOLUME = 0.95F;
   private static final float NAIL_HIT_VOLUME = 0.92F;
   private static final float WORMHOLE_VOLUME = 0.7F;
   private static final float ACT4_V_READY_VOLUME = 0.78F;
   private static final float ACT4_V_AIM_VOLUME = 0.74F;
   private static final float ACT4_V_SHOOT_VOLUME = 0.62F;
   private static final float ACT4_V_HIT_VOLUME = 1.0F;
   private static final float BARRAGE_VOLUME = 0.84F;
   private static final float ORA_VOLUME = 0.82F;
   private static final double IMPACT_RADIUS = 96.0;
   private static final double CINEMATIC_RADIUS = 192.0;

   private TuskSoundManager() {
   }

   public static void playSummon(ServerPlayer player, int act) {
      playSummon(player, act, true);
   }

   public static void playSummonOnly(ServerPlayer player, int act) {
      playSummon(player, act, false);
   }

   private static void playSummon(ServerPlayer player, int act, boolean includeActCall) {
      if (player != null) {
         int normalizedAct = Math.max(1, Math.min(4, act));
         long gameTime = player.serverLevel().getGameTime();
         TuskRuntime.State runtime = TuskRuntime.state(player);
         boolean samePresentationTick = runtime.lastSummonSoundTick == gameTime && runtime.lastSummonSoundAct == normalizedAct;
         if (samePresentationTick) {
            if (includeActCall && !runtime.lastSummonSoundIncludedActCall) {
               playFollowingUninterrupted(player, actCall(normalizedAct), 0.7F);
               runtime.lastSummonSoundIncludedActCall = true;
            }
         } else {
            runtime.lastSummonSoundTick = gameTime;
            runtime.lastSummonSoundAct = normalizedAct;
            runtime.lastSummonSoundIncludedActCall = includeActCall;
            playFollowingUninterrupted(player, ModSounds.TUSK_SUMMON, 0.9F);
            if (includeActCall) {
               playFollowingUninterrupted(player, actCall(normalizedAct), 0.7F);
            }
         }
      }
   }

   private static RegistryObject<SoundEvent> actCall(int normalizedAct) {
      return switch (normalizedAct) {
         case 2 -> ModSounds.TUSK_ACT2;
         case 3 -> ModSounds.TUSK_ACT3;
         case 4 -> ModSounds.TUSK_ACT4;
         default -> ModSounds.TUSK_ACT1;
      };
   }

   public static void playAct2NailCue(ServerPlayer player) {
      if (player != null) {
         ModNetwork.sendTuskSoundToTracking(player, player, id(ModSounds.TUSK_ACT2_NAIL), (byte)2, 0.7F, 1.0F);
      }
   }

   public static void stopAct2NailCue(ServerPlayer player) {
      if (player != null) {
         ModNetwork.sendTuskFlatSoundToLevel(player.serverLevel(), player.getId(), id(ModSounds.TUSK_ACT2_NAIL), (byte)3, 0.7F, 1.0F);
      }
   }

   public static void playNailShot(ServerPlayer player, int projectileMode) {
      if (player != null) {
         if (projectileMode == 5) {
            ModNetwork.sendTuskFlatSoundNear(
               player.serverLevel(), player.position(), player.getId(), id(ModSounds.TUSK_ACT4_V_SHOOT), (byte)0, 0.62F, 1.0F, 192.0, player
            );
         } else {
            RegistryObject<SoundEvent> sound = projectileMode == 0 ? ModSounds.TUSK_NAIL_SHOT : ModSounds.TUSK_GOLDEN_NAIL_SHOT;
            ModNetwork.sendTuskSoundToTracking(player, player, id(sound), (byte)1, 0.95F, 1.0F);
         }
      }
   }

   public static void playNailHit(ServerPlayer owner, Vec3 position) {
      if (owner != null && position != null) {
         ModNetwork.sendTuskSoundNear(owner.serverLevel(), position, owner.getId(), -1, id(ModSounds.TUSK_NAIL_HIT), (byte)0, 0.92F, 1.0F, 96.0);
      }
   }

   public static void playWormholeOpen(ServerPlayer player, Vec3 position) {
      if (player != null) {
         Vec3 soundPosition = position == null ? player.position() : position;
         ModNetwork.sendTuskSoundNear(player.serverLevel(), soundPosition, player.getId(), -1, id(ModSounds.TUSK_WORMHOLE_OPEN), (byte)0, 0.7F, 1.0F, 96.0);
      }
   }

   public static void playAct4VReady(ServerPlayer player) {
      if (player != null) {
         ModNetwork.sendTuskFlatSoundNear(
            player.serverLevel(), player.position(), player.getId(), id(ModSounds.TUSK_ACT4_V_READY), (byte)0, 0.78F, 1.0F, 192.0, player
         );
      }
   }

   public static void startAct4VAim(ServerPlayer player) {
      if (player != null) {
         ModNetwork.sendTuskFlatSoundNear(
            player.serverLevel(), player.position(), player.getId(), id(ModSounds.TUSK_ACT4_V_AIM), (byte)2, 0.74F, 1.0F, 192.0, player
         );
      }
   }

   public static void stopAct4VAim(ServerPlayer player) {
      if (player != null) {
         ModNetwork.sendTuskFlatSoundToLevel(player.serverLevel(), player.getId(), id(ModSounds.TUSK_ACT4_V_AIM), (byte)3, 0.74F, 1.0F);
      }
   }

   public static void playAct4VHit(ServerPlayer owner, LivingEntity victim) {
      if (owner != null && victim != null) {
         ServerPlayer forcedVictim = victim instanceof ServerPlayer serverVictim ? serverVictim : null;
         ModNetwork.sendTuskFlatSoundNear(
            owner.serverLevel(), victim.position(), owner.getId(), id(ModSounds.TUSK_ACT4_V_HIT), (byte)2, 1.0F, 1.0F, 192.0, owner, forcedVictim
         );
      }
   }

   public static void stopAct4VHit(ServerPlayer owner) {
      if (owner != null) {
         ModNetwork.sendTuskFlatSoundToLevel(owner.serverLevel(), owner.getId(), id(ModSounds.TUSK_ACT4_V_HIT), (byte)3, 1.0F, 1.0F);
      }
   }

   public static void startBarrage(ServerPlayer owner, TuskStandEntity stand) {
      if (owner != null && stand != null) {
         playControlledFollowing(stand, ModSounds.TUSK_BARRAGE, 0.84F);
         playControlledFollowing(stand, ModSounds.TUSK_ORA, 0.82F);
      }
   }

   public static void stopBarrage(ServerPlayer owner, TuskStandEntity stand) {
      if (owner != null && stand != null) {
         stopControlledFollowing(stand, ModSounds.TUSK_BARRAGE, 0.84F);
         stopControlledFollowing(stand, ModSounds.TUSK_ORA, 0.82F);
      }
   }

   private static void playFollowingUninterrupted(ServerPlayer player, RegistryObject<SoundEvent> sound, float volume) {
      if (player != null && sound != null) {
         ModNetwork.sendTuskSoundToTracking(player, player, id(sound), (byte)0, volume, 1.0F);
      }
   }

   private static void playControlledFollowing(TuskStandEntity stand, RegistryObject<SoundEvent> sound, float volume) {
      ModNetwork.sendTuskSoundToTracking(stand, stand, id(sound), (byte)2, volume, 1.0F);
   }

   private static void stopControlledFollowing(TuskStandEntity stand, RegistryObject<SoundEvent> sound, float volume) {
      ModNetwork.sendTuskSoundToTracking(stand, stand, id(sound), (byte)3, volume, 1.0F);
   }

   private static ResourceLocation id(RegistryObject<SoundEvent> sound) {
      return sound.getId();
   }
}
