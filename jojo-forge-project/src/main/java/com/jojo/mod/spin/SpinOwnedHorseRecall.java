package com.jojo.mod.spin;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

final class SpinOwnedHorseRecall {
   private static final String TRACKED_HORSES = "jojo.spin_tracked_horses";
   private static final String HORSE_UUID = "Horse";
   private static final String DIMENSION = "Dimension";
   private static final String POSITION_X = "X";
   private static final String POSITION_Y = "Y";
   private static final String POSITION_Z = "Z";
   private static final int CHECK_INTERVAL_TICKS = 10;
   private static final int UNLOADED_RECOVERY_INTERVAL_TICKS = 100;
   private static final int RECOVERY_TICKET_TICKS = 200;
   private static final double RECALL_DISTANCE = 24.0;
   private static final double RECALL_DISTANCE_SQR = 576.0;
   private static final double HORSE_SIDE_OFFSET = 2.8;
   private static final TicketType<UUID> HORSE_RECOVERY_TICKET = TicketType.create("jojo_spin_horse_recovery", UUID::compareTo, 200);
   private static final Map<UUID, Map<UUID, SpinOwnedHorseRecall.TrackedHorse>> TRACKED_BY_OWNER = new HashMap<>();
   private static final Set<UUID> LOADED_OWNERS = new HashSet<>();

   private SpinOwnedHorseRecall() {
   }

   static void tick(ServerPlayer player) {
      if (player != null && SpinData.isSpinUser(player) && player.isAlive() && !player.isSpectator() && player.tickCount % 10 == 0) {
         ensureTrackingLoaded(player);
         ServerLevel level = player.serverLevel();
         Map<UUID, SpinOwnedHorseRecall.TrackedHorse> tracked = trackedFor(player);
         Set<UUID> currentlyLoaded = new HashSet<>();
         List<Horse> loadedOwnedHorses = new ArrayList<>();

         for (Entity entity : level.getAllEntities()) {
            if (entity instanceof Horse) {
               Horse horse = (Horse)entity;
               if (horse.isAlive() && !horse.isRemoved() && SpinManager.isOwnedHorse(player, horse)) {
                  loadedOwnedHorses.add(horse);
               }
            }
         }

         for (Horse horse : loadedOwnedHorses) {
            if (horse.isAlive() && !horse.isRemoved() && horse.level() == level && SpinManager.isOwnedHorse(player, horse)) {
               currentlyLoaded.add(horse.getUUID());
               SpinOwnedHorseRecall.TrackedHorse loadedRecord = tracked.get(horse.getUUID());
               if (loadedRecord != null) {
                  releaseRecoveryTicket(player, loadedRecord);
               }

               rememberHorse(player, horse, false);
               if (horse.distanceToSqr(player) >= 576.0) {
                  recallIfSafe(player, horse);
               }
            }
         }

         long now = level.getGameTime();

         for (SpinOwnedHorseRecall.TrackedHorse record : new ArrayList<>(tracked.values())) {
            if (!currentlyLoaded.contains(record.horseUuid) && record.dimension.equals(level.dimension())) {
               Entity recovered = level.getEntity(record.horseUuid);
               if (recovered instanceof Horse) {
                  Horse horsex = (Horse)recovered;
                  if (horsex.isAlive() && SpinManager.isOwnedHorse(player, horsex)) {
                     releaseRecoveryTicket(player, record);
                     rememberHorse(player, horsex, true);
                     recallIfSafe(player, horsex);
                     continue;
                  }
               }

               if (record.recoveryTicketActive) {
                  if (now >= record.recoveryTicketExpiresAt) {
                     releaseRecoveryTicket(player, record);
                     record.nextRecoveryTick = now + 100L;
                  }
               } else if (!(record.position.distanceToSqr(player.position()) < 576.0) && now >= record.nextRecoveryTick) {
                  addRecoveryTicket(level, record, now);
                  break;
               }
            }
         }
      }
   }

   static void observeLevelTransition(ServerLevel level, Horse horse) {
      if (level != null && horse != null) {
         ServerPlayer owner = findOnlineSpinOwner(level, horse);
         if (owner != null) {
            ensureTrackingLoaded(owner);
            if (!horse.isDeadOrDying()) {
               rememberHorse(owner, horse, true);
            } else {
               forgetHorse(owner, horse.getUUID());
            }
         }
      }
   }

   static void forgetDeadHorse(ServerLevel level, Horse horse) {
      if (level != null && horse != null) {
         ServerPlayer owner = findOnlineSpinOwner(level, horse);
         if (owner != null) {
            forgetHorse(owner, horse.getUUID());
         }
      }
   }

   static void copyAfterClone(Player oldPlayer, Player newPlayer) {
      if (oldPlayer instanceof ServerPlayer oldServerPlayer && newPlayer instanceof ServerPlayer newServerPlayer) {
         Tag saved = oldServerPlayer.getPersistentData().get("jojo.spin_tracked_horses");
         if (saved != null) {
            newServerPlayer.getPersistentData().put("jojo.spin_tracked_horses", saved.copy());
         }

         TRACKED_BY_OWNER.remove(newServerPlayer.getUUID());
         LOADED_OWNERS.remove(newServerPlayer.getUUID());
         return;
      }
   }

