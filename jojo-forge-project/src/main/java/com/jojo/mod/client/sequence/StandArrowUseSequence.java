package com.jojo.mod.client.sequence;

import com.jojo.mod.JojoMod;
import com.jojo.mod.client.animation.ClientPlayerAnimationHandler;
import com.jojo.mod.client.animation.ClientPlayerAnimationStateSync;
import com.jojo.mod.client.animation.VampirePlayerAnimationController;
import com.jojo.mod.client.renderer.StandArrowFallingRenderer;
import com.jojo.mod.item.StandArrowItem;
import java.util.UUID;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.InputEvent.InteractionKeyMappingTriggered;
import net.minecraftforge.client.event.InputEvent.Key;
import net.minecraftforge.client.event.InputEvent.MouseButton;
import net.minecraftforge.client.event.InputEvent.MouseScrollingEvent;
import net.minecraftforge.client.event.RenderPlayerEvent.Post;
import net.minecraftforge.client.event.RenderPlayerEvent.Pre;
import net.minecraftforge.client.event.ScreenEvent.Opening;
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
public final class StandArrowUseSequence {
   public static final int INSERT_TICK = 80;
   public static final int DISCARD_TICK = 200;
   public static final int TOTAL_TICKS = 220;
   private static boolean active;
   private static int tick;
   private static UUID playerId;
   private static double lockedX;
   private static double lockedY;
   private static double lockedZ;
   private static float lockedYaw;
   private static float lockedPitch;
   private static ItemStack fallingArrowStack = ItemStack.EMPTY;
   private static StandArrowUseSequence.SavedPose savedRenderPose;
   private static Player savedRenderPlayer;

   private StandArrowUseSequence() {
   }

   public static boolean start(Player player) {
      if (!active && player != null) {
         ItemStack held = player.getMainHandItem();
         if (held.isEmpty() || !(held.getItem() instanceof StandArrowItem)) {
            return false;
         } else if (!ClientPlayerAnimationHandler.playStandArrowUseAnimation(player)) {
            return false;
         } else {
            ClientPlayerAnimationStateSync.publish(ClientPlayerAnimationStateSync.Source.ITEM_SEQUENCE, "stand_arrow_use");
            active = true;
            tick = 0;
            playerId = player.getUUID();
            lockedX = player.getX();
            lockedY = player.getY();
            lockedZ = player.getZ();
            lockedYaw = player.getYRot();
            lockedPitch = player.getXRot();
            fallingArrowStack = held.copy();
            fallingArrowStack.setCount(1);
            lockPlayerPosition(player);
            forceGameplayInputLock(Minecraft.getInstance());
            JojoMod.LOGGER.info("[StandArrowUseSequence] Started");
            return true;
         }
      } else {
         return false;
      }
   }

   public static boolean isActive() {
      return active;
   }

   public static boolean isActiveFor(Player player) {
      return active && player != null && playerId != null && playerId.equals(player.getUUID());
   }

   public static int getTick() {
      return tick;
   }

   public static float getLockedYaw() {
      return lockedYaw;
   }

   public static float getLockedPitch() {
      return lockedPitch;
   }

   public static Vec3 getLockedFeetPosition() {
      return new Vec3(lockedX, lockedY, lockedZ);
   }

   public static ItemStack getFallingArrowStack() {
      return fallingArrowStack;
   }

   public static boolean shouldRenderFallingArrow() {
      return active && tick >= 200 && tick < 220 && !fallingArrowStack.isEmpty();
   }

   public static float getFallingArrowAge(float partialTick) {
      return !shouldRenderFallingArrow() ? 0.0F : Math.max(0.0F, (float)(tick - 200) + partialTick);
   }

   @SubscribeEvent(
      priority = EventPriority.HIGHEST
   )
   public static void onClientTick(ClientTickEvent event) {
      if (active) {
         Minecraft minecraft = Minecraft.getInstance();
         Player player = minecraft.player;
         if (player != null && minecraft.level != null && isActiveFor(player)) {
            lockPlayerPosition(player);
            ensureArrowVisibleInMainHand(player);
            forceGameplayInputLock(minecraft);
            if (event.phase == Phase.END) {
               tick++;
               if (tick == 200) {
                  StandArrowFallingRenderer.spawn(fallingArrowStack, new Vec3(lockedX, lockedY, lockedZ), lockedYaw);
                  player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
               }

               if (tick >= 220) {
                  reset(player);
               }
            }
         } else {
            reset(player);
         }
      }
   }

   @SubscribeEvent(
      priority = EventPriority.LOWEST
   )
   public static void onClientTickAfterOtherMods(ClientTickEvent event) {
      if (active) {
         Minecraft minecraft = Minecraft.getInstance();
         if (minecraft.player != null && minecraft.level != null) {
            lockPlayerPosition(minecraft.player);
            ensureArrowVisibleInMainHand(minecraft.player);
            forceGameplayInputLock(minecraft);
         }
      }
   }

   @SubscribeEvent(
      priority = EventPriority.HIGHEST
   )
   public static void onRenderPlayerPre(Pre event) {
      Player player = event.getEntity();
      Minecraft minecraft = Minecraft.getInstance();
      if (active && minecraft.player != null && player == minecraft.player && isActiveFor(player)) {
         ensureArrowVisibleInMainHand(player);
         savedRenderPlayer = player;
         savedRenderPose = StandArrowUseSequence.SavedPose.capture(player);
         applyRenderOnlyPoseLock(player);
      }
   }

   @SubscribeEvent(
      priority = EventPriority.LOWEST
   )
   public static void onRenderPlayerPost(Post event) {
      if (savedRenderPlayer != null && savedRenderPose != null && event.getEntity() == savedRenderPlayer) {
         savedRenderPose.restore(savedRenderPlayer);
         savedRenderPlayer = null;
         savedRenderPose = null;
      }
   }

