package com.jojo.mod.spin;

import com.jojo.mod.registry.ModItems;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraftforge.event.entity.item.ItemTossEvent;
import net.minecraftforge.event.entity.living.LivingDropsEvent;

final class SpinSteelBallProtection {
   private static final String RETAINED_STEEL_BALLS = "jojo.spin_retained_steel_balls";
   private static final String SLOT = "Slot";
   private static final String STACK = "Stack";
   private static final int DROP_CONFIRM_TICKS = 60;
   private static final Map<UUID, Long> DROP_CONFIRM_UNTIL = new HashMap<>();

   private SpinSteelBallProtection() {
   }

   static void captureBeforeDeath(ServerPlayer player) {
      if (player != null) {
         CompoundTag persistentData = player.getPersistentData();
         persistentData.remove("jojo.spin_retained_steel_balls");
         DROP_CONFIRM_UNTIL.remove(player.getUUID());
         if (SpinData.isSpinUser(player) && !player.serverLevel().getGameRules().getBoolean(GameRules.RULE_KEEPINVENTORY)) {
            ListTag retained = new ListTag();
            Inventory inventory = player.getInventory();

            for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
               ItemStack stack = inventory.getItem(slot);
               if (stack.is((Item)ModItems.STEEL_BALL.get())) {
                  CompoundTag entry = new CompoundTag();
                  entry.putInt("Slot", slot);
                  entry.put("Stack", stack.save(new CompoundTag()));
                  retained.add(entry);
               }
            }

            if (!retained.isEmpty()) {
               persistentData.put("jojo.spin_retained_steel_balls", retained);
            }
         }
      }
   }

   static void removeProtectedDeathDrops(LivingDropsEvent event) {
      if (event.getEntity() instanceof ServerPlayer player && SpinData.isSpinUser(player) && !player.serverLevel().getGameRules().getBoolean(GameRules.RULE_KEEPINVENTORY)) {
         event.getDrops().removeIf(drop -> drop.getItem().is((Item)ModItems.STEEL_BALL.get()));
         return;
      }
   }

   static void restoreAfterDeathClone(Player oldPlayer, Player newPlayer) {
      if (oldPlayer != null && newPlayer != null) {
         CompoundTag oldData = oldPlayer.getPersistentData();
         if (oldData.contains("jojo.spin_retained_steel_balls", 9)) {
            ListTag retained = oldData.getList("jojo.spin_retained_steel_balls", 10);
            Inventory inventory = newPlayer.getInventory();

            for (int index = 0; index < retained.size(); index++) {
               CompoundTag entry = retained.getCompound(index);
               ItemStack stack = ItemStack.of(entry.getCompound("Stack"));
               if (stack.is((Item)ModItems.STEEL_BALL.get())) {
                  int slot = entry.getInt("Slot");
                  if (slot >= 0 && slot < inventory.getContainerSize() && inventory.getItem(slot).isEmpty()) {
                     inventory.setItem(slot, stack);
                  } else if (!inventory.add(stack)) {
                     newPlayer.drop(stack, false);
                  }
               }
            }

            inventory.setChanged();
            oldData.remove("jojo.spin_retained_steel_balls");
            newPlayer.getPersistentData().remove("jojo.spin_retained_steel_balls");
         }
      }
   }

   static void handleToss(ItemTossEvent event) {
      if (event.getPlayer() instanceof ServerPlayer player
         && SpinData.isSpinUser(player)
         && event.getEntity().getItem().is((Item)ModItems.STEEL_BALL.get())) {
         long now = player.serverLevel().getGameTime();
         long confirmUntil = DROP_CONFIRM_UNTIL.getOrDefault(player.getUUID(), -9223372036854775808L);
         if (now <= confirmUntil) {
            DROP_CONFIRM_UNTIL.remove(player.getUUID());
            return;
         }

         event.setCanceled(true);
         ItemStack returned = event.getEntity().getItem().copy();
         if (!player.getInventory().add(returned)) {
            player.getInventory().placeItemBackInInventory(returned);
         }

         player.getInventory().setChanged();
         player.containerMenu.broadcastChanges();
         DROP_CONFIRM_UNTIL.put(player.getUUID(), now + 60L);
         player.displayClientMessage(Component.translatable("message.jojo.spin.confirm_steel_ball_drop"), true);
         return;
      }
   }

   static void clearDropConfirmation(Player player) {
      if (player != null) {
         DROP_CONFIRM_UNTIL.remove(player.getUUID());
      }
   }
}
