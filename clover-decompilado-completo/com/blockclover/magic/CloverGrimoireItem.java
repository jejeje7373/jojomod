package com.blockclover.magic;

import com.blockclover.ceremony.CeremonyBookAppearance;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Item.Properties;
import org.jspecify.annotations.Nullable;

public final class CloverGrimoireItem extends Item {
   private final CloverGrimoires.Book book;

   public CloverGrimoireItem(CloverGrimoires.Book book, Properties properties) {
      super(properties);
      this.book = book;
   }

   public void inventoryTick(ItemStack stack, ServerLevel level, Entity owner, @Nullable EquipmentSlot slot) {
      if (owner instanceof ServerPlayer player && CeremonyBookAppearance.matches(stack, this.book.id())) {
         CloverPlayerGrimoire.acquire(player, this.book);
         stack.setCount(0);
         player.getInventory().setChanged();
      }
   }

   public CloverGrimoires.Book book() {
      return this.book;
   }

   public boolean onDroppedByPlayer(ItemStack stack, Player player) {
      if (player instanceof ServerPlayer owner) {
         SoulboundItems.refuse(owner);
      }

      return false;
   }

   public boolean canFitInsideContainerItems() {
      return false;
   }
}
