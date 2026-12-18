package com.blockclover.relic;

import net.minecraft.world.item.Item.Properties;

public final class ScrollItem extends LegacyRelicItem {
   public ScrollItem(String scroll, Properties properties) {
      super(scroll, properties.stacksTo(RelicData.bundled().rules().scrollStack()));
   }

   public String scroll() {
      return this.relicId();
   }
}
