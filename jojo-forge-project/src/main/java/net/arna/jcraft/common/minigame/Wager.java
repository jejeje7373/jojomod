package net.arna.jcraft.common.minigame;

import java.util.Collection;
import java.util.List;
import java.util.Objects;
import lombok.NonNull;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;

public class Wager extends AbstractWager {
   public Wager() {
   }

   public Wager(@NonNull AbstractWager wager) {
      if (wager == null) {
         throw new NullPointerException("wager is marked non-null but is null");
      } else {
         for (ItemStack stack : wager.items) {
            this.items.add(stack.copy());
         }
      }
   }

   public void increaseWager(@NonNull ItemStack increase) {
      if (increase == null) {
         throw new NullPointerException("increase is marked non-null but is null");
      } else {
         this.items.add(Objects.requireNonNull(increase));
      }
   }

   public void sort() {
      this.items.sort(ITEM_STACK_COMPARATOR);
   }

   public void readFromNbt(@NonNull CompoundTag tag) {
      if (tag == null) {
         throw new NullPointerException("tag is marked non-null but is null");
      } else {
         this.items.clear();

         for (Tag itemTag : tag.getList("wager_items", 10)) {
            this.items.add(ItemStack.of((CompoundTag)itemTag));
         }
      }
   }

   public static Wager sum(@NonNull Collection<? extends AbstractWager> coll) {
      if (coll == null) {
         throw new NullPointerException("coll is marked non-null but is null");
      } else {
         Wager result = new Wager();

         for (AbstractWager wager : coll) {
            for (ItemStack stack : wager.items) {
               result.increaseWager(stack);
            }
         }

         return result;
      }
   }

   public static Wager sum(@NonNull AbstractWager wager1, @NonNull AbstractWager wager2) {
      if (wager1 == null) {
         throw new NullPointerException("wager1 is marked non-null but is null");
      } else if (wager2 == null) {
         throw new NullPointerException("wager2 is marked non-null but is null");
      } else {
         return sum(List.of(wager1, wager2));
      }
   }

   public static ImmutableWager split(@NonNull AbstractWager wager, int divisor) {
      if (wager == null) {
         throw new NullPointerException("wager is marked non-null but is null");
      } else if (divisor <= 0) {
         throw new IllegalArgumentException("Divisor must be positive!");
      } else if (divisor == 1) {
         return new ImmutableWager(wager);
      } else {
         Wager split = new Wager();

         for (ItemStack stack : wager.items) {
            split.increaseWager(stack.copyWithCount(stack.getCount() / divisor));
         }

         return new ImmutableWager(split);
      }
   }
}
