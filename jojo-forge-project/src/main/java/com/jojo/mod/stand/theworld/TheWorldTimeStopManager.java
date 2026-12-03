package com.jojo.mod.stand.theworld;

import com.jojo.mod.mob.StandMobSupport;
import com.jojo.mod.network.ModNetwork;
import com.jojo.mod.stand.tusk.TuskAct4VTimeStopManager;
import com.jojo.mod.stand.tusk.TuskTimeStopResistance;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.Map.Entry;
import net.minecraft.resources.ResourceKey;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

public final class TheWorldTimeStopManager {
   private static final Map<ResourceKey<Level>, TheWorldTimeStopManager.ActiveStop> ACTIVE = new ConcurrentHashMap<>();
   private static final int TIME_STOP_NIGHT_VISION_DURATION_TICKS = 260;
   private static final int TIME_STOP_NIGHT_VISION_REFRESH_BELOW_TICKS = 220;
   private static final int TIME_STOP_NIGHT_VISION_AMPLIFIER = 0;

   private TheWorldTimeStopManager() {
   }

   public static boolean start(ServerPlayer owner, int durationTicks, TheWorldTimeStopManager.Reason reason) {
      return start(owner, durationTicks, reason, 0);
   }

   public static boolean start(ServerPlayer owner, int durationTicks, TheWorldTimeStopManager.Reason reason, int initialCountdownHoldTicks) {
      if (owner != null && durationTicks > 0 && !TuskAct4VTimeStopManager.isActive(owner.serverLevel())) {
         ResourceKey<Level> dimension = owner.level().dimension();
         TheWorldTimeStopManager.ActiveStop existing = ACTIVE.get(dimension);
         if (existing != null) {
            if (!existing.owner.equals(owner.getUUID())) {
               return false;
            } else {
               existing.remainingTicks = Math.max(existing.remainingTicks, durationTicks);
               existing.totalTicks = Math.max(existing.totalTicks, existing.remainingTicks);
               existing.initialCountdownHoldTicks = Math.max(existing.initialCountdownHoldTicks, Math.max(0, initialCountdownHoldTicks));
               synchronizeFrozenEntities(owner.serverLevel(), existing);
               maintainOwnerNightVision(owner, existing);
               ModNetwork.sendTimeStopAuthority(owner.serverLevel());
               return true;
            }
         } else {
            StandMobSupport.onTheWorldTimeStopStarted(owner);
            TheWorldTimeStopManager.ActiveStop created = new TheWorldTimeStopManager.ActiveStop(
               owner.getUUID(),
               Math.max(1, durationTicks),
               Math.max(1, durationTicks),
               reason == null ? TheWorldTimeStopManager.Reason.NORMAL : reason,
               Math.max(0, initialCountdownHoldTicks)
            );
            ACTIVE.put(dimension, created);
            synchronizeFrozenEntities(owner.serverLevel(), created);
            maintainOwnerNightVision(owner, created);
            ModNetwork.sendTimeStopAuthority(owner.serverLevel());
            return true;
         }
      } else {
         return false;
      }
   }

