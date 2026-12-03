package net.arna.jcraft.common.item;

import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tier;
import net.minecraft.world.item.Item.Properties;

public class ShivItem extends SwordItem {
   public ShivItem(Tier tier, Properties properties) {
      super(tier, 1, -1.8F, properties);
   }
}
