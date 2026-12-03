package com.jojo.mod.stand.theworld;

import com.jojo.mod.combat.CombatTargetRules;
import com.jojo.mod.entity.projectile.ThrownKnifeEntity;
import com.jojo.mod.entity.projectile.TuskNailProjectile;
import com.jojo.mod.network.ModNetwork;
import com.jojo.mod.stand.StandActionState;
import com.jojo.mod.stand.StandManager;
import com.jojo.mod.stand.entity.AbstractStandEntity;
import com.jojo.mod.vampire.VampireStunHandler;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;

public final class TheWorldCombatHandler {
   private TheWorldCombatHandler() {
   }

   public static boolean executeBasicAttack(ServerPlayer owner, int combo) {
      boolean finisher = combo >= 5;
      float damage = finisher ? 6.5F : 4.0F;
      int stun = finisher ? 42 : 24;
      double knockback = finisher ? 0.68 : 0.06;
      return hitNearestInFront(owner, 3.15, 0.88, 0.82, damage, stun, knockback, false);
   }

   public static boolean executeRushHit(ServerPlayer owner, boolean kick) {
      return executeRushHit(owner, kick, kick ? 0.5F : 0.4F);
   }

   public static boolean executeRushHit(ServerPlayer owner, boolean kick, float damage) {
      return hitAllInFront(owner, 4.0, 1.0, 0.95, Math.max(0.0F, damage), 6, kick ? 0.055 : 0.035, true, kick);
   }

   public static int blockIncomingProjectiles(ServerPlayer owner) {
      if (owner != null && owner.isAlive()) {
         AbstractStandEntity stand = StandManager.findOwnedStand(owner);
         if (stand == null) {
            return 0;
         } else {
            boolean kick = stand.getActionState() == StandActionState.KICK_RUSH;
            TheWorldRushGeometry.RushFrame frame = TheWorldRushGeometry.serverFrame(owner, stand, kick);
            AABB guardVolume = TheWorldRushGeometry.rushHitbox(frame, kick).inflate(0.45);
            int blocked = 0;

            for (Projectile projectile : owner.serverLevel()
               .getEntitiesOfClass(Projectile.class, guardVolume, projectilex -> projectilex.isAlive() && projectilex.getOwner() != owner)) {
               if (projectile instanceof TuskNailProjectile nail && nail.bypassesProjectileDefenses()) {
                  continue;
               }

               Entity projectileOwner = projectile.getOwner();
               if (projectileOwner == null || projectileOwner != owner && !owner.isAlliedTo(projectileOwner)) {
                  Vec3 velocity = projectile.getDeltaMovement();
                  Vec3 towardOwner = owner.getBoundingBox().getCenter().subtract(projectile.position());
                  if (!(velocity.lengthSqr() > 1.0E-6) || !(velocity.dot(towardOwner) <= 0.0)) {
                     projectile.discard();
                     blocked++;
                  }
               }
            }

            return blocked;
         }
      } else {
         return 0;
      }
   }

   public static boolean executeStrongAttack(ServerPlayer owner) {
      return hitNearestInFront(owner, 3.6, 1.03, 0.9199999999999999, 9.0F, 18, 1.05, false);
   }

   public static boolean teleport(ServerPlayer owner, Vec3 clientAimStart, Vec3 clientAimDirection, int aimedEntityId) {
      ServerLevel level = owner.serverLevel();
      Vec3 fallbackStart = owner.getEyePosition(1.0F);
      Vec3 start = sanitizeAimStart(owner, clientAimStart, fallbackStart);
      Vec3 look = sanitizeAimDirection(owner, clientAimDirection);
      Vec3 end = start.add(look.scale(54.0));
      BlockHitResult blockHit = level.clip(new ClipContext(start, end, Block.COLLIDER, Fluid.NONE, owner));
      double blockDistanceSqr = blockHit.getType() == Type.MISS ? 2916.0 : start.distanceToSqr(blockHit.getLocation());
      LivingEntity rayTarget = validateClientCrosshairTarget(owner, aimedEntityId, start, end, blockDistanceSqr);
      if (rayTarget == null) {
         rayTarget = findCrosshairTarget(owner, start, end, blockDistanceSqr);
      }

      LivingEntity target = normalizeTeleportTarget(rayTarget);
      if (target != null && isValidTarget(owner, target)) {
         Vec3 targetForward = horizontalDirection(resolveTargetBodyYaw(target));
         Vec3 desired = findSafeBehindTarget(owner, target, targetForward);
         if (desired != null) {
            float yaw = horizontalYawToward(desired, target.getBoundingBox().getCenter(), owner.getYRot());
            teleportPlayer(owner, desired, yaw, owner.getXRot());
            return applyDirectHit(owner, target, 5.5F, 40, 0.42, false);
         }
      }

      Vec3 desired = blockHit.getType() == Type.MISS ? end : blockHit.getLocation().subtract(look.scale(0.45));
      desired = findSafeTeleport(owner, desired, owner.position());
      teleportPlayer(owner, desired, owner.getYRot(), owner.getXRot());
      return false;
   }

