package com.blockclover.client.ui;

import net.minecraft.network.chat.Component;

public final class CloverKeyHint {
   private CloverKeyHint() {
   }

   public static Component onParchment(Component binding) {
      return binding.copy().withStyle(style -> style.withColor(2182453).withBold(true));
   }

   public static Component onLeather(Component binding) {
      return binding.copy().withStyle(style -> style.withColor(11986351).withBold(true));
   }
}
