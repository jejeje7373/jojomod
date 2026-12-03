package net.arna.jcraft.common.entity.projectile;

import java.util.Set;
import lombok.NonNull;
import mod.azure.azurelib.animation.dispatch.command.AzCommand;
import mod.azure.azurelib.animation.play_behavior.AzPlayBehaviors;
import net.arna.jcraft.api.Attacks;
import net.arna.jcraft.api.component.living.CommonHitPropertyComponent;
import net.arna.jcraft.api.registry.JEntityTypeRegistry;
import net.arna.jcraft.common.util.IOwnable;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier.Builder;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

public class SandTornadoEntity extends JAttackEntity implements IOwnable {
   private int hitsLeft = 5;
   public static final int LIFETIME = 500;
   private static final AzCommand IDLE = AzCommand.create("base_controller", "animation.sandtornado.idle", AzPlayBehaviors.LOOP);
   private static final AzCommand DISAPPEAR = AzCommand.create("base_controller", "animation.sandtornado.disappear", AzPlayBehaviors.HOLD_ON_LAST_FRAME);

   public SandTornadoEntity(Level world) {
      super((EntityType<? extends LivingEntity>)JEntityTypeRegistry.SAND_TORNADO.get(), world);
   }

   private void disappear() {
      DISAPPEAR.sendForEntity(this);
      this.kill();
   }

   public void tick() {
      super.tick();
      if (this.hitsLeft > 0) {
         Vec3 circulation = new Vec3(
            (double)(Mth.sin((float)this.tickCount * 0.25F) * 0.3F), 0.0, (double)(Mth.cos((float)this.tickCount * 0.25F) * 0.3F)
         );
         if (this.level().isClientSide) {
            if (this.tickCount < 500) {
               IDLE.sendForEntity(this);
            }

            for (int i = 0; i < 3; i++) {
               this.level()
                  .addParticle(
                     new BlockParticleOption(ParticleTypes.BLOCK, Blocks.SAND.defaultBlockState()),
                     this.getX() + (double)this.random.nextFloat() - 0.5,
                     this.getY() + (double)(this.random.nextFloat() * 2.0F),
                     this.getZ() + (double)this.random.nextFloat() - 0.5,
                     circulation.x,
                     0.0,
                     circulation.z
                  );
            }
         } else {
            if (this.deathTime > 26 || this.tickCount > 526) {
               this.discard();
               return;
            }

            if (this.tickCount % 5 == 0) {
               if (this.master == null) {
                  if (this.isAlive()) {
                     this.discard();
                  }

                  return;
               }

               Set<LivingEntity> toHurt = JUtils.generateHitbox(this.level(), this.getEyePosition(), 1.8, Set.of(this, this.master));
               if (toHurt.isEmpty()) {
                  this.setDeltaMovement(this.getDeltaMovement().add(this.getLookAngle().scale(0.5)).scale(0.4));
               } else {
                  this.setDeltaMovement(this.getDeltaMovement().scale(0.25));

                  for (LivingEntity living : toHurt) {
                     LivingEntity target = JUtils.getUserIfStand(living);
                     if (target.isPassengerOfSameVehicle(this.master)) {
                        return;
                     }

                     Attacks.damageLogic(
                        this.level(),
                        target,
                        circulation,
                        10,
                        1,
                        false,
                        2.0F,
                        true,
                        6,
                        this.level().damageSources().mobAttack(this.master),
                        this.master,
                        CommonHitPropertyComponent.HitAnimation.MID,
                        false
                     );
                  }

                  this.hitsLeft--;
               }

               this.hurtMarked = true;
               if (this.hitsLeft < 1 || this.getHealth() <= 0.0F || this.tickCount >= 500) {
                  this.disappear();
               }
            }
         }
      }
   }

   public boolean isInvulnerableTo(DamageSource damageSource) {
      return !damageSource.is(DamageTypes.FELL_OUT_OF_WORLD) && !damageSource.is(DamageTypes.GENERIC_KILL);
   }

   protected void doPush(@NonNull Entity entity) {
      if (entity == null) {
         throw new NullPointerException("entity is marked non-null but is null");
      }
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

   public boolean fireImmune() {
      return true;
   }

   @Nullable
   protected SoundEvent getHurtSound(@NonNull DamageSource source) {
      if (source == null) {
         throw new NullPointerException("source is marked non-null but is null");
      } else {
         return SoundEvents.SAND_STEP;
      }
   }

   @Nullable
   protected SoundEvent getDeathSound() {
      return SoundEvents.SAND_BREAK;
   }

   public boolean isNoGravity() {
      return true;
   }

   public boolean startRiding(@NonNull Entity entity, boolean force) {
      if (entity == null) {
         throw new NullPointerException("entity is marked non-null but is null");
      } else {
         return false;
      }
   }

   public static Builder createTornadoAttributes() {
      return createLivingAttributes()
         .add(Attributes.MAX_HEALTH, 20.0)
         .add(Attributes.KNOCKBACK_RESISTANCE)
         .add(Attributes.MOVEMENT_SPEED)
         .add(Attributes.ARMOR)
         .add(Attributes.ARMOR_TOUGHNESS);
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
}
