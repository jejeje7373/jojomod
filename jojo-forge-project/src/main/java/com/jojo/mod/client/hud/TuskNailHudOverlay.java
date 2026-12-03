package com.jojo.mod.client.hud;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiEvent.Post;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus;

@EventBusSubscriber(
   modid = "jojo",
   bus = Bus.FORGE,
   value = {Dist.CLIENT}
)
public final class TuskNailHudOverlay {
   private TuskNailHudOverlay() {
   }

   @SubscribeEvent
   public static void onRenderGui(Post var0) {
   }

   private static void drawArmPips(GuiGraphics graphics, int x, int y, int count, int color) {
      for (int nail = 0; nail < count; nail++) {
         graphics.fill(x + nail * 4, y, x + nail * 4 + 3, y + 2, color);
      }
   }
}
