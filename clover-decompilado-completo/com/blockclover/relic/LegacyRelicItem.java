package com.blockclover.relic;

import com.blockclover.magic.SoulboundItems;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Item.Properties;
import org.jspecify.annotations.Nullable;

public abstract sealed class LegacyRelicItem extends Item permits ScrollItem, TomeItem {
   private final String id;

   LegacyRelicItem(String id, Properties properties) {
      super(properties);
      this.id = id;
   }

   public final String relicId() {
      return this.id;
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

   public void inventoryTick(ItemStack stack, ServerLevel level, Entity owner, @Nullable EquipmentSlot slot) {
      if (owner instanceof ServerPlayer player && RelicSwitch.on(level.getServer())) {
         RelicMigration.inventory(player);
      }
   }
}
