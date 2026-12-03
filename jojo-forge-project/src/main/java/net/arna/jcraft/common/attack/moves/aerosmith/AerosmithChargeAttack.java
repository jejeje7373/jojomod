package net.arna.jcraft.common.attack.moves.aerosmith;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import it.unimi.dsi.fastutil.ints.IntCollection;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractMultiHitAttack;
import net.arna.jcraft.common.entity.stand.AerosmithEntity;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public class AerosmithChargeAttack extends AbstractMultiHitAttack<AerosmithChargeAttack, AerosmithEntity> {
   Vec3 up;
   Vec3 forward;
   Vec3 peak;
   Vec3 chargeStart;
   Vec3 remoteChargeTarget;
   AerosmithChargeAttack.Segment segment;
   boolean remoteCharge;

   public AerosmithChargeAttack(
      int cooldown, int duration, float damage, int stun, float hitboxSize, float knockback, float offset, @NonNull IntCollection hitMoments
   ) {
      this(cooldown, duration, 0.0F, damage, stun, hitboxSize, knockback, offset, hitMoments);
      if (hitMoments == null) {
         throw new NullPointerException("hitMoments is marked non-null but is null");
      }
   }

   private AerosmithChargeAttack(
      int cooldown,
      int duration,
      float moveDistance,
      float damage,
      int stun,
      float hitboxSize,
      float knockback,
      float offset,
      @NonNull IntCollection hitMoments
   ) {
      super(cooldown, duration, moveDistance, damage, stun, hitboxSize, knockback, offset, hitMoments);
      if (hitMoments == null) {
         throw new NullPointerException("hitMoments is marked non-null but is null");
      } else {
         this.withLift(true);
      }
   }

   public void onInitiate(AerosmithEntity attacker) {
      super.onInitiate(attacker);
      this.remoteCharge = attacker.isRemote();
      LivingEntity user = attacker.getUserOrThrow();
      if (!this.remoteCharge) {
         this.up = JUtils.getLocalUp(user);
         this.forward = user.getLookAngle();
         Vec3 pos = user.position().add(this.up);
         Vec3 toPeak = this.forward.add(this.up);
         this.segment = AerosmithChargeAttack.Segment.FIRST_RISE;
         this.peak = pos.add(toPeak);
         this.chargeStart = pos.add(this.forward);
         attacker.setRemote(true);
         attacker.setPos(pos.subtract(this.forward));
         attacker.setDeltaMovement(toPeak.normalize().scale(0.5));
         attacker.setFlyState(AerosmithEntity.FlyState.RETURN);
      } else {
         Vec3 start = user.position();
         HitResult goal = JUtils.raycastAll(user, start, start.add(user.getLookAngle().scale(64.0)), Fluid.NONE);
         this.chargeAt(attacker, goal.getLocation());
      }
   }

   public void chargeAt(AerosmithEntity attacker, Vec3 goal) {
      attacker.setFlyState(AerosmithEntity.FlyState.FLYBY);
      this.forward = attacker.getLookAngle();
      this.remoteChargeTarget = goal;
      this.segment = AerosmithChargeAttack.Segment.CHARGE;
   }

   public void tick(AerosmithEntity attacker) {
      if (attacker.getCurrentMove() == this) {
         if (this.remoteCharge) {
            attacker.setDeltaMovement(attacker.getDeltaMovement().scale(0.4).add(attacker.getLookAngle().scale(0.3)));
            attacker.allowXRotChange();
            attacker.lookAt(this.remoteChargeTarget, 10.0F, 10.0F);
            attacker.disallowXRotChange();
         } else {
            int duration = this.getDuration();
            int time = duration - attacker.getMoveStun();
            switch (this.segment) {
               case FIRST_RISE:
                  if (time > duration / 10) {
                     this.segment = AerosmithChargeAttack.Segment.CHARGE_START;
                  }
                  break;
               case CHARGE_START:
                  Vec3 pos = attacker.position();
                  attacker.setDeltaMovement(this.chargeStart.subtract(pos).normalize().scale(0.4));
                  if (time > duration * 2 / 10) {
                     this.segment = AerosmithChargeAttack.Segment.CHARGE;
                  }
                  break;
               case CHARGE: {
                  Vec3 vel = attacker.getDeltaMovement();
                  attacker.setDeltaMovement(vel.scale(0.6).add(this.forward.scale(0.2)));
                  if (time > duration * 7 / 10) {
                     this.segment = AerosmithChargeAttack.Segment.RISE;
                  }
                  break;
               }
               case RISE: {
                  Vec3 vel = attacker.getDeltaMovement();
                  attacker.setDeltaMovement(vel.scale(0.95).add(this.up.scale(0.04)));
                  double d = this.forward.x;
                  double f = this.forward.z;
                  attacker.setXRot(89.0F);
                  attacker.setYRot(Mth.wrapDegrees((float)(Mth.atan2(f, d) * 57.2957763671875) - 90.0F));
                  attacker.setYHeadRot(attacker.getYRot());
               }
            }
         }
      }
   }

   protected void performHook(
      AerosmithEntity attacker, Set<LivingEntity> targets, Set<AABB> boxes, DamageSource damageSource, Vec3 forwardPos, Vec3 rotationVector
   ) {
      for (LivingEntity target : targets) {
         if (this.segment == AerosmithChargeAttack.Segment.RISE) {
            JUtils.addVelocity(target, this.up.x * 0.45, this.up.y * 0.45, this.up.z * 0.45);
         } else {
            Vec3 forceInFront = attacker.position().add(this.forward).subtract(target.position()).normalize().scale(0.65);
            JUtils.setVelocity(target, attacker.getDeltaMovement().scale(0.8).add(forceInFront));
         }
      }
   }

   @NonNull
   protected AerosmithChargeAttack getThis() {
      return this;
   }

   @NonNull
   public AerosmithChargeAttack copy() {
      return this.copyExtras(
         new AerosmithChargeAttack(
            this.getCooldown(),
            this.getDuration(),
            this.getMoveDistance(),
            this.getDamage(),
            this.getStun(),
            this.getHitboxSize(),
            this.getKnockback(),
            this.getOffset(),
            this.getHitMoments()
         )
      );
   }

   @NonNull
   @Override
   public MoveType<AerosmithChargeAttack> getMoveType() {
      return AerosmithChargeAttack.Type.INSTANCE;
   }

   static enum Segment {
      FIRST_RISE,
      CHARGE_START,
      CHARGE,
      RISE;
   }

   public static class Type extends AbstractMultiHitAttack.Type<AerosmithChargeAttack> {
      public static final AerosmithChargeAttack.Type INSTANCE = new AerosmithChargeAttack.Type();

      @NonNull
      @Override
      protected App<Mu<AerosmithChargeAttack>, AerosmithChargeAttack> buildCodec(Instance<AerosmithChargeAttack> instance) {
         return this.multiHitDefault(instance, AerosmithChargeAttack::new);
      }
   }
}
