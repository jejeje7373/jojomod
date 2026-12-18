package com.blockclover.client.ui.tutorial;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.toasts.RecipeToast;
import net.minecraft.client.gui.components.toasts.Toast;
import net.minecraft.client.gui.components.toasts.TutorialToast;
import net.minecraft.client.tutorial.TutorialSteps;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ToastAddEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingIn;

@EventBusSubscriber(
   modid = "blockclover",
   value = {Dist.CLIENT}
)
public final class VanillaTutorials {
   private VanillaTutorials() {
   }

   public static boolean hidden(Toast toast) {
      return toast instanceof TutorialToast || toast instanceof RecipeToast;
   }

   @SubscribeEvent
   static void toast(ToastAddEvent event) {
      if (hidden(event.getToast())) {
         event.setCanceled(true);
      }
   }

   @SubscribeEvent
   static void login(LoggingIn event) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.options.tutorialStep != TutorialSteps.NONE) {
         mc.getTutorial().setStep(TutorialSteps.NONE);
      }
   }
}
