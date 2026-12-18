package com.blockclover.client.qa.scenario;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.common.NeoForge;

final class SwordQaInput {
   private static int releaseIn = -1;
   private static boolean listening;

   private SwordQaInput() {
   }

   static void lunge(Minecraft mc) {
      if (!listening) {
         listening = true;
         NeoForge.EVENT_BUS.addListener(e -> {
            if (releaseIn > 0 && --releaseIn == 0) {
               Minecraft.getInstance().options.keyAttack.setDown(false);
            }
         });
      }

      mc.options.keyAttack.setDown(true);
      KeyMapping.click(mc.options.keyAttack.getKey());
      releaseIn = 9;
   }
}
