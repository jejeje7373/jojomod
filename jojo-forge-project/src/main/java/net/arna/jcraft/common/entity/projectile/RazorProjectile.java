package net.arna.jcraft.common.entity.projectile;

import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.component.living.CommonHitPropertyComponent;
import net.arna.jcraft.api.registry.JEntityTypeRegistry;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.common.entity.stand.MetallicaEntity;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Entity.RemovalReason;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.AbstractArrow.Pickup;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

public class RazorProjectile extends AbstractArrow {
   public static final float IRON_COST = 5.0F;
   private final IntOpenHashSet pierced = new IntOpenHashSet(4);

   public RazorProjectile(Level world) {
      super((EntityType)JEntityTypeRegistry.RAZOR.get(), world);
   }

   public RazorProjectile(Level world, LivingEntity owner) {
      super((EntityType)JEntityTypeRegistry.RAZOR.get(), owner, world);
      this.pickup = Pickup.ALLOWED;
   }

   public void tick() {
      super.tick();
      if (this.level().isClientSide()) {
         if (this.inGround && this.tickCount % 20 == 0) {
            JCraft.getClientEntityHandler().spawnGroundedMoshParticles(this);
         }
      } else if (this.inGround) {
         if (this.inGroundTime >= 300) {
            this.discard();
         }

         float width = this.getBbWidth();

         for (LivingEntity living : JUtils.generateHitbox(
            this.level(), this.position().subtract((double)(width / 2.0F), (double)(width / 2.0F), (double)(width / 2.0F)), (double)width, Set.of(this)
         )) {
            LivingEntity target = JUtils.getUserIfStand(living);
            int targetId = target.getId();
            if (target != this.getOwner() && !this.pierced.contains(targetId)) {
               JUtils.projectileDamageLogic(this, this.level(), target, Vec3.ZERO, 5, 1, false, 1.0F, 2, CommonHitPropertyComponent.HitAnimation.LOW);
               this.pierced.add(targetId);
            }
         }
      }
   }

   protected void onHitBlock(@NonNull BlockHitResult result) {
      if (result == null) {
         throw new NullPointerException("result is marked non-null but is null");
      } else {
         super.onHitBlock(result);
      }
   }

   public void handleEntityEvent(byte id) {
      super.handleEntityEvent(id);
      if (id == 3) {
         this.remove(RemovalReason.KILLED);
      }
   }

   protected void onHitEntity(@NonNull EntityHitResult entityHitResult) {
      if (entityHitResult == null) {
         throw new NullPointerException("entityHitResult is marked non-null but is null");
      } else if (!this.level().isClientSide && this.tickCount >= 3) {
         Entity entity = entityHitResult.getEntity();
         this.doDamage(entity);
      }
   }

   private void doDamage(Entity entity) {
      if (entity instanceof StandEntity<?, ?> stand) {
         entity = stand.getUser();
      }

      if (entity != null) {
         if (!this.pierced.contains(entity.getId())) {
            Entity owner = this.getOwner();
            if ((owner == null || !owner.hasPassenger(entity)) && entity != owner) {
               if (this.isOnFire()) {
                  entity.setSecondsOnFire(5);
               }

               int blockstun = 4;
               int stunT = 10;
               JUtils.projectileDamageLogic(this, this.level(), entity, Vec3.ZERO, 10, 1, false, 2.0F, 4, CommonHitPropertyComponent.HitAnimation.MID);
               this.playSound(SoundEvents.PLAYER_HURT_SWEET_BERRY_BUSH, 1.0F, 1.0F);
               this.hurtMarked = true;
               this.pierced.add(entity.getId());
            }
         }
      }
   }

   protected boolean tryPickup(@NonNull Player player) {
      if (player == null) {
         throw new NullPointerException("player is marked non-null but is null");
      } else {
         return MetallicaEntity.ironProjectilePickup(player, 5.0F) ? true : super.tryPickup(player);
      }
   }

   @NonNull
   protected ItemStack getPickupItem() {
      return ItemStack.EMPTY;
   }
}
