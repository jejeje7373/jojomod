package net.arna.jcraft.common.entity.projectile;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import lombok.NonNull;
import mod.azure.azurelib.animation.dispatch.command.AzCommand;
import mod.azure.azurelib.animation.play_behavior.AzPlayBehaviors;
import net.arna.jcraft.api.Attacks;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.arna.jcraft.api.component.living.CommonHitPropertyComponent;
import net.arna.jcraft.api.registry.JEntityTypeRegistry;
import net.arna.jcraft.common.entity.damage.JDamageSources;
import net.arna.jcraft.common.entity.stand.MagiciansRedEntity;
import net.arna.jcraft.common.entity.stand.TheSunEntity;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.AbstractArrow.Pickup;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

public class MeteorProjectile extends AbstractArrow {
   private static final EntityDataAccessor<Integer> SKIN = SynchedEntityData.defineId(MeteorProjectile.class, EntityDataSerializers.INT);
   private int ticksInAir = 0;
   private int ticksInGround = 0;
   @Nullable
   private final TheSunEntity sun;
   private boolean explosive = false;
   private static final AzCommand EXPLODE = AzCommand.create("base_controller", "animation.meteor.explode");
   public static final AzCommand ANIMATION = AzCommand.controllerBuilder()
      .playSequence(
         "base_controller",
         sequenceBuilder -> sequenceBuilder.queue("animation.meteor.spawn", props -> props.withPlayBehavior(AzPlayBehaviors.PLAY_ONCE))
               .queue("animation.meteor.idle", props -> props.withPlayBehavior(AzPlayBehaviors.LOOP))
      )
      .setFreezeTickOffset("base_controller", 0.0F)
      .setStartTickOffset("base_controller", 0.0F)
      .setSpeed("base_controller", 1.0F)
      .setRepeatAmount("base_controller", 0.0F)
      .setReverseAnimation("base_controller", false)
      .build();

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

   public MeteorProjectile(Level world) {
      super((EntityType)JEntityTypeRegistry.METEOR.get(), world);
      this.sun = null;
   }

   public MeteorProjectile(Level world, LivingEntity owner, @Nullable TheSunEntity sun) {
      super((EntityType)JEntityTypeRegistry.METEOR.get(), owner, world);
      this.sun = sun;
      this.pickup = Pickup.DISALLOWED;
   }

   @NonNull
   public ItemStack getPickupItem() {
      return ItemStack.EMPTY;
   }

   protected boolean updateInWaterStateAndDoFluidPushing() {
      return false;
   }

   @NonNull
   protected SoundEvent getDefaultHitGroundSoundEvent() {
      return SoundEvents.FIRECHARGE_USE;
   }

   protected void onHitEntity(@NonNull EntityHitResult entityHitResult) {
      if (entityHitResult == null) {
         throw new NullPointerException("entityHitResult is marked non-null but is null");
      } else {
         Entity owner = this.getOwner();
         if (owner != null) {
            Entity entity = entityHitResult.getEntity();
            if (!owner.hasPassenger(entity) && entity != owner && entity != this.sun) {
               if (this.level().isClientSide) {
                  this.inGround = true;
               } else {
                  entity.setSecondsOnFire(3);
                  JUtils.projectileDamageLogic(
                     this, this.level(), entity, this.getDeltaMovement(), 20, 1, false, 6.0F, 10, CommonHitPropertyComponent.HitAnimation.HIGH
                  );
                  if (this.explosive && this.ticksInGround < 1) {
                     this.explode();
                     this.playSound(this.getHitGroundSoundEvent(), 1.0F, 1.2F / (this.random.nextFloat() * 0.2F + 0.9F));
                     this.ticksInGround = 1;
                  } else {
                     this.discard();
                  }
               }
            }
         }
      }
   }

