package net.arna.jcraft.common.entity.projectile;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import lombok.NonNull;
import mod.azure.azurelib.animation.dispatch.command.AzCommand;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.Attacks;
import net.arna.jcraft.api.component.living.CommonHitPropertyComponent;
import net.arna.jcraft.api.registry.JEntityTypeRegistry;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.common.entity.damage.JDamageSources;
import net.arna.jcraft.common.entity.stand.TheSunEntity;
import net.arna.jcraft.common.util.JParticleType;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

public class SunBeamProjectile extends AbstractArrow {
   private static final int MAX_LENGTH = 64;
   private int length = 0;
   @Nullable
   private final TheSunEntity sun;
   private DamageSource damageSource;
   public static final EntityDataAccessor<Integer> SKIN = SynchedEntityData.defineId(SunBeamProjectile.class, EntityDataSerializers.INT);
   private boolean allowRotation = true;
   private static final AzCommand FIRE = AzCommand.create("base_controller", "animation.sunbeam.fire");

   protected void defineSynchedData() {
      super.defineSynchedData();
      this.entityData.define(SKIN, 0);
   }

   public int getSkin() {
      return (Integer)this.entityData.get(SKIN);
   }

   public void setSkin(int skin) {
      this.entityData.set(SKIN, skin);
   }

   public SunBeamProjectile(Level world, @Nullable LivingEntity owner, @Nullable TheSunEntity sun) {
      super((EntityType)JEntityTypeRegistry.SUN_BEAM.get(), world);
      this.setOwner(owner);
      this.setNoGravity(true);
      this.sun = sun;
      this.noCulling = true;
   }

   public void setOwner(@Nullable Entity owner) {
      super.setOwner(owner);
      if (owner instanceof LivingEntity living) {
         StandEntity stand = JUtils.getStand(living);
         if (stand != null) {
            this.damageSource = JDamageSources.stand(stand);
            return;
         }
      }

      this.damageSource = JDamageSources.create(this.level(), DamageTypes.MOB_ATTACK, owner);
   }

   @NonNull
   protected ItemStack getPickupItem() {
      return ItemStack.EMPTY;
   }

   public void push(@NonNull Entity entity) {
      if (entity == null) {
         throw new NullPointerException("entity is marked non-null but is null");
      }
   }

   public boolean canCollideWith(@NonNull Entity other) {
      if (other == null) {
         throw new NullPointerException("other is marked non-null but is null");
      } else {
         return false;
      }
   }

   public boolean isOnFire() {
      return false;
   }

   public void setXRot(float xRot) {
      if (this.allowRotation) {
         super.setXRot(xRot);
      }
   }

   public void setYRot(float yRot) {
      if (this.allowRotation) {
         super.setYRot(yRot);
      }
   }

   public void tick() {
      this.allowRotation = false;
      super.tick();
      if (this.sun != null) {
         this.setPos(this.position().add(JUtils.deltaPos(this.sun)));
      }

      Vec3 curPos = this.position();
      if (this.tickCount > 5 && this.tickCount <= 10) {
         this.length += 12;
      }

      if (this.level().isClientSide()) {
         FIRE.sendForEntity(this);
         if (this.tickCount <= 20) {
            Vec3 velocity = this.getDeltaMovement().scale(this.random.nextDouble() * (double)this.length * 10.0);
            this.level()
               .addParticle(
                  this.getSkin() == 2 ? ParticleTypes.SOUL_FIRE_FLAME : ParticleTypes.FLAME,
                  curPos.x + this.random.nextGaussian() * 0.25,
                  curPos.y + this.random.nextGaussian() * 0.25,
                  curPos.z + this.random.nextGaussian() * 0.25,
                  velocity.x,
                  velocity.y,
                  velocity.z
               );
         }
      } else if (this.tickCount <= 20) {
         if (this.tickCount % 3 == 0 && this.getOwner() instanceof LivingEntity owner) {
            Set<Entity> filter = new HashSet<>();
            filter.add(owner);
            filter.add(this.sun);
            filter.add(this);
            if (owner.isVehicle()) {
               filter.addAll(owner.getPassengers());
            }

            Vec3 towardsVec = this.getDeltaMovement().normalize();
            List<LivingEntity> hurtAll = new ArrayList<>();
            double hitboxSize = 2.0;

            for (double i = 0.0; i < (double)this.length / hitboxSize; i++) {
               Vec3 laserPos = curPos.add(towardsVec.scale(i * hitboxSize));
               Set<LivingEntity> targets = JUtils.generateHitbox(this.level(), laserPos, hitboxSize, filter);
               targets.removeIf(hurtAll::contains);
               hurtAll.addAll(targets);
               TheSunEntity.dryOut((ServerLevel)this.level(), BlockPos.containing(laserPos));
            }

            hurtAll.removeIf(e -> !JUtils.canDamage(this.damageSource, e));
            if (!hurtAll.isEmpty()) {
               for (LivingEntity l : hurtAll) {
                  LivingEntity target = JUtils.getUserIfStand(l);
                  int stun = 10;
                  Attacks.damageLogic(
                     this.level(),
                     target,
                     Vec3.ZERO,
                     stun,
                     1,
                     false,
                     1.0F,
                     true,
                     2,
                     this.damageSource,
                     owner,
                     CommonHitPropertyComponent.HitAnimation.values()[this.random.nextInt(3)]
                  );
               }

               Vec3 hitPos = hurtAll.get(0).position();
               JCraft.createParticle(
                  (ServerLevel)this.level(),
                  hitPos.x + this.random.nextGaussian() * 0.25,
                  hitPos.y + this.random.nextGaussian() * 0.25,
                  hitPos.z + this.random.nextGaussian() * 0.25,
                  JParticleType.HIT_SPARK_1
               );
            }
         }
      } else if (this.tickCount >= 24) {
         this.kill();
      }
   }
}
