package com.jojo.mod.stand;

import com.jojo.mod.combat.CombatModeData;
import com.jojo.mod.mob.StandMobSupport;
import com.jojo.mod.network.ModNetwork;
import com.jojo.mod.registry.ModEntities;
import com.jojo.mod.stand.entity.AbstractStandEntity;
import com.jojo.mod.stand.entity.TheWorldStandEntity;
import com.jojo.mod.stand.entity.TuskStandEntity;
import com.jojo.mod.stand.theworld.TheWorldCombatRuntime;
import com.jojo.mod.stand.theworld.TheWorldSoundManager;
import com.jojo.mod.stand.tusk.TuskAct4BasicAttackSupport;
import com.jojo.mod.stand.tusk.TuskData;
import com.jojo.mod.stand.tusk.TuskManager;
import com.jojo.mod.stand.tusk.TuskRuntime;
import com.jojo.mod.stand.tusk.TuskSoundManager;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.phys.AABB;

public final class StandManager {
   private static final double LOOKUP_RADIUS = 192.0;
   private static final String STAND_TYPE_KEY = "jojo.stand_type";
   private static final String LEGACY_THE_WORLD_OWNED_KEY = "jojo.the_world_owned";

   private StandManager() {
   }

   public static TheWorldStandEntity summonTheWorld(ServerPlayer owner) {
      return !ownsTheWorld(owner) ? null : createTheWorld(owner);
   }

   private static TheWorldStandEntity createTheWorld(ServerPlayer owner) {
      AbstractStandEntity existing = findOwnedStand(owner);
      if (existing instanceof TheWorldStandEntity theWorld && existing.isAlive()) {
         return theWorld;
      }

      if (existing != null) {
         existing.discard();
      }

      TheWorldStandEntity stand = (TheWorldStandEntity)((EntityType)ModEntities.THE_WORLD_STAND.get()).create(owner.serverLevel());
      if (stand == null) {
         return null;
      } else {
         stand.setOwner(owner);
         stand.setPos(owner.getX(), owner.getY(), owner.getZ());
         stand.setVisuallyHidden(false);
         stand.setActionState(StandActionState.SUMMONING);
         owner.serverLevel().addFreshEntity(stand);
         TheWorldSoundManager.playSummon(owner);
         return stand;
      }
   }

   private static TuskStandEntity createTusk(ServerPlayer owner) {
      AbstractStandEntity existing = findOwnedStand(owner);
      if (existing instanceof TuskStandEntity tusk && existing.isAlive()) {
         return tusk;
      }

      if (existing != null) {
         existing.discard();
      }

      TuskStandEntity stand = (TuskStandEntity)((EntityType)ModEntities.TUSK_STAND.get()).create(owner.serverLevel());
      if (stand == null) {
         return null;
      } else {
         stand.setOwner(owner);
         stand.setAct(TuskData.getCurrentAct(owner));
         stand.setPos(owner.getX(), owner.getY(), owner.getZ());
         stand.setVisuallyHidden(false);
         stand.setActionState(StandActionState.SUMMONING);
         stand.restartSummonPresentation();
         if (!owner.serverLevel().addFreshEntity(stand)) {
            return null;
         } else {
            TuskSoundManager.playSummon(owner, stand.getAct());
            return stand;
         }
      }
   }

   public static Optional<StandType> getStandType(ServerPlayer owner) {
      if (owner == null) {
         return Optional.empty();
      } else {
         CompoundTag persisted = persistedData(owner);
         Optional<StandType> stored = StandType.byId(persisted.getString("jojo.stand_type"));
         if (stored.isPresent()) {
            return stored;
         } else if (!persisted.getBoolean("jojo.the_world_owned") && !(findOwnedStand(owner) instanceof TheWorldStandEntity)) {
            return Optional.empty();
         } else {
            persistStandType(owner, StandType.THE_WORLD);
            return Optional.of(StandType.THE_WORLD);
         }
      }
   }

   public static boolean ownsAnyStand(ServerPlayer owner) {
      return getStandType(owner).isPresent();
   }

   public static boolean ownsTheWorld(ServerPlayer owner) {
      return getStandType(owner).orElse(null) == StandType.THE_WORLD;
   }

   public static boolean grantStand(ServerPlayer owner, StandType type) {
      if (owner != null && type != null) {
         StandType previous = getStandType(owner).orElse(null);
         if (previous == type) {
            syncClientPowerState(owner);
            return false;
         } else {
            TheWorldCombatRuntime.clear(owner);
            if (previous == StandType.TUSK) {
               TuskManager.clearForPowerChange(owner);
            }

            dismissOwnedStand(owner, false);
            persistStandType(owner, type);
            if (type == StandType.TUSK) {
               TuskRuntime.clear(owner);
               TuskData.clearAll(owner);
               TuskData.setUnlockedAct(owner, 1);
               TuskData.setCurrentAct(owner, 1);
               TuskData.restoreAllNails(owner);
            }

            syncClientPowerState(owner);
            return true;
         }
      } else {
         return false;
      }
   }

   public static boolean revokeStand(ServerPlayer owner) {
      if (owner != null && ownsAnyStand(owner)) {
         StandType previous = getStandType(owner).orElse(null);
         TheWorldCombatRuntime.clear(owner);
         if (previous == StandType.TUSK) {
            TuskManager.clearForPowerChange(owner);
         }

         dismissOwnedStand(owner, false);
         CompoundTag root = owner.getPersistentData();
         CompoundTag persisted = root.getCompound("PlayerPersisted");
         persisted.remove("jojo.stand_type");
         persisted.remove("jojo.the_world_owned");
         root.put("PlayerPersisted", persisted);
         syncClientPowerState(owner);
         return true;
      } else {
         return false;
      }
   }

