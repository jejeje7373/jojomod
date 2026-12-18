package com.blockclover.magic;

import com.blockclover.quest.QuestItems;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.item.component.ItemContainerContents;

public final class PackedReceipts {
   private PackedReceipts() {
   }

   public static void recover(ServerPlayer owner) {
      ArrayList<ItemStack> receipts = new ArrayList<>();
      unpack(owner.getInventory(), receipts);
      unpack(owner.getEnderChestInventory(), receipts);
      if (!receipts.isEmpty()) {
         for (ItemStack receipt : receipts) {
            if (!SoulboundItems.claim(owner, receipt)) {
               QuestItems.retain(owner, receipt);
            }
         }

         owner.inventoryMenu.broadcastChanges();
      }
   }

   private static void unpack(Container storage, List<ItemStack> receipts) {
      for (int i = 0; i < storage.getContainerSize(); i++) {
         ItemStack stack = storage.getItem(i);
         if (!stack.isEmpty() && !SoulboundItems.isBound(stack) && SoulboundItems.containsBound(stack)) {
            extract(stack, receipts);
            storage.setChanged();
         }
      }
   }

   private static void extract(ItemStack stack, List<ItemStack> receipts) {
      if (SoulboundItems.isBound(stack)) {
         receipts.add(stack.copyAndClear());
      } else {
         ItemContainerContents contents = (ItemContainerContents)stack.get(DataComponents.CONTAINER);
         if (contents != null) {
            int before = receipts.size();
            List<ItemStack> slots = contents.allItemsCopyStream().toList();

            for (ItemStack item : slots) {
               extract(item, receipts);
            }

            if (receipts.size() != before) {
               stack.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(slots));
            }
         }

         BundleContents bundle = (BundleContents)stack.get(DataComponents.BUNDLE_CONTENTS);
         if (bundle != null) {
            int before = receipts.size();
            ArrayList<ItemStackTemplate> left = new ArrayList<>();

            for (ItemStackTemplate entry : bundle.items()) {
               ItemStack item = entry.create();
               extract(item, receipts);
               if (!item.isEmpty()) {
                  left.add(ItemStackTemplate.fromNonEmptyStack(item));
               }
            }

            if (receipts.size() != before) {
               stack.set(DataComponents.BUNDLE_CONTENTS, new BundleContents(List.copyOf(left)));
            }
         }
      }
   }
}
