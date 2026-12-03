package com.jojo.mod.client.effect;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiEvent.Post;
import net.minecraftforge.event.TickEvent.ClientTickEvent;
import net.minecraftforge.event.TickEvent.Phase;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus;

@EventBusSubscriber(
   modid = "jojo",
   bus = Bus.FORGE,
   value = {Dist.CLIENT}
)
public final class SpinCorpseBindingClientEffect {
   private static final int TOTAL_TICKS = 44;
   private static int ticks;
   private static int previousTicks;

   private SpinCorpseBindingClientEffect() {
   }

   public static void start() {
      ticks = 44;
      previousTicks = 44;
   }

   @SubscribeEvent
   public static void onClientTick(ClientTickEvent event) {
      if (event.phase == Phase.END) {
         previousTicks = ticks;
         if (ticks > 0) {
            ticks--;
         }
      }
   }

   @SubscribeEvent
   public static void onRenderGui(Post event) {
      if (ticks > 0) {
         Minecraft minecraft = Minecraft.getInstance();
         if (!minecraft.options.hideGui) {
            float remaining = Mth.lerp(event.getPartialTick(), (float)previousTicks, (float)ticks);
            float progress = 1.0F - remaining / 44.0F;
            float envelope = (float)Math.sin(3.141592653589793 * (double)progress);
            int width = minecraft.getWindow().getGuiScaledWidth();
            int height = minecraft.getWindow().getGuiScaledHeight();
            GuiGraphics graphics = event.getGuiGraphics();
            int bands = 12;

            for (int i = 0; i < bands; i++) {
               int y0 = i * height / bands;
               int y1 = (i + 1) * height / bands;
               float wave = (float)Math.sin((double)(progress * 31.0F + (float)i * 1.7F));
               int alpha = Mth.clamp(Math.round((20.0F + Math.abs(wave) * 28.0F) * envelope), 0, 72);
               int red = i % 2 == 0 ? 120 : 35;
               int blue = i % 2 == 0 ? 160 : 90;
               graphics.fill(0, y0, width, y1, alpha << 24 | red << 16 | 6400 | blue);
            }
         }
      }
   }
}
