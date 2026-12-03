package com.jojo.mod.vampire.skill.impl;

import com.jojo.mod.combat.CombatTargetRules;
import com.jojo.mod.network.ModNetwork;
import com.jojo.mod.vampire.VampireStunHandler;
import com.jojo.mod.vampire.skill.VampireSkill;
import com.jojo.mod.vampire.skill.VampireSkillContext;
import com.jojo.mod.vampire.skill.VampireSkillSlot;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class ChargeSkill implements VampireSkill {
   private static final int ACTIVE_TICKS = 14;
   private static final int COOLDOWN_TICKS = 80;
   private static final int INPUT_LOCK_TICKS = 16;
   public static final double DASH_SPEED = 0.82;
   private static final double HITBOX_FORWARD = 1.55;
   private static final double HITBOX_HALF_WIDTH = 0.95;
   private static final double HITBOX_HALF_HEIGHT = 0.95;
   private static final float DAMAGE = 3.0F;
   private static final int STUN_TICKS = 30;
   private static final int KNOCKBACK_MOTION_TICKS = 4;
   private static final double KNOCKBACK = 0.25;
   private final Map<UUID, Set<Integer>> hitEntityIdsByPlayer = new HashMap<>();

   @Override
   public VampireSkillSlot slot() {
      return VampireSkillSlot.SKILL_1;
   }

   @Override
   public int cooldownTicks() {
      return 80;
   }

   @Override
   public int activeTicks() {
      return 14;
   }

   @Override
   public int inputLockTicks() {
      return 16;
   }

   @Override
   public void start(VampireSkillContext context) {
      ServerPlayer player = context.player();
      this.hitEntityIdsByPlayer.put(player.getUUID(), new HashSet<>());
      ModNetwork.sendPlayerAnimationToTracking(player, "vampire_charge");
   }

   @Override
   public void tick(VampireSkillContext context, int elapsedTicks) {
      ServerPlayer player = context.player();
      Vec3 forward = applyChargeMovement(context);
      Set<Integer> hitEntityIds = this.hitEntityIdsByPlayer.computeIfAbsent(player.getUUID(), ignored -> new HashSet<>());
      AABB hitbox = player.getBoundingBox().move(forward.scale(1.55)).inflate(0.95, 0.95, 0.95);
      ModNetwork.sendVampireAttackHitboxDebugToTracking(player, hitbox, false);

      for (LivingEntity target : player.level()
         .getEntitiesOfClass(
            LivingEntity.class,
            hitbox,
            targetx -> isValidTarget(player, targetx) && !hitEntityIds.contains(targetx.getId()) && targetx.getBoundingBox().intersects(hitbox)
         )) {
         hitEntityIds.add(target.getId());
         hitTarget(player, target);
      }
   }

   public static Vec3 applyChargeMovement(VampireSkillContext context) {
      ServerPlayer player = context.player();
      Vec3 forward = context.horizontalLookAngle();
      Vec3 motion = player.getDeltaMovement();
      player.setDeltaMovement(forward.x * 0.82, motion.y, forward.z * 0.82);
      player.setSprinting(false);
      syncMotion(player);
      return forward;
   }

   @Override
   public void stop(VampireSkillContext context, VampireSkill.StopReason reason) {
      this.hitEntityIdsByPlayer.remove(context.player().getUUID());
   }

   private static void hitTarget(ServerPlayer player, LivingEntity target) {
      target.invulnerableTime = 0;
      boolean hurt = target.hurt(player.damageSources().playerAttack(player), 3.0F);
      if (hurt) {
         applyHorizontalKnockback(player, target, 0.25);
         VampireStunHandler.stun(target, 30, 4);
      }
   }

   private static boolean isValidTarget(Player player, LivingEntity target) {
      return target != null
         && target != player
         && target.isAlive()
         && !target.isSpectator()
         && CombatTargetRules.canReceiveJojoAttack(player, target)
         && !player.isAlliedTo(target);
   }

   private static void applyHorizontalKnockback(ServerPlayer player, LivingEntity target, double strength) {
      if (!(strength <= 0.0)) {
         double x = player.getX() - target.getX();
         double z = player.getZ() - target.getZ();
         if (x * x + z * z < 1.0E-5) {
            Vec3 look = player.getLookAngle();
            Vec3 horizontal = new Vec3(look.x, 0.0, look.z);
            if (horizontal.lengthSqr() >= 1.0E-5) {
               horizontal = horizontal.normalize();
               x = -horizontal.x;
               z = -horizontal.z;
            } else {
               x = 0.0;
               z = -1.0;
            }
         }

         target.knockback(strength, x, z);
         syncMotion(target);
      }
   }

   private static void syncMotion(LivingEntity entity) {
      entity.hasImpulse = true;
      entity.hurtMarked = true;
      if (entity.level() instanceof ServerLevel serverLevel) {
         serverLevel.getChunkSource().broadcastAndSend(entity, new ClientboundSetEntityMotionPacket(entity));
      }

      if (entity instanceof ServerPlayer serverPlayer) {
         serverPlayer.connection.send(new ClientboundSetEntityMotionPacket(entity));
      }
   }
}
