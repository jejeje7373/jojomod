package com.jojo.mod.stand.theworld;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.Map.Entry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;

public final class TheWorldStoppedDamageQueue {
   private static final int MAX_HITS_PER_TARGET = 4096;
   private static final Map<ResourceKey<Level>, TheWorldStoppedDamageQueue.DimensionQueue> QUEUES = new HashMap<>();
   private static final ThreadLocal<Boolean> APPLYING_QUEUED_DAMAGE = ThreadLocal.withInitial(() -> Boolean.FALSE);
   private static long nextSequence;

   private TheWorldStoppedDamageQueue() {
   }

   public static boolean tryQueue(LivingEntity attacker, LivingEntity target, float damage, int stunTicks, double knockback, boolean ignoreIFrames) {
      if (attacker != null && target != null && attacker.level() == target.level()) {
         if (attacker.level() instanceof ServerLevel level) {
            if (!TheWorldTimeStopManager.isActive(level)) {
               return false;
            } else if (!TheWorldTimeStopManager.isOwnerEntity(attacker)) {
               return false;
            } else if (!TheWorldTimeStopManager.shouldFreeze(target)) {
               return false;
            } else {
               TheWorldStoppedDamageQueue.DimensionQueue dimensionQueue = QUEUES.computeIfAbsent(
                  level.dimension(), ignored -> new TheWorldStoppedDamageQueue.DimensionQueue()
               );
               List<TheWorldStoppedDamageQueue.QueuedHit> targetHits = dimensionQueue.collecting
                  .computeIfAbsent(target.getUUID(), ignored -> new ArrayList<>());
               if (targetHits.size() >= 4096) {
                  return true;
               } else {
                  double knockbackX = attacker.getX() - target.getX();
                  double knockbackZ = attacker.getZ() - target.getZ();
                  targetHits.add(
                     new TheWorldStoppedDamageQueue.QueuedHit(
                        attacker.getUUID(),
                        Math.max(0.0F, damage) * 5.0F,
                        Math.max(1, stunTicks),
                        Math.max(0.0, knockback),
                        true,
                        knockbackX,
                        knockbackZ,
                        nextSequence++
                     )
                  );
                  return true;
               }
            }
         } else {
            return false;
         }
      } else {
         return false;
      }
   }

   public static void beginRelease(ServerLevel level) {
      if (level != null) {
         TheWorldStoppedDamageQueue.DimensionQueue dimensionQueue = QUEUES.get(level.dimension());
         if (dimensionQueue != null) {
            for (Entry<UUID, List<TheWorldStoppedDamageQueue.QueuedHit>> entry : dimensionQueue.collecting.entrySet()) {
               UUID targetId = entry.getKey();
               List<TheWorldStoppedDamageQueue.QueuedHit> ordered = new ArrayList<>();
               ArrayDeque<TheWorldStoppedDamageQueue.QueuedHit> alreadyWaiting = dimensionQueue.releasing.get(targetId);
               if (alreadyWaiting != null) {
                  ordered.addAll(alreadyWaiting);
               }

               ordered.addAll(entry.getValue());
               ordered.sort(
                  Comparator.comparingDouble(TheWorldStoppedDamageQueue.QueuedHit::damage)
                     .reversed()
                     .thenComparingLong(TheWorldStoppedDamageQueue.QueuedHit::sequence)
               );
               dimensionQueue.releasing.put(targetId, new ArrayDeque<>(ordered));
            }

            dimensionQueue.collecting.clear();
            dimensionQueue.nextApplyGameTime = Math.max(dimensionQueue.nextApplyGameTime, level.getGameTime() + 1L);
         }
      }
   }

   public static void tick(ServerLevel level) {
      if (level != null && !TheWorldTimeStopManager.isActive(level)) {
         TheWorldStoppedDamageQueue.DimensionQueue dimensionQueue = QUEUES.get(level.dimension());
         if (dimensionQueue != null && level.getGameTime() >= dimensionQueue.nextApplyGameTime) {
            Iterator<Entry<UUID, ArrayDeque<TheWorldStoppedDamageQueue.QueuedHit>>> iterator = dimensionQueue.releasing.entrySet().iterator();

            while (iterator.hasNext()) {
               Entry<UUID, ArrayDeque<TheWorldStoppedDamageQueue.QueuedHit>> entry = iterator.next();
               if (level.getEntity(entry.getKey()) instanceof LivingEntity target && target.isAlive() && !target.isRemoved()) {
                  ArrayDeque<TheWorldStoppedDamageQueue.QueuedHit> hits = entry.getValue();
                  TheWorldStoppedDamageQueue.QueuedHit hit = hits.pollFirst();
                  if (hit != null) {
                     APPLYING_QUEUED_DAMAGE.set(Boolean.TRUE);

                     try {
                        TheWorldCombatHandler.applyReleasedStoppedTimeHit(
                           level,
                           hit.attackerId(),
                           target,
                           hit.damage(),
                           hit.stunTicks(),
                           hit.knockback(),
                           hit.ignoreIFrames(),
                           hit.knockbackX(),
                           hit.knockbackZ()
                        );
                     } finally {
                        APPLYING_QUEUED_DAMAGE.set(Boolean.FALSE);
                     }
                  }

                  if (hits.isEmpty() || !target.isAlive()) {
                     iterator.remove();
                  }
                  continue;
               }

               iterator.remove();
            }

            dimensionQueue.nextApplyGameTime = level.getGameTime() + 1L;
            if (dimensionQueue.collecting.isEmpty() && dimensionQueue.releasing.isEmpty()) {
               QUEUES.remove(level.dimension());
            }
         }
      }
   }

   public static boolean isApplyingQueuedDamage() {
      return APPLYING_QUEUED_DAMAGE.get();
   }

   public static void clearDimension(ServerLevel level) {
      if (level != null) {
         QUEUES.remove(level.dimension());
      }
   }

   private static final class DimensionQueue {
      private final Map<UUID, List<TheWorldStoppedDamageQueue.QueuedHit>> collecting = new HashMap<>();
      private final Map<UUID, ArrayDeque<TheWorldStoppedDamageQueue.QueuedHit>> releasing = new HashMap<>();
      private long nextApplyGameTime;
   }

   private static record QueuedHit(
      UUID attackerId, float damage, int stunTicks, double knockback, boolean ignoreIFrames, double knockbackX, double knockbackZ, long sequence
   ) {
   }
}
