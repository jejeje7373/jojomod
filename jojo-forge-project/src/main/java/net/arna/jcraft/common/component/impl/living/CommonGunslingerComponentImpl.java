package net.arna.jcraft.common.component.impl.living;

import lombok.NonNull;
import net.arna.jcraft.api.component.living.CommonGunslingerComponent;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

public class CommonGunslingerComponentImpl implements CommonGunslingerComponent {
   private final LivingEntity entity;
   @NonNull
   private ItemStack holsteredItem = ItemStack.EMPTY;
   private boolean focusActive = false;
   private float focus = 100.0F;

   public CommonGunslingerComponentImpl(LivingEntity entity) {
      this.entity = entity;
   }

   @Override
   public void setHolsteredItem(@NonNull ItemStack stack) {
      if (stack == null) {
         throw new NullPointerException("stack is marked non-null but is null");
      } else {
         this.holsteredItem = stack;
      }
   }

   @Override
   public void setFocusActive(boolean active) {
      this.focusActive = active;
      this.sync(this.entity);
   }

   @Override
   public void setFocus(float focus) {
      this.focus = focus;
      this.sync(this.entity);
   }

   public void sync(Entity entity) {
   }

   public boolean shouldSyncWith(ServerPlayer player) {
      return true;
   }

   public void writeSyncPacket(FriendlyByteBuf buf, ServerPlayer recipient) {
      buf.writeBoolean(this.focusActive);
      buf.writeFloat(this.focus);
   }

   public void applySyncPacket(FriendlyByteBuf buf) {
      this.focusActive = buf.readBoolean();
      this.focus = buf.readFloat();
   }

   @Override
   public void readFromNbt(@NonNull CompoundTag tag) {
      if (tag == null) {
         throw new NullPointerException("tag is marked non-null but is null");
      } else {
         this.holsteredItem = ItemStack.of(tag.getCompound("HolsteredItem"));
      }
   }

   @Override
   public void writeToNbt(@NonNull CompoundTag tag) {
      if (tag == null) {
         throw new NullPointerException("tag is marked non-null but is null");
      } else {
         if (!this.holsteredItem.isEmpty()) {
            tag.put("HolsteredItem", this.holsteredItem.save(new CompoundTag()));
         }
      }
   }

   @NonNull
   @Override
   public ItemStack getHolsteredItem() {
      return this.holsteredItem;
   }

   @Override
   public boolean isFocusActive() {
      return this.focusActive;
   }

   @Override
   public float getFocus() {
      return this.focus;
   }
}
