package com.jojo.mod.client.hud;

import com.jojo.mod.client.cinematic.RaceCinematicClientState;
import com.jojo.mod.client.event.RoadRollerClientMovement;
import com.jojo.mod.client.stand.TheWorldClientData;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiEvent.Pre;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus;

@EventBusSubscriber(
   modid = "jojo",
   bus = Bus.FORGE,
   value = {Dist.CLIENT}
)
public final class TheWorldTimeStopOverlay {
   private static boolean displaying;

   private TheWorldTimeStopOverlay() {
   }

   @SubscribeEvent
   public static void onRenderGui(Pre event) {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.player != null && !minecraft.options.hideGui) {
         if (RoadRollerClientMovement.isLocalSequenceActive() || RaceCinematicClientState.isActive()) {
            clearOverlayMessage(minecraft);
         } else {
            Float seconds = null;
            if (TheWorldClientData.isTimeStopCharging()) {
               seconds = Math.min(12.0F, Math.max(0.0F, (float)TheWorldClientData.getTimeStopChargeTicks() / 20.0F));
            } else if (TheWorldClientData.isLocalTimeStopOwner() && !TheWorldClientData.isCounterTimeStop()) {
               float remainingTicks = TheWorldClientData.getTimeStopRemainingTicks(event.getPartialTick());
               seconds = Math.max(0.0F, remainingTicks / 20.0F);
            }

            if (seconds == null) {
               clearOverlayMessage(minecraft);
            } else {
               displaying = true;
               String formattedSeconds = String.format(Locale.ROOT, "%.1f", seconds);
               minecraft.gui.setOverlayMessage(Component.translatable("hud.jojo.stand.the_world.time_stop_seconds", new Object[]{formattedSeconds}), false);
            }
         }
      }
   }

   private static void clearOverlayMessage(Minecraft minecraft) {
      if (displaying && minecraft != null) {
         minecraft.gui.setOverlayMessage(Component.empty(), false);
         displaying = false;
      }
   }
}