   public static void throwKnife(ServerPlayer owner, int chargeTicks, Vec3 clientAimStart, Vec3 clientAimDirection) {
      ServerLevel level = owner.serverLevel();
      Vec3 aimStart = sanitizeAimStart(owner, clientAimStart, owner.getEyePosition(1.0F));
      Vec3 aimDirection = sanitizeAimDirection(owner, clientAimDirection);
      Vec3 aimEnd = aimStart.add(aimDirection.scale(96.0));
      BlockHitResult aimHit = level.clip(new ClipContext(aimStart, aimEnd, Block.COLLIDER, Fluid.NONE, owner));
      Vec3 aimPoint = aimHit.getType() == Type.MISS ? aimEnd : aimHit.getLocation();
      Vec3 horizontalAim = aimDirection.multiply(1.0, 0.0, 1.0);
      if (horizontalAim.lengthSqr() < 1.0E-6) {
         horizontalAim = horizontalDirection(owner.getYRot());
      }

      horizontalAim = horizontalAim.normalize();
      Vec3 bodyRight = new Vec3(horizontalAim.z, 0.0, -horizontalAim.x);
      Vec3 bodyFront = owner.position().add(0.0, (double)owner.getBbHeight() * 0.58, 0.0).add(horizontalAim.scale(0.78));
      int count = Math.max(1, 5);
      float center = (float)(count - 1) * 0.5F;

      for (int i = 0; i < count; i++) {
         float horizontalOffset = ((float)i - center) * 3.6F;
         float verticalOffset = ((i & 1) == 0 ? 0.45F : -0.45F) * Math.abs((float)i - center);
         double spawnSideOffset = (double)((float)i - center) * 0.105;
         double spawnHeightOffset = (double)(i % 3 - 1) * 0.055;
         Vec3 spawn = bodyFront.add(bodyRight.scale(spawnSideOffset)).add(0.0, spawnHeightOffset, 0.0);
         Vec3 centeredDirection = aimPoint.subtract(spawn);
         if (!(centeredDirection.lengthSqr() < 0.0625) && !(centeredDirection.dot(aimDirection) <= 0.05)) {
            centeredDirection = centeredDirection.normalize();
         } else {
            centeredDirection = aimDirection;
         }

         Vec3 shotDirection = offsetKnifeDirection(centeredDirection, horizontalOffset, verticalOffset);
         ThrownKnifeEntity knife = new ThrownKnifeEntity(level, spawn.x, spawn.y, spawn.z);
         knife.setOwner(owner);
         knife.setCombatValues(TheWorldBalance.knifeDamage(chargeTicks), 8, true);
         knife.shoot(shotDirection.x, shotDirection.y, shotDirection.z, TheWorldBalance.knifeSpeed(chargeTicks), 0.2F);
         level.addFreshEntity(knife);
      }
   }

   public static void surroundWithCounterKnives(ServerPlayer owner, LivingEntity target) {
      ServerLevel level = owner.serverLevel();
      Vec3 center = target.getBoundingBox().getCenter();
      int count = Math.max(1, 20);
      double goldenAngle = 3.141592653589793 * (3.0 - Math.sqrt(5.0));

      for (int i = 0; i < count; i++) {
         double y = 1.0 - 2.0 * (((double)i + 0.5) / (double)count);
         double radial = Math.sqrt(Math.max(0.0, 1.0 - y * y));
         double angle = goldenAngle * (double)i;
         Vec3 radialDirection = new Vec3(Math.cos(angle) * radial, y, Math.sin(angle) * radial).normalize();
         double spawnRadius = 2.2 + ThrownKnifeEntity.getCheckmateApproachDistance();
         Vec3 spawn = center.add(radialDirection.scale(spawnRadius));
         Vec3 direction = center.subtract(spawn).normalize();
         ThrownKnifeEntity knife = new ThrownKnifeEntity(level, spawn.x, spawn.y, spawn.z);
         knife.setOwner(owner);
         knife.setCombatValues(1.725F, 8, true);
         knife.configureCheckmateTimeStopMotion(direction.scale(1.45));
         knife.setYRot((float)(Mth.atan2(direction.x, direction.z) * 57.2957763671875));
         knife.setXRot(
            (float)(
               Mth.atan2(direction.y, Math.sqrt(direction.x * direction.x + direction.z * direction.z))
                  * -57.2957763671875
            )
         );
         level.addFreshEntity(knife);
      }
   }

