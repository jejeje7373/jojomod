package com.blockclover.farming;

import com.blockclover.registry.CloverItems;
import java.util.Collections;
import java.util.function.ToIntFunction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.registries.DeferredItem;

public final class FarmGoods {
   private FarmGoods() {
   }

   public static int inventoryCount(Player player, String id) {
      DeferredItem<Item> food = CloverItems.FARM_FOODS.get(id);
      return food == null ? 0 : inventoryCount(player, (Item)food.get());
   }

   public static int inventoryCount(Player player, Item item) {
      return portions(player.getInventory(), item, 0);
   }

   public static int takeInventory(ServerPlayer player, String id, int count) {
      DeferredItem<Item> food = CloverItems.FARM_FOODS.get(id);
      return food == null ? 0 : takeInventory(player, (Item)food.get(), count);
   }

   public static int takeInventory(ServerPlayer player, Item item, int count) {
      return count <= 0 ? 0 : portions(player.getInventory(), item, count);
   }

   private static int portions(Inventory inventory, Item item, int take) {
      int found = 0;

      for (int i = 0; i <= 36; i++) {
         int slot = i == 36 ? 40 : i;
         ItemStack stack = inventory.getItem(slot);
         if (stack.is(item)) {
            if (take == 0) {
               found += stack.getCount();
            } else {
               found += inventory.removeItem(slot, take - found).getCount();
               if (found == take) {
                  break;
               }
            }
         }
      }

      if (take > 0 && found > 0) {
         inventory.setChanged();
      }

      return found;
   }

   public static FarmGoods.Availability recipe(Player player, FarmBasket basket, String id) {
      return recipe(basket, id, part -> inventoryCount(player, part));
   }

   public static FarmGoods.Availability recipe(FarmBasket basket, String id, ToIntFunction<String> inventory) {
      FarmCatalog.Recipe recipe = FarmCatalog.recipes().get(id);
      if (recipe == null) {
         return FarmGoods.Availability.MISSING;
      } else if (basket.schema() != 1) {
         return FarmGoods.Availability.FULL;
      } else {
         for (String part : recipe.ingredients().stream().distinct().toList()) {
            int needed = Collections.frequency(recipe.ingredients(), part);
            int fromBasket = Math.min(needed, basket.countOf(part));
            if (fromBasket < needed && inventory.applyAsInt(part) < needed - fromBasket) {
               return FarmGoods.Availability.MISSING;
            }
         }

         return basket.roomFor(id) > 0 ? FarmGoods.Availability.READY : FarmGoods.Availability.FULL;
      }
   }

   public static enum Availability {
      READY,
      MISSING,
      FULL;
   }
}
