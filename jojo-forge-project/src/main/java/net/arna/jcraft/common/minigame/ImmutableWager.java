package net.arna.jcraft.common.minigame;

import java.util.Collections;
import java.util.List;
import lombok.NonNull;
import net.minecraft.world.item.ItemStack;

public final class ImmutableWager extends AbstractWager {
   public static final ImmutableWager EMPTY = new ImmutableWager();

   private ImmutableWager() {
   }

   public ImmutableWager(@NonNull AbstractWager wager) {
      if (wager == null) {
         throw new NullPointerException("wager is marked non-null but is null");
      } else {
         for (ItemStack stack : wager.items) {
            this.items.add(stack.copy());
         }
      }
   }

   @NonNull
   public List<ItemStack> getItemWager() {
      return Collections.unmodifiableList(this.items);
   }
}