   public static void tick(ServerLevel level) {
      if (level != null) {
         TheWorldTimeStopManager.ActiveStop stop = ACTIVE.get(level.dimension());
         if (stop != null) {
            label48: {
               synchronizeFrozenEntities(level, stop);
               ModNetwork.sendTimeStopAuthority(level);
               ServerPlayer owner = level.getPlayerByUUID(stop.owner) instanceof ServerPlayer serverPlayer ? serverPlayer : null;
               if (owner != null) {
                  if (!owner.isAlive()) {
                     if (owner != null) {
                        removeOwnerNightVision(owner, stop);
                     }
                     break label48;
                  }

                  if (!owner.isRemoved()) {
                     maintainOwnerNightVision(owner, stop);
                     if (stop.initialCountdownHoldTicks > 0) {
                        stop.initialCountdownHoldTicks--;
                     } else {
                        stop.remainingTicks--;
                        if (stop.reason == TheWorldTimeStopManager.Reason.NORMAL) {
                           stop.clockElapsedTicks++;
                           if (stop.clockElapsedTicks % 20 == 0 && !TheWorldRoadRollerSequence.isActive(owner)) {
                              TheWorldSoundManager.playTimeStopClock(owner);
                           }
                        }
                     }

                     if (stop.remainingTicks <= 0) {
                        if (stop.reason == TheWorldTimeStopManager.Reason.NORMAL) {
                           TheWorldSoundManager.playTimeResume(owner);
                        }

                        removeOwnerNightVision(owner, stop);
                        ACTIVE.remove(level.dimension());
                        releaseFrozenEntities(level, stop);
                        TheWorldStoppedDamageQueue.beginRelease(level);
                        ModNetwork.sendTimeStopAuthority(level);
                        TheWorldCombatRuntime.onTimeStopEnded(owner);
                     }

                     return;
                  }
               }

               if (StandMobSupport.handleMobTimeStopTick(level, stop.owner, stop)) {
                  return;
               }
            }

            ACTIVE.remove(level.dimension());
            releaseFrozenEntities(level, stop);
            TheWorldStoppedDamageQueue.beginRelease(level);
            ModNetwork.sendTimeStopAuthority(level);
         }
      }
   }

   public static void enforceFrozenEntity(Entity entity) {
      if (entity != null && !entity.level().isClientSide()) {
         TheWorldTimeStopManager.ActiveStop stop = ACTIVE.get(entity.level().dimension());
         if (stop != null && isFrozenBy(stop, entity)) {
            TheWorldTimeStopManager.FrozenTransform transform = stop.frozenTransforms
               .computeIfAbsent(entity.getUUID(), ignored -> TheWorldTimeStopManager.FrozenTransform.capture(entity));
            transform.enforce(entity);
         }
      }
   }

   public static boolean shouldFreeze(Entity entity) {
      if (entity != null && !entity.level().isClientSide()) {
         TheWorldTimeStopManager.ActiveStop stop = ACTIVE.get(entity.level().dimension());
         return stop != null && isFrozenBy(stop, entity);
      } else {
         return false;
      }
   }

   public static boolean isActive(ServerLevel level) {
      return level != null && ACTIVE.containsKey(level.dimension());
   }

   public static boolean isOwner(ServerPlayer player) {
      if (player == null) {
         return false;
      } else {
         TheWorldTimeStopManager.ActiveStop stop = ACTIVE.get(player.level().dimension());
         return stop != null && stop.owner.equals(player.getUUID());
      }
   }

   public static boolean isOwnerEntity(Entity entity) {
      if (entity != null && !entity.level().isClientSide()) {
         TheWorldTimeStopManager.ActiveStop stop = ACTIVE.get(entity.level().dimension());
         return stop != null && isOwnerEntity(stop, entity);
      } else {
         return false;
      }
   }

   public static boolean isFrozen(ServerPlayer player) {
      return player != null && shouldFreeze(player);
   }

   public static UUID getOwner(ServerLevel level) {
      TheWorldTimeStopManager.ActiveStop stop = level == null ? null : ACTIVE.get(level.dimension());
      return stop == null ? null : stop.owner;
   }

   public static int getRemainingTicks(ServerLevel level) {
      TheWorldTimeStopManager.ActiveStop stop = level == null ? null : ACTIVE.get(level.dimension());
      return stop == null ? 0 : Math.max(0, stop.remainingTicks);
   }

   public static int getTotalTicks(ServerLevel level) {
      TheWorldTimeStopManager.ActiveStop stop = level == null ? null : ACTIVE.get(level.dimension());
      return stop == null ? 0 : Math.max(0, stop.totalTicks);
   }

   public static TheWorldTimeStopManager.Reason getReason(ServerLevel level) {
      TheWorldTimeStopManager.ActiveStop stop = level == null ? null : ACTIVE.get(level.dimension());
      return stop == null ? TheWorldTimeStopManager.Reason.NORMAL : stop.reason;
   }

