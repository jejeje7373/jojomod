package com.jojo.mod.client.animation;

import com.jojo.mod.network.C2SPlayerAnimationStatePacket;
import com.jojo.mod.network.ModNetwork;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent.LoggingOut;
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
public final class ClientPlayerAnimationStateSync {
   private static final int HEARTBEAT_TICKS = 20;
   private static ClientPlayerAnimationStateSync.Source desiredSource;
   private static String desiredAnimation = "";
   private static int heartbeatTicks;

   private ClientPlayerAnimationStateSync() {
   }

   public static void publish(ClientPlayerAnimationStateSync.Source source, String animationName) {
      if (source != null && animationName != null && !animationName.isBlank()) {
         desiredSource = source;
         desiredAnimation = animationName;
         heartbeatTicks = 0;
         ModNetwork.sendToServer(new C2SPlayerAnimationStatePacket(animationName));
      } else {
         clear(source);
      }
   }

   public static void clear(ClientPlayerAnimationStateSync.Source source) {
      if (source != null && desiredSource == source) {
         if (!desiredAnimation.isBlank()) {
            ModNetwork.sendToServer(new C2SPlayerAnimationStatePacket("__jojo_state_stop__"));
         }

         reset();
      }
   }

   @SubscribeEvent
   public static void onClientTick(ClientTickEvent event) {
      if (event.phase == Phase.END && !desiredAnimation.isBlank()) {
         Minecraft minecraft = Minecraft.getInstance();
         if (minecraft.player == null || minecraft.level == null) {
            reset();
         } else if (!ClientPlayerAnimationHandler.isAnimationActive(minecraft.player, desiredAnimation)) {
            heartbeatTicks = 0;
         } else {
            if (++heartbeatTicks >= 20) {
               heartbeatTicks = 0;
               ModNetwork.sendToServer(new C2SPlayerAnimationStatePacket(desiredAnimation));
            }
         }
      }
   }

   @SubscribeEvent
   public static void onLogout(LoggingOut event) {
      reset();
   }

   private static void reset() {
      desiredSource = null;
      desiredAnimation = "";
      heartbeatTicks = 0;
   }

   public static enum Source {
      VAMPIRE,
      TUSK,
      ITEM_SEQUENCE;
   }
}