   public static boolean applyDirectHit(LivingEntity attacker, LivingEntity target, float damage, int stunTicks, double knockback, boolean ignoreIFrames) {
      if (attacker != null
         && target != null
         && target.isAlive()
         && attacker != target
         && CombatTargetRules.canReceiveJojoAttack(attacker, target)
         && !attacker.isAlliedTo(target)) {
         LivingEntity effectiveTarget = resolveDamageRecipient(target);
         if (effectiveTarget == null || !effectiveTarget.isAlive()) {
            return false;
         } else {
            return TheWorldStoppedDamageQueue.tryQueue(attacker, effectiveTarget, damage, stunTicks, knockback, ignoreIFrames)
               ? true
               : applyImmediateHit(attacker, effectiveTarget, damage, stunTicks, knockback, ignoreIFrames);
         }
      } else {
         return false;
      }
   }

   static boolean applyReleasedStoppedTimeHit(
      ServerLevel level,
      UUID attackerId,
      LivingEntity target,
      float damage,
      int stunTicks,
      double knockback,
      boolean ignoreIFrames,
      double knockbackX,
      double knockbackZ
   ) {
      if (level != null && target != null && target.isAlive() && !target.isRemoved() && CombatTargetRules.canReceiveJojoAttack(attackerId, target)) {
         LivingEntity var10000;
         label43: {
            if ((attackerId == null ? null : level.getEntity(attackerId)) instanceof LivingEntity living && living.isAlive()) {
               var10000 = living;
               break label43;
            }

            var10000 = null;
         }

         LivingEntity attacker = var10000;
         target.invulnerableTime = 0;
         target.hurtTime = 0;
         boolean hurt;
         if (attacker instanceof Player player) {
            hurt = target.hurt(attacker.damageSources().playerAttack(player), Math.max(0.0F, damage));
         } else if (attacker != null) {
            hurt = target.hurt(attacker.damageSources().mobAttack(attacker), Math.max(0.0F, damage));
         } else {
            hurt = target.hurt(target.damageSources().generic(), Math.max(0.0F, damage));
         }

         if (!hurt) {
            return false;
         } else {
            target.invulnerableTime = 0;
            target.hurtTime = 0;
            if (!TheWorldEvents.consumeGuardSuperArmor(target)) {
               applyStoredKnockback(target, knockback, knockbackX, knockbackZ);
               VampireStunHandler.stun(target, Math.max(1, stunTicks), knockback > 0.08 ? 3 : 0);
            }

            return true;
         }
      } else {
         return false;
      }
   }

   private static boolean applyImmediateHit(LivingEntity attacker, LivingEntity target, float damage, int stunTicks, double knockback, boolean ignoreIFrames) {
      if (ignoreIFrames) {
         target.invulnerableTime = 0;
         target.hurtTime = 0;
      }

      boolean hurt = attacker instanceof Player player
         ? target.hurt(attacker.damageSources().playerAttack(player), Math.max(0.0F, damage))
         : target.hurt(attacker.damageSources().mobAttack(attacker), Math.max(0.0F, damage));
      if (!hurt) {
         return false;
      } else {
         if (ignoreIFrames) {
            target.invulnerableTime = 0;
         }

         if (!TheWorldEvents.consumeGuardSuperArmor(target)) {
            applyKnockback(attacker, target, knockback);
            VampireStunHandler.stun(target, Math.max(1, stunTicks), knockback > 0.08 ? 3 : 0);
         }

         return true;
      }
   }

