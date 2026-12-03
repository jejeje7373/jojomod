package net.arna.jcraft.common.enchantments;

import net.arna.jcraft.api.registry.JItemRegistry;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentCategory;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantment.Rarity;

public class CinderellasKissEnchantment extends Enchantment {
   public static final CinderellasKissEnchantment INSTANCE = new CinderellasKissEnchantment();

   private CinderellasKissEnchantment() {
      super(Rarity.RARE, EnchantmentCategory.WEARABLE, new EquipmentSlot[]{EquipmentSlot.HEAD});
   }

   public int getMaxLevel() {
      return 3;
   }

   public boolean canEnchant(ItemStack stack) {
      return stack.getItem() == JItemRegistry.CINDERELLA_MASK.get();
   }

   public boolean isDiscoverable() {
      return false;
   }

   public static int getCKLevel(ItemStack stack) {
      return EnchantmentHelper.getItemEnchantmentLevel(INSTANCE, stack);
   }
}