   @SubscribeEvent(
      priority = EventPriority.HIGHEST
   )
   public static void onInteractionInput(InteractionKeyMappingTriggered event) {
      if (active) {
         event.setSwingHand(false);
         if (event.isCancelable()) {
            event.setCanceled(true);
         }

         forceGameplayInputLock(Minecraft.getInstance());
      }
   }

   @SubscribeEvent(
      priority = EventPriority.HIGHEST
   )
   public static void onKeyInput(Key event) {
      if (active) {
         if (event.isCancelable()) {
            event.setCanceled(true);
         }

         forceGameplayInputLock(Minecraft.getInstance());
      }
   }

   @SubscribeEvent(
      priority = EventPriority.HIGHEST
   )
   public static void onMouseButton(MouseButton event) {
      if (active) {
         if (event.isCancelable()) {
            event.setCanceled(true);
         }

         forceGameplayInputLock(Minecraft.getInstance());
      }
   }

   @SubscribeEvent(
      priority = EventPriority.HIGHEST
   )
   public static void onMouseScroll(MouseScrollingEvent event) {
      if (active) {
         if (event.isCancelable()) {
            event.setCanceled(true);
         }

         forceGameplayInputLock(Minecraft.getInstance());
      }
   }

   @SubscribeEvent(
      priority = EventPriority.HIGHEST
   )
   public static void onScreenOpening(Opening event) {
      if (active) {
         if (event.isCancelable()) {
            event.setCanceled(true);
         }

         forceGameplayInputLock(Minecraft.getInstance());
      }
   }

   private static void ensureArrowVisibleInMainHand(Player player) {
      if (active && player != null && tick < 200 && !fallingArrowStack.isEmpty()) {
         ItemStack current = player.getMainHandItem();
         if (current.isEmpty() || !(current.getItem() instanceof StandArrowItem)) {
            ItemStack visibleArrow = fallingArrowStack.copy();
            visibleArrow.setCount(1);
            player.setItemInHand(InteractionHand.MAIN_HAND, visibleArrow);
         }
      }
   }

   private static void lockPlayerPosition(Player player) {
      player.setDeltaMovement(Vec3.ZERO);
      player.fallDistance = 0.0F;
      player.setPos(lockedX, lockedY, lockedZ);
      player.xo = lockedX;
      player.yo = lockedY;
      player.zo = lockedZ;
      player.setYBodyRot(lockedYaw);
      player.yBodyRotO = lockedYaw;
      player.setYHeadRot(lockedYaw);
      player.yHeadRotO = lockedYaw;
   }

   private static void applyRenderOnlyPoseLock(Player player) {
      player.setYRot(lockedYaw);
      player.yRotO = lockedYaw;
      player.setXRot(lockedPitch);
      player.xRotO = lockedPitch;
      player.setYBodyRot(lockedYaw);
      player.yBodyRotO = lockedYaw;
      player.setYHeadRot(lockedYaw);
      player.yHeadRotO = lockedYaw;
   }

   private static void forceGameplayInputLock(Minecraft minecraft) {
      if (minecraft != null && minecraft.options != null) {
         if (minecraft.player != null && minecraft.player.input != null) {
            minecraft.player.input.leftImpulse = 0.0F;
            minecraft.player.input.forwardImpulse = 0.0F;
            minecraft.player.input.up = false;
            minecraft.player.input.down = false;
            minecraft.player.input.left = false;
            minecraft.player.input.right = false;
            minecraft.player.input.jumping = false;
            minecraft.player.input.shiftKeyDown = false;
         }

         KeyMapping.releaseAll();

         for (KeyMapping keyMapping : minecraft.options.keyMappings) {
            if (keyMapping != null) {
               keyMapping.setDown(false);

               while (keyMapping.consumeClick()) {
               }
            }
         }
      }
   }

   private static void reset(Player player) {
      if (player != null) {
         ClientPlayerAnimationHandler.stopJojoAnimation(player);
         ClientPlayerAnimationStateSync.clear(ClientPlayerAnimationStateSync.Source.ITEM_SEQUENCE);
         player.setDeltaMovement(Vec3.ZERO);
      }

      if (savedRenderPlayer != null && savedRenderPose != null) {
         savedRenderPose.restore(savedRenderPlayer);
      }

      active = false;
      tick = 0;
      playerId = null;
      fallingArrowStack = ItemStack.EMPTY;
      savedRenderPlayer = null;
      savedRenderPose = null;
      VampirePlayerAnimationController.forceRefreshStateAnimation();
      JojoMod.LOGGER.info("[StandArrowUseSequence] Ended");
   }

   private static record SavedPose(float yRot, float yRotO, float xRot, float xRotO, float yBodyRot, float yBodyRotO, float yHeadRot, float yHeadRotO) {
      private static StandArrowUseSequence.SavedPose capture(Player player) {
         return new StandArrowUseSequence.SavedPose(
            player.getYRot(), player.yRotO, player.getXRot(), player.xRotO, player.yBodyRot, player.yBodyRotO, player.getYHeadRot(), player.yHeadRotO
         );
      }

      private void restore(Player player) {
         player.setYRot(this.yRot);
         player.yRotO = this.yRotO;
         player.setXRot(this.xRot);
         player.xRotO = this.xRotO;
         player.setYBodyRot(this.yBodyRot);
         player.yBodyRotO = this.yBodyRotO;
         player.setYHeadRot(this.yHeadRot);
         player.yHeadRotO = this.yHeadRotO;
      }
   }
}
