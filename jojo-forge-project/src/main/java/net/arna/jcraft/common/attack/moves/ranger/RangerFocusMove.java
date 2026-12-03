package net.arna.jcraft.common.attack.moves.ranger;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.arna.jcraft.api.component.living.CommonGunslingerComponent;
import net.arna.jcraft.api.registry.JSoundRegistry;
import net.arna.jcraft.common.spec.RangerSpec;
import net.arna.jcraft.common.util.JUtils;
import net.arna.jcraft.platform.JComponentPlatformUtils;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

public final class RangerFocusMove extends AbstractMove<RangerFocusMove, RangerSpec> {
   public static final double TARGET_RANGE = 512.0;
   private static final double MIN_TARGET_DOT = 0.866;
   private static final float MAX_TURN_DEGREES = 6.0F;
   private static final double SHOOTDOWN_RANGE = 1.0;
   public static final int GLOW_COLOR = -43691;

   public RangerFocusMove(int cooldown) {
      super(cooldown, 0, 0, 0.0F);
   }

   public boolean conditionsMet(RangerSpec attacker) {
      CommonGunslingerComponent gunslinger = JComponentPlatformUtils.getGunslinger(attacker.getUserOrThrow());
      return super.conditionsMet(attacker) && (gunslinger.isFocusActive() || gunslinger.getFocus() > 0.0F);
   }

   @NonNull
   public Set<LivingEntity> perform(RangerSpec attacker, LivingEntity user) {
      CommonGunslingerComponent gunslinger = JComponentPlatformUtils.getGunslinger(user);
      gunslinger.setFocusActive(!gunslinger.isFocusActive());
      return Set.of();
   }

   public static boolean isFocusTarget(LivingEntity user, Entity target) {
      if (target != user && target.isAlive()) {
         if (target instanceof Projectile projectile) {
            Entity projectileOwner = projectile.getOwner();
            if (projectileOwner != null && JUtils.getUserIfStand(projectileOwner) == user || projectile.onGround() || projectile.getDeltaMovement().lengthSqr() < 0.001) {
               return false;
            }
         } else {
            if (!(target instanceof LivingEntity)) {
               return false;
            }

            if (target == JUtils.getStand(user) || !EntitySelector.NO_CREATIVE_OR_SPECTATOR.test(target)) {
               return false;
            }
         }

         return (double)user.distanceTo(target) > 512.0 ? false : horizontalAlignment(user, target) > 0.866 && user.hasLineOfSight(target);
      } else {
         return false;
      }
   }

   @Nullable
   public static Entity selectFocusTarget(LivingEntity user) {
      AABB box = user.getBoundingBox().inflate(512.0);
      Entity best = null;
      double bestDot = 0.866;

      for (Entity candidate : user.level().getEntities(user, box, e -> isFocusTarget(user, e))) {
         double dot = horizontalAlignment(user, candidate);
         if (dot > bestDot) {
            bestDot = dot;
            best = candidate;
         }
      }

      return best;
   }

   @Nullable
   public static Entity selectOutlineTarget(LivingEntity user) {
      AABB box = user.getBoundingBox().inflate(512.0);
      Entity best = null;
      double bestDot = 0.866;

      for (Entity candidate : user.level().getEntities(user, box, e -> isFocusTarget(user, e) && wouldFocusedShotHit(user, e))) {
         double dot = horizontalAlignment(user, candidate);
         if (dot > bestDot) {
            bestDot = dot;
            best = candidate;
         }
      }

      return best;
   }

