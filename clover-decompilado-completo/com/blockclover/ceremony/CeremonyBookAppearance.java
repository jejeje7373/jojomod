package com.blockclover.ceremony;

import com.blockclover.BlockClover;
import com.blockclover.magic.CloverGrimoireItem;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

public final class CeremonyBookAppearance {
   private static final Map<String, Identifier> MODELS = Stream.concat(
         Stream.of("hage_three_leaf"), GrimoirePoolRules.pool().stream().map(GrimoirePoolRules.Entry::id)
      )
      .collect(Collectors.toUnmodifiableMap(id -> (String)id, id -> BlockClover.id("ceremony/" + id)));

   private CeremonyBookAppearance() {
   }

   public static ItemStack mark(ItemStack stack) {
      if (stack.getItem() instanceof CloverGrimoireItem item) {
         Identifier model = MODELS.get(item.book().id());
         if (model != null) {
            stack.set(DataComponents.ITEM_MODEL, model);
         }
      }

      return stack;
   }

   public static boolean matches(ItemStack stack, String book) {
      Identifier model = MODELS.get(book);
      return model != null && model.equals(stack.get(DataComponents.ITEM_MODEL));
   }
}
