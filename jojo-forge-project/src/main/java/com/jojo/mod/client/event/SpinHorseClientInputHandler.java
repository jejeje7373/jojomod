package com.jojo.mod.client.event;

import com.jojo.mod.client.spin.SpinClientData;
import com.jojo.mod.client.spin.SpinHorseClientController;
import com.jojo.mod.network.C2SSpinHorseInputPacket;
import com.jojo.mod.network.ModNetwork;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent.ClientTickEvent;
import net.minecraftforge.event.TickEvent.Phase;
import net.minecraftforge.event.TickEvent.RenderTickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus;

@EventBusSubscriber(
   modid = "jojo",
   bus = Bus.FORGE,
   value = {Dist.CLIENT}
)
public final class SpinHorseClientInputHandler {
   private static boolean controlledLastTick;

   private SpinHorseClientInputHandler() {
   }

   @SubscribeEvent
   public static void onClientTick(ClientTickEvent event) {
      if (event.phase == Phase.END) {
         Minecraft minecraft = Minecraft.getInstance();
         if (minecraft.player != null && minecraft.level != null) {
            boolean controlsHorse = SpinClientData.isSpinUser()
               && minecraft.player.getVehicle() instanceof Horse horse
               && horse.getControllingPassenger() == minecraft.player;
            if (!controlsHorse) {
               resetControl(controlledLastTick);
            } else {
               controlledLastTick = true;
               boolean acceptsInput = minecraft.screen == null;
               float forward = acceptsInput ? minecraft.player.input.forwardImpulse : 0.0F;
               float strafe = acceptsInput ? minecraft.player.input.leftImpulse : 0.0F;
               boolean sprint = acceptsInput && minecraft.options.keySprint.isDown();
               boolean jump = acceptsInput && minecraft.options.keyJump.isDown();
               ModNetwork.sendToServer(new C2SSpinHorseInputPacket(forward, strafe, sprint, jump));
            }
         } else {
            resetControl(false);
         }
      }
   }

   @SubscribeEvent
   public static void onRenderTick(RenderTickEvent event) {
      if (event.phase == Phase.START) {
         Minecraft minecraft = Minecraft.getInstance();
         if (minecraft.player != null
            && minecraft.level != null
            && SpinClientData.isSpinUser()
            && minecraft.player.getVehicle() instanceof Horse horse
            && horse.getControllingPassenger() == minecraft.player) {
            SpinHorseClientController.updateRiderViewFrame(horse, minecraft.player, minecraft.getFrameTime());
         }
      }
   }

   private static void resetControl(boolean notifyServer) {
      if (notifyServer) {
         ModNetwork.sendToServer(new C2SSpinHorseInputPacket(0.0F, 0.0F, false, false));
      }

      controlledLastTick = false;
      SpinHorseClientController.clear();
   }
}