   public static boolean hitNearestInFront(
      ServerPlayer owner, double reach, double halfWidth, double halfHeight, float damage, int stun, double knockback, boolean ignoreIFrames
   ) {
      Vec3 look = normalizedLook(owner);
      Vec3 base = standCombatBase(owner);
      Vec3 start = base.add(look.scale(0.2));
      Vec3 end = base.add(look.scale(reach));
      AABB hitbox = new AABB(start, end).inflate(halfWidth, halfHeight, halfWidth);
      Optional<LivingEntity> target = owner.serverLevel()
         .getEntitiesOfClass(LivingEntity.class, hitbox, living -> isValidTarget(owner, living) && living.getBoundingBox().intersects(hitbox))
         .stream()
         .min(Comparator.comparingDouble(living -> targetScore(living, base, look)));
      return target.<Boolean>map(living -> applyDirectHit(owner, living, damage, stun, knockback, ignoreIFrames)).orElse(false);
   }

   private static boolean hitAllInFront(
      ServerPlayer owner, double reach, double halfWidth, double halfHeight, float damage, int stun, double knockback, boolean ignoreIFrames, boolean kick
   ) {
      AbstractStandEntity stand = StandManager.findOwnedStand(owner);
      if (stand == null) {
         return false;
      } else {
         TheWorldRushGeometry.RushFrame frame = TheWorldRushGeometry.serverFrame(owner, stand, kick);
         List<AABB> hitboxes = TheWorldRushGeometry.rushHitboxes(frame, kick);
         AABB broadPhase = TheWorldRushGeometry.rushHitbox(frame, kick);
         boolean hitAny = false;

         for (LivingEntity target : owner.serverLevel()
            .getEntitiesOfClass(
               LivingEntity.class, broadPhase, living -> isValidTarget(owner, living) && hitboxes.stream().anyMatch(box -> living.getBoundingBox().intersects(box))
            )) {
            hitAny |= applyDirectHit(owner, target, damage, stun, knockback, ignoreIFrames);
         }

         return hitAny;
      }
   }

   private static LivingEntity validateClientCrosshairTarget(ServerPlayer owner, int aimedEntityId, Vec3 start, Vec3 end, double maximumDistanceSqr) {
      if (aimedEntityId < 0) {
         return null;
      } else {
         if (owner.serverLevel().getEntity(aimedEntityId) instanceof LivingEntity candidate && isValidTarget(owner, candidate)) {
            AABB hitbox = candidate.getBoundingBox().inflate(0.1);
            Optional<Vec3> intersection = hitbox.clip(start, end);
            double distanceSqr;
            if (hitbox.contains(start)) {
               distanceSqr = 0.0;
            } else {
               if (!intersection.isPresent()) {
                  return null;
               }

               distanceSqr = start.distanceToSqr(intersection.get());
            }

            return distanceSqr <= maximumDistanceSqr + 0.25 ? candidate : null;
         }

         return null;
      }
   }

   private static LivingEntity normalizeTeleportTarget(LivingEntity target) {
      if (target instanceof AbstractStandEntity stand) {
         Player standOwner = stand.getOwnerPlayer();
         if (standOwner != null && standOwner.isAlive() && !standOwner.isRemoved()) {
            return standOwner;
         }
      }

      return target;
   }

   private static float resolveTargetBodyYaw(LivingEntity target) {
      float bodyYaw = target.yBodyRot;
      return Float.isFinite(bodyYaw) ? bodyYaw : target.getYRot();
   }

   private static Vec3 findSafeBehindTarget(ServerPlayer player, LivingEntity target, Vec3 targetForward) {
      double baseDistance = Math.max(1.5, (double)(player.getBbWidth() + target.getBbWidth()) * 0.5 + 0.85);
      double[] distances = new double[]{baseDistance, baseDistance + 0.3, baseDistance + 0.65, baseDistance + 1.0};
      double[] angleOffsets = new double[]{0.0, 15.0, -15.0, 30.0, -30.0, 45.0, -45.0};
      double[] yOffsets = new double[]{0.0, 1.0, -1.0, 2.0};
      Vec3 behind = targetForward.scale(-1.0);

      for (double distance : distances) {
         for (double angleOffset : angleOffsets) {
            Vec3 direction = rotateHorizontal(behind, angleOffset);
            Vec3 horizontal = target.position().add(direction.scale(distance));

            for (double yOffset : yOffsets) {
               Vec3 candidate = horizontal.add(0.0, yOffset, 0.0);
               if (isSafeTeleportPosition(player, candidate, target)) {
                  return candidate;
               }
            }
         }
      }

      return null;
   }

