package net.arna.jcraft.common.entity.projectile;

import lombok.NonNull;
import net.arna.jcraft.api.AttackData;
import net.arna.jcraft.api.Attacks;
import net.arna.jcraft.api.attack.enums.StunType;
import net.arna.jcraft.api.component.living.CommonHitPropertyComponent;
import net.arna.jcraft.api.registry.JEntityTypeRegistry;
import net.arna.jcraft.api.registry.JParticleTypeRegistry;
import net.arna.jcraft.api.registry.JSoundRegistry;
import net.arna.jcraft.api.registry.JStatusRegistry;
import net.arna.jcraft.common.entity.damage.JDamageSources;
import net.arna.jcraft.common.events.JServerEvents;
import net.arna.jcraft.common.spec.RangerSpec;
import net.arna.jcraft.common.util.JUtils;
import net.arna.jcraft.platform.JComponentPlatformUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.gameevent.GameEvent.Context;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import org.jetbrains.annotations.Nullable;

public class BulletProjectile extends AbstractArrow {
   public int stunTicks = 0;
   public StunType stunType = StunType.BURSTABLE;
   public float damage = 0.0F;
   public boolean doStunLaunch = true;
   private float mass;
   private boolean cancelMoves = false;
   private static final EntityDataAccessor<Float> CALIBER = SynchedEntityData.defineId(BulletProjectile.class, EntityDataSerializers.FLOAT);

   public void setCaliber(float cal) {
      this.entityData.set(CALIBER, cal);
   }

   public float getCaliber() {
      return (Float)this.entityData.get(CALIBER);
   }

   protected void defineSynchedData() {
      this.entityData.define(CALIBER, 9.0F);
      super.defineSynchedData();
   }

   public BulletProjectile(Level world) {
      super((EntityType)JEntityTypeRegistry.BULLET.get(), world);
   }

   public BulletProjectile(Level world, LivingEntity owner, float caliber, float length, int stunTicks, float damage) {
      super((EntityType)JEntityTypeRegistry.BULLET.get(), owner, world);
      this.setCaliber(caliber);
      this.stunTicks = stunTicks;
      this.damage = damage;
      this.mass = length * caliber * caliber * 3.1415927F * 1.3E-8F;
      this.setSoundEvent((SoundEvent)JSoundRegistry.BULLET_RICOCHET.get());
   }

   protected void onHit(HitResult hitResult) {
      Type type = hitResult.getType();
      if (type == Type.ENTITY) {
         this.onHitEntity((EntityHitResult)hitResult);
         this.level().gameEvent(GameEvent.PROJECTILE_LAND, hitResult.getLocation(), Context.of(this, null));
      } else if (type == Type.BLOCK) {
         BlockHitResult blockHitResult = (BlockHitResult)hitResult;
         BlockPos blockPos = blockHitResult.getBlockPos();
         BlockState blockState = this.level().getBlockState(blockPos);
         if (blockState.isAir()) {
            return;
         }

         this.setPos(hitResult.getLocation());
         Vec3i intNormal = blockHitResult.getDirection().getNormal();
         Vec3 normal = new Vec3((double)intNormal.getX(), (double)intNormal.getY(), (double)intNormal.getZ());
         Vec3 impactVec = this.getDeltaMovement();
         double impactAngleRad = Math.acos(normal.dot(impactVec.normalize())) - 1.5707963267948966;
         double impactAngleDeg = Math.toDegrees(impactAngleRad);
         double kineticEnergy = (double)this.mass * impactVec.lengthSqr() / 2.0;
         double hardness = (double)blockState.getBlock().defaultDestroyTime();
         if (hardness < 0.0) {
            hardness = 1.7976931348623157E308;
         }

         double penAngle = 45.0 + hardness * 5.0;
         boolean lowEnergy = kineticEnergy < 0.001;
         if (!(impactAngleDeg > penAngle) && !lowEnergy) {
            this.setDeltaMovement(impactVec.add(normal).scale(0.5 / hardness));
            if (!this.level().isClientSide()) {
               JUtils.serverPlaySound((SoundEvent)JSoundRegistry.BULLET_RICOCHET.get(), (ServerLevel)this.level(), this.position(), 32.0);
               if (this.level() instanceof ServerLevel serverLevel) {
                  serverLevel.sendParticles(
                     (SimpleParticleType)JParticleTypeRegistry.BLOCKSPARK.get(), this.getX(), this.getY(), this.getZ(), 1, 0.0, 0.0, 0.0, 0.0
                  );
               }
            }
         } else {
            boolean through = hardness <= 1.0;
            if (lowEnergy || !through) {
               this.onHitBlock(blockHitResult);
               this.level().gameEvent(GameEvent.PROJECTILE_LAND, blockPos, Context.of(this, blockState));
               if (!this.level().isClientSide() && this.level() instanceof ServerLevel serverLevel) {
                  serverLevel.sendParticles(
                     (SimpleParticleType)JParticleTypeRegistry.HITSPARK_1.get(), this.getX(), this.getY(), this.getZ(), 1, 0.0, 0.0, 0.0, 0.0
                  );
               }

               this.discard();
            } else if (!this.level().isClientSide()) {
               JUtils.serverPlaySound((SoundEvent)JSoundRegistry.BULLET_PENETRATE.get(), (ServerLevel)this.level(), this.position(), 32.0);
               if (this.level() instanceof ServerLevel serverLevel) {
                  serverLevel.sendParticles(
                     (SimpleParticleType)JParticleTypeRegistry.STUN_PIERCE.get(), this.getX(), this.getY(), this.getZ(), 1, 0.0, 0.0, 0.0, 0.0
                  );
               }
            }
         }
      }
   }