   static void onLogout(ServerPlayer player) {
      if (player != null) {
         ensureTrackingLoaded(player);
         saveTracking(player);
         releaseAllRecoveryTickets(player);
         TRACKED_BY_OWNER.remove(player.getUUID());
         LOADED_OWNERS.remove(player.getUUID());
      }
   }

   static void clear(Player player) {
      if (player != null) {
         if (player instanceof ServerPlayer serverPlayer) {
            releaseAllRecoveryTickets(serverPlayer);
         }

         player.getPersistentData().remove("jojo.spin_tracked_horses");
         TRACKED_BY_OWNER.remove(player.getUUID());
         LOADED_OWNERS.remove(player.getUUID());
      }
   }

   private static void recallIfSafe(ServerPlayer player, Horse horse) {
      if (!horse.isPassenger() && !horse.isVehicle() && !horse.isLeashed()) {
         Vec3 destination = findSafeDestination(player.serverLevel(), player, horse);
         if (destination != null) {
            horse.getNavigation().stop();
            horse.setDeltaMovement(Vec3.ZERO);
            horse.fallDistance = 0.0F;
            horse.teleportTo(destination.x, destination.y, destination.z);
            horse.setYRot(player.getYRot());
            horse.setYHeadRot(player.getYRot());
            horse.yBodyRot = player.getYRot();
            horse.hasImpulse = true;
            horse.hurtMarked = true;
            SpinOwnedHorseRecall.TrackedHorse record = trackedFor(player).get(horse.getUUID());
            if (record != null) {
               releaseRecoveryTicket(player, record);
            }

            rememberHorse(player, horse, true);
         }
      }
   }

   private static ServerPlayer findOnlineSpinOwner(ServerLevel level, Horse horse) {
      UUID ownerUuid = horse.getOwnerUUID();
      if (ownerUuid != null) {
         ServerPlayer owner = level.getServer().getPlayerList().getPlayer(ownerUuid);
         if (owner != null && SpinData.isSpinUser(owner)) {
            return owner;
         }
      }

      for (ServerPlayer player : level.getServer().getPlayerList().getPlayers()) {
         if (SpinData.isSpinUser(player) && SpinManager.isCompanionHorse(player, horse)) {
            return player;
         }
      }

      return null;
   }

   private static void rememberHorse(ServerPlayer owner, Horse horse, boolean forceSave) {
      Map<UUID, SpinOwnedHorseRecall.TrackedHorse> tracked = trackedFor(owner);
      SpinOwnedHorseRecall.TrackedHorse record = tracked.get(horse.getUUID());
      ResourceKey<Level> dimension = horse.level().dimension();
      Vec3 position = horse.position();
      boolean persistentLocationChanged = record == null
         || !record.dimension.equals(dimension)
         || record.chunkX() != Mth.floor(position.x) >> 4
         || record.chunkZ() != Mth.floor(position.z) >> 4;
      if (record == null) {
         record = new SpinOwnedHorseRecall.TrackedHorse(horse.getUUID(), dimension, position);
         tracked.put(horse.getUUID(), record);
      } else {
         record.dimension = dimension;
         record.position = position;
      }

      record.nextRecoveryTick = 0L;
      if (forceSave || persistentLocationChanged) {
         saveTracking(owner);
      }
   }

   private static void forgetHorse(ServerPlayer owner, UUID horseUuid) {
      ensureTrackingLoaded(owner);
      SpinOwnedHorseRecall.TrackedHorse removed = trackedFor(owner).remove(horseUuid);
      if (removed != null) {
         releaseRecoveryTicket(owner, removed);
         saveTracking(owner);
      }
   }

   private static void addRecoveryTicket(ServerLevel level, SpinOwnedHorseRecall.TrackedHorse record, long now) {
      record.recoveryTicketChunkX = record.chunkX();
      record.recoveryTicketChunkZ = record.chunkZ();
      level.getChunkSource().addRegionTicket(HORSE_RECOVERY_TICKET, new ChunkPos(record.recoveryTicketChunkX, record.recoveryTicketChunkZ), 2, record.horseUuid);
      record.recoveryTicketActive = true;
      record.recoveryTicketExpiresAt = now + 200L;
   }

   private static void releaseRecoveryTicket(ServerPlayer owner, SpinOwnedHorseRecall.TrackedHorse record) {
      if (record.recoveryTicketActive) {
         ServerLevel ticketLevel = owner.getServer().getLevel(record.dimension);
         if (ticketLevel != null) {
            ticketLevel.getChunkSource().removeRegionTicket(HORSE_RECOVERY_TICKET, new ChunkPos(record.recoveryTicketChunkX, record.recoveryTicketChunkZ), 2, record.horseUuid);
         }

         record.recoveryTicketActive = false;
         record.recoveryTicketExpiresAt = 0L;
      }
   }

