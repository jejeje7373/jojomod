package net.arna.jcraft.mixin;

import java.util.Map;
import net.arna.jcraft.api.registry.JEnchantmentRegistry;
import net.arna.jcraft.api.registry.JItemRegistry;
import net.arna.jcraft.api.stand.StandType;
import net.arna.jcraft.common.enchantments.CinderellasKissEnchantment;
import net.arna.jcraft.common.item.StandDiscItem;
import net.minecraft.Util;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.ItemCombinerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.ItemLike;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({AnvilMenu.class})
public abstract class AnvilMenuMixin extends ItemCombinerMenu {
   @Shadow
   @Final
   private DataSlot cost;
   @Shadow
   private String itemName;
   @Shadow
   private int repairItemCountCost;

   private AnvilMenuMixin(@Nullable MenuType<?> type, int containerId, Inventory playerInventory, ContainerLevelAccess access) {
      super(type, containerId, playerInventory, access);
   }

   @Inject(
      method = {"createResult()V"},
      at = {@At("RETURN")}
   )
   private void jcraft$injectAnvil(CallbackInfo ci) {
      ItemStack item1 = this.inputSlots.getItem(0);
      ItemStack item2 = this.inputSlots.getItem(1);
      if (item1.is((Item)JItemRegistry.CINDERELLA_MASK.get()) && item2.is(Items.ENCHANTED_BOOK)) {
         this.jcraft$enchantMask(item1, item2);
      } else if (item1.is((Item)JItemRegistry.STAND_DISC.get()) && item2.is((Item)JItemRegistry.CINDERELLA_MASK.get())) {
         this.jcraft$switchSkin(item1, item2);
      }
   }

   @Unique
   private void jcraft$enchantMask(ItemStack mask, ItemStack book) {
      Map<Enchantment, Integer> bookEnchantments = EnchantmentHelper.getEnchantments(book);
      if (bookEnchantments.containsKey(JEnchantmentRegistry.CINDERELLAS_KISS.get())) {
         Map<Enchantment, Integer> maskEnchantments = EnchantmentHelper.getEnchantments(mask);
         Integer enchantedLevel = maskEnchantments.computeIfAbsent((Enchantment)JEnchantmentRegistry.CINDERELLAS_KISS.get(), e -> 0);
         Integer enchantLevel = bookEnchantments.get(JEnchantmentRegistry.CINDERELLAS_KISS.get());
         int c = enchantedLevel + enchantLevel;
         if (c > 0) {
            int newEnchantedLevel = enchantedLevel.equals(enchantLevel) ? enchantedLevel + 1 : Math.max(enchantedLevel, enchantLevel);
            ItemStack enchantedMask = new ItemStack((ItemLike)JItemRegistry.CINDERELLA_MASK.get());
            EnchantmentHelper.setEnchantments(Map.of((Enchantment)JEnchantmentRegistry.CINDERELLAS_KISS.get(), newEnchantedLevel), enchantedMask);
            if (this.itemName != null && !Util.isBlank(this.itemName)) {
               if (!this.itemName.equals(mask.getHoverName().getString())) {
                  c++;
                  enchantedMask.setHoverName(Component.literal(this.itemName));
               }
            } else if (mask.hasCustomHoverName()) {
               c++;
               enchantedMask.resetHoverName();
            }

            c += mask.getBaseRepairCost() + book.getBaseRepairCost();
            enchantedMask.setRepairCost(AnvilMenu.calculateIncreasedRepairCost(Math.max(mask.getBaseRepairCost(), book.getBaseRepairCost())));
            this.resultSlots.setItem(0, enchantedMask);
            this.cost.set(c);
            this.broadcastChanges();
         }
      }
   }

   @Unique
   private void jcraft$switchSkin(ItemStack disc, ItemStack mask) {
      StandType standType = StandDiscItem.getStandType(disc);
      if (standType != null) {
         int level = CinderellasKissEnchantment.getCKLevel(mask);
         if (level < standType.getData().getInfo().getSkinCount() && level != StandDiscItem.getSkin(disc)) {
            this.repairItemCountCost = 1;
            ItemStack newDisc = StandDiscItem.createDiscStack(standType, level);
            int c = 5;
            if (this.itemName != null && !Util.isBlank(this.itemName)) {
               if (!this.itemName.equals(disc.getHoverName().getString())) {
                  c++;
                  newDisc.setHoverName(Component.literal(this.itemName));
               }
            } else if (mask.hasCustomHoverName()) {
               c++;
               newDisc.resetHoverName();
            }

            this.resultSlots.setItem(0, newDisc);
            this.cost.set(c);
         }
      }
   }
}
