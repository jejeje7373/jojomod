package com.blockclover.quest;

import com.blockclover.BlockClover;
import com.blockclover.magic.SoulboundItems;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.gamerules.GameRules;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.Clone;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerRespawnEvent;

public final class QuestItems {
   public static final TagKey<Item> TAG = TagKey.create(Registries.ITEM, BlockClover.id("quest_items"));

   private QuestItems() {
   }

   static void register() {
      NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, QuestItems::onDeath);
      NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, true, QuestItems::onDeathCancelled);
      NeoForge.EVENT_BUS.addListener(QuestItems::onClone);
      NeoForge.EVENT_BUS.addListener(QuestItems::onRespawn);
      NeoForge.EVENT_BUS.addListener(event -> {
         if (event.getEntity() instanceof ServerPlayer player) {
            retainCursor(player);
         }
      });
      NeoForge.EVENT_BUS.addListener(event -> {
         if (event.getEntity() instanceof ServerPlayer player && player.isAlive()) {
            giveBack(player, true);
         }
      });
   }

   public static void retain(ServerPlayer player, ItemStack receipt) {
      List<ItemStack> stash = new ArrayList<>((Collection<? extends ItemStack>)player.getData(CloverQuests.DEATH_KEPT));
      stash.add(receipt.copy());
      player.setData(CloverQuests.DEATH_KEPT, List.copyOf(stash));
      receipt.setCount(0);
   }

   private static void retainCursor(ServerPlayer player) {
      if (SoulboundItems.isBound(player.containerMenu.getCarried())) {
         retain(player, player.containerMenu.getCarried());
         player.containerMenu.setCarried(ItemStack.EMPTY);
      }
   }

   private static void onDeath(LivingDeathEvent event) {
      if (event.getEntity() instanceof ServerPlayer player) {
         retainCursor(player);
         Inventory var8 = player.getInventory();
         ArrayList slots = new ArrayList();

         for (int picked = 0; picked < var8.getContainerSize(); picked++) {
            slots.add(var8.getItem(picked));
         }

         List<Integer> picked = QuestItemRules.stashSlots(
            slots, s -> s.is(TAG) || SoulboundItems.isBound(s), (Boolean)player.level().getGameRules().get(GameRules.KEEP_INVENTORY)
         );
         if (!picked.isEmpty()) {
            List<ItemStack> stash = new ArrayList<>((Collection<? extends ItemStack>)player.getData(CloverQuests.DEATH_KEPT));

            for (int slot : picked) {
               stash.add(var8.removeItemNoUpdate(slot));
            }

            player.setData(CloverQuests.DEATH_KEPT, List.copyOf(stash));
            QuestService.goodsChanged(player);
         }
      }
   }

   private static void onDeathCancelled(LivingDeathEvent event) {
      if (event.isCanceled() && event.getEntity() instanceof ServerPlayer player) {
         giveBack(player, false);
      }
   }

   private static void onClone(Clone event) {
      if (event.isWasDeath() && event.getEntity() instanceof ServerPlayer player) {
         List<ItemStack> stash = (List<ItemStack>)event.getOriginal().getData(CloverQuests.DEATH_KEPT);
         if (!stash.isEmpty()) {
            event.getOriginal().removeData(CloverQuests.DEATH_KEPT);
            player.setData(CloverQuests.DEATH_KEPT, stash);
            giveBack(player, false);
         }
      }
   }

   private static void onRespawn(PlayerRespawnEvent event) {
      if (event.getEntity() instanceof ServerPlayer player) {
         giveBack(player, true);
      }
   }

   private static void giveBack(ServerPlayer player, boolean dropRest) {
      List<ItemStack> stash = (List<ItemStack>)player.getData(CloverQuests.DEATH_KEPT);
      if (!stash.isEmpty()) {
         List<ItemStack> left = QuestItemRules.giveBack(stash.stream().<ItemStack>map(ItemStack::copy).toList(), stack -> {
            if (!SoulboundItems.isBound(stack)) {
               if (dropRest) {
                  player.getInventory().placeItemBackInInventory(stack);
                  return true;
               } else {
                  player.getInventory().add(stack);
                  return stack.isEmpty();
               }
            } else {
               return player.connection != null && (dropRest || player.connection.player == player) ? SoulboundItems.claim(player, stack) : false;
            }
         });
         if (left.isEmpty()) {
            player.removeData(CloverQuests.DEATH_KEPT);
         } else {
            player.setData(CloverQuests.DEATH_KEPT, List.copyOf(left));
         }

         QuestService.goodsChanged(player);
      }
   }
}