   private static boolean wouldFocusedShotHit(LivingEntity user, Entity target) {
      Vec3 look = user.getLookAngle();
      double horizontalSpeed = look.horizontalDistance();
      if (horizontalSpeed < 0.001) {
         return false;
      } else {
         Vec3 targetCenter = target.getBoundingBox().getCenter();
         Vec3 toTarget = targetCenter.subtract(user.getEyePosition());
         Vec3 flatToTarget = new Vec3(toTarget.x, 0.0, toTarget.z);
         if (flatToTarget.lengthSqr() < 1.0E-4) {
            return false;
         } else {
            float currentYaw = (float)(Mth.atan2(look.z, look.x) * 57.2957763671875);
            float targetYaw = (float)(Mth.atan2(toTarget.z, toTarget.x) * 57.2957763671875);
            float newYaw = (currentYaw + Mth.clamp(Mth.wrapDegrees(targetYaw - currentYaw), -6.0F, 6.0F)) * 0.017453292F;
            Vec3 focusedDirection = new Vec3((double)Mth.cos(newYaw) * horizontalSpeed, look.y, (double)Mth.sin(newYaw) * horizontalSpeed)
               .normalize();
            Vec3 start = user.getEyePosition();
            Vec3 end = start.add(focusedDirection.scale(Math.min(512.0, (double)user.distanceTo(target) + 2.0)));
            return target.getBoundingBox().inflate(0.3).clip(start, end).isPresent();
         }
      }
   }

   private static double horizontalAlignment(LivingEntity user, Entity target) {
      Vec3 look = user.getLookAngle();
      Vec3 toTarget = target.getBoundingBox().getCenter().subtract(user.getEyePosition());
      Vec3 flatLook = new Vec3(look.x, 0.0, look.z);
      Vec3 flatToTarget = new Vec3(toTarget.x, 0.0, toTarget.z);
      return !(flatLook.lengthSqr() < 1.0E-4) && !(flatToTarget.lengthSqr() < 1.0E-4) ? flatLook.normalize().dot(flatToTarget.normalize()) : -1.0;
   }

   public static boolean steerProjectile(Projectile projectile, LivingEntity owner, boolean yawUpdated) {
      Entity target = selectFocusTarget(owner);
      if (target == null) {
         return false;
      } else {
         Vec3 velocity = projectile.getDeltaMovement();
         double speed = velocity.horizontalDistance();
         boolean updated = false;
         if (!yawUpdated && speed > 0.001) {
            Vec3 toTarget = target.getBoundingBox().getCenter().subtract(projectile.position());
            float currentYaw = (float)(Mth.atan2(velocity.z, velocity.x) * 57.2957763671875);
            float targetYaw = (float)(Mth.atan2(toTarget.z, toTarget.x) * 57.2957763671875);
            float newYaw = (currentYaw + Mth.clamp(Mth.wrapDegrees(targetYaw - currentYaw), -6.0F, 6.0F)) * 0.017453292F;
            projectile.setDeltaMovement((double)Mth.cos(newYaw) * speed, velocity.y, (double)Mth.sin(newYaw) * speed);
            projectile.hurtMarked = true;
            updated = true;
         }

         if (target instanceof Projectile shot && (double)projectile.distanceTo(shot) < 1.0) {
            shot.playSound((SoundEvent)JSoundRegistry.BULLET_RICOCHET.get());
            shot.discard();
         }

         return updated;
      }
   }

   @NonNull
   @Override
   public MoveType<RangerFocusMove> getMoveType() {
      return RangerFocusMove.Type.INSTANCE;
   }

   @NonNull
   protected RangerFocusMove getThis() {
      return this;
   }

   @NonNull
   public RangerFocusMove copy() {
      return this.copyExtras(new RangerFocusMove(this.getCooldown()));
   }

   public static class Type extends AbstractMove.Type<RangerFocusMove> {
      public static final RangerFocusMove.Type INSTANCE = new RangerFocusMove.Type();

      @NonNull
      @Override
      protected App<Mu<RangerFocusMove>, RangerFocusMove> buildCodec(Instance<RangerFocusMove> instance) {
         return instance.group(this.extras(), this.cooldown()).apply(instance, this.applyExtras(RangerFocusMove::new));
      }
   }
}