   public static void syncClientPowerState(ServerPlayer owner) {
      if (owner != null) {
         TheWorldCombatRuntime.sendSync(owner);
         TuskManager.sendSync(owner);
         ModNetwork.sendVampireSync(owner);
      }
   }

   public static AbstractStandEntity summonOwnedStand(ServerPlayer owner) {
      StandType type = getStandType(owner).orElse(null);
      if (type == null) {
         return null;
      } else {
         return (AbstractStandEntity)(switch (type) {
            case THE_WORLD -> createTheWorld(owner);
            case TUSK -> createTusk(owner);
         });
      }
   }

   public static boolean toggleOwnedStand(ServerPlayer owner) {
      if (owner != null && ownsAnyStand(owner)) {
         AbstractStandEntity stand = findOwnedStand(owner);
         if (stand == null) {
            return summonOwnedStand(owner) != null;
         } else {
            TheWorldCombatRuntime.cancelCombatActionsPreservingTimeStop(owner);
            stand.setActionState(StandActionState.DESUMMONING);
            return true;
         }
      } else {
         return false;
      }
   }

   private static CompoundTag persistedData(ServerPlayer owner) {
      return owner.getPersistentData().getCompound("PlayerPersisted");
   }

   private static void persistStandType(ServerPlayer owner, StandType type) {
      StandMobSupport.clearJCraftStand(owner);
      CompoundTag root = owner.getPersistentData();
      CompoundTag persisted = root.getCompound("PlayerPersisted");
      persisted.putString("jojo.stand_type", type.serializedId());
      if (type == StandType.THE_WORLD) {
         persisted.putBoolean("jojo.the_world_owned", true);
      } else {
         persisted.remove("jojo.the_world_owned");
      }

      root.put("PlayerPersisted", persisted);
   }

   public static AbstractStandEntity findOwnedStand(ServerPlayer owner) {
      ServerLevel level = owner.serverLevel();
      AABB searchBox = owner.getBoundingBox().inflate(192.0);
      List<AbstractStandEntity> stands = level.getEntitiesOfClass(
         AbstractStandEntity.class, searchBox, stand -> stand.getOwnerUuid().map(owner.getUUID()::equals).orElse(false)
      );
      return stands.stream().min(Comparator.comparingDouble(owner::distanceToSqr)).orElse(null);
   }

   public static boolean dismissOwnedStand(ServerPlayer owner, boolean animated) {
      AbstractStandEntity stand = findOwnedStand(owner);
      if (stand == null) {
         return false;
      } else {
         if (animated) {
            stand.setActionState(StandActionState.DESUMMONING);
         } else {
            stand.discard();
         }

         return true;
      }
   }

   public static boolean requestBasicAttack(ServerPlayer owner) {
      if (!CombatModeData.isCombatMode(owner)) {
         return false;
      } else {
         AbstractStandEntity stand = findOwnedStand(owner);
         return TuskAct4BasicAttackSupport.shouldBlockBasicAttack(owner, stand) ? false : stand != null && stand.requestBasicAttack();
      }
   }

   public static boolean setBlocking(ServerPlayer owner, boolean blocking) {
      StandMobSupport.setJCraftStandBlocking(owner, blocking);
      AbstractStandEntity stand = findOwnedStand(owner);
      if (stand == null) {
         return false;
      } else if (blocking && !CombatModeData.isCombatMode(owner)) {
         return false;
      } else if (blocking && stand instanceof TuskStandEntity && TuskData.getCurrentAct(owner) != 4) {
         return false;
      } else {
         return blocking ? stand.beginBlock() : stand.endBlock();
      }
   }

   public static boolean setBarrage(ServerPlayer owner, boolean active) {
      AbstractStandEntity stand = findOwnedStand(owner);
      if (stand == null) {
         return false;
      } else if (active && !CombatModeData.isCombatMode(owner)) {
         return false;
      } else {
         return active ? stand.beginBarrage() : stand.endBarrage();
      }
   }

   public static boolean setOwnedStandState(ServerPlayer owner, StandActionState state) {
      AbstractStandEntity stand = findOwnedStand(owner);
      if (stand == null) {
         return false;
      } else if (state != null && (state.isAttack() || state.isBlocking()) && !CombatModeData.isCombatMode(owner)) {
         return false;
      } else {
         if (state == StandActionState.BLOCK_HOLD) {
            stand.beginBlock();
         } else {
            stand.setActionState(state);
         }

         return true;
      }
   }

   public static boolean hasOwnedStand(ServerPlayer owner) {
      return findOwnedStand(owner) != null;
   }

   public static boolean setOwnedStandHidden(ServerPlayer owner, boolean hidden) {
      AbstractStandEntity stand = findOwnedStand(owner);
      if (stand == null) {
         return false;
      } else {
         stand.setVisuallyHidden(hidden);
         return true;
      }
   }

   public static void cancelCombatActions(ServerPlayer owner) {
      AbstractStandEntity stand = findOwnedStand(owner);
      if (stand != null) {
         stand.setVisuallyHidden(false);
         stand.cancelCombatActions();
      }
   }
}
