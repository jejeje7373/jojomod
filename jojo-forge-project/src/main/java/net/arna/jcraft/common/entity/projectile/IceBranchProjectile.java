package net.arna.jcraft.common.entity.projectile;

import java.util.Comparator;
import java.util.Optional;
import java.util.Set;
import lombok.NonNull;
import mod.azure.azurelib.animation.dispatch.command.AzCommand;
import mod.azure.azurelib.animation.play_behavior.AzPlayBehaviors;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.Attacks;
import net.arna.jcraft.api.component.living.CommonHitPropertyComponent;
import net.arna.jcraft.api.registry.JEntityTypeRegistry;
import net.arna.jcraft.common.util.JParticleType;
import net.arna.jcraft.common.util.JUtils;
import net.arna.jcraft.platform.JComponentPlatformUtils;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.AbstractArrow.Pickup;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public class IceBranchProjectile extends AbstractArrow {
   private static final int MAX_CHAIN_LENGTH = 10;
   private final int chainIndex;
   private LivingEntity livingOwner;
   private boolean grown = false;
   private boolean lockRotation = false;
   private boolean lockVelocity = true;
   private final Comparator<Entity> distanceComparator = (entity1, entity2) -> {
      double distance1 = this.distanceToSqr(entity1);
      double distance2 = this.distanceToSqr(entity2);
      return Double.compare(distance1, distance2);
   };
   public static final double LENGTH = 1.0;
   public static final int DEATH_TICK = 100;
   public static final AzCommand SPAWN = AzCommand.create("base_controller", "animation.ice_branch.spawn", AzPlayBehaviors.HOLD_ON_LAST_FRAME);

   public IceBranchProjectile(Level level) {
      super((EntityType)JEntityTypeRegistry.ICE_BRANCH.get(), level);
      this.chainIndex = 0;
   }

   public IceBranchProjectile(Level level, LivingEntity owner, int chainIndex) {
      super((EntityType)JEntityTypeRegistry.ICE_BRANCH.get(), level);
      this.setOwner(owner);
      this.livingOwner = owner;
      this.setNoGravity(true);
      this.setNoPhysics(true);
      this.chainIndex = chainIndex;
      this.pickup = Pickup.DISALLOWED;
   }

   public void setXRot(float xRot) {
      if (!this.lockRotation) {
         super.setXRot(xRot);
      }
   }

   public void setYRot(float yRot) {
      if (!this.lockRotation) {
         super.setYRot(yRot);
      }
   }

   public void setDeltaMovement(@NonNull Vec3 deltaMovement) {
      if (deltaMovement == null) {
         throw new NullPointerException("deltaMovement is marked non-null but is null");
      } else if (!this.lockVelocity) {
         super.setDeltaMovement(deltaMovement);
      }
   }

   public void tick() {
      this.lockRotation = true;
      super.tick();
      this.lockRotation = false;
      if (this.level().isClientSide()) {
         if (this.tickCount == 1) {
            Vec3 rotVec = this.calculateViewVector(this.getXRot(), -this.getYRot());

            for (int i = 0; i < 6; i++) {
               this.level()
                  .addParticle(
                     (ParticleOptions)(this.random.nextBoolean() ? LargeIcicleProjectile.ICE_PARTICLE : ParticleTypes.SNOWFLAKE),
                     this.getX(),
                     this.getY(),
                     this.getZ(),
                     (this.random.nextGaussian() - rotVec.x) * 0.1,
                     (this.random.nextGaussian() - rotVec.y) * 0.1,
                     (this.random.nextGaussian() - rotVec.z) * 0.1
                  );
            }
         } else if (this.tickCount == 100) {
            for (int i = 0; i < 6; i++) {
               this.level()
                  .addParticle(
                     LargeIcicleProjectile.ICE_PARTICLE,
                     this.getX(),
                     this.getY(),
                     this.getZ(),
                     this.random.nextGaussian(),
                     this.random.nextGaussian(),
                     this.random.nextGaussian()
                  );
            }
         } else if (this.random.nextFloat() < 0.1F) {
            this.level()
               .addParticle(
                  this.random.nextBoolean() ? ParticleTypes.SPIT : ParticleTypes.SNOWFLAKE,
                  this.getX() + this.random.nextGaussian() * 0.25,
                  this.getY() + this.random.nextGaussian() * 0.25,
                  this.getZ() + this.random.nextGaussian() * 0.25,
                  0.0,
                  0.0,
                  0.0
               );
         }
      } else if (this.livingOwner == null) {
         this.discard();
      } else {
         if (this.tickCount == 1) {
            Vec3 rotVec = this.calculateViewVector(this.getXRot(), -this.getYRot());
            Vec3 pos = this.position();
            Level level = this.level();
            Set<LivingEntity> hurt = JUtils.generateHitbox(level, pos.add(rotVec.scale(-0.25)), 1.25, e -> true);
            boolean hit = false;

            for (LivingEntity living : hurt) {
               if (this.canAttack(living)) {
                  hit = !JUtils.isBlocking(living);
                  LivingEntity target = JUtils.getUserIfStand(living);
                  Attacks.damageLogic(
                     level,
                     target,
                     Vec3.ZERO,
                     30 - 10 * this.chainIndex / 10,
                     0,
                     false,
                     4.0F,
                     true,
                     10,
                     level.damageSources().mobAttack(this.livingOwner),
                     this.livingOwner,
                     CommonHitPropertyComponent.HitAnimation.MID
                  );
               }
            }

            if (hit) {
               Vec3 frontPos = pos.add(rotVec.scale(-0.5));
               this.playSound(SoundEvents.PLAYER_HURT_FREEZE, 1.0F, 1.0F);
               ServerLevel serverWorld = (ServerLevel)level;
               JCraft.createParticle(
                  serverWorld,
                  frontPos.x + this.random.nextGaussian() * 0.25,
                  frontPos.y + this.random.nextGaussian() * 0.25,
                  frontPos.z + this.random.nextGaussian() * 0.25,
                  JParticleType.HIT_SPARK_1
               );
               JUtils.around(serverWorld, frontPos, 128.0)
                  .forEach(
                     serverPlayer -> serverWorld.sendParticles(
                           serverPlayer,
                           LargeIcicleProjectile.ICE_PARTICLE,
                           false,
                           frontPos.x - 0.25,
                           frontPos.y - 0.25,
                           frontPos.z - 0.25,
                           10,
                           0.5,
                           0.5,
                           0.5,
                           0.1
                        )
                  );
               this.grown = true;
            }
         } else if (this.chainIndex < 10 && !this.grown && this.tickCount == 10) {
            ServerLevel serverWorld = (ServerLevel)this.level();
            Vec3 rotVec = this.calculateViewVector(this.getXRot(), -this.getYRot());
            Vec3 initialPos = this.position().add(rotVec.scale(-1.0));
            Optional<LivingEntity> target = serverWorld.getEntitiesOfClass(LivingEntity.class, this.getBoundingBox().inflate(32.0), EntitySelector.NO_CREATIVE_OR_SPECTATOR)
               .stream()
               .filter(livingEntity -> livingEntity != this.livingOwner && !livingEntity.isPassengerOfSameVehicle(this.livingOwner))
               .min(this.distanceComparator);
            boolean shouldSplit = this.chainIndex % 4 == 2;
            float inaccuracy = shouldSplit ? 25.0F : 0.0F;

            for (int i = 0; i < (shouldSplit ? 2 : 1); i++) {
               IceBranchProjectile next = new IceBranchProjectile(this.level(), this.livingOwner, this.chainIndex + 1);
               if (target.isPresent()) {
                  LivingEntity nearestTarget = target.get();
                  float currentXRot = this.getXRot();
                  float currentYRot = this.getYRot();
                  Vec3 toTargetVec = nearestTarget.position().subtract(this.position());
                  double dx = toTargetVec.x;
                  double dy = toTargetVec.y;
                  double dz = toTargetVec.z;
                  double flatDist = Math.sqrt(dx * dx + dz * dz);
                  float targetXRot = (float)(Mth.atan2(dy, flatDist) * 57.29577951308232);
                  float targetYRot = (float)(-(Mth.atan2(dz, dx) * 57.29577951308232)) - 90.0F;
                  float clampedXRot = Mth.approachDegrees(currentXRot, targetXRot, 25.0F) + (float)this.random.nextGaussian() * inaccuracy;
                  float clampedYRot = -Mth.approachDegrees(currentYRot, targetYRot, 25.0F) + (float)this.random.nextGaussian() * inaccuracy;
                  Vec3 toTarget = this.calculateViewVector(clampedXRot, clampedYRot).normalize();
                  next.setXRot(clampedXRot);
                  next.setYRot(-clampedYRot);
                  next.setPos(initialPos.add(toTarget.scale(-1.0)));
               } else {
                  float xRot = this.getXRot() + this.random.nextFloat() * 60.0F - 30.0F;
                  float yRot = this.getYRot() + this.random.nextFloat() * 60.0F - 30.0F;
                  Vec3 newRotVec = this.calculateViewVector(xRot, yRot).normalize();
                  next.setXRot(xRot);
                  next.setYRot(-yRot);
                  next.setPos(initialPos.add(newRotVec.scale(-1.0)));
               }

               next.xRotO = next.getXRot();
               next.yRotO = next.getYRot();
               this.level().addFreshEntity(next);
            }

            this.grown = true;
         } else if (this.tickCount == 90) {
            this.lockVelocity = false;
            this.setNoGravity(false);
            this.setNoPhysics(false);
         } else if (this.tickCount == 100) {
            this.discard();
         }
      }
   }

   private boolean canAttack(LivingEntity living) {
      return living == this.livingOwner ? false : this.livingOwner == null || JComponentPlatformUtils.getStandComponent(this.livingOwner).getStand() != living;
   }

   protected void onHit(@NonNull HitResult result) {
      if (result == null) {
         throw new NullPointerException("result is marked non-null but is null");
      }
   }

   @NonNull
   protected ItemStack getPickupItem() {
      return ItemStack.EMPTY;
   }
}
