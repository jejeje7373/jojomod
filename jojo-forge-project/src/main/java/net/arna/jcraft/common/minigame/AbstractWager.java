package net.arna.jcraft.common.minigame;

import java.util.Comparator;
import java.util.Iterator;
import java.util.LinkedList;
import java.util.List;
import java.util.Objects;
import lombok.NonNull;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.item.ItemStack;

public abstract class AbstractWager {
   private static final Comparator<ItemStack> STACK_COMPARATOR = Comparator.comparing(ItemStack::getCount).reversed();
   private static final Comparator<ItemStack> ITEM_COMPARATOR = Comparator.comparing(stack -> stack.getDisplayName().getString());
   protected static final Comparator<ItemStack> ITEM_STACK_COMPARATOR = ITEM_COMPARATOR.thenComparing(STACK_COMPARATOR);
   protected final List<ItemStack> items = new LinkedList<>();

   protected AbstractWager() {
   }

   public boolean expands(@NonNull AbstractWager wager) {
      if (wager == null) {
         throw new NullPointerException("wager is marked non-null but is null");
      } else if (wager.items.size() > this.items.size()) {
         return false;
      } else {
         Iterator<ItemStack> smallerIt = wager.items.iterator();
         Iterator<ItemStack> biggerIt = this.items.iterator();

         while (smallerIt.hasNext()) {
            if (!ItemStack.isSameItemSameTags(smallerIt.next(), biggerIt.next())) {
               return false;
            }
         }

         return true;
      }
   }

   public void writeToNbt(@NonNull CompoundTag tag) {
      if (tag == null) {
         throw new NullPointerException("tag is marked non-null but is null");
      } else {
         ListTag itemsTag = new ListTag();

         for (ItemStack stack : this.items) {
            CompoundTag itemNbt = new CompoundTag();
            stack.save(itemNbt);
            itemsTag.add(itemNbt);
         }

         tag.put("wager_items", itemsTag);
      }
   }

   @Override
   public boolean equals(Object o) {
      if (this == o) {
         return true;
      } else if (o instanceof Wager wager) {
         if (this.items.size() != wager.items.size()) {
            return false;
         } else {
            Iterator<ItemStack> it1 = this.items.iterator();
            Iterator<ItemStack> it2 = wager.items.iterator();

            while (it1.hasNext()) {
               if (!ItemStack.isSameItemSameTags(it1.next(), it2.next())) {
                  return false;
               }
            }

            return true;
         }
      } else {
         return false;
      }
   }

   @Override
   public int hashCode() {
      int hash = 43 + this.items.size();

      for (ItemStack stack : this.items) {
         hash = 43 * hash + stack.getCount() * stack.getItem().hashCode();
      }

      return Objects.hash(this.items);
   }

   @Override
   public String toString() {
      StringBuilder sb = new StringBuilder(this.getClass().getSimpleName());
      sb.append("{items=").append(this.items);
      sb.append('}');
      return sb.toString();
   }
}
