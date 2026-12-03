package net.arna.jcraft.common.entity.projectile;

import java.util.Objects;
import java.util.Set;
import lombok.NonNull;
import mod.azure.azurelib.animation.dispatch.command.AzCommand;
import mod.azure.azurelib.animation.play_behavior.AzPlayBehaviors;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.Attacks;
import net.arna.jcraft.api.component.living.CommonHitPropertyComponent;
import net.arna.jcraft.api.registry.JEntityTypeRegistry;
import net.arna.jcraft.api.registry.JSoundRegistry;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier.Builder;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

public class BlockProjectile extends JAttackEntity {
   private static final int MAX_TIME_TO_LAUNCH = 15;
   private int timeToLaunch = 15;
   private int timeLaunched = 0;
   private boolean toRefresh = false;
   private boolean launched = false;
   private boolean hit = false;
   public static final AzCommand IDLE = AzCommand.create("base_controller", "animation.block.idle", AzPlayBehaviors.LOOP);
   private static final EntityDataAccessor<Byte> EFFECT = SynchedEntityData.defineId(BlockProjectile.class, EntityDataSerializers.BYTE);
   private static final EntityDataAccessor<ItemStack> BLOCKSTACK = SynchedEntityData.defineId(BlockProjectile.class, EntityDataSerializers.ITEM_STACK);
   @NonNull
   private ItemStack item = ItemStack.EMPTY;

   public BlockProjectile(Level world) {
      super((EntityType<? extends LivingEntity>)JEntityTypeRegistry.BLOCK_PROJECTILE.get(), world);
      this.setNoGravity(true);
   }

   public BlockProjectile(LivingEntity master) {
      this(master.level());
      this.setMaster(master);
   }

   protected void defineSynchedData() {
      super.defineSynchedData();
      this.entityData.define(EFFECT, (byte)0);
      this.entityData.define(BLOCKSTACK, Items.STONE.getDefaultInstance());
   }

   public void setBlockStack(ItemStack stack) {
      this.entityData.set(BLOCKSTACK, stack);
      this.item = stack;
   }

   public void setEffect(byte effect) {
      this.entityData.set(EFFECT, effect);
   }

   public byte getEffect() {
      return (Byte)this.entityData.get(EFFECT);
   }

   public ItemStack getBlockStack() {
      return (ItemStack)this.entityData.get(BLOCKSTACK);
   }

   public void markRefresh() {
      this.toRefresh = true;
   }

   private void breakBlock() {
      this.setPos(this.position().add(this.getDeltaMovement()));
      this.setDeltaMovement(0.0, 0.0, 0.0);
      this.setEffect((byte)1);
      this.setDiscardFriction(false);
      this.kill();
   }

