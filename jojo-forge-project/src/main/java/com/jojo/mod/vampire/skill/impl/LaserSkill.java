package com.jojo.mod.vampire.skill.impl;

import com.jojo.mod.combat.CombatTargetRules;
import com.jojo.mod.combat.ServerPlayerMovementLock;
import com.jojo.mod.network.ModNetwork;
import com.jojo.mod.vampire.VampireCombatHandler;
import com.jojo.mod.vampire.skill.VampireSkill;
import com.jojo.mod.vampire.skill.VampireSkillContext;
import com.jojo.mod.vampire.skill.VampireSkillSlot;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;

public final class LaserSkill implements VampireSkill {
   public static final int ACTIVE_TICKS = 60;
   public static final int FIRE_START_TICK = 15;
   public static final int FIRE_END_TICK = 60;
   public static final double RANGE = 128.0;
   private static final int COOLDOWN_TICKS = 200;
   private static final int INPUT_LOCK_TICKS = 60;
   private static final double HIT_RADIUS = 0.5;
   private static final double SWEEP_SAMPLE_DEGREES = 2.0;
   private static final int MAX_SWEEP_SAMPLES = 32;
   private static final float MAX_BODY_YAW_OFFSET = 32.0F;
   private static final float MAX_BODY_YAW_STEP_PER_REPORT = 8.0F;
   private static final float DAMAGE = 19.0F;
   private static final int FIRE_SECONDS = 5;
   private static final Map<UUID, LaserSkill.LaserState> ACTIVE = new HashMap<>();

   @Override
   public VampireSkillSlot slot() {
      return VampireSkillSlot.SKILL_3;
   }

   @Override
   public int cooldownTicks() {
      return 200;
   }

   @Override
   public int activeTicks() {
      return 60;
   }

   @Override
   public int inputLockTicks() {
      return 60;
   }

   @Override
   public void start(VampireSkillContext context) {
      ServerPlayer player = context.player();
      float lockedYaw = player.getYRot();
      Vec3 initialAim = safeDirection(Vec3.directionFromRotation(0.0F, lockedYaw));
      LaserSkill.LaserState state = new LaserSkill.LaserState(player, player.getEyePosition(1.0F), initialAim, lockedYaw);
      ACTIVE.put(player.getUUID(), state);
      VampireCombatHandler.cancelPendingPunch(player);
      state.applyOwnerLock(player);
      ModNetwork.sendPlayerAnimationToTracking(player, "vampire_laser");
      ModNetwork.sendVampireLaserEffectToTracking(player, 60);
   }

   @Override
   public void tick(VampireSkillContext context, int elapsedTicks) {
      ServerPlayer player = context.player();
      LaserSkill.LaserState state = ACTIVE.get(player.getUUID());
      if (state != null) {
         state.applyOwnerLock(player);
         if (elapsedTicks >= 15 && elapsedTicks < 60) {
            hitSweptBeam(context, state);
         }
      }
   }

   @Override
   public void stop(VampireSkillContext context, VampireSkill.StopReason reason) {
      ServerPlayer player = context.player();
      ACTIVE.remove(player.getUUID());
      zeroOwnerMotion(player);
      ModNetwork.sendVampireLaserEffectToTracking(player, 0);
   }

   public static boolean isSuperArmorActive(LivingEntity entity) {
      return entity != null && ACTIVE.containsKey(entity.getUUID());
   }

   public static void acceptClientAim(ServerPlayer player, Vec3 origin, Vec3 direction, float bodyYaw) {
      if (player != null && origin != null && direction != null && isFinite(origin) && isFinite(direction) && Float.isFinite(bodyYaw)) {
         LaserSkill.LaserState state = ACTIVE.get(player.getUUID());
         if (state != null && !(direction.lengthSqr() < 1.0E-6) && !(origin.distanceToSqr(player.getEyePosition(1.0F)) > 4.0)) {
            state.aimOrigin = origin;
            state.aimDirection = direction.normalize();
            float requestedOffset = Mth.clamp(Mth.wrapDegrees(bodyYaw - state.baseYaw), -32.0F, 32.0F);
            float requestedYaw = Mth.wrapDegrees(state.baseYaw + requestedOffset);
            float yawStep = Mth.clamp(Mth.wrapDegrees(requestedYaw - state.lockedYaw), -8.0F, 8.0F);
            state.lockedYaw = Mth.wrapDegrees(state.lockedYaw + yawStep);
            ModNetwork.sendVampireLaserAimToTracking(player, state.aimDirection, state.lockedYaw);
         }
      }
   }