   public static void ensureRemaining(ServerPlayer owner, int ticks) {
      if (owner != null) {
         TheWorldTimeStopManager.ActiveStop stop = ACTIVE.get(owner.level().dimension());
         if (stop != null && stop.owner.equals(owner.getUUID())) {
            stop.remainingTicks = Math.max(stop.remainingTicks, Math.max(0, ticks));
            stop.totalTicks = Math.max(stop.totalTicks, stop.remainingTicks);
         }
      }
   }

   public static void finish(ServerPlayer owner) {
      if (owner != null) {
         TheWorldTimeStopManager.ActiveStop stop = ACTIVE.get(owner.level().dimension());
         if (stop != null && stop.owner.equals(owner.getUUID())) {
            if (stop.reason == TheWorldTimeStopManager.Reason.NORMAL) {
               TheWorldSoundManager.playTimeResume(owner);
            }

            removeOwnerNightVision(owner, stop);
            ACTIVE.remove(owner.level().dimension());
            releaseFrozenEntities(owner.serverLevel(), stop);
            TheWorldStoppedDamageQueue.beginRelease(owner.serverLevel());
            ModNetwork.sendTimeStopAuthority(owner.serverLevel());
            TheWorldCombatRuntime.onTimeStopEnded(owner);
         }
      }
   }

   public static void clearDimension(ServerLevel level) {
      if (level != null) {
         TheWorldTimeStopManager.ActiveStop stop = ACTIVE.remove(level.dimension());
         if (stop != null) {
            if (level.getPlayerByUUID(stop.owner) instanceof ServerPlayer owner) {
               removeOwnerNightVision(owner, stop);
            }

            releaseFrozenEntities(level, stop);
         }

         TheWorldStoppedDamageQueue.clearDimension(level);
         ModNetwork.sendTimeStopAuthority(level);
      }
   }

