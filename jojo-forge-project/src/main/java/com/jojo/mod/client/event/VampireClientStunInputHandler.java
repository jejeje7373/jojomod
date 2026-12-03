package com.jojo.mod.client.event;

import com.jojo.mod.client.effect.TuskAct4VHitClientState;
import com.jojo.mod.client.effect.VampireBloodsuckingClientEffects;
import com.jojo.mod.client.effect.VampireWeakUltimateClientEffects;
import com.jojo.mod.client.vampire.VampireClientData;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.MovementInputUpdateEvent;
import net.minecraftforge.client.event.InputEvent.InteractionKeyMappingTriggered;
import net.minecraftforge.event.TickEvent.ClientTickEvent;
import net.minecraftforge.event.TickEvent.Phase;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus;

@EventBusSubscriber(
   modid = "jojo",
   bus = Bus.FORGE,
   value = {Dist.CLIENT}
)
public final class VampireClientStunInputHandler {
   private VampireClientStunInputHandler() {
   }

   @SubscribeEvent(
      priority = EventPriority.HIGHEST
   )
   public static void onClientTick(ClientTickEvent event) {
      if (event.phase == Phase.END && isFullInputLocked()) {
         Minecraft minecraft = Minecraft.getInstance();
         if (minecraft.player != null && minecraft.level != null) {
            if (!VampireBloodsuckingClientEffects.isLocalInputLocked()
               && !VampireWeakUltimateClientEffects.isLocalInputLocked()
               && !TuskAct4VHitClientState.isLocalSequenceActorLocked()) {
               clearKey(minecraft.options.keyAttack);
               clearKey(minecraft.options.keyUse);
            }
         }
      }
   }

   @SubscribeEvent(
      priority = EventPriority.LOWEST
   )
   public static void onMovementInput(MovementInputUpdateEvent event) {
      if (isFullInputLocked() || VampireClientData.isLocalAttackMovementLocked()) {
         event.getInput().leftImpulse = 0.0F;
         event.getInput().forwardImpulse = 0.0F;
         event.getInput().jumping = false;
         event.getInput().shiftKeyDown = false;
         event.getInput().up = false;
         event.getInput().down = false;
         event.getInput().left = false;
         event.getInput().right = false;
      }
   }

   @SubscribeEvent(
      priority = EventPriority.HIGHEST
   )
   public static void onInteractionInput(InteractionKeyMappingTriggered event) {
      if (isFullInputLocked()) {
         event.setSwingHand(false);
         if (event.isCancelable()) {
            event.setCanceled(true);
         }
      }
   }

   private static void clearKey(KeyMapping key) {
      if (key != null) {
         key.setDown(false);

         while (key.consumeClick()) {
         }
      }
   }

   private static boolean isFullInputLocked() {
      return VampireClientData.isLocallyStunned()
         || VampireBloodsuckingClientEffects.isLocalInputLocked()
         || VampireWeakUltimateClientEffects.isLocalInputLocked()
         || TuskAct4VHitClientState.isLocalSequenceActorLocked();
   }
}