   private static void hitSweptBeam(VampireSkillContext context, LaserSkill.LaserState state) {
      Vec3 currentOrigin = state.aimOrigin;
      Vec3 currentDirection = safeDirection(state.aimDirection);
      if (!state.hasProcessedBeam) {
         traceBeamRay(context, state, currentOrigin, currentDirection);
         state.previousBeamOrigin = currentOrigin;
         state.previousBeamDirection = currentDirection;
         state.hasProcessedBeam = true;
      } else {
         Vec3 previousDirection = safeDirection(state.previousBeamDirection);
         double dot = Mth.clamp(previousDirection.dot(currentDirection), -1.0, 1.0);
         double angleDegrees = Math.toDegrees(Math.acos(dot));
         int samples = Mth.clamp((int)Math.ceil(angleDegrees / 2.0), 1, 32);

         for (int sample = 1; sample <= samples; sample++) {
            double progress = (double)sample / (double)samples;
            Vec3 origin = state.previousBeamOrigin.lerp(currentOrigin, progress);
            Vec3 direction = slerpDirection(previousDirection, currentDirection, progress);
            traceBeamRay(context, state, origin, direction);
         }

         state.previousBeamOrigin = currentOrigin;
         state.previousBeamDirection = currentDirection;
      }
   }

   private static void traceBeamRay(VampireSkillContext context, LaserSkill.LaserState state, Vec3 origin, Vec3 direction) {
      ServerPlayer player = context.player();
      Vec3 start = origin.add(direction.scale(0.05));
      Vec3 unclippedEnd = start.add(direction.scale(128.0));
      BlockHitResult blockHit = context.level().clip(new ClipContext(start, unclippedEnd, Block.COLLIDER, Fluid.NONE, player));
      Vec3 end = blockHit.getType() == Type.MISS ? unclippedEnd : blockHit.getLocation();
      AABB searchBox = new AABB(start, end).inflate(0.5);

      for (LivingEntity target : context.level()
         .getEntitiesOfClass(
            LivingEntity.class,
            searchBox,
            targetx -> isValidTarget(player, targetx) && !state.hitEntityIds.contains(targetx.getId()) && intersectsBeam(targetx, start, end)
         )) {
         state.hitEntityIds.add(target.getId());
         target.invulnerableTime = 0;
         if (target.hurt(player.damageSources().playerAttack(player), 19.0F)) {
            target.setSecondsOnFire(5);
         }
      }
   }

   private static Vec3 slerpDirection(Vec3 from, Vec3 to, double progress) {
      Vec3 start = safeDirection(from);
      Vec3 end = safeDirection(to);
      double dot = Mth.clamp(start.dot(end), -1.0, 1.0);
      if (dot > 0.9995) {
         return safeDirection(start.lerp(end, progress));
      } else {
         double angle = Math.acos(dot);
         double sinAngle = Math.sin(angle);
         if (Math.abs(sinAngle) < 1.0E-6) {
            return progress < 0.5 ? start : end;
         } else {
            double startWeight = Math.sin((1.0 - progress) * angle) / sinAngle;
            double endWeight = Math.sin(progress * angle) / sinAngle;
            return safeDirection(start.scale(startWeight).add(end.scale(endWeight)));
         }
      }
   }

   private static boolean intersectsBeam(LivingEntity target, Vec3 start, Vec3 end) {
      return target.getBoundingBox().inflate(0.5).clip(start, end).isPresent();
   }

   private static boolean isValidTarget(Player player, LivingEntity target) {
      return target != null
         && target != player
         && target.isAlive()
         && !target.isSpectator()
         && CombatTargetRules.canReceiveJojoAttack(player, target)
         && !player.isAlliedTo(target);
   }

   private static Vec3 safeDirection(Vec3 direction) {
      return direction != null && isFinite(direction) && !(direction.lengthSqr() < 1.0E-6) ? direction.normalize() : new Vec3(0.0, 0.0, 1.0);
   }

   private static boolean isFinite(Vec3 value) {
      return Double.isFinite(value.x) && Double.isFinite(value.y) && Double.isFinite(value.z);
   }

   private static void applyServerBodyFacing(ServerPlayer player, float yaw) {
      player.setYBodyRot(yaw);
      player.yBodyRotO = yaw;
      player.setYHeadRot(yaw);
      player.yHeadRotO = yaw;
   }

   private static void zeroOwnerMotion(ServerPlayer player) {
      ServerPlayerMovementLock.release(player);
   }

   private static final class LaserState {
      private final Set<Integer> hitEntityIds = new HashSet<>();
      private final double lockedX;
      private final double lockedY;
      private final double lockedZ;
      private final float baseYaw;
      private float lockedYaw;
      private Vec3 aimOrigin;
      private Vec3 aimDirection;
      private Vec3 previousBeamOrigin;
      private Vec3 previousBeamDirection;
      private boolean hasProcessedBeam;

      private LaserState(ServerPlayer player, Vec3 aimOrigin, Vec3 aimDirection, float lockedYaw) {
         this.lockedX = player.getX();
         this.lockedY = player.getY();
         this.lockedZ = player.getZ();
         this.baseYaw = lockedYaw;
         this.lockedYaw = lockedYaw;
         this.aimOrigin = aimOrigin;
         this.aimDirection = aimDirection;
      }

      private void applyOwnerLock(ServerPlayer player) {
         ServerPlayerMovementLock.apply(player, this.lockedX, this.lockedY, this.lockedZ);
         player.hurtTime = 0;
         player.hurtDuration = 0;
         LaserSkill.applyServerBodyFacing(player, this.lockedYaw);
      }
   }
}
