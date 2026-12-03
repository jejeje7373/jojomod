package net.arna.jcraft.common.entity.projectile;

import java.util.Set;
import lombok.NonNull;
import mod.azure.azurelib.animation.dispatch.command.AzCommand;
import mod.azure.azurelib.animation.play_behavior.AzPlayBehaviors;
import net.arna.jcraft.api.Attacks;
import net.arna.jcraft.api.attack.enums.StunType;
import net.arna.jcraft.api.component.living.CommonHitPropertyComponent;
import net.arna.jcraft.api.registry.JEntityTypeRegistry;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.AbstractArrow.Pickup;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

public class GEVinesEntity extends AbstractArrow {
   private final Vec3 launchVec;
   private final LivingEntity livingOwner;
   int hitCount = 0;
   private boolean lockRotation = false;
   public static final AzCommand ANIMATION = AzCommand.controllerBuilder()
      .playSequence(
         "base_controller",
         sequenceBuilder -> sequenceBuilder.queue("animation.gevine.attack", props -> props.withPlayBehavior(AzPlayBehaviors.HOLD_ON_LAST_FRAME))
      )
      .setFreezeTickOffset("base_controller", 0.0F)
      .setStartTickOffset("base_controller", 0.0F)
      .setSpeed("base_controller", 1.0F)
      .setRepeatAmount("base_controller", 0.0F)
      .setReverseAnimation("base_controller", false)
      .build();

   public GEVinesEntity(Level world) {
      this(world, null, Vec3.ZERO);
   }

   public GEVinesEntity(Level world, LivingEntity owner, Vec3 launchVec) {
      super((EntityType)JEntityTypeRegistry.GE_VINES.get(), world);
      this.setOwner(owner);
      this.setInvulnerable(true);
      this.setSilent(true);
      this.livingOwner = owner;
      this.pickup = Pickup.DISALLOWED;
      this.launchVec = launchVec;
   }

   public void setXRot(float xRot) {
      if (!this.lockRotation) {
         super.setXRot(xRot);
      }
   }

   public void setYRot(float yRot) {
      if (!this.lockRotation) {
         super.setYRot(yRot);
      }
   }

   public void tick() {
      this.lockRotation = true;
      super.tick();
      this.lockRotation = false;
      if (this.tickCount > 72) {
         this.discard();
      }

      if (!this.level().isClientSide && this.livingOwner != null) {
         if (this.tickCount == 16 || this.tickCount == 36 || this.tickCount == 42 || this.tickCount == 49) {
            DamageSource ds = this.level().damageSources().mobAttack(this.livingOwner);
            Vec3 kbVec = this.launchVec.scale((double)this.hitCount * 0.15 - 1.0);
            Set<LivingEntity> hurt = JUtils.generateHitbox(
               this.level(), this.position().add(this.launchVec.normalize()), 2.5 - (double)this.hitCount * 0.25, Set.of(this)
            );
            boolean anyHit = false;

            for (LivingEntity living : hurt) {
               LivingEntity target = JUtils.getUserIfStand(living);
               if (JUtils.canDamage(ds, target) && this.livingOwner != target) {
                  Attacks.damageLogic(
                     this.level(),
                     target,
                     kbVec,
                     22 - this.hitCount * 2,
                     StunType.BURSTABLE.ordinal(),
                     false,
                     5.0F,
                     true,
                     11,
                     ds,
                     this.livingOwner,
                     CommonHitPropertyComponent.HitAnimation.MID,
                     false
                  );
                  anyHit = true;
               }
            }

            if (anyHit) {
               this.level().playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.PLAYER_HURT_SWEET_BERRY_BUSH, this.getSoundSource(), 1.0F, 1.0F);
            }

            this.hitCount++;
         }
      }
   }

   protected void onHitEntity(EntityHitResult result) {
   }

   @NonNull
   protected ItemStack getPickupItem() {
      return ItemStack.EMPTY;
   }

   public boolean startRiding(@NonNull Entity entity, boolean force) {
      if (entity == null) {
         throw new NullPointerException("entity is marked non-null but is null");
      } else {
         return false;
      }
   }
}
