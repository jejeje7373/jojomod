package net.arna.jcraft.common.item;

import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.Item.Properties;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

public class LivingArrowItem extends Item {
   public LivingArrowItem(Properties settings) {
      super(settings);
   }

   public void appendHoverText(ItemStack stack, @Nullable Level world, List<Component> tooltip, TooltipFlag context) {
      tooltip.add(Component.translatable("jcraft.livingarrow.desc"));
      tooltip.add(Component.translatable("jcraft.livingarrow.evodesc"));
      super.appendHoverText(stack, world, tooltip, context);
   }
}
