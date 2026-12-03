package net.arna.jcraft.common.item;

import java.util.List;
import net.arna.jcraft.api.registry.JItemRegistry;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.Item.Properties;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

public class BulletItem extends Item {
   public BulletItem(Properties settings) {
      super(settings);
   }

   public void appendHoverText(ItemStack stack, @Nullable Level world, List<Component> tooltip, TooltipFlag context) {
      CompoundTag itemData = stack.getTag();
      if (itemData != null && itemData.contains("Caliber")) {
         tooltip.add(Component.translatable("jcraft.bullet.caliber").append(" §e" + itemData.getFloat("Caliber") + "§9mm"));
      }

      super.appendHoverText(stack, world, tooltip, context);
   }

   public static ItemStack ofCaliber(float caliber) {
      ItemStack s = new ItemStack((ItemLike)JItemRegistry.BULLET.get());
      CompoundTag nbt = s.getOrCreateTag();
      nbt.putFloat("Caliber", caliber);
      return s;
   }

   public ItemStack getDefaultInstance() {
      ItemStack s = new ItemStack(this);
      CompoundTag nbt = s.getOrCreateTag();
      nbt.putFloat("Caliber", 9.0F);
      return s;
   }
}