   protected void onHitBlock(@NonNull BlockHitResult blockHitResult) {
      if (blockHitResult == null) {
         throw new NullPointerException("blockHitResult is marked non-null but is null");
      } else {
         if (!this.level().isClientSide()) {
            Direction movementDirection;
            BlockPos blockPos2;
            boolean var10000;
            label23: {
               movementDirection = this.getMotionDirection();
               blockPos2 = this.blockPosition();
               if (this.getOwner() instanceof LivingEntity le && AbstractMove.mayBreak(le, blockPos2)) {
                  var10000 = true;
                  break label23;
               }

               var10000 = false;
            }

            boolean mayBreak = var10000;
            if (BaseFireBlock.canBePlacedAt(this.level(), blockPos2, movementDirection) && mayBreak) {
               BlockState blockState2 = BaseFireBlock.getState(this.level(), blockPos2);
               this.level().setBlock(blockPos2, blockState2, 11);
            }

            MagiciansRedEntity.ignite(this.level(), blockHitResult.getBlockPos());
         }

         this.inGround = true;
         super.onHitBlock(blockHitResult);
      }
   }

   public void addAdditionalSaveData(@NonNull CompoundTag tag) {
      if (tag == null) {
         throw new NullPointerException("tag is marked non-null but is null");
      } else {
         super.addAdditionalSaveData(tag);
         tag.putShort("life", (short)this.ticksInAir);
      }
   }

   public void readAdditionalSaveData(@NonNull CompoundTag tag) {
      if (tag == null) {
         throw new NullPointerException("tag is marked non-null but is null");
      } else {
         super.readAdditionalSaveData(tag);
         this.ticksInAir = tag.getShort("life");
      }
   }

   public void tick() {
      super.tick();
      if (this.level().isClientSide()) {
         Vec3 vel = this.getDeltaMovement();
         this.level()
            .addParticle(
               this.getSkin() == 2 ? ParticleTypes.SOUL_FIRE_FLAME : ParticleTypes.FLAME,
               this.getX() + (double)(this.random.nextFloat() * 0.5F) - 0.25,
               this.getY() + (double)(this.random.nextFloat() * 0.5F) - 0.25,
               this.getZ() + (double)(this.random.nextFloat() * 0.5F) - 0.25,
               vel.x / 2.0,
               vel.y / 2.0,
               vel.z / 2.0
            );
         if (this.inGround) {
            this.ticksInGround++;
         } else {
            ANIMATION.sendForEntity(this);
         }
      } else {
         if (this.inGround) {
            if (this.explosive && this.ticksInGround == 0) {
               this.explode();
            }

            this.ticksInGround++;
            if (!this.explosive || this.ticksInGround > 10) {
               this.discard();
               return;
            }
         } else {
            this.ticksInAir++;
            if (this.ticksInAir >= 600) {
               this.discard();
               return;
            }
         }

         if (!(this.getOwner() instanceof LivingEntity)) {
            this.discard();
            return;
         }

         TheSunEntity.dryOut((ServerLevel)this.level(), this.blockPosition());
      }
   }

   private void explode() {
      Entity owner = this.getOwner();
      Set<Entity> filter = new HashSet<>();
      filter.add(owner);
      filter.add(this);
      List<LivingEntity> hurtAll = new ArrayList<>(JUtils.generateHitbox(this.level(), this.position(), 2.0, filter));
      hurtAll.removeIf(e -> !JUtils.canDamage(JDamageSources.create(this.level(), DamageTypes.ON_FIRE), e));
      if (!hurtAll.isEmpty()) {
         for (LivingEntity l : hurtAll) {
            LivingEntity target = JUtils.getUserIfStand(l);
            Attacks.damageLogic(
               this.level(),
               target,
               l.position().subtract(this.position()).normalize(),
               20,
               3,
               false,
               5.0F,
               false,
               10,
               JDamageSources.create(this.level(), DamageTypes.ON_FIRE),
               owner,
               CommonHitPropertyComponent.HitAnimation.LAUNCH
            );
         }
      }

      EXPLODE.sendForEntity(this);
   }

   public boolean fireImmune() {
      return true;
   }

   public void setExplosive(boolean explosive) {
      this.explosive = explosive;
   }
}
