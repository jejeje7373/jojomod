package net.arna.jcraft.common.component.impl.player;

import lombok.NonNull;
import net.arna.jcraft.api.component.player.CommonPhComponent;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

public class CommonPhComponentImpl implements CommonPhComponent {
   private final Player player;
   private int level = 0;

   public CommonPhComponentImpl(Player player) {
      this.player = player;
   }

   @Override
   public int getLevel() {
      return this.level;
   }

   @Override
   public void increaseLevel() {
      this.level++;
   }

   @Override
   public void resetLevel() {
      this.level = 0;
   }

   public void sync(Entity entity) {
   }

   @Override
   public void readFromNbt(@NonNull CompoundTag tag) {
      if (tag == null) {
         throw new NullPointerException("tag is marked non-null but is null");
      } else {
         this.level = tag.getInt("level");
      }
   }

   @Override
   public void writeToNbt(@NonNull CompoundTag tag) {
      if (tag == null) {
         throw new NullPointerException("tag is marked non-null but is null");
      } else {
         tag.putInt("level", this.level);
      }
   }

   public boolean shouldSyncWith(ServerPlayer player) {
      return player == this.player;
   }
}
