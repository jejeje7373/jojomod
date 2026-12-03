package net.arna.jcraft.api.registry;

import dev.architectury.registry.registries.RegistrySupplier;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.common.enchantments.CinderellasKissEnchantment;
import net.minecraft.world.item.enchantment.Enchantment;

public interface JEnchantmentRegistry {
   RegistrySupplier<Enchantment> CINDERELLAS_KISS = JCraft.ENCHANTMENT.register("cinderellas_kiss", () -> CinderellasKissEnchantment.INSTANCE);

   static void init() {
   }
}