   public void tick() {
      super.tick();
      this.resetFallDistance();
      if (this.level().isClientSide) {
         JCraft.getClientEntityHandler().blockProjectileTick(this);
      } else {
         if (this.master == null || this.deathTime > 1) {
            this.discard();
            return;
         }

         if ((Byte)this.entityData.get(EFFECT) != 0) {
            this.setEffect((byte)0);
         }

         if (this.hit || this.onGround() || this.tickCount > 200) {
            this.breakBlock();
         }

         this.timeToLaunch--;
         if (this.timeToLaunch == 0) {
            if (this.toRefresh) {
               this.timeToLaunch = 15;
               this.toRefresh = false;
               this.setDeltaMovement(0.0, 0.0, 0.0);
               this.setEffect((byte)2);
               this.playSound((SoundEvent)JSoundRegistry.CMOON_BLOCKHALT.get(), 1.0F, 1.0F);
            } else if (!this.launched) {
               Vec3 eP = this.master.getEyePosition();
               Vec3 rangeMod = this.master.getLookAngle().scale(32.0);
               EntityHitResult eHit = ProjectileUtil.getEntityHitResult(
                  this.master, eP, eP.add(rangeMod), this.master.getBoundingBox().inflate(32.0), EntitySelector.NO_CREATIVE_OR_SPECTATOR.and(entity -> entity != this), 1024.0
               );
               Vec3 targetPos = Objects.requireNonNullElseGet(
                     eHit, () -> this.level().clip(new ClipContext(eP, eP.add(rangeMod), Block.COLLIDER, Fluid.NONE, this.master))
                  )
                  .getLocation();
               this.setDeltaMovement(targetPos.subtract(this.position()).normalize());
               this.playSound((SoundEvent)JSoundRegistry.CMOON_BLOCKLAUNCH.get(), 1.0F, 1.0F);
               this.launched = true;
               this.setDiscardFriction(true);
            }
         }

         if (this.launched && this.timeLaunched < 20 && !this.hit) {
            this.timeLaunched++;
            Set<LivingEntity> toHurt = JUtils.generateHitbox(this.level(), this.position(), 1.0, Set.of(this.master));
            DamageSource damageSource = this.level().damageSources().mobAttack(this.master);

            for (LivingEntity living : toHurt) {
               LivingEntity target = JUtils.getUserIfStand(living);
               if (target != this.master && target != this && JUtils.canDamage(damageSource, target)) {
                  this.hit = true;
                  Attacks.damageLogic(
                     this.level(),
                     target,
                     this.getDeltaMovement(),
                     15,
                     1,
                     true,
                     6.0F,
                     false,
                     11,
                     damageSource,
                     this.master,
                     CommonHitPropertyComponent.HitAnimation.MID,
                     false
                  );
               }
            }
         }

         if (this.timeLaunched == 20) {
            this.setNoGravity(false);
         }
      }
   }

   public static Builder createBlockAttributes() {
      return createLivingAttributes()
         .add(Attributes.MAX_HEALTH, 10.0)
         .add(Attributes.KNOCKBACK_RESISTANCE, 1.0)
         .add(Attributes.MOVEMENT_SPEED)
         .add(Attributes.ARMOR, 10.0)
         .add(Attributes.ARMOR_TOUGHNESS);
   }

   public void push(@NonNull Entity entity) {
      if (entity == null) {
         throw new NullPointerException("entity is marked non-null but is null");
      }
   }

   public boolean hurt(DamageSource source, float amount) {
      return source.getDirectEntity() != null ? false : super.hurt(source, amount);
   }

   @Nullable
   protected SoundEvent getHurtSound(@NonNull DamageSource source) {
      if (source == null) {
         throw new NullPointerException("source is marked non-null but is null");
      } else {
         return SoundEvents.STONE_STEP;
      }
   }

   @Nullable
   protected SoundEvent getDeathSound() {
      return null;
   }

   @NonNull
   protected AABB makeBoundingBox() {
      double x = this.getX();
      double y = this.getY();
      double z = this.getZ();
      double s = 0.5;
      return new AABB(x + s, y + s, z + s, x - s, y - s, z - s);
   }

   public void addAdditionalSaveData(@NonNull CompoundTag tag) {
      if (tag == null) {
         throw new NullPointerException("tag is marked non-null but is null");
      } else {
         super.addAdditionalSaveData(tag);
         this.writeMasterNbt(tag);
      }
   }

   public void readAdditionalSaveData(@NonNull CompoundTag tag) {
      if (tag == null) {
         throw new NullPointerException("tag is marked non-null but is null");
      } else {
         super.readAdditionalSaveData(tag);
         this.readMasterNbt(tag);
      }
   }

   @Override
   public void setItemSlot(@NonNull EquipmentSlot slot, @NonNull ItemStack stack) {
      if (slot == null) {
         throw new NullPointerException("slot is marked non-null but is null");
      } else if (stack == null) {
         throw new NullPointerException("stack is marked non-null but is null");
      } else {
         this.item = stack;
      }
   }

   @NonNull
   @Override
   public ItemStack getItemBySlot(@NonNull EquipmentSlot slot) {
      if (slot == null) {
         throw new NullPointerException("slot is marked non-null but is null");
      } else {
         return this.item;
      }
   }

   public int getTimeToLaunch() {
      return this.timeToLaunch;
   }

   public void setTimeToLaunch(int timeToLaunch) {
      this.timeToLaunch = timeToLaunch;
   }
}
