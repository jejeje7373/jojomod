package com.jojo.mod.client.event;

import com.jojo.mod.client.spin.SpinClientData;
import com.jojo.mod.client.stand.TheWorldClientData;
import com.jojo.mod.client.stand.TuskClientData;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.MovementInputUpdateEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus;

@EventBusSubscriber(
   modid = "jojo",
   bus = Bus.FORGE,
   value = {Dist.CLIENT}
)
public final class TuskTimeStopResistanceClientHandler {
   private TuskTimeStopResistanceClientHandler() {
   }

   public static boolean canLocalPlayerMoveInStoppedTime() {
      return TheWorldClientData.isTimeStopActive()
         && !TheWorldClientData.isLocalTimeStopOwner()
         && TuskClientData.isOwned()
         && TuskClientData.getCurrentAct() == 4
         && SpinClientData.isCompleteGoldenRotationActive();
   }

   @SubscribeEvent
   public static void onMovementInput(MovementInputUpdateEvent event) {
      if (canLocalPlayerMoveInStoppedTime()) {
         event.getInput().forwardImpulse *= 0.18F;
         event.getInput().leftImpulse *= 0.18F;
      }
   }
}
