package net.arna.jcraft.common.entity.projectile;

import java.util.Collections;
import lombok.NonNull;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.common.util.IOwnable;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

public class JAttackEntity extends LivingEntity implements IOwnable {
   protected LivingEntity master;

   protected JAttackEntity(EntityType<? extends LivingEntity> entityType, Level world) {
      super(entityType, world);
   }

   @Override
   public LivingEntity getMaster() {
      return this.master;
   }

   @Override
   public void setMaster(LivingEntity m) {
      this.master = m;
   }

   @NonNull
   public Iterable<ItemStack> getArmorSlots() {
      return Collections.emptyList();
   }

   @NonNull
   public ItemStack getItemBySlot(@NonNull EquipmentSlot slot) {
      if (slot == null) {
         throw new NullPointerException("slot is marked non-null but is null");
      } else {
         return ItemStack.EMPTY;
      }
   }

   public void setItemSlot(@NonNull EquipmentSlot slot, @NonNull ItemStack stack) {
      if (slot == null) {
         throw new NullPointerException("slot is marked non-null but is null");
      } else if (stack == null) {
         throw new NullPointerException("stack is marked non-null but is null");
      } else {
         JCraft.LOGGER.warn("Attempted to set item slot of " + this.getClass().getName() + "@" + this.hashCode());
      }
   }

   public boolean shouldShowName() {
      return false;
   }

   public void writeMasterNbt(CompoundTag nbt) {
      if (this.master != null) {
         boolean ownerIsPlayer = this.master instanceof Player;
         nbt.putBoolean("OwnerIsPlayer", ownerIsPlayer);
         if (ownerIsPlayer) {
            nbt.putUUID("MasterUUID", this.master.getUUID());
         } else {
            nbt.putInt("MasterID", this.master.getId());
         }
      }
   }

   public void readMasterNbt(CompoundTag nbt) {
      boolean ownerIsPlayer = nbt.getBoolean("OwnerIsPlayer");
      if (ownerIsPlayer) {
         this.master = this.level().getPlayerByUUID(nbt.getUUID("MasterUUID"));
      } else if (this.level().getEntity(nbt.getInt("MasterID")) instanceof LivingEntity living) {
         this.master = living;
      }
   }

   @NonNull
   public HumanoidArm getMainArm() {
      return HumanoidArm.RIGHT;
   }
}