   private static void releaseAllRecoveryTickets(ServerPlayer owner) {
      Map<UUID, SpinOwnedHorseRecall.TrackedHorse> tracked = TRACKED_BY_OWNER.get(owner.getUUID());
      if (tracked != null) {
         for (SpinOwnedHorseRecall.TrackedHorse record : tracked.values()) {
            releaseRecoveryTicket(owner, record);
         }
      }
   }

   private static void ensureTrackingLoaded(ServerPlayer player) {
      if (LOADED_OWNERS.add(player.getUUID())) {
         Map<UUID, SpinOwnedHorseRecall.TrackedHorse> tracked = trackedFor(player);
         ListTag saved = player.getPersistentData().getList("jojo.spin_tracked_horses", 10);

         for (int index = 0; index < saved.size(); index++) {
            CompoundTag entry = saved.getCompound(index);
            if (entry.hasUUID("Horse")) {
               ResourceLocation dimensionId = ResourceLocation.tryParse(entry.getString("Dimension"));
               if (dimensionId != null) {
                  ResourceKey<Level> dimension = ResourceKey.create(Registries.DIMENSION, dimensionId);
                  Vec3 position = new Vec3(entry.getDouble("X"), entry.getDouble("Y"), entry.getDouble("Z"));
                  UUID horseUuid = entry.getUUID("Horse");
                  tracked.put(horseUuid, new SpinOwnedHorseRecall.TrackedHorse(horseUuid, dimension, position));
               }
            }
         }
      }
   }

   private static Map<UUID, SpinOwnedHorseRecall.TrackedHorse> trackedFor(ServerPlayer player) {
      return TRACKED_BY_OWNER.computeIfAbsent(player.getUUID(), ignored -> new LinkedHashMap<>());
   }

   private static void saveTracking(ServerPlayer player) {
      ListTag saved = new ListTag();

      for (SpinOwnedHorseRecall.TrackedHorse record : trackedFor(player).values()) {
         CompoundTag entry = new CompoundTag();
         entry.putUUID("Horse", record.horseUuid);
         entry.putString("Dimension", record.dimension.location().toString());
         entry.putDouble("X", record.position.x);
         entry.putDouble("Y", record.position.y);
         entry.putDouble("Z", record.position.z);
         saved.add(entry);
      }

      if (saved.isEmpty()) {
         player.getPersistentData().remove("jojo.spin_tracked_horses");
      } else {
         player.getPersistentData().put("jojo.spin_tracked_horses", saved);
      }
   }

   private static Vec3 findSafeDestination(ServerLevel level, ServerPlayer player, Horse horse) {
      float yawRadians = player.getYRot() * 0.017453292F;
      Vec3 forward = new Vec3((double)(-Mth.sin(yawRadians)), 0.0, (double)Mth.cos(yawRadians));
      Vec3 right = new Vec3(forward.z, 0.0, -forward.x);
      Vec3[] horizontalOffsets = new Vec3[]{
         forward.scale(-2.8),
         right.scale(2.8),
         right.scale(-2.8),
         forward.scale(2.8),
         forward.scale(-2.2).add(right.scale(2.2)),
         forward.scale(-2.2).add(right.scale(-2.2)),
         forward.scale(2.2).add(right.scale(2.2)),
         forward.scale(2.2).add(right.scale(-2.2))
      };
      double[] verticalOffsets = new double[]{0.0, 0.5, -0.5, 1.0, -1.0, 1.5, -1.5, 2.0, -2.0, 3.0, -3.0};

      for (Vec3 horizontal : horizontalOffsets) {
         for (double vertical : verticalOffsets) {
            Vec3 candidate = player.position().add(horizontal).add(0.0, vertical, 0.0);
            if (isSafeHorsePosition(level, horse, candidate)) {
               return candidate;
            }
         }
      }

      return null;
   }

   private static boolean isSafeHorsePosition(ServerLevel level, Horse horse, Vec3 candidate) {
      AABB body = horse.getBoundingBox().move(candidate.subtract(horse.position()));
      if (level.getWorldBorder().isWithinBounds(body) && level.noCollision(horse, body) && !level.containsAnyLiquid(body)) {
         AABB supportProbe = body.move(0.0, -0.16, 0.0);
         return level.getBlockCollisions(horse, supportProbe).iterator().hasNext();
      } else {
         return false;
      }
   }

   private static final class TrackedHorse {
      private final UUID horseUuid;
      private ResourceKey<Level> dimension;
      private Vec3 position;
      private long nextRecoveryTick;
      private boolean recoveryTicketActive;
      private long recoveryTicketExpiresAt;
      private int recoveryTicketChunkX;
      private int recoveryTicketChunkZ;

      private TrackedHorse(UUID horseUuid, ResourceKey<Level> dimension, Vec3 position) {
         this.horseUuid = horseUuid;
         this.dimension = dimension;
         this.position = position;
      }

      private int chunkX() {
         return Mth.floor(this.position.x) >> 4;
      }

      private int chunkZ() {
         return Mth.floor(this.position.z) >> 4;
      }
   }
}
