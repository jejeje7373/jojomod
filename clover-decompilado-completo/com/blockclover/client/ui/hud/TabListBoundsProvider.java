package com.blockclover.client.ui.hud;

import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

public interface TabListBoundsProvider {
   @Nullable
   TabListOverlapRules.RectPx blockclover$tabListBoundsPx(int var1, int var2);

   @Nullable
   default Component blockclover$tabHeader() {
      return null;
   }

   @Nullable
   default Component blockclover$tabFooter() {
      return null;
   }
}