   private static void maintainOwnerNightVision(ServerPlayer owner, TheWorldTimeStopManager.ActiveStop stop) {
      if (owner != null && stop != null) {
         if (stop.reason == TheWorldTimeStopManager.Reason.COUNTER) {
            removeOwnerNightVision(owner, stop);
         } else {
            MobEffectInstance current = owner.getEffect(MobEffects.NIGHT_VISION);
            if (current == null) {
               boolean added = owner.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 260, 0, false, false, false));
               if (added) {
                  stop.ownerNightVisionApplied = true;
               }
            } else {
               if (stop.ownerNightVisionApplied && isTimeStopNightVision(current) && current.getDuration() <= 220) {
                  owner.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 260, 0, false, false, false));
               }
            }
         }
      }
   }

   private static void removeOwnerNightVision(ServerPlayer owner, TheWorldTimeStopManager.ActiveStop stop) {
      if (owner != null && stop != null && stop.ownerNightVisionApplied) {
         MobEffectInstance current = owner.getEffect(MobEffects.NIGHT_VISION);
         if (current != null && isTimeStopNightVision(current)) {
            owner.removeEffect(MobEffects.NIGHT_VISION);
         }

         stop.ownerNightVisionApplied = false;
      }
   }

   private static boolean isTimeStopNightVision(MobEffectInstance effect) {
      return effect.getAmplifier() == 0 && effect.getDuration() <= 260 && !effect.isAmbient() && !effect.isVisible() && !effect.showIcon();
   }

   private static boolean isFrozenBy(TheWorldTimeStopManager.ActiveStop stop, Entity entity) {
      return !isOwnerEntity(stop, entity) && !TuskTimeStopResistance.isResistant(entity);
   }

   private static boolean isOwnerEntity(TheWorldTimeStopManager.ActiveStop stop, Entity entity) {
      return TheWorldTimeStopOwnerRelation.isOwnerActorOrVehicle(stop.owner, entity);
   }

   private static void synchronizeFrozenEntities(ServerLevel level, TheWorldTimeStopManager.ActiveStop stop) {
      Set<UUID> seen = new HashSet<>();

      for (Entity entity : level.getAllEntities()) {
         if (isFrozenBy(stop, entity)) {
            seen.add(entity.getUUID());
            TheWorldTimeStopManager.FrozenTransform transform = stop.frozenTransforms
               .computeIfAbsent(entity.getUUID(), ignored -> TheWorldTimeStopManager.FrozenTransform.capture(entity));
            transform.enforce(entity);
         }
      }

      Iterator<Entry<UUID, TheWorldTimeStopManager.FrozenTransform>> iterator = stop.frozenTransforms.entrySet().iterator();

      while (iterator.hasNext()) {
         Entry<UUID, TheWorldTimeStopManager.FrozenTransform> entry = iterator.next();
         if (!seen.contains(entry.getKey())) {
            Entity entityx = level.getEntity(entry.getKey());
            if (entityx != null) {
               entry.getValue().release(entityx);
            }

            iterator.remove();
         }
      }
   }

   private static void releaseFrozenEntities(ServerLevel level, TheWorldTimeStopManager.ActiveStop stop) {
      for (Entry<UUID, TheWorldTimeStopManager.FrozenTransform> entry : stop.frozenTransforms.entrySet()) {
         Entity entity = level.getEntity(entry.getKey());
         if (entity != null) {
            entry.getValue().release(entity);
         }
      }

      stop.frozenTransforms.clear();
   }

   private static final class ActiveStop {
      private final UUID owner;
      private int remainingTicks;
      private int totalTicks;
      private final TheWorldTimeStopManager.Reason reason;
      private int initialCountdownHoldTicks;
      private int clockElapsedTicks;
      private boolean ownerNightVisionApplied;
      private final Map<UUID, TheWorldTimeStopManager.FrozenTransform> frozenTransforms = new HashMap<>();

      private ActiveStop(UUID owner, int remainingTicks, int totalTicks, TheWorldTimeStopManager.Reason reason, int initialCountdownHoldTicks) {
         this.owner = owner;
         this.remainingTicks = remainingTicks;
         this.totalTicks = totalTicks;
         this.reason = reason;
         this.initialCountdownHoldTicks = Math.max(0, initialCountdownHoldTicks);
      }
   }

   private static record FrozenTransform(double x, double y, double z, float yaw, float pitch, float bodyYaw, float headYaw, Vec3 originalMotion) {
      private static TheWorldTimeStopManager.FrozenTransform capture(Entity entity) {
         float body = entity instanceof LivingEntity living ? living.yBodyRot : entity.getYRot();
         float head = entity instanceof LivingEntity livingx ? livingx.yHeadRot : entity.getYRot();
         return new TheWorldTimeStopManager.FrozenTransform(
            entity.getX(), entity.getY(), entity.getZ(), entity.getYRot(), entity.getXRot(), body, head, entity.getDeltaMovement()
         );
      }

      private void enforce(Entity entity) {
         entity.absMoveTo(this.x, this.y, this.z, this.yaw, this.pitch);
         entity.xo = this.x;
         entity.yo = this.y;
         entity.zo = this.z;
         entity.xOld = this.x;
         entity.yOld = this.y;
         entity.zOld = this.z;
         entity.yRotO = this.yaw;
         entity.xRotO = this.pitch;
         entity.setDeltaMovement(Vec3.ZERO);
         if (entity instanceof LivingEntity living) {
            living.yBodyRot = this.bodyYaw;
            living.yBodyRotO = this.bodyYaw;
            living.yHeadRot = this.headYaw;
            living.yHeadRotO = this.headYaw;
         }
      }

      private void release(Entity entity) {
         entity.setDeltaMovement(this.originalMotion);
         entity.xo = entity.getX();
         entity.yo = entity.getY();
         entity.zo = entity.getZ();
         entity.xOld = entity.getX();
         entity.yOld = entity.getY();
         entity.zOld = entity.getZ();
      }
   }

   public static enum Reason {
      NORMAL,
      COUNTER;
   }
}
