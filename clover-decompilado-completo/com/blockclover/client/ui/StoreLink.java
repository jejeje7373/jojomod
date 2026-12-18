package com.blockclover.client.ui;

import com.blockclover.config.CloverServerConfig;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.client.gui.screens.Screen;

public final class StoreLink {
   private StoreLink() {
   }

   public static void open(Screen parent) {
      ConfirmLinkScreen.confirmLinkNow(parent, CloverServerConfig.storeUrl(), false);
   }
}
