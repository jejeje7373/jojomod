package com.blockclover.magic;

import com.blockclover.loot.RoadTrinkets;
import com.blockclover.quest.QuestItems;
import com.blockclover.relic.LegacyRelicItem;
import com.blockclover.relic.RelicService;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemInstance;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.item.component.ChargedProjectiles;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.component.UseRemainder;
import net.minecraft.world.level.block.DecoratedPotBlock;
import net.minecraft.world.level.block.ShelfBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;

public final class SoulboundItems {
   private static final Map<ServerPlayer, Integer> LAST_NOTICE = new WeakHashMap<>();

   private SoulboundItems() {
   }

   public static boolean isBound(ItemInstance stack) {
      Item item = (Item)stack.typeHolder().value();
      return item instanceof CloverGrimoireItem || item instanceof LegacyRelicItem;
   }

   public static boolean containsBound(ItemInstance stack) {
      if (isBound(stack)) {
         return true;
      } else {
         ItemContainerContents contents = (ItemContainerContents)stack.get(DataComponents.CONTAINER);
         if (contents != null) {
            for (ItemStackTemplate item : contents.nonEmptyItems()) {
               if (containsBound(item)) {
                  return true;
               }
            }
         }

         BundleContents bundle = (BundleContents)stack.get(DataComponents.BUNDLE_CONTENTS);
         if (bundle != null) {
            for (ItemStackTemplate itemx : bundle.items()) {
               if (containsBound(itemx)) {
                  return true;
               }
            }
         }

         UseRemainder remainder = (UseRemainder)stack.get(DataComponents.USE_REMAINDER);
         if (remainder != null && containsBound(remainder.convertInto())) {
            return true;
         } else {
            ChargedProjectiles projectiles = (ChargedProjectiles)stack.get(DataComponents.CHARGED_PROJECTILES);
            if (projectiles != null) {
               for (ItemStackTemplate itemxx : projectiles.items()) {
                  if (containsBound(itemxx)) {
                     return true;
                  }
               }
            }

            return false;
         }
      }
   }

   public static boolean claim(ServerPlayer owner, ItemStack stack) {
      if (stack.isEmpty()) {
         return false;
      } else {
         if (stack.getItem() instanceof CloverGrimoireItem item) {
            CloverPlayerGrimoire.acquire(owner, item.book());
         } else if (!(stack.getItem() instanceof LegacyRelicItem relic) || !RelicService.grant(owner, relic.relicId(), stack.getCount())) {
            return false;
         }

         stack.setCount(0);
         return true;
      }
   }

   public static void refuse(ServerPlayer player) {
      if (player.connection != null) {
         player.containerMenu.sendAllDataToRemote();
         Integer last = LAST_NOTICE.get(player);
         if (last == null || player.tickCount - last >= 40) {
            LAST_NOTICE.put(player, player.tickCount);
            RoadTrinkets.notice(player, "blocked", "blockclover.ownership.bound");
         }
      }
   }

   public static boolean blockMove(AbstractContainerMenu menu, int index, int button, ContainerInput action, ServerPlayer owner) {
      Inventory inventory = owner.getInventory();
      if (!isBound(menu.getCarried())
         && (action != ContainerInput.SWAP || !Inventory.isHotbarSlot(button) && button != 40 || !isBound(inventory.getItem(button)))) {
         if (index >= 0 && index < menu.slots.size()) {
            Slot slot = menu.getSlot(index);
            if (!isBound(slot.getItem())) {
               return false;
            } else if (slot.container == inventory
               || !(slot.getItem().getItem() instanceof CloverGrimoireItem)
               || (action != ContainerInput.PICKUP || !menu.getCarried().isEmpty()) && action != ContainerInput.QUICK_MOVE && action != ContainerInput.SWAP) {
               if (slot.container == inventory
                  && action == ContainerInput.PICKUP
                  && button == 0
                  && menu.getCarried().isEmpty()
                  && !owner.isSpectator()
                  && slot.mayPickup(owner)
                  && claim(owner, slot.getItem())) {
                  slot.set(ItemStack.EMPTY);
                  menu.sendAllDataToRemote();
               } else {
                  refuse(owner);
               }

               return true;
            } else {
               return false;
            }
         } else {
            return false;
         }
      } else {
         refuse(owner);
         return true;
      }
   }

   public static void register() {
      NeoForge.EVENT_BUS.addListener(event -> {
         if (event.getEntity() instanceof ServerPlayer owner) {
            PackedReceipts.recover(owner);
         }
      });
      NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, event -> {
         if (event.getEntity() instanceof ServerPlayer owner && isBound(event.getItemStack())) {
            Entity target = event.getTarget();
            if (target instanceof ItemFrame || target instanceof ArmorStand || target.getType() == EntityTypes.ALLAY) {
               event.setCancellationResult(InteractionResult.FAIL);
               event.setCanceled(true);
               refuse(owner);
            }
         }
      });
      NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, event -> {
         if (event.getEntity() instanceof ServerPlayer owner) {
            BlockState state = event.getLevel().getBlockState(event.getPos());
            if (state.getBlock() instanceof ShelfBlock && (Boolean)state.getValue(ShelfBlock.POWERED)) {
               if (!boundInHotbar(owner.getInventory())) {
                  return;
               }
            } else if (!(state.getBlock() instanceof ShelfBlock) && !(state.getBlock() instanceof DecoratedPotBlock) || !isBound(event.getItemStack())) {
               return;
            }

            event.setCancellationResult(InteractionResult.FAIL);
            event.setCanceled(true);
            refuse(owner);
         }
      });
      NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, event -> {
         ItemStack stack = event.getEntity().getItem();
         if (event.getPlayer() instanceof ServerPlayer owner && isBound(stack)) {
            event.setCanceled(true);
            if (!claim(owner, stack)) {
               QuestItems.retain(owner, stack);
            }

            refuse(owner);
         }
      });
   }

   private static boolean boundInHotbar(Inventory inventory) {
      for (int i = 0; i < 9; i++) {
         if (isBound(inventory.getItem(i))) {
            return true;
         }
      }

      return false;
   }
}
