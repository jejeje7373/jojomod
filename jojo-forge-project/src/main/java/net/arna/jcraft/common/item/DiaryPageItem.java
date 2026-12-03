package net.arna.jcraft.common.item;

import java.util.List;
import lombok.NonNull;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.Item.Properties;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

public class DiaryPageItem extends Item {
   public DiaryPageItem(Properties settings) {
      super(settings);
   }

   public void appendHoverText(@NonNull ItemStack stack, @Nullable Level world, List<Component> tooltip, @NonNull TooltipFlag context) {
      if (stack == null) {
         throw new NullPointerException("stack is marked non-null but is null");
      } else if (context == null) {
         throw new NullPointerException("context is marked non-null but is null");
      } else {
         tooltip.add(Component.translatable("jcraft.diosdiary.desc"));
         tooltip.add(Component.translatable("jcraft.diarypage.evodesc"));
         super.appendHoverText(stack, world, tooltip, context);
      }
   }
}