   private static Vec3 rotateHorizontal(Vec3 vector, double degrees) {
      double radians = Math.toRadians(degrees);
      double cos = Math.cos(radians);
      double sin = Math.sin(radians);
      return new Vec3(vector.x * cos - vector.z * sin, 0.0, vector.x * sin + vector.z * cos).normalize();
   }

   private static boolean isSafeTeleportPosition(ServerPlayer player, Vec3 candidate, LivingEntity target) {
      AABB moved = player.getBoundingBox()
         .move(candidate.x - player.getX(), candidate.y - player.getY(), candidate.z - player.getZ());
      return moved.intersects(target.getBoundingBox().inflate(0.05)) ? false : player.level().noCollision(player, moved);
   }

   private static LivingEntity findCrosshairTarget(ServerPlayer owner, Vec3 start, Vec3 end, double maximumDistanceSqr) {
      AABB search = new AABB(start, end).inflate(1.0);
      LivingEntity closest = null;
      double closestDistanceSqr = maximumDistanceSqr;

      for (LivingEntity candidate : owner.serverLevel().getEntitiesOfClass(LivingEntity.class, search, living -> isValidTarget(owner, living))) {
         AABB hitbox = candidate.getBoundingBox().inflate(0.035);
         Optional<Vec3> intersection = hitbox.clip(start, end);
         double distanceSqr;
         if (hitbox.contains(start)) {
            distanceSqr = 0.0;
         } else {
            if (!intersection.isPresent()) {
               continue;
            }

            distanceSqr = start.distanceToSqr(intersection.get());
         }

         if (distanceSqr <= closestDistanceSqr) {
            closestDistanceSqr = distanceSqr;
            closest = candidate;
         }
      }

      return closest;
   }

   private static Vec3 standCombatBase(ServerPlayer owner) {
      AbstractStandEntity stand = StandManager.findOwnedStand(owner);
      Vec3 feet = stand == null ? owner.position() : stand.getCombatAnchor(owner);
      double torsoHeight = stand == null ? (double)owner.getBbHeight() * 0.52 : (double)stand.getBbHeight() * 0.52;
      return feet.add(0.0, torsoHeight, 0.0);
   }

   private static boolean isValidTarget(LivingEntity attacker, LivingEntity target) {
      if (target != null
         && target != attacker
         && target.isAlive()
         && !target.isSpectator()
         && CombatTargetRules.canReceiveJojoAttack(attacker, target)
         && !attacker.isAlliedTo(target)) {
         if (target instanceof AbstractStandEntity stand && stand.getOwnerUuid().map(attacker.getUUID()::equals).orElse(false)) {
            return false;
         }

         return true;
      } else {
         return false;
      }
   }

   private static double targetScore(LivingEntity target, Vec3 origin, Vec3 look) {
      Vec3 to = target.getBoundingBox().getCenter().subtract(origin);
      double lateral = to.subtract(look.scale(Math.max(0.0, to.dot(look)))).lengthSqr();
      return origin.distanceToSqr(target.getBoundingBox().getCenter()) + lateral * 3.0;
   }

   private static Vec3 normalizedLook(ServerPlayer player) {
      Vec3 look = player.getLookAngle();
      return look.lengthSqr() < 1.0E-6 ? horizontalDirection(player.getYRot()) : look.normalize();
   }

   private static Vec3 offsetKnifeDirection(Vec3 direction, float horizontalOffsetDegrees, float verticalOffsetDegrees) {
      Vec3 safeDirection = direction.lengthSqr() < 1.0E-6 ? new Vec3(0.0, 0.0, 1.0) : direction.normalize();
      double horizontalLength = Math.sqrt(safeDirection.x * safeDirection.x + safeDirection.z * safeDirection.z);
      float yaw = (float)(Mth.atan2(-safeDirection.x, safeDirection.z) * 57.2957763671875);
      float pitch = (float)(-Mth.atan2(safeDirection.y, horizontalLength) * 57.2957763671875);
      return Vec3.directionFromRotation(pitch + verticalOffsetDegrees, yaw + horizontalOffsetDegrees).normalize();
   }

   private static Vec3 horizontalDirection(float yaw) {
      float radians = yaw * 0.017453292F;
      return new Vec3((double)(-Mth.sin(radians)), 0.0, (double)Mth.cos(radians)).normalize();
   }

