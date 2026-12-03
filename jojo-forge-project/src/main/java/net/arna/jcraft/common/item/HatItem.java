package net.arna.jcraft.common.item;

import java.util.List;
import lombok.NonNull;
import net.arna.jcraft.api.registry.JTagRegistry;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.ArmorItem.Type;
import net.minecraft.world.item.Item.Properties;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

public class HatItem extends ArmorItem {
   public HatItem(ArmorMaterial materialIn, Properties builder) {
      super(materialIn, Type.HELMET, builder);
   }

   public boolean isValidRepairItem(@NonNull ItemStack stack, ItemStack ingredient) {
      if (stack == null) {
         throw new NullPointerException("stack is marked non-null but is null");
      } else {
         return ingredient.is(Items.LEATHER) ? true : super.isValidRepairItem(stack, ingredient);
      }
   }

   public void appendHoverText(@NonNull ItemStack stack, @Nullable Level world, @NonNull List<Component> tooltip, @NonNull TooltipFlag context) {
      if (stack == null) {
         throw new NullPointerException("stack is marked non-null but is null");
      } else if (tooltip == null) {
         throw new NullPointerException("tooltip is marked non-null but is null");
      } else if (context == null) {
         throw new NullPointerException("context is marked non-null but is null");
      } else {
         if (this.getDefaultInstance().is(JTagRegistry.PROTECTS_FROM_SUN)) {
            tooltip.add(Component.translatable("jcraft.sunprotection.desc"));
         }

         super.appendHoverText(stack, world, tooltip, context);
      }
   }
}
