package net.arna.jcraft.common.item;

import dev.architectury.registry.registries.RegistrySupplier;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Item.Properties;
import net.minecraft.world.level.ItemLike;

public class MockItem extends Item {
   private static final ItemStack FALLBACK = new ItemStack(Items.DIRT);

   protected MockItem() {
      super(new Properties());
   }

   public static ItemStack getMockedStack(ItemStack mockItemStack) {
      CompoundTag nbt = mockItemStack.getTag();
      if (nbt != null && nbt.contains("MockItem", 8)) {
         String mockItemId = nbt.getString("MockItem");
         Item mockItem = (Item)BuiltInRegistries.ITEM.get(new ResourceLocation(mockItemId));
         CompoundTag mockData = nbt.contains("MockData", 10) ? nbt.getCompound("MockData") : null;
         ItemStack mockedStack = new ItemStack(mockItem, mockItemStack.getCount());
         mockedStack.setTag(mockData);
         return mockedStack;
      } else {
         return FALLBACK;
      }
   }

   protected static ItemStack createMockStack(ItemStack stack, RegistrySupplier<Item> mockItem) {
      ItemStack mockStack = new ItemStack((ItemLike)mockItem.get(), stack.getCount());
      CompoundTag nbt = mockStack.getOrCreateTag();
      nbt.putString("MockItem", BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
      if (stack.getTag() != null) {
         nbt.put("MockData", stack.getTag());
      }

      return mockStack;
   }

   public String getDescriptionId(ItemStack stack) {
      return getMockedStack(stack).getDescriptionId();
   }
}
