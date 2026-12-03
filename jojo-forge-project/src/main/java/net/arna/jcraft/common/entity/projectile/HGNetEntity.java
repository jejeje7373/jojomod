package net.arna.jcraft.common.entity.projectile;

import java.util.List;
import lombok.NonNull;
import mod.azure.azurelib.animation.dispatch.command.AzCommand;
import mod.azure.azurelib.animation.play_behavior.AzPlayBehaviors;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.Attacks;
import net.arna.jcraft.api.MoveUsage;
import net.arna.jcraft.api.component.living.CommonHitPropertyComponent;
import net.arna.jcraft.api.itfs.ICustomDamageHandler;
import net.arna.jcraft.api.registry.JEntityTypeRegistry;
import net.arna.jcraft.api.registry.JSoundRegistry;
import net.arna.jcraft.api.registry.JStatusRegistry;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.common.gravity.api.GravityChangerAPI;
import net.arna.jcraft.common.util.IOwnable;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier.Builder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

public class HGNetEntity extends JAttackEntity implements ICustomDamageHandler {
   public static final EntityDataAccessor<Integer> SKIN = SynchedEntityData.defineId(HGNetEntity.class, EntityDataSerializers.INT);
   public static final EntityDataAccessor<Integer> STATE = SynchedEntityData.defineId(HGNetEntity.class, EntityDataSerializers.INT);
   public static final EntityDataAccessor<Boolean> CHARGED = SynchedEntityData.defineId(HGNetEntity.class, EntityDataSerializers.BOOLEAN);
   private int animTimer = 0;
   private Vec3 target;
   private int lifeTime = 620;
   private static final int FIRE_COOLDOWN = 200;
   private static final int CONSTRICT_COOLDOWN = 200;
   private int fireCooldown = 0;
   private int constrictCooldown = 0;
   private boolean finalAttack = false;
   public static final AzCommand SPAWN = AzCommand.create("base_controller", "animation.hg_nets.spawn");
   public static final AzCommand WILT = AzCommand.create("base_controller", "animation.hg_nets.wilt");
   public static final AzCommand CONSTRICT = AzCommand.create("base_controller", "animation.hg_nets.constrict");
   public static final AzCommand IDLE = AzCommand.create("base_controller", "animation.hg_nets.idle", AzPlayBehaviors.LOOP);

   public HGNetEntity(Level world) {
      super((EntityType<? extends LivingEntity>)JEntityTypeRegistry.HG_NET.get(), world);
   }

   protected void defineSynchedData() {
      super.defineSynchedData();
      this.entityData.define(SKIN, 0);
      this.entityData.define(STATE, 0);
      this.entityData.define(CHARGED, true);
   }

   public boolean isCharged() {
      return (Boolean)this.entityData.get(CHARGED);
   }

   public void setCharged(boolean charged) {
      if (this.isCharged() != charged) {
         this.entityData.set(CHARGED, charged);
      }
   }

   public int getState() {
      return (Integer)this.entityData.get(STATE);
   }

   public int getSkin() {
      return (Integer)this.entityData.get(SKIN);
   }

   public void setState(int state) {
      if (this.getState() != state) {
         this.entityData.set(STATE, state);
      }
   }

   public void setSkin(int skin) {
      this.entityData.set(SKIN, skin);
   }

   public void tryFireAt(Vec3 target, boolean finalAttack) {
      if (this.isCharged() && JUtils.canAct(this) && this.getState() != 2) {
         this.playSound((SoundEvent)JSoundRegistry.HG_SPLASH.get(), 1.0F, 1.0F);
         this.target = target;
         this.fireCooldown = 200;
         this.setCharged(false);
         if (finalAttack) {
            this.finalAttack = true;
            this.animTimer = 50;
         } else {
            this.animTimer = 25;
         }
      }
   }

   public void tick() {
      if (this.getFeetBlockState().canOcclude()) {
         this.setDeltaMovement(0.0, 0.0, 0.0);
      }

      super.tick();
      if (!this.level().isClientSide) {
         if (--this.lifeTime <= 0 || this.master == null) {
            this.discard();
            return;
         }

         if (this.lifeTime <= 20) {
            this.setState(3);
            return;
         }

         if (JUtils.canAct(this)) {
            Vec3 upVec = GravityChangerAPI.getEyeOffset(this);
            if (this.tickCount == 1) {
               Vec3 launchVec = upVec.scale(0.2);
               JUtils.displayHitbox(this.level(), this.getBoundingBox());
               this.getInsideEntities()
                  .forEach(
                     living -> {
                        if (!living.isPassengerOfSameVehicle(this.master)) {
                           Attacks.damageLogic(
                              this.level(),
                              living,
                              launchVec,
                              15,
                              3,
                              false,
                              5.0F,
                              false,
                              10,
                              this.level().damageSources().mobAttack(this),
                              this.master,
                              CommonHitPropertyComponent.HitAnimation.HIGH
                           );
                        }
                     }
                  );
            }

            if (this.getState() == 2) {
               if (this.animTimer == 0) {
                  JUtils.displayHitbox(this.level(), this.getBoundingBox());
                  this.getInsideEntities().forEach(living -> {
                     if (!JUtils.isBlocking(living) && !living.isPassengerOfSameVehicle(this.master)) {
                        JCraft.stun(living, 17, 0, this.master);
                     }
                  });
               } else if (this.animTimer <= -20) {
                  this.setState(0);
               }
            } else if (this.animTimer > 0) {
               if (this.animTimer % 8 == 0) {
                  for (int i = 0; i < 3; i++) {
                     EmeraldProjectile emerald = new EmeraldProjectile(this.level(), this.getMaster());
                     Vec3 heightOffset = upVec.scale(0.8);
                     Vec3 emeraldPos = this.position().add(heightOffset).add(JUtils.randUnitVec(this.getRandom()));
                     emerald.setPos(emeraldPos);
                     emerald.setDeltaMovement(this.target.subtract(emeraldPos).normalize().scale(1.5));
                     if (this.finalAttack) {
                        emerald.withReflect();
                     }

                     this.level().addFreshEntity(emerald);
                  }
               }
            } else if (this.finalAttack) {
               this.lifeTime = 20;
            }
         } else if (this.animTimer > 0) {
            this.setState(0);
            this.animTimer = 0;
         }

         if (--this.fireCooldown < 0) {
            this.setCharged(true);
         }

         this.constrictCooldown--;
         this.animTimer--;
      }
   }

