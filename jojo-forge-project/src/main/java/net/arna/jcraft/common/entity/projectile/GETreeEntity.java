package net.arna.jcraft.common.entity.projectile;

import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;
import java.util.Set;
import lombok.NonNull;
import mod.azure.azurelib.animation.dispatch.command.AzCommand;
import mod.azure.azurelib.animation.play_behavior.AzPlayBehaviors;
import net.arna.jcraft.api.Attacks;
import net.arna.jcraft.api.component.living.CommonHitPropertyComponent;
import net.arna.jcraft.api.registry.JEntityTypeRegistry;
import net.arna.jcraft.common.util.JUtils;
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

public class GETreeEntity extends AbstractArrow {
   private final Vec3 launchVec;
   private final LivingEntity livingOwner;
   private boolean lockRotation = false;
   public static final AzCommand ANIMATION = AzCommand.controllerBuilder()
      .playSequence(
         "base_controller",
         sequenceBuilder -> sequenceBuilder.queue("animation.getree.spawn", props -> props.withPlayBehavior(AzPlayBehaviors.PLAY_ONCE))
               .queue("animation.getree.idle", props -> props.withPlayBehavior(AzPlayBehaviors.PLAY_ONCE))
               .queue("animation.getree.return", props -> props.withPlayBehavior(AzPlayBehaviors.PLAY_ONCE))
      )
      .setFreezeTickOffset("base_controller", 0.0F)
      .setStartTickOffset("base_controller", 0.0F)
      .setSpeed("base_controller", 1.0F)
      .setRepeatAmount("base_controller", 0.0F)
      .setReverseAnimation("base_controller", false)
      .build();

   public GETreeEntity(Level world) {
      this(world, null, Vec3.ZERO);
   }

   public GETreeEntity(Level world, LivingEntity owner, Vec3 launchVec) {
      super((EntityType)JEntityTypeRegistry.GE_TREE.get(), world);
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
      if (this.tickCount > 120) {
         this.discard();
      }

      if (!this.level().isClientSide && this.livingOwner != null) {
         if (this.tickCount == 4) {
            DamageSource ds = this.level().damageSources().mobAttack(this.livingOwner);
            Set<LivingEntity> hurt = JUtils.generateHitbox(this.level(), this.position().add(this.launchVec.normalize()), 2.5, Set.of(this));
            IntSet processed = new IntOpenHashSet(4);

            for (LivingEntity living : hurt) {
               LivingEntity target = JUtils.getUserIfStand(living);
               int id = target.getId();
               if (!processed.contains(id) && JUtils.canDamage(ds, target)) {
                  if (this.livingOwner == target) {
                     JUtils.addVelocity(target, this.launchVec.x, this.launchVec.y, this.launchVec.z);
                  } else {
                     Attacks.damageLogic(
                        this.level(),
                        target,
                        this.launchVec,
                        25,
                        3,
                        false,
                        7.0F,
                        false,
                        11,
                        ds,
                        this.livingOwner,
                        CommonHitPropertyComponent.HitAnimation.MID,
                        false
                     );
                  }

                  processed.add(id);
               }
            }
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
