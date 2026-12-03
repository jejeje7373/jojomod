package com.jojo.mod.client.renderer;

import com.jojo.mod.client.sequence.StoneMaskUseSequence;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus;

@EventBusSubscriber(
   modid = "jojo",
   bus = Bus.FORGE,
   value = {Dist.CLIENT}
)
public final class StoneMaskFirstPersonHideHandler {
   private StoneMaskFirstPersonHideHandler() {
   }

   @SubscribeEvent
   public static void onRenderHand(RenderHandEvent event) {
      if (StoneMaskUseSequence.isActive()) {
         event.setCanceled(true);
      }
   }
}
