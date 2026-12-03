package com.jojo.mod.vampire.skill;

import com.jojo.mod.sequence.StoneMaskServerSequence;
import com.jojo.mod.vampire.VampireCombatHandler;
import com.jojo.mod.vampire.VampireData;
import com.jojo.mod.vampire.VampireManager;
import com.jojo.mod.vampire.VampireStunHandler;
import com.jojo.mod.vampire.skill.impl.VampireWeakUltimateSkill;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;

public final class VampireSkillRuntime {
   private static final Map<UUID, int[]> COOLDOWNS = new HashMap<>();
   private static final Map<UUID, Integer> INPUT_LOCK_TICKS = new HashMap<>();
   private static final Map<UUID, VampireSkillRuntime.ActiveSkillState> ACTIVE_SKILLS = new HashMap<>();

   private VampireSkillRuntime() {
   }

   public static void tryUseSkill(ServerPlayer player, int rawSlot) {
      VampireSkillSlot slot = VampireSkillSlot.fromIndex(rawSlot);
      if (slot != null && canStartAnySkill(player)) {
         VampireSkill skill = VampireSkillRegistry.get(slot);
         if (skill != null && getCooldown(player, slot) <= 0 && !isBusy(player)) {
            long now = player.level().getGameTime();
            VampireSkillContext context = new VampireSkillContext(player, slot, now);
            if (skill.canStart(context)) {
               VampireCombatHandler.cancelPendingPunch(player);
               skill.start(context);
               boolean deferCooldownUntilEnd = skill.activeTicks() > 0 && skill.cooldownStartsWhenSkillEnds();
               if (!deferCooldownUntilEnd) {
                  setCooldown(player, slot, skill.cooldownTicks());
               }

               setInputLock(player, skill.inputLockTicks());
               if (skill.activeTicks() > 0) {
                  ACTIVE_SKILLS.put(
                     player.getUUID(),
                     new VampireSkillRuntime.ActiveSkillState(skill, slot, player.level().dimension(), now, skill.activeTicks(), deferCooldownUntilEnd)
                  );
               }

               VampireManager.sync(player);
            }
         }
      }
   }

   public static void tickPlayer(ServerPlayer player) {
      if (player != null) {
         tickCooldowns(player);
         tickInputLock(player);
         tickActiveSkill(player);
      }
   }

   public static boolean handleOwnerAttack(LivingAttackEvent event) {
      if (event != null && event.getEntity() instanceof ServerPlayer player) {
         VampireSkillRuntime.ActiveSkillState active = ACTIVE_SKILLS.get(player.getUUID());
         if (active == null || active.skill == null) {
            return false;
         } else if (!active.dimension.equals(player.level().dimension())) {
            return false;
         } else {
            VampireSkillContext context = new VampireSkillContext(player, active.slot, player.level().getGameTime());
            return active.skill.onOwnerAttack(context, event);
         }
      } else {
         return false;
      }
   }

   public static boolean handleOwnerHurt(LivingHurtEvent event) {
      if (event != null && event.getEntity() instanceof ServerPlayer player) {
         VampireSkillRuntime.ActiveSkillState active = ACTIVE_SKILLS.get(player.getUUID());
         if (active == null || active.skill == null) {
            return false;
         } else if (!active.dimension.equals(player.level().dimension())) {
            return false;
         } else {
            VampireSkillContext context = new VampireSkillContext(player, active.slot, player.level().getGameTime());
            return active.skill.onOwnerHurt(context, event);
         }
      } else {
         return false;
      }
   }

   public static void extendInputLock(Player player, int ticks) {
      if (player != null && ticks > 0) {
         UUID id = player.getUUID();
         int current = INPUT_LOCK_TICKS.getOrDefault(id, 0);
         INPUT_LOCK_TICKS.put(id, Math.max(current, ticks));
      }
   }

   public static void clearInputLock(Player player) {
      if (player != null) {
         INPUT_LOCK_TICKS.remove(player.getUUID());
      }
   }

   public static void startDeferredCooldownNow(ServerPlayer player, VampireSkillSlot slot, int ticks) {
      if (player != null && slot != null && ticks > 0) {
         VampireSkillRuntime.ActiveSkillState active = ACTIVE_SKILLS.get(player.getUUID());
         if (active != null && active.slot == slot && active.deferCooldownUntilEnd && !active.deferredCooldownStarted) {
            active.deferredCooldownStarted = true;
            setCooldown(player, slot, ticks);
            VampireManager.sync(player);
         }
      }
   }

   public static boolean isBusy(Player player) {
      if (player == null) {
         return false;
      } else {
         UUID id = player.getUUID();
         if (INPUT_LOCK_TICKS.getOrDefault(id, 0) > 0) {
            return true;
         } else {
            VampireSkillRuntime.ActiveSkillState active = ACTIVE_SKILLS.get(id);
            if (active != null && player instanceof ServerPlayer serverPlayer) {
               if (!active.dimension.equals(player.level().dimension())) {
                  return false;
               } else {
                  VampireSkillContext context = new VampireSkillContext(serverPlayer, active.slot, serverPlayer.level().getGameTime());
                  return active.skill.blocksInputWhileActive(context);
               }
            } else {
               return false;
            }
         }
      }
   }

