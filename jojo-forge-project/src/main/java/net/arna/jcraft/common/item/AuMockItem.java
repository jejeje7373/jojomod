package net.arna.jcraft.common.item;

import net.arna.jcraft.api.registry.JItemRegistry;
import net.minecraft.world.item.ItemStack;

public class AuMockItem extends MockItem {
   public static ItemStack createMockStack(ItemStack stack) {
      return stack.getItem() instanceof AuMockItem ? stack : MockItem.createMockStack(stack, JItemRegistry.AU_MOCK_ITEM);
   }
}
