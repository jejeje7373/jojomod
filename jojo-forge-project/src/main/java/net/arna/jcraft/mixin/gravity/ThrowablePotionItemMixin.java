package net.arna.jcraft.mixin.gravity;

import net.minecraft.world.item.PotionItem;
import net.minecraft.world.item.ThrowablePotionItem;
import net.minecraft.world.item.Item.Properties;
import org.spongepowered.asm.mixin.Mixin;

@Mixin({ThrowablePotionItem.class})
public abstract class ThrowablePotionItemMixin extends PotionItem {
   public ThrowablePotionItemMixin(Properties settings) {
      super(settings);
   }
}