   public void setDeltaMovement(@NonNull Vec3 velocity) {
      if (velocity == null) {
         throw new NullPointerException("velocity is marked non-null but is null");
      } else {
         super.setDeltaMovement(velocity);
         this.hurtMarked = true;
      }
   }

   protected void onHitEntity(EntityHitResult entityHitResult) {
      if (entityHitResult.getEntity() instanceof LivingEntity living) {
         if (!this.level().isClientSide()) {
            Entity owner = this.getOwner();
            LivingEntity target = JUtils.getUserIfStand(living);
            DamageSource thrown = JDamageSources.apBullet(this.level(), owner);
            double impactScale = target.onGround() ? 0.2 : 0.1;
            AttackData attackData = new AttackData(
               this.getDeltaMovement().normalize().scale(impactScale),
               this.stunTicks,
               this.stunType.ordinal(),
               false,
               this.damage,
               true,
               (int)(4.0F + this.damage),
               thrown,
               owner,
               CommonHitPropertyComponent.HitAnimation.MID,
               null,
               false,
               false,
               this.cancelMoves
            );
            Attacks.damageLogic(this.level(), target, attackData);
            if (this.doStunLaunch) {
               JServerEvents.maybeLaunch(living, thrown, (ServerLevel)this.level(), living.getEffect((MobEffect)JStatusRegistry.DAZED.get()), owner);
            }

            JUtils.serverPlaySound((SoundEvent)JSoundRegistry.BULLET_PENETRATE.get(), (ServerLevel)this.level(), this.position(), 32.0);
            if (this.level() instanceof ServerLevel serverLevel) {
               serverLevel.sendParticles(
                  (SimpleParticleType)JParticleTypeRegistry.HITSPARK_2.get(), this.getX(), this.getY(), this.getZ(), 1, 0.0, 0.0, 0.0, 0.0
               );
            }

            this.discard();
         }
      } else {
         super.onHitEntity(entityHitResult);
      }
   }

   public void gameEvent(GameEvent event, @Nullable Entity entity) {
      super.gameEvent(event, entity);
      if (event == GameEvent.PROJECTILE_SHOOT) {
         if (entity instanceof LivingEntity living
            && JUtils.getSpec(living) instanceof RangerSpec
            && JComponentPlatformUtils.getGunslinger(living).isFocusActive()) {
            this.stunTicks = 5 + (int)(2.0F * Mth.sqrt(this.damage));
            this.doStunLaunch = false;
         }
      }
   }

   public void tick() {
      super.tick();
      if (this.level() instanceof ServerLevel serverLevel && !this.inGround) {
         Vec3 velocity = this.getDeltaMovement();
         double speed = velocity.length();
         if (speed > 0.1) {
            double currentX = this.getX();
            double currentY = this.getY();
            double currentZ = this.getZ();
            double prevX = this.xOld;
            double prevY = this.yOld;
            double prevZ = this.zOld;
            int particleCount = Math.max(1, (int)(speed * 4.0));

            for (int i = 0; i < particleCount; i++) {
               double t = (double)i / (double)particleCount;
               double x = prevX + (currentX - prevX) * t;
               double y = prevY + (currentY - prevY) * t;
               double z = prevZ + (currentZ - prevZ) * t;
               ClientboundLevelParticlesPacket packet = new ClientboundLevelParticlesPacket(
                  ParticleTypes.END_ROD, true, x, y, z, 0.02F, 0.02F, 0.02F, 0.0F, 1
               );

               for (ServerPlayer player : serverLevel.players()) {
                  serverLevel.sendParticles(player, true, x, y, z, packet);
               }
            }
         }
      }
   }

   public void addAdditionalSaveData(@NonNull CompoundTag nbt) {
      if (nbt == null) {
         throw new NullPointerException("nbt is marked non-null but is null");
      } else {
         super.addAdditionalSaveData(nbt);
         nbt.putInt("StunTicks", this.stunTicks);
         nbt.putFloat("Mass", this.mass);
         nbt.putFloat("Damage", this.damage);
      }
   }

   public void readAdditionalSaveData(@NonNull CompoundTag nbt) {
      if (nbt == null) {
         throw new NullPointerException("nbt is marked non-null but is null");
      } else {
         super.readAdditionalSaveData(nbt);
         this.stunTicks = nbt.getInt("StunTicks");
         this.mass = nbt.getFloat("Mass");
         this.damage = nbt.getFloat("Damage");
      }
   }

   @NonNull
   protected ItemStack getPickupItem() {
      return ItemStack.EMPTY;
   }
}
