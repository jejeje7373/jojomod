package net.arna.jcraft.common.entity.projectile;

import lombok.NonNull;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.arna.jcraft.api.component.living.CommonHitPropertyComponent;
import net.arna.jcraft.api.misc.JBlockBreaker;
import net.arna.jcraft.api.registry.JEntityTypeRegistry;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.gameevent.GameEvent.Context;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import org.jetbrains.annotations.NotNull;

public class EmeraldProjectile extends AbstractArrow {
   private static final float BLOCK_BREAK_STRENGTH = 2.0F;
   private int ticksInAir;
   private int bouncesLeft = 5;
   private boolean reflect = false;
   private static final BlockParticleOption EMERALD_PARTICLE = new BlockParticleOption(ParticleTypes.BLOCK, Blocks.EMERALD_BLOCK.defaultBlockState());

   public EmeraldProjectile(Level world) {
      super((EntityType)JEntityTypeRegistry.EMERALD.get(), world);
   }

   public EmeraldProjectile(Level world, LivingEntity owner) {
      super((EntityType)JEntityTypeRegistry.EMERALD.get(), owner, world);
      this.setNoGravity(true);
      this.setOwner(owner);
      this.setSoundEvent(SoundEvents.AMETHYST_BLOCK_BREAK);
   }

   public void withReflect() {
      this.reflect = true;
   }

   @NonNull
   public ItemStack getPickupItem() {
      return ItemStack.EMPTY;
   }

   protected void tickDespawn() {
      this.discard();
   }

   public void tick() {
      super.tick();
      if (!this.inGround) {
         this.ticksInAir++;
      } else if (this.level().isClientSide) {
         double x = this.getX();
         double y = this.getY();
         double z = this.getZ();

         for (int i = 0; i < 8; i++) {
            this.level().addParticle(EMERALD_PARTICLE, x, y, z, this.random.nextGaussian(), this.random.nextGaussian(), this.random.nextGaussian());
         }
      }

      if (this.level().isClientSide) {
         if ((double)this.random.nextFloat() < -0.002) {
            double x = this.getX();
            double y = this.getY();
            double z = this.getZ();
            this.level().addParticle(ParticleTypes.HAPPY_VILLAGER, x, y, z, this.random.nextGaussian(), this.random.nextGaussian(), this.random.nextGaussian());
         }
      } else {
         if (this.ticksInAir > 200) {
            this.discard();
         }
      }
   }

   protected void onHit(@NonNull HitResult hitResult) {
      if (hitResult == null) {
         throw new NullPointerException("hitResult is marked non-null but is null");
      } else {
         if (this.reflect) {
            Type type = hitResult.getType();
            if (type == Type.ENTITY) {
               this.onHitEntity((EntityHitResult)hitResult);
               this.level().gameEvent(GameEvent.PROJECTILE_LAND, hitResult.getLocation(), Context.of(this, null));
            } else if (type == Type.BLOCK) {
               BlockHitResult blockHitResult = (BlockHitResult)hitResult;
               if (this.bouncesLeft-- > 0) {
                  Vec3i normal = blockHitResult.getDirection().getNormal();
                  this.setDeltaMovement(this.getDeltaMovement().add(Vec3.atLowerCornerOf(normal)).normalize());
               } else {
                  this.onHitBlock(blockHitResult);
                  BlockPos blockPos = blockHitResult.getBlockPos();
                  this.level().gameEvent(GameEvent.PROJECTILE_LAND, blockPos, Context.of(this, this.level().getBlockState(blockPos)));
               }
            }
         } else {
            super.onHit(hitResult);
         }

         this.hurtMarked = true;
      }
   }

   protected void onHitEntity(@NonNull EntityHitResult entityHitResult) {
      if (entityHitResult == null) {
         throw new NullPointerException("entityHitResult is marked non-null but is null");
      } else if (!this.level().isClientSide) {
         Entity entity = entityHitResult.getEntity();
         Entity owner = this.getOwner();
         if ((owner == null || !owner.hasPassenger(entity)) && entity != owner) {
            if (entity instanceof JAttackEntity attackEntity && attackEntity.getMaster() == owner) {
               return;
            }

            if (this.isOnFire()) {
               entity.setSecondsOnFire(5);
            }

            JUtils.projectileDamageLogic(this, this.level(), entity, Vec3.ZERO, 10, 1, false, 1.0F, 4, CommonHitPropertyComponent.HitAnimation.MID);
            this.playSound(SoundEvents.AMETHYST_BLOCK_BREAK, 1.0F, 1.0F);
            this.discard();
         }
      }
   }

   protected void onHitBlock(@NotNull BlockHitResult result) {
      super.onHitBlock(result);
      if (!this.level().isClientSide()) {
         LivingEntity owner = this.getOwner() instanceof LivingEntity le ? le : null;
         if (AbstractMove.mayBreak(this.level(), owner, result.getBlockPos(), null)) {
            float breakage = JBlockBreaker.calcBreakageForProjectile(this.level(), result.getBlockPos(), this.getDeltaMovement(), 2.0F);
            JBlockBreaker.setBreakState(this.level(), owner, result.getBlockPos(), breakage);
         }

         this.discard();
      }
   }

   protected float getWaterInertia() {
      return 0.8F;
   }

   public void addAdditionalSaveData(@NonNull CompoundTag tag) {
      if (tag == null) {
         throw new NullPointerException("tag is marked non-null but is null");
      } else {
         super.addAdditionalSaveData(tag);
         tag.putInt("Life", this.ticksInAir);
      }
   }

   public void readAdditionalSaveData(@NonNull CompoundTag tag) {
      if (tag == null) {
         throw new NullPointerException("tag is marked non-null but is null");
      } else {
         super.readAdditionalSaveData(tag);
         this.ticksInAir = tag.getInt("Life");
      }
   }
}
