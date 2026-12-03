package net.arna.jcraft.common.attack.moves.madeinheaven;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.lang.ref.WeakReference;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.enums.MobilityType;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.arna.jcraft.api.registry.JParticleTypeRegistry;
import net.arna.jcraft.api.registry.JStatusRegistry;
import net.arna.jcraft.common.entity.stand.MadeInHeavenEntity;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

public final class CircleAttack extends AbstractMove<CircleAttack, MadeInHeavenEntity> {
   private int circlingTime = 0;
   private float orbitProg = 0.0F;
   private WeakReference<LivingEntity> target = new WeakReference<>(null);

   public CircleAttack(int cooldown, int windup, int duration, float moveDistance) {
      super(cooldown, windup, duration, moveDistance);
      this.ranged = true;
      this.mobilityType = MobilityType.DASH;
   }

   @NonNull
   @Override
   public MoveType<CircleAttack> getMoveType() {
      return CircleAttack.Type.INSTANCE;
   }

   public void onInitiate(MadeInHeavenEntity attacker) {
      super.onInitiate(attacker);
      LivingEntity user = attacker.getUserOrThrow();
      double range = 6.0;
      Vec3 eye = user.getEyePosition();
      Vec3 end = eye.add(user.getLookAngle().scale(6.0));
      EntityHitResult hit = ProjectileUtil.getEntityHitResult(
         user, eye, end, user.getBoundingBox().inflate(6.0), EntitySelector.NO_CREATIVE_OR_SPECTATOR.and(e -> e != user && e != attacker && e instanceof LivingEntity), 36.0
      );
      LivingEntity target = null;
      if (hit != null && hit.getEntity() instanceof LivingEntity living) {
         LivingEntity mapped = JUtils.getUserIfStand(living);
         if (mapped != user) {
            target = mapped;
         }
      }

      attacker.setCirclingTarget(target);
      this.target = new WeakReference<>(target);
      this.orbitProg = user.getYHeadRot();
   }

   public void onCancel(MadeInHeavenEntity attacker) {
      this.endCircle(attacker);
   }

   public void tick(MadeInHeavenEntity attacker) {
      super.tick(attacker);
      this.tickCircle(attacker);
   }

   @NonNull
   public Set<LivingEntity> perform(MadeInHeavenEntity attacker, LivingEntity user) {
      this.circlingTime = 100;
      attacker.setAfterimage(true);
      attacker.updateRemoteInputs(0, 0, false, false);
      LivingEntity target = this.target.get();
      return target == null ? Set.of() : Set.of(target);
   }

   public void endCircle(MadeInHeavenEntity attacker) {
      this.circlingTime = 0;
      this.target = new WeakReference<>(null);
      attacker.setCirclingTarget(null);
      if (attacker.getAccelTime() <= 0) {
         attacker.setAfterimage(false);
      }
   }

   private void tickCircle(MadeInHeavenEntity attacker) {
      if (this.circlingTime > 0 && attacker.hasUser()) {
         LivingEntity user = attacker.getUserOrThrow();
         this.circlingTime--;
         LivingEntity target = this.target.get();
         if (target != null && target.isAlive() && !target.isRemoved()) {
            this.orbitProg += 0.15F;
            boolean toExit = attacker.getCurrentMove() != null && attacker.getCurrentMove() != this;
            Vec3 rotVec = user.getLookAngle();
            Vec3 exitVel = Vec3.ZERO;
            double side = attacker.getRemoteSideInput();
            double forw = attacker.getRemoteForwardInput();
            if (side != 0.0) {
               exitVel = exitVel.add(rotVec.yRot(1.5707963F).scale(side));
               toExit = true;
            }

            if (forw != 0.0) {
               exitVel = exitVel.add(rotVec.scale(forw));
               toExit = true;
            }

            Vec3 newVelocity;
            if (toExit) {
               newVelocity = exitVel.add(0.0, 0.5, 0.0);
               this.endCircle(attacker);
            } else {
               Vec3 orbitPos = target.getEyePosition().add(Math.sin((double)this.orbitProg) * 7.0, 0.0, Math.cos((double)this.orbitProg) * 7.0);
               Vec3 towardsVel = orbitPos.subtract(user.position()).normalize();
               double stabilization = user.position().distanceTo(orbitPos);
               if (stabilization > 0.5) {
                  stabilization = 0.5;
               }

               newVelocity = user.getDeltaMovement().scale(stabilization).add(towardsVel);
            }

            JUtils.setVelocity(user, newVelocity.x, newVelocity.y, newVelocity.z);
         } else {
            this.circlingTime = 1;
         }

         if (this.circlingTime == 1 || user.hasEffect((MobEffect)JStatusRegistry.DAZED.get())) {
            this.endCircle(attacker);
         }
      }
   }

   public static void createSpeedParticles(MadeInHeavenEntity attacker, Entity entity) {
      RandomSource random = attacker.getRandom();
      AABB box = entity.getBoundingBox();

      for (int i = 0; (double)i < box.getSize(); i++) {
         entity.level()
            .addParticle(
               (ParticleOptions)JParticleTypeRegistry.SPEED_PARTICLE.get(),
               random.nextDouble() * box.getXsize() + box.minX,
               random.nextDouble() * box.getYsize() + box.minY,
               random.nextDouble() * box.getZsize() + box.minZ,
               0.0,
               0.0,
               0.0
            );
      }
   }

   @NonNull
   protected CircleAttack getThis() {
      return this;
   }

   @NonNull
   public CircleAttack copy() {
      return this.copyExtras(new CircleAttack(this.getCooldown(), this.getWindup(), this.getDuration(), this.getMoveDistance()));
   }

   public static class Type extends AbstractMove.Type<CircleAttack> {
      public static final CircleAttack.Type INSTANCE = new CircleAttack.Type();

      @NonNull
      @Override
      protected App<Mu<CircleAttack>, CircleAttack> buildCodec(Instance<CircleAttack> instance) {
         return this.baseDefault(instance, CircleAttack::new);
      }
   }
}
