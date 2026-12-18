package com.blockclover.relic;

import net.minecraft.world.item.Item.Properties;

public final class TomeItem extends LegacyRelicItem {
   public TomeItem(String tome, Properties properties) {
      super(tome, properties.stacksTo(1));
   }

   public String tome() {
      return this.relicId();
   }
}
