package com.blockclover.client.render;

import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent.Post;
import net.neoforged.neoforge.event.level.ChunkEvent.Load;

@EventBusSubscriber(
   modid = "blockclover",
   value = {Dist.CLIENT}
)
public final class OcclusionRefresh {
   private static final int MIN_TICKS_BETWEEN = 20;
   private static boolean enabled = !"false".equals(System.getProperty("blockclover.occlusionRefresh"));
   private static boolean pending;
   private static long requested;
   private static int cooldown;

   private OcclusionRefresh() {
   }

   public static void setEnabled(boolean on) {
      enabled = on;
      pending = false;
   }

   public static long requested() {
      return requested;
   }

   @SubscribeEvent
   static void onChunkLoad(Load event) {
      if (event.getLevel().isClientSide()) {
         pending = true;
      }
   }

   @SubscribeEvent
   static void onTick(Post event) {
      if (cooldown > 0) {
         cooldown--;
      }

      Minecraft mc = Minecraft.getInstance();
      if (enabled && pending && cooldown <= 0 && mc.level != null && mc.levelRenderer.hasRenderedAllSections()) {
         pending = false;
         cooldown = 20;
         requested++;
         mc.levelRenderer.sectionOcclusionGraph().invalidate();
      }
   }
}
