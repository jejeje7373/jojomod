package com.jojo.mod.vampire;

import com.jojo.mod.combat.CombatTargetRules;
import com.jojo.mod.network.ModNetwork;
import com.jojo.mod.sequence.StoneMaskServerSequence;
import com.jojo.mod.vampire.animation.VampireAnimationNames;
import com.jojo.mod.vampire.skill.VampireSkillRuntime;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class VampireCombatHandler {
   private static final Map<UUID, VampireCombatHandler.PendingPunch> PENDING_PUNCHES = new HashMap<>();

   private VampireCombatHandler() {
   }

   public static void tryBasicPunch(ServerPlayer player) {
      if (canStartPunch(player)) {
         long now = player.level().getGameTime();
         int nextCombo = getNextCombo(player, now);
         boolean finisher = VampireBalance.isFinisher(nextCombo);
         VampireData.setComboIndex(player, nextCombo);
         VampireData.setLastComboTime(player, now);
         VampireData.setAttackCooldown(player, VampireBalance.attackCooldownTicks(nextCombo));
         startSelfDashAndMovementLock(player, nextCombo);
         player.swing(InteractionHand.MAIN_HAND, true);
         ModNetwork.sendPlayerAnimationToTracking(player, VampireAnimationNames.basicPunch(nextCombo));
         int delay = VampireBalance.hitboxDelayTicks(nextCombo);
         if (delay <= 0) {
            executePunchHitbox(player, nextCombo, finisher);
         } else {
            PENDING_PUNCHES.put(player.getUUID(), new VampireCombatHandler.PendingPunch(player.level().dimension(), now + (long)delay, nextCombo, finisher));
         }

         VampireManager.sync(player);
      }
   }

   public static void tickPendingPunches(ServerPlayer player) {
      if (player != null) {
         VampireCombatHandler.PendingPunch pending = PENDING_PUNCHES.get(player.getUUID());
         if (pending != null) {
            if (!pending.dimension.equals(player.level().dimension())) {
               PENDING_PUNCHES.remove(player.getUUID());
            } else {
               long now = player.level().getGameTime();
               if (now >= pending.executeAtTick) {
                  PENDING_PUNCHES.remove(player.getUUID());
                  executePunchHitbox(player, pending.combo, pending.finisher);
               }
            }
         }
      }
   }

   public static void cancelPendingPunch(Player player) {
      if (player != null) {
         PENDING_PUNCHES.remove(player.getUUID());
         VampireData.clearAttackMovement(player);
      }
   }

   public static void tickSelfDashAndMovementLock(ServerPlayer player) {
      if (player != null) {
         if (!VampireStunHandler.isStunned(player) && VampireData.isVampire(player) && VampireData.isCombatMode(player)) {
            int lockTicks = VampireData.getAttackMoveLockTicks(player);
            if (lockTicks <= 0) {
               VampireData.clearAttackMovement(player);
            } else {
               int dashTicks = VampireData.getAttackDashTicks(player);
               Vec3 motion = player.getDeltaMovement();
               if (dashTicks > 0) {
                  player.setDeltaMovement(VampireData.getAttackDashX(player), motion.y, VampireData.getAttackDashZ(player));
                  VampireData.setAttackDash(player, dashTicks - 1, VampireData.getAttackDashX(player), VampireData.getAttackDashZ(player));
               } else {
                  player.setDeltaMovement(0.0, motion.y, 0.0);
               }

               player.setSprinting(false);
               player.hasImpulse = true;
               syncEntityMotion(player);
               VampireData.setAttackMoveLockTicks(player, lockTicks - 1);
            }
         } else {
            VampireData.clearAttackMovement(player);
         }
      }
   }

   private static void startSelfDashAndMovementLock(ServerPlayer player, int combo) {
      int lockTicks = VampireBalance.selfMovementLockTicks(combo);
      if (lockTicks <= 0) {
         VampireData.clearAttackMovement(player);
      } else {
         Vec3 direction = buildHorizontalLookDirection(player);
         double speed = VampireBalance.selfDashSpeed(combo);
         int dashTicks = Math.min(VampireBalance.selfDashTicks(combo), lockTicks);
         VampireData.setAttackMoveLockTicks(player, lockTicks);
         VampireData.setAttackDash(player, dashTicks, direction.x * speed, direction.z * speed);
      }
   }

   private static boolean canStartPunch(ServerPlayer player) {
      return !canResolvePunch(player) ? false : VampireData.getAttackCooldown(player) <= 0;
   }

   private static boolean canResolvePunch(ServerPlayer player) {
      if (player == null || !player.isAlive() || player.isSpectator()) {
         return false;
      } else if (StoneMaskServerSequence.isActive(player)) {
         return false;
      } else if (VampireStunHandler.isStunned(player)) {
         cancelPendingPunch(player);
         return false;
      } else {
         return VampireSkillRuntime.isBusy(player) ? false : VampireData.isVampire(player) && VampireData.isCombatMode(player);
      }
   }

   private static int getNextCombo(ServerPlayer player, long now) {
      long last = VampireData.getLastComboTime(player);
      int current = VampireData.getComboIndex(player);
      if (last > 0L && now - last <= 20L) {
         int next = current + 1;
         return next > 5 ? 1 : next;
      } else {
         return 1;
      }
   }

   private static void executePunchHitbox(ServerPlayer player, int combo, boolean finisher) {
      if (canResolvePunch(player)) {
         AABB hitbox = buildPunchHitbox(player);
         ModNetwork.sendVampireAttackHitboxDebugToTracking(player, hitbox, finisher);
         findPunchTarget(player, hitbox).ifPresent(entity -> hitTarget(player, entity, combo, finisher));
      }
   }

   private static AABB buildPunchHitbox(ServerPlayer player) {
      Vec3 look = player.getLookAngle().normalize();
      if (look.lengthSqr() < 1.0E-5) {
         look = new Vec3(0.0, 0.0, 1.0);
      }

      Vec3 base = player.getEyePosition(1.0F).subtract(0.0, 0.46, 0.0);
      Vec3 start = base.add(look.scale(0.18));
      Vec3 end = base.add(look.scale(2.85));
      return new AABB(start, end).inflate(0.72, 0.86, 0.72);
   }

   private static Optional<LivingEntity> findPunchTarget(ServerPlayer player, AABB hitbox) {
      List<LivingEntity> candidates = player.level()
         .getEntitiesOfClass(LivingEntity.class, hitbox, entity -> isValidTarget(player, entity) && entity.getBoundingBox().intersects(hitbox));
      Vec3 origin = player.getEyePosition(1.0F);
      Vec3 look = player.getLookAngle().normalize();
      return candidates.stream().min(Comparator.comparingDouble(entity -> scoreTarget(entity, origin, look)));
   }

   private static boolean isValidTarget(Player player, LivingEntity target) {
      return target != null
         && target != player
         && target.isAlive()
         && !target.isSpectator()
         && CombatTargetRules.canReceiveJojoAttack(player, target)
         && !player.isAlliedTo(target);
   }

   private static double scoreTarget(LivingEntity target, Vec3 origin, Vec3 look) {
      Vec3 center = target.getBoundingBox().getCenter();
      Vec3 toTarget = center.subtract(origin);
      double projected = Math.max(0.0, toTarget.dot(look));
      double rawDistance = center.distanceToSqr(origin);
      return projected + rawDistance * 0.035;
   }

   private static void hitTarget(ServerPlayer player, LivingEntity target, int combo, boolean finisher) {
      float damage = VampireBalance.damage(combo);
      int stunTicks = VampireBalance.stunTicks(combo);
      double knockback = VampireBalance.knockback(combo);
      target.invulnerableTime = 0;
      boolean hurt = target.hurt(player.damageSources().playerAttack(player), damage);
      if (hurt) {
         applyKnockback(player, target, knockback);
         VampireStunHandler.stun(target, stunTicks, VampireBalance.knockbackMotionTicks(combo));
      }
   }

   private static void applyKnockback(ServerPlayer player, LivingEntity target, double strength) {
      if (!(strength <= 0.0)) {
         double x = player.getX() - target.getX();
         double z = player.getZ() - target.getZ();
         if (x * x + z * z < 1.0E-5) {
            Vec3 look = buildHorizontalLookDirection(player);
            x = -look.x;
            z = -look.z;
         }

         target.knockback(strength, x, z);
         target.hasImpulse = true;
         target.hurtMarked = true;
         syncEntityMotion(target);
      }
   }

   private static Vec3 buildHorizontalLookDirection(ServerPlayer player) {
      Vec3 look = player.getLookAngle();
      Vec3 horizontal = new Vec3(look.x, 0.0, look.z);
      return horizontal.lengthSqr() >= 1.0E-5 ? horizontal.normalize() : Vec3.directionFromRotation(0.0F, player.getYRot()).multiply(1.0, 0.0, 1.0).normalize();
   }

   private static void syncEntityMotion(LivingEntity target) {
      target.hasImpulse = true;
      target.hurtMarked = true;
      if (target.level() instanceof ServerLevel serverLevel) {
         serverLevel.getChunkSource().broadcastAndSend(target, new ClientboundSetEntityMotionPacket(target));
      }

      if (target instanceof ServerPlayer serverPlayer) {
         serverPlayer.connection.send(new ClientboundSetEntityMotionPacket(target));
      }
   }

   private static record PendingPunch(ResourceKey<Level> dimension, long executeAtTick, int combo, boolean finisher) {
   }
}
