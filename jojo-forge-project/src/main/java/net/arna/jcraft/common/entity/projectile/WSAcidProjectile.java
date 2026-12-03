package net.arna.jcraft.common.entity.projectile;

import lombok.NonNull;
import mod.azure.azurelib.animation.dispatch.command.AzCommand;
import mod.azure.azurelib.animation.play_behavior.AzPlayBehaviors;
import net.arna.jcraft.api.AttackData;
import net.arna.jcraft.api.Attacks;
import net.arna.jcraft.api.component.living.CommonHitPropertyComponent;
import net.arna.jcraft.api.registry.JEntityTypeRegistry;
import net.arna.jcraft.api.registry.JSplatterTypeRegistry;
import net.arna.jcraft.api.registry.JStatusRegistry;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.AbstractArrow.Pickup;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

public class WSAcidProjectile extends AbstractArrow {
   private static final EntityDataAccessor<Boolean> MYH = SynchedEntityData.defineId(WSAcidProjectile.class, EntityDataSerializers.BOOLEAN);
   private int timeOnSurface = 0;
   private static final AzCommand MELT_IDLE = AzCommand.create("base_controller", "animation.wsacid.meltidle", AzPlayBehaviors.LOOP);
   private static final AzCommand IDLE = AzCommand.create("base_controller", "animation.wsacid.idle", AzPlayBehaviors.LOOP);

   public WSAcidProjectile(Level world) {
      super((EntityType)JEntityTypeRegistry.WS_ACID_PROJECTILE.get(), world);
   }

   public WSAcidProjectile(Level world, LivingEntity owner) {
      super((EntityType)JEntityTypeRegistry.WS_ACID_PROJECTILE.get(), owner, world);
      this.setSoundEvent(SoundEvents.SLIME_BLOCK_FALL);
      this.pickup = Pickup.DISALLOWED;
      this.noCulling = true;
   }

   public void markMeltYourHeart() {
      this.entityData.set(MYH, true);
   }

   private void splat() {
      JUtils.getSplatterManager(this.level())
         .addSplatter(this.position(), JSplatterTypeRegistry.ACID_SPLATTER_TYPE, 1.0F, 100, (LivingEntity)this.getOwner());
      this.discard();
   }

   protected void defineSynchedData() {
      super.defineSynchedData();
      this.entityData.define(MYH, false);
   }

   protected void onHitEntity(@NonNull EntityHitResult entityHitResult) {
      if (entityHitResult == null) {
         throw new NullPointerException("entityHitResult is marked non-null but is null");
      } else if (!this.level().isClientSide) {
         Entity owner = this.getOwner();
         if (owner != null) {
            if (!(Boolean)this.entityData.get(MYH)) {
               Entity entity = entityHitResult.getEntity();
               if (!owner.hasPassenger(entity) && entity != owner) {
                  if (entity instanceof LivingEntity living) {
                     LivingEntity target = living;
                     if (entity instanceof StandEntity<?, ?> stand && stand.hasUser()) {
                        target = stand.getUserOrThrow();
                     }

                     Level level = this.level();
                     Attacks.damageLogic(
                        level,
                        target,
                        new AttackData(
                           Vec3.ZERO,
                           10,
                           1,
                           false,
                           5.0F,
                           false,
                           6,
                           level.damageSources().thrown(this, owner),
                           owner,
                           CommonHitPropertyComponent.HitAnimation.MID,
                           null,
                           false,
                           false,
                           false
                        )
                     );
                     target.addEffect(new MobEffectInstance((MobEffect)JStatusRegistry.WSPOISON.get(), 60, 0, false, true));
                     this.discard();
                  }

                  if (entity instanceof EndCrystal endCrystal) {
                     endCrystal.hurt(this.level().damageSources().thrown(this, owner), 2.0F);
                  }

                  this.playSound(SoundEvents.BUCKET_EMPTY, 1.0F, 0.5F);
               }
            }
         }
      }
   }

   protected void tickDespawn() {
      super.tickDespawn();
      if (!this.level().isClientSide) {
         if (this.timeOnSurface++ >= 100) {
            this.discard();
         }

         this.splat();
      }
   }

   public void tick() {
      Entity owner = this.getOwner();
      if (owner == null) {
         if (!this.level().isClientSide()) {
            this.discard();
         }
      } else {
         if (this.firstTick) {
            double x = this.getX();
            double y = this.getY();
            double z = this.getZ();

            for (int h = 0; h < 128; h++) {
               double pX = x + this.random.nextDouble() * 2.0 - 1.0;
               double pY = y + this.random.nextDouble() * 2.0 - 1.0;
               double pZ = z + this.random.nextDouble() * 2.0 - 1.0;
               Vec3 awayVector = this.getForward().scale(0.3);
               this.level().addParticle(ParticleTypes.SPIT, pX, pY, pZ, -awayVector.x, -awayVector.y, awayVector.z);
            }

            if ((Boolean)this.entityData.get(MYH)) {
               MELT_IDLE.sendForEntity(this);
            } else {
               IDLE.sendForEntity(this);
            }
         }

         super.tick();
         if (!this.inGround) {
            Vec3 vel = this.getDeltaMovement();
            this.level().addParticle(ParticleTypes.SPIT, this.getX(), this.getY(), this.getZ(), vel.x, vel.y, vel.z);
         }
      }
   }

   @NonNull
   public ItemStack getPickupItem() {
      return ItemStack.EMPTY;
   }

   public boolean isNoGravity() {
      return false;
   }
}