   public static int getCooldown(Player player, VampireSkillSlot slot) {
      if (player != null && slot != null) {
         int[] cooldowns = COOLDOWNS.get(player.getUUID());
         return cooldowns == null ? 0 : Math.max(0, cooldowns[slot.index()]);
      } else {
         return 0;
      }
   }

   public static void clear(Player player) {
      if (player != null) {
         UUID id = player.getUUID();
         COOLDOWNS.remove(id);
         INPUT_LOCK_TICKS.remove(id);
         VampireSkillRuntime.ActiveSkillState active = ACTIVE_SKILLS.remove(id);
         if (active != null && player instanceof ServerPlayer serverPlayer) {
            active.skill.stop(new VampireSkillContext(serverPlayer, active.slot, serverPlayer.level().getGameTime()), VampireSkill.StopReason.CLEARED);
         }
      }
   }

   private static boolean canStartAnySkill(ServerPlayer player) {
      if (player == null || !player.isAlive() || player.isSpectator()) {
         return false;
      } else {
         return VampireData.isVampire(player) && VampireData.isCombatMode(player)
            ? !StoneMaskServerSequence.isActive(player) && !VampireStunHandler.isStunned(player)
            : false;
      }
   }

   private static void setCooldown(Player player, VampireSkillSlot slot, int ticks) {
      if (player != null && slot != null && ticks > 0) {
         int[] cooldowns = COOLDOWNS.computeIfAbsent(player.getUUID(), ignored -> new int[6]);
         cooldowns[slot.index()] = Math.max(cooldowns[slot.index()], ticks);
      }
   }

   private static void setInputLock(Player player, int ticks) {
      if (player != null && ticks > 0) {
         INPUT_LOCK_TICKS.put(player.getUUID(), ticks);
      }
   }

   private static void tickCooldowns(Player player) {
      int[] cooldowns = COOLDOWNS.get(player.getUUID());
      if (cooldowns != null) {
         boolean any = false;

         for (int i = 1; i <= 5; i++) {
            if (cooldowns[i] > 0) {
               cooldowns[i]--;
            }

            any |= cooldowns[i] > 0;
         }

         if (!any) {
            COOLDOWNS.remove(player.getUUID());
         }
      }
   }

   private static void tickInputLock(Player player) {
      UUID id = player.getUUID();
      int ticks = INPUT_LOCK_TICKS.getOrDefault(id, 0);
      if (ticks <= 0) {
         INPUT_LOCK_TICKS.remove(id);
      } else {
         if (ticks == 1) {
            INPUT_LOCK_TICKS.remove(id);
         } else {
            INPUT_LOCK_TICKS.put(id, ticks - 1);
         }
      }
   }

   private static void tickActiveSkill(ServerPlayer player) {
      UUID id = player.getUUID();
      VampireSkillRuntime.ActiveSkillState active = ACTIVE_SKILLS.get(id);
      if (active != null) {
         boolean capturedWeakSequence = active.skill instanceof VampireWeakUltimateSkill && VampireWeakUltimateSkill.hasCapturedSequence(player);
         boolean invalidDimension = !active.dimension.equals(player.level().dimension());
         boolean invalidOwner = !player.isAlive() || player.isRemoved() || player.isSpectator();
         boolean normalInterruption = !capturedWeakSequence && !canStartAnySkill(player);
         if (!invalidDimension && !invalidOwner && !normalInterruption) {
            long now = player.level().getGameTime();
            int elapsed = (int)Math.max(0L, now - active.startTick);
            VampireSkillContext context = new VampireSkillContext(player, active.slot, now);
            active.skill.tick(context, elapsed);
            if (elapsed >= active.maxTicks || active.skill.isFinished(context, elapsed)) {
               finishActiveSkill(player, id, active, VampireSkill.StopReason.FINISHED);
            }
         } else {
            finishActiveSkill(player, id, active, VampireSkill.StopReason.INTERRUPTED);
         }
      }
   }

   private static void finishActiveSkill(ServerPlayer player, UUID playerId, VampireSkillRuntime.ActiveSkillState active, VampireSkill.StopReason reason) {
      ACTIVE_SKILLS.remove(playerId);
      VampireSkillContext context = new VampireSkillContext(player, active.slot, player.level().getGameTime());
      active.skill.stop(context, reason);
      if (active.deferCooldownUntilEnd && !active.deferredCooldownStarted) {
         setCooldown(player, active.slot, active.skill.cooldownTicks());
         VampireManager.sync(player);
      }
   }

   private static final class ActiveSkillState {
      private final VampireSkill skill;
      private final VampireSkillSlot slot;
      private final ResourceKey<Level> dimension;
      private final long startTick;
      private final int maxTicks;
      private final boolean deferCooldownUntilEnd;
      private boolean deferredCooldownStarted;

      private ActiveSkillState(
         VampireSkill skill, VampireSkillSlot slot, ResourceKey<Level> dimension, long startTick, int maxTicks, boolean deferCooldownUntilEnd
      ) {
         this.skill = skill;
         this.slot = slot;
         this.dimension = dimension;
         this.startTick = startTick;
         this.maxTicks = maxTicks;
         this.deferCooldownUntilEnd = deferCooldownUntilEnd;
      }
   }
}