   private List<LivingEntity> getInsideEntities() {
      return this.level()
         .getEntitiesOfClass(LivingEntity.class, this.getBoundingBox(), EntitySelector.LIVING_ENTITY_STILL_ALIVE.and(EntitySelector.NO_CREATIVE_OR_SPECTATOR).and(entity -> !entity.equals(this)));
   }

   public boolean fireImmune() {
      return true;
   }

   public boolean hurt(DamageSource source, float amount) {
      return source.is(DamageTypes.IN_WALL) ? false : super.hurt(source, amount);
   }

   public void push(@NonNull Entity entity) {
      if (entity == null) {
         throw new NullPointerException("entity is marked non-null but is null");
      } else {
         this.tryConstrict(entity);
      }
   }

   public void doPush(@NonNull Entity entity) {
      if (entity == null) {
         throw new NullPointerException("entity is marked non-null but is null");
      } else {
         this.tryConstrict(entity);
      }
   }

   private void tryConstrict(Entity entity) {
      if (entity != null) {
         if (entity instanceof Player player && (player.isCreative() || player.isSpectator())) {
            return;
         }

         if (JUtils.canAct(this)) {
            if (this.master != null && !entity.isPassengerOfSameVehicle(this.master)) {
               if (entity instanceof JAttackEntity attackEntity && attackEntity.getMaster() == this.master) {
                  return;
               }

               if (entity instanceof StandEntity<?, ?> stand && stand.getUser() == this.master) {
                  return;
               }

               if (this.getState() < 2 && this.constrictCooldown <= 0) {
                  this.setState(2);
                  this.constrictCooldown = 200;
                  this.animTimer = 6;
               }
            }
         }
      }
   }

   @Nullable
   protected SoundEvent getHurtSound(@NonNull DamageSource source) {
      if (source == null) {
         throw new NullPointerException("source is marked non-null but is null");
      } else {
         return SoundEvents.SLIME_HURT;
      }
   }

   @Nullable
   protected SoundEvent getDeathSound() {
      return SoundEvents.CHORUS_FLOWER_DEATH;
   }

   public boolean isNoGravity() {
      return false;
   }

   public boolean startRiding(@NonNull Entity entity, boolean force) {
      if (entity == null) {
         throw new NullPointerException("entity is marked non-null but is null");
      } else {
         return false;
      }
   }

   public boolean addEffect(MobEffectInstance effect, @Nullable Entity source) {
      return effect.getEffect() == JStatusRegistry.DAZED.get() ? super.addEffect(effect, source) : false;
   }

   public static Builder createNetAttributes() {
      return createLivingAttributes()
         .add(Attributes.MAX_HEALTH, 20.0)
         .add(Attributes.KNOCKBACK_RESISTANCE, 20.0)
         .add(Attributes.MOVEMENT_SPEED, 0.0)
         .add(Attributes.ARMOR, 10.0)
         .add(Attributes.ARMOR_TOUGHNESS, 10.0);
   }

   @Override
   public boolean reflectsDamage() {
      return false;
   }

   @Override
   public boolean handleDamage(
      Vec3 kbVec,
      int stunTicks,
      int stunLevel,
      boolean overrideStun,
      float damage,
      boolean lift,
      int blockstun,
      DamageSource source,
      Entity attacker,
      CommonHitPropertyComponent.HitAnimation hitAnimation,
      MoveUsage moveUsage,
      boolean canBackstab,
      boolean unblockable,
      boolean cancelAttacks
   ) {
      if (attacker == this.master) {
         return false;
      } else {
         if (attacker instanceof IOwnable ownable && ownable.getMaster() == this.master) {
            return false;
         }

         return true;
      }
   }

   public void addAdditionalSaveData(@NonNull CompoundTag tag) {
      if (tag == null) {
         throw new NullPointerException("tag is marked non-null but is null");
      } else {
         super.addAdditionalSaveData(tag);
         tag.putInt("lifeTime", this.lifeTime);
         this.writeMasterNbt(tag);
      }
   }

   public void readAdditionalSaveData(@NonNull CompoundTag tag) {
      if (tag == null) {
         throw new NullPointerException("tag is marked non-null but is null");
      } else {
         super.readAdditionalSaveData(tag);
         this.lifeTime = tag.getInt("lifeTime");
         this.readMasterNbt(tag);
      }
   }
}
