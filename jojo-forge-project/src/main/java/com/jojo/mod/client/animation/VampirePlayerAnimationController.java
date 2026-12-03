package com.jojo.mod.client.animation;

import com.jojo.mod.client.sequence.StandArrowUseSequence;
import com.jojo.mod.client.sequence.StoneMaskUseSequence;
import com.jojo.mod.client.spin.SpinClientData;
import com.jojo.mod.client.stand.StandClientState;
import com.jojo.mod.client.stand.TuskClientData;
import com.jojo.mod.client.vampire.VampireClientData;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.player.LocalPlayer;
import net.minecraftforge.api.distmarker.Dist;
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
public final class VampirePlayerAnimationController {
   private static String lastStateAnimation = "";
   private static boolean wasStateAnimationLocked = false;

   private VampirePlayerAnimationController() {
   }

   @SubscribeEvent
   public static void onClientTick(ClientTickEvent event) {
      if (event.phase == Phase.END) {
         Minecraft minecraft = Minecraft.getInstance();
         LocalPlayer player = minecraft.player;
         if (player == null || minecraft.level == null) {
            lastStateAnimation = "";
            wasStateAnimationLocked = false;
         } else if (StoneMaskUseSequence.isActive() || StandArrowUseSequence.isActive()) {
            lastStateAnimation = "";
            wasStateAnimationLocked = false;
         } else if (StandClientState.hasLocalStand() || TuskClientData.isOwned()) {
            lastStateAnimation = "";
            wasStateAnimationLocked = false;
         } else if (SpinClientData.isPlayerAnimationActive()) {
            lastStateAnimation = "";
            wasStateAnimationLocked = false;
         } else if (!VampireClientData.isVampire() || !VampireClientData.isCombatMode()) {
            clearLocalVampireAnimation(player);
            wasStateAnimationLocked = false;
         } else if (VampireClientData.isStateAnimationLocked()) {
            wasStateAnimationLocked = true;
         } else {
            if (wasStateAnimationLocked) {
               lastStateAnimation = "";
               wasStateAnimationLocked = false;
            }

            String nextAnimation = selectStateAnimation(player, minecraft.options);
            if (!nextAnimation.equals(lastStateAnimation)) {
               if (ClientPlayerAnimationHandler.playAnimationIfChanged(player, nextAnimation)) {
                  lastStateAnimation = nextAnimation;
                  ClientPlayerAnimationStateSync.publish(ClientPlayerAnimationStateSync.Source.VAMPIRE, nextAnimation);
               }
            }
         }
      }
   }

   private static String selectStateAnimation(LocalPlayer player, Options options) {
      boolean forward = options.keyUp.isDown();
      boolean back = options.keyDown.isDown();
      boolean left = options.keyLeft.isDown();
      boolean right = options.keyRight.isDown();
      if (forward && !back && player.isSprinting()) {
         return "run_w";
      } else if (forward && !back) {
         return "walk_w";
      } else if (back && !forward) {
         return "walk_s";
      } else if (left && !right) {
         return "walk_a";
      } else {
         return right && !left ? "walk_d" : "idle";
      }
   }

   private static void clearLocalVampireAnimation(LocalPlayer player) {
      ClientPlayerAnimationHandler.stopJojoAnimation(player);
      ClientPlayerAnimationStateSync.clear(ClientPlayerAnimationStateSync.Source.VAMPIRE);
      lastStateAnimation = "";
      wasStateAnimationLocked = false;
   }

   public static void forceRefreshStateAnimation() {
      lastStateAnimation = "";
      wasStateAnimationLocked = false;
   }
}
