package net.arna.jcraft.common.entity.projectile;

import lombok.NonNull;
import net.arna.jcraft.api.component.living.CommonHitPropertyComponent;
import net.arna.jcraft.api.registry.JEntityTypeRegistry;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.common.entity.stand.SilverChariotEntity;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.gameevent.GameEvent.Context;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import org.jetbrains.annotations.Nullable;

public class RapierProjectile extends AbstractArrow {
   private static final EntityDataAccessor<Integer> SKIN = SynchedEntityData.defineId(RapierProjectile.class, EntityDataSerializers.INT);
   @Nullable
   private final StandEntity<?, ?> origin;
   private int ticksInAir;
   private int bouncesLeft = 5;

   public RapierProjectile(Level world) {
      super((EntityType)JEntityTypeRegistry.RAPIER.get(), world);
      this.origin = null;
   }

   public RapierProjectile(Level world, LivingEntity owner, @NonNull StandEntity<?, ?> silverChariot) {
      super((EntityType)JEntityTypeRegistry.RAPIER.get(), owner, world);
      if (silverChariot == null) {
         throw new NullPointerException("silverChariot is marked non-null but is null");
      } else {
         this.origin = silverChariot;
      }
   }

   public int getSkin() {
      return (Integer)this.entityData.get(SKIN);
   }

   public void setSkin(int skin) {
      this.entityData.set(SKIN, skin);
   }

   protected void defineSynchedData() {
      super.defineSynchedData();
      this.entityData.define(SKIN, 0);
   }

   @NonNull
   public ItemStack getPickupItem() {
      return ItemStack.EMPTY;
   }

   public void tick() {
      super.tick();
      if (this.level().isClientSide) {
         if (!this.inGround) {
            Vec3 vel = this.getDeltaMovement();

            for (double i = 0.0; i < 3.0; i++) {
               this.level()
                  .addParticle(
                     ParticleTypes.ELECTRIC_SPARK,
                     Mth.lerp(i / 3.0, this.getX(), this.xo),
                     Mth.lerp(i / 3.0, this.getY(), this.yo),
                     Mth.lerp(i / 3.0, this.getZ(), this.zo),
                     vel.x,
                     vel.y,
                     vel.z
                  );
            }
         }
      } else if (this.origin == null || !this.origin.isAlive() || ++this.ticksInAir > 640) {
         this.discard();
      }
   }

   protected void onHit(HitResult hitResult) {
      Type type = hitResult.getType();
      if (type == Type.ENTITY) {
         this.onHitEntity((EntityHitResult)hitResult);
         this.level().gameEvent(GameEvent.PROJECTILE_LAND, hitResult.getLocation(), Context.of(this, null));
      } else if (type == Type.BLOCK) {
         BlockHitResult blockHitResult = (BlockHitResult)hitResult;
         if (this.bouncesLeft-- > 0) {
            Vec3i normal = blockHitResult.getDirection().getNormal();
            this.push((double)normal.getX(), (double)normal.getY(), (double)normal.getZ());
         } else {
            this.onHitBlock(blockHitResult);
            BlockPos blockPos = blockHitResult.getBlockPos();
            this.level().gameEvent(GameEvent.PROJECTILE_LAND, blockPos, Context.of(this, this.level().getBlockState(blockPos)));
         }
      }
   }

   protected void onHitEntity(@NonNull EntityHitResult entityHitResult) {
      if (entityHitResult == null) {
         throw new NullPointerException("entityHitResult is marked non-null but is null");
      } else if (!this.level().isClientSide) {
         Entity owner = this.getOwner();
         if (owner != null) {
            Entity entity = entityHitResult.getEntity();
            if (!owner.hasPassenger(entity) && entity != owner) {
               if (this.isOnFire()) {
                  entity.setSecondsOnFire(5);
               }

               JUtils.projectileDamageLogic(this, this.level(), entity, Vec3.ZERO, 20, 1, false, 2.0F, 6, CommonHitPropertyComponent.HitAnimation.MID);
               this.playSound(SoundEvents.TRIDENT_HIT, 1.0F, 1.0F);
               this.discard();
            }
         }
      }
   }

   protected boolean tryPickup(@NonNull Player player) {
      if (player == null) {
         throw new NullPointerException("player is marked non-null but is null");
      } else if (player == this.getOwner() && JUtils.getStand(player) instanceof SilverChariotEntity silverChariot) {
         silverChariot.setHasRapier(true);
         return true;
      } else {
         return false;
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
}