   private static Vec3 sanitizeAimStart(ServerPlayer owner, Vec3 requested, Vec3 fallback) {
      return requested != null
            && Double.isFinite(requested.x)
            && Double.isFinite(requested.y)
            && Double.isFinite(requested.z)
            && !(requested.distanceToSqr(fallback) > 36.0)
         ? requested
         : fallback;
   }

   private static Vec3 sanitizeAimDirection(ServerPlayer owner, Vec3 requested) {
      return requested != null
            && Double.isFinite(requested.x)
            && Double.isFinite(requested.y)
            && Double.isFinite(requested.z)
            && !(requested.lengthSqr() < 1.0E-6)
         ? requested.normalize()
         : normalizedLook(owner);
   }

   private static LivingEntity resolveDamageRecipient(LivingEntity target) {
      if (target instanceof AbstractStandEntity stand) {
         Player owner = stand.getOwnerPlayer();
         if (owner != null && owner.isAlive() && !owner.isRemoved()) {
            return owner;
         }
      }

      return target;
   }

   private static Vec3 findSafeTeleport(ServerPlayer player, Vec3 desired, Vec3 fallback) {
      Vec3[] candidates = new Vec3[]{desired, desired.add(0.0, 1.0, 0.0), desired.add(0.0, 2.0, 0.0), desired.subtract(0.0, 1.0, 0.0)};

      for (Vec3 candidate : candidates) {
         AABB moved = player.getBoundingBox()
            .move(candidate.x - player.getX(), candidate.y - player.getY(), candidate.z - player.getZ());
         if (player.level().noCollision(player, moved)) {
            return candidate;
         }
      }

      Vec3 start = fallback == null ? player.position() : fallback;

      for (int i = 9; i >= 0; i--) {
         Vec3 candidatex = start.lerp(desired, (double)i / 10.0);
         AABB moved = player.getBoundingBox()
            .move(candidatex.x - player.getX(), candidatex.y - player.getY(), candidatex.z - player.getZ());
         if (player.level().noCollision(player, moved)) {
            return candidatex;
         }
      }

      return player.position();
   }

   private static void teleportPlayer(ServerPlayer player, Vec3 position, float yaw, float pitch) {
      player.connection.teleport(position.x, position.y, position.z, yaw, pitch);
      player.setYRot(yaw);
      player.setYHeadRot(yaw);
      player.setYBodyRot(yaw);
      player.setXRot(pitch);
      player.fallDistance = 0.0F;
      player.setDeltaMovement(Vec3.ZERO);
      player.connection.send(new ClientboundSetEntityMotionPacket(player));
      ModNetwork.sendTheWorldTeleportVfx(player);
   }

   private static float horizontalYawToward(Vec3 origin, Vec3 target, float fallbackYaw) {
      Vec3 delta = target.subtract(origin);
      return delta.x * delta.x + delta.z * delta.z < 1.0E-8
         ? fallbackYaw
         : (float)(Mth.atan2(-delta.x, delta.z) * 57.2957763671875);
   }

   private static void applyKnockback(LivingEntity attacker, LivingEntity target, double strength) {
      if (!(strength <= 0.0)) {
         double x = attacker.getX() - target.getX();
         double z = attacker.getZ() - target.getZ();
         if (x * x + z * z < 1.0E-6) {
            Vec3 forward = attacker.getLookAngle().multiply(1.0, 0.0, 1.0).normalize();
            x = -forward.x;
            z = -forward.z;
         }

         applyStoredKnockback(target, strength, x, z);
      }
   }

   private static void applyStoredKnockback(LivingEntity target, double strength, double sourceOffsetX, double sourceOffsetZ) {
      if (!(strength <= 0.0)) {
         double x = sourceOffsetX;
         double z = sourceOffsetZ;
         if (sourceOffsetX * sourceOffsetX + sourceOffsetZ * sourceOffsetZ < 1.0E-6) {
            x = 0.0;
            z = 1.0;
         }

         target.knockback(strength, x, z);
         target.hasImpulse = true;
         target.hurtMarked = true;
         if (target.level() instanceof ServerLevel serverLevel) {
            serverLevel.getChunkSource().broadcastAndSend(target, new ClientboundSetEntityMotionPacket(target));
         }

         if (target instanceof ServerPlayer serverPlayer) {
            serverPlayer.connection.send(new ClientboundSetEntityMotionPacket(target));
         }
      }
   }
}
