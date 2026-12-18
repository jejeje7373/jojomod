package com.blockclover.farming;

import com.blockclover.registry.CloverItems;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;
import net.neoforged.neoforge.registries.DeferredItem;

public final class FoodCooldowns {
   private FoodCooldowns() {
   }

   public static ItemStack stack(String id) {
      DeferredItem<Item> item = CloverItems.FARM_FOODS.get(id);
      return item == null ? ItemStack.EMPTY : new ItemStack((ItemLike)item.get());
   }

   public static boolean cooling(Player p, ItemStack stack) {
      return !stack.isEmpty() && p.getCooldowns().isOnCooldown(stack);
   }

   public static int secondsLeft(Player p, String id) {
      FarmCatalog.Item item = FarmCatalog.items().get(id);
      ItemStack stack = stack(id);
      return item != null && item.cooldownTicks() > 0 && cooling(p, stack)
         ? seconds(p.getCooldowns().getCooldownPercent(stack, 0.0F), item.cooldownTicks())
         : 0;
   }

   public static int seconds(float fractionLeft, int ticks) {
      return fractionLeft <= 0.0F ? 0 : Math.max(1, (int)Math.ceil(fractionLeft * ticks / 20.0 - 1.0E-4));
   }

   public static String notice(Player p, ItemStack stack) {
      Identifier key = BuiltInRegistries.ITEM.getKey(stack.getItem());
      int left = key.getNamespace().equals("blockclover") ? secondsLeft(p, key.getPath()) : 0;
      return left > 0 ? "cooldown|" + left : "cooldown_wait";
   }

   public static void start(Player p, String id) {
      FarmCatalog.Item item = FarmCatalog.items().get(id);
      ItemStack stack = stack(id);
      if (item != null && item.cooldownTicks() > 0 && !stack.isEmpty()) {
         p.getCooldowns().addCooldown(stack, item.cooldownTicks());
      }
   }
}
