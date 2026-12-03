package net.arna.jcraft.common.entity.projectile;

import lombok.NonNull;
import net.arna.jcraft.api.registry.JEntityTypeRegistry;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.AbstractArrow.Pickup;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.HitResult.Type;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import org.jetbrains.annotations.Nullable;

public class BubbleProjectile extends AbstractArrow {
   public BubbleProjectile(Level world) {
      super((EntityType)JEntityTypeRegistry.BUBBLE.get(), world);
      this.pickup = Pickup.DISALLOWED;
   }

   public BubbleProjectile(Level world, LivingEntity owner) {
      super((EntityType)JEntityTypeRegistry.BUBBLE.get(), owner, world);
      this.setOwner(owner);
   }

   public void setOwner(@Nullable Entity owner) {
      super.setOwner(owner);
   }

   @NonNull
   public ItemStack getPickupItem() {
      return new ItemStack(Items.AIR);
   }

   protected void onHit(HitResult hitResult) {
      Type type = hitResult.getType();
      if (type == Type.BLOCK) {
         this.onHitBlock((BlockHitResult)hitResult);
         this.gameEvent(GameEvent.PROJECTILE_LAND, this.getOwner());
         this.discard();
      }
   }

   public boolean isInGround() {
      return this.inGround;
   }

   public void tick() {
      super.tick();
      if (!this.level().isClientSide() && (this.getOwner() == null || this.tickCount > 1600)) {
         this.discard();
      }
   }

   @OnlyIn(Dist.CLIENT)
   public boolean shouldRenderAtSqrDistance(double distance) {
      return true;
   }

   public boolean isNoGravity() {
      return true;
   }

   @NonNull
   protected SoundEvent getDefaultHitGroundSoundEvent() {
      return SoundEvents.BUBBLE_COLUMN_BUBBLE_POP;
   }
}
