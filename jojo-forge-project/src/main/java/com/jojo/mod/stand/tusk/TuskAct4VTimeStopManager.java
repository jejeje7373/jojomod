package com.jojo.mod.stand.tusk;

import com.jojo.mod.mob.StandMobSupport;
import com.jojo.mod.network.ModNetwork;
import com.jojo.mod.stand.theworld.TheWorldTimeStopManager;
import com.jojo.mod.stand.theworld.TheWorldTimeStopOwnerRelation;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;

public final class TuskAct4VTimeStopManager {
   private static final Map<ResourceKey<Level>, UUID> ACTIVE_OWNER = new ConcurrentHashMap<>();
   private static final Map<ResourceKey<Level>, UUID> ACTIVE_HORSE = new ConcurrentHashMap<>();

   private TuskAct4VTimeStopManager() {
   }

   public static boolean canStart(ServerPlayer owner) {
      if (owner != null && !TheWorldTimeStopManager.isActive(owner.serverLevel())) {
         UUID existing = ACTIVE_OWNER.get(owner.level().dimension());
         return existing == null || existing.equals(owner.getUUID());
      } else {
         return false;
      }
   }

   public static boolean start(ServerPlayer owner) {
      if (!canStart(owner)) {
         return false;
      } else {
         ResourceKey<Level> dimension = owner.level().dimension();
         UUID existing = ACTIVE_OWNER.get(dimension);
         if (existing != null) {
            return true;
         } else {
            StandMobSupport.onTuskTimeStopStarted(owner);
            UUID horseUuid = TuskRuntime.state(owner).act4VHorse;
            ACTIVE_OWNER.put(dimension, owner.getUUID());
            if (horseUuid != null) {
               ACTIVE_HORSE.put(dimension, horseUuid);
            }

            ModNetwork.sendTuskAct4VTimeStop(owner.serverLevel(), true, owner.getUUID(), horseUuid);
            return true;
         }
      }
   }

   public static void finish(ServerPlayer owner) {
      if (owner != null) {
         ResourceKey<Level> dimension = owner.level().dimension();
         UUID existing = ACTIVE_OWNER.get(dimension);
         if (existing != null && existing.equals(owner.getUUID())) {
            UUID horseUuid = ACTIVE_HORSE.remove(dimension);
            ACTIVE_OWNER.remove(dimension);
            ModNetwork.sendTuskAct4VTimeStop(owner.serverLevel(), false, owner.getUUID(), horseUuid);
         }
      }
   }

   public static void tick(ServerLevel level) {
      if (level != null) {
         UUID ownerUuid = ACTIVE_OWNER.get(level.dimension());
         if (ownerUuid != null) {
            if (level.getPlayerByUUID(ownerUuid) instanceof ServerPlayer owner && owner.isAlive() && !owner.isRemoved() && TuskRuntime.state(owner).act4VActive) {
               return;
            }

            ACTIVE_OWNER.remove(level.dimension());
            UUID horseUuid = ACTIVE_HORSE.remove(level.dimension());
            ModNetwork.sendTuskAct4VTimeStop(level, false, ownerUuid, horseUuid);
         }
      }
   }

   public static boolean isActive(ServerLevel level) {
      return level != null && ACTIVE_OWNER.containsKey(level.dimension());
   }

   public static UUID getOwner(ServerLevel level) {
      return level == null ? null : ACTIVE_OWNER.get(level.dimension());
   }

   public static boolean isOwner(ServerPlayer player) {
      return player != null && player.getUUID().equals(getOwner(player.serverLevel()));
   }

   public static boolean shouldFreeze(Entity entity) {
      if (TuskTimeStopNailBarrageSupport.isAct4TimeStopResistantEntity(entity)) {
         return false;
      } else if (TuskTimeStopResistance.isResistant(entity)) {
         return false;
      } else if (entity != null && !entity.level().isClientSide() && entity.level() instanceof ServerLevel level) {
         UUID ownerUuid = ACTIVE_OWNER.get(level.dimension());
         return ownerUuid != null && !TheWorldTimeStopOwnerRelation.isOwnerOrStandOrVehicle(ownerUuid, entity);
      } else {
         return false;
      }
   }

   public static void syncTo(ServerPlayer recipient) {
      if (recipient != null) {
         ServerLevel level = recipient.serverLevel();
         UUID ownerUuid = getOwner(level);
         UUID horseUuid = ACTIVE_HORSE.get(level.dimension());
         ModNetwork.sendTuskAct4VTimeStop(recipient, ownerUuid != null, ownerUuid, horseUuid);
      }
   }

   public static void clearDimension(ServerLevel level) {
      if (level != null) {
         UUID removed = ACTIVE_OWNER.remove(level.dimension());
         UUID horseUuid = ACTIVE_HORSE.remove(level.dimension());
         if (removed != null) {
            ModNetwork.sendTuskAct4VTimeStop(level, false, removed, horseUuid);
         }
      }
   }
}
