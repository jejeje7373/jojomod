package net.arna.jcraft.client.registry;

import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.registry.JItemRegistry;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.world.item.Item;

public interface JItemPropertiesRegistry {
   static void registerItemProperties() {
      ItemProperties.register(
         (Item)JItemRegistry.BLOOD_BOTTLE.get(), JCraft.id("blood"), (stack, world, entity, seed) -> stack.getOrCreateTag().getFloat("Blood") / 16.0F
      );
   }
}
