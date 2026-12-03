package net.arna.jcraft.common.entity.projectile;

import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import java.util.HashSet;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.Attacks;
import net.arna.jcraft.api.component.living.CommonHitPropertyComponent;
import net.arna.jcraft.api.registry.JEntityTypeRegistry;
import net.arna.jcraft.common.util.JParticleType;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public class BisectProjectile extends AbstractArrow {
   private final IntOpenHashSet hit = new IntOpenHashSet(8);
   private static final EntityDataAccessor<Float> SCALE = SynchedEntityData.defineId(BisectProjectile.class, EntityDataSerializers.FLOAT);

   public BisectProjectile(Level level) {
      super((EntityType)JEntityTypeRegistry.BISECT.get(), level);
      this.setNoGravity(true);
   }

   public BisectProjectile(Level level, LivingEntity owner) {
      super((EntityType)JEntityTypeRegistry.BISECT.get(), owner, level);
   }

   protected void defineSynchedData() {
      super.defineSynchedData();
      this.entityData.define(SCALE, 1.0F);
   }

   public void setScale(float scale) {
      this.entityData.set(SCALE, scale);
   }

   public float getScale() {
      return (Float)this.entityData.get(SCALE);
   }

   protected void tickDespawn() {
      this.discard();
   }

   public void tick() {
      super.tick();
      if (!this.level().isClientSide()) {
         Vec3 curPos = this.position();
         Entity owner = this.getOwner();
         float scale = this.getScale();
         if (owner instanceof LivingEntity livingOwner) {
            Set<Entity> filter = new HashSet<>(2);
            filter.add(owner);
            filter.add(this);
            if (owner.isVehicle()) {
               filter.addAll(owner.getPassengers());
            }

            DamageSource damageSource = this.level().damageSources().mobAttack(livingOwner);
            Vec3 towardsVec = curPos.subtract(new Vec3(this.xo, this.yo, this.zo));
            float yaw = (this.getYRot() + 90.0F) * 0.017453292F;
            Vec3 sideVec = new Vec3((double)Mth.sin(yaw), 0.0, (double)Mth.cos(yaw));
            Set<LivingEntity> hurtAll = new HashSet<>();

            for (double i = 0.0; i < 2.0; i++) {
               hurtAll.addAll(JUtils.generateHitbox(this.level(), curPos.add(towardsVec.scale(i / 2.0)), 1.0 * (double)scale, filter));
               hurtAll.addAll(
                  JUtils.generateHitbox(
                     this.level(), curPos.add(towardsVec.scale(i / 2.0)).add(sideVec.scale((double)scale)), 1.0 * (double)scale, filter
                  )
               );
               hurtAll.addAll(
                  JUtils.generateHitbox(
                     this.level(), curPos.add(towardsVec.scale(i / 2.0)).subtract(sideVec.scale((double)scale)), 1.0 * (double)scale, filter
                  )
               );
            }

            hurtAll.removeIf(e -> !JUtils.canDamage(damageSource, e));
            hurtAll.removeIf(e -> this.hit.contains(e.getId()));
            if (!hurtAll.isEmpty()) {
               for (LivingEntity l : hurtAll) {
                  LivingEntity target = JUtils.getUserIfStand(l);
                  Attacks.damageLogic(
                     this.level(),
                     target,
                     this.getDeltaMovement(),
                     (int)(10.0F * scale),
                     3,
                     false,
                     5.0F * scale,
                     true,
                     0,
                     damageSource,
                     owner,
                     CommonHitPropertyComponent.HitAnimation.LAUNCH,
                     false,
                     true
                  );
                  this.hit.add(target.getId());
               }

               JCraft.createParticle(
                  (ServerLevel)this.level(),
                  curPos.x + this.random.nextGaussian() * 0.25,
                  curPos.y + this.random.nextGaussian() * 0.25,
                  curPos.z + this.random.nextGaussian() * 0.25,
                  JParticleType.HIT_SPARK_3
               );
               this.playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 1.0F, 0.5F);
            }

            if (this.tickCount > 240) {
               this.discard();
            }
         }
      }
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
