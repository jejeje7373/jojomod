package com.jojo.mod.client.renderer;

import com.jojo.mod.client.sequence.StandArrowUseSequence;
import com.jojo.mod.client.vampire.VampireClientData;
import com.jojo.mod.item.StandArrowItem;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.client.event.RenderPlayerEvent.Post;
import net.minecraftforge.client.event.RenderPlayerEvent.Pre;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus;

@EventBusSubscriber(
   modid = "jojo",
   bus = Bus.FORGE,
   value = {Dist.CLIENT}
)
public final class VampireHeldItemHideHandler {
   private static Player hiddenPlayer;
   private static ItemStack hiddenMainHand = ItemStack.EMPTY;
   private static ItemStack hiddenOffHand = ItemStack.EMPTY;

   private VampireHeldItemHideHandler() {
   }

   @SubscribeEvent(
      priority = EventPriority.HIGHEST
   )
   public static void onRenderHand(RenderHandEvent event) {
      if (isVampireCombatMode()) {
         if (StandArrowUseSequence.isActive()) {
            restoreStaleHiddenStateForArrowSequence();
            if (event.getHand() != InteractionHand.MAIN_HAND || StandArrowUseSequence.getTick() >= 200) {
               event.setCanceled(true);
            }
         } else if (event.getHand() != InteractionHand.MAIN_HAND || !isLocalMainHandStandArrow()) {
            event.setCanceled(true);
         }
      }
   }

   @SubscribeEvent(
      priority = EventPriority.LOWEST
   )
   public static void onRenderPlayerPre(Pre event) {
      if (StandArrowUseSequence.isActive()) {
         restoreStaleHiddenStateForArrowSequence();
      } else if (isVampireCombatMode()) {
         Minecraft minecraft = Minecraft.getInstance();
         if (minecraft.player != null && event.getEntity() == minecraft.player) {
            if (hiddenPlayer == null) {
               hiddenPlayer = event.getEntity();
               hiddenMainHand = hiddenPlayer.getItemInHand(InteractionHand.MAIN_HAND);
               hiddenOffHand = hiddenPlayer.getItemInHand(InteractionHand.OFF_HAND);
               if (!isStandArrow(hiddenMainHand)) {
                  hiddenPlayer.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
               }

               hiddenPlayer.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
            }
         }
      }
   }

   @SubscribeEvent(
      priority = EventPriority.LOWEST
   )
   public static void onRenderPlayerPost(Post event) {
      if (hiddenPlayer != null && event.getEntity() == hiddenPlayer) {
         restoreHiddenItemsNormally();
      }
   }

   private static boolean isVampireCombatMode() {
      return VampireClientData.isVampire() && VampireClientData.isCombatMode();
   }

   private static boolean isLocalMainHandStandArrow() {
      Minecraft minecraft = Minecraft.getInstance();
      return minecraft.player != null && isStandArrow(minecraft.player.getMainHandItem());
   }

   private static boolean isStandArrow(ItemStack stack) {
      return stack != null && !stack.isEmpty() && stack.getItem() instanceof StandArrowItem;
   }

   private static void restoreStaleHiddenStateForArrowSequence() {
      if (hiddenPlayer != null) {
         if (StandArrowUseSequence.getTick() < 200) {
            hiddenPlayer.setItemInHand(InteractionHand.MAIN_HAND, hiddenMainHand);
         } else {
            hiddenPlayer.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
         }

         hiddenPlayer.setItemInHand(InteractionHand.OFF_HAND, hiddenOffHand);
         clearHiddenState();
      }
   }

   private static void restoreHiddenItemsNormally() {
      hiddenPlayer.setItemInHand(InteractionHand.MAIN_HAND, hiddenMainHand);
      hiddenPlayer.setItemInHand(InteractionHand.OFF_HAND, hiddenOffHand);
      clearHiddenState();
   }

   private static void clearHiddenState() {
      hiddenPlayer = null;
      hiddenMainHand = ItemStack.EMPTY;
      hiddenOffHand = ItemStack.EMPTY;
   }
}
