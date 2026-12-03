package com.jojo.mod.client.sequence;

import com.jojo.mod.JojoMod;
import com.jojo.mod.client.animation.ClientPlayerAnimationHandler;
import com.jojo.mod.client.animation.ClientPlayerAnimationStateSync;
import java.util.UUID;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.InputEvent.InteractionKeyMappingTriggered;
import net.minecraftforge.client.event.InputEvent.Key;
import net.minecraftforge.client.event.InputEvent.MouseButton;
import net.minecraftforge.client.event.InputEvent.MouseScrollingEvent;
import net.minecraftforge.client.event.ScreenEvent.Opening;
import net.minecraftforge.event.TickEvent.ClientTickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus;

@EventBusSubscriber(
   modid = "jojo",
   bus = Bus.FORGE,
   value = {Dist.CLIENT}
)
public final class StoneMaskUseSequence {
   public static final int HAND_TRACK_START_TICK = 0;
   public static final int HAND_TRACK_END_TICK = 60;
   public static final int FACE_SIDE_START_TICK = 60;
   public static final int FACE_SIDE_END_TICK = 100;
   public static final int FRONT_ZOOM_START_TICK = 100;
   public static final int FRONT_ZOOM_END_TICK = 146;
   public static final int FLASH_START_TICK = 146;
   public static final int FLASH_END_TICK = 150;
   public static final int BODY_EFFECT_START_TICK = 150;
   public static final int BODY_EFFECT_END_TICK = 230;
   public static final int GROUND_CAMERA_START_TICK = 230;
   public static final int GROUND_CAMERA_END_TICK = 270;
   public static final int RESTORE_START_TICK = 270;
   public static final int RESTORE_END_TICK = 280;
   public static final int TOTAL_TICKS = 280;
   public static final int MASK_ATTACH_TICK = 60;
   public static final int SPIKES_OUT_TICK = 66;
   public static final int MASK_FALL_START_TICK = 230;
   private static boolean active = false;
   private static int tick = 0;
   private static UUID playerId = null;
   private static double lockedX;
   private static double lockedY;
   private static double lockedZ;
   private static float lockedYRot;
   private static float lockedXRot;
   private static boolean maskAttachLogged = false;
   private static boolean spikesLogged = false;
   private static boolean flashLogged = false;
   private static boolean bodyEffectLogged = false;
   private static boolean groundCameraLogged = false;

   private StoneMaskUseSequence() {
   }

   public static boolean start(Player player) {
      if (active) {
         return false;
      } else {
         active = true;
         tick = 0;
         playerId = player.getUUID();
         lockedX = player.getX();
         lockedY = player.getY();
         lockedZ = player.getZ();
         lockedYRot = player.getYRot();
         lockedXRot = player.getXRot();
         lockPlayerCompletely(player);
         forceInputLock(Minecraft.getInstance());
         maskAttachLogged = false;
         spikesLogged = false;
         flashLogged = false;
         bodyEffectLogged = false;
         groundCameraLogged = false;
         ClientPlayerAnimationHandler.playStoneMaskEquipAnimation(player);
         ClientPlayerAnimationStateSync.publish(ClientPlayerAnimationStateSync.Source.ITEM_SEQUENCE, "stone_mask_equip");
         JojoMod.LOGGER.info("[StoneMaskCutscene] Started");
         return true;
      }
   }

   public static boolean isActive() {
      return active;
   }

   public static boolean isActiveFor(Player player) {
      return active && player != null && playerId != null && player.getUUID().equals(playerId);
   }

   public static int getTick() {
      return tick;
   }

   public static float getLockedYRot() {
      return lockedYRot;
   }

   public static float getLockedXRot() {
      return lockedXRot;
   }

   public static Vec3 getLockedFeetPosition() {
      return new Vec3(lockedX, lockedY, lockedZ);
   }

   public static boolean shouldHideHud() {
      return active;
   }

   public static boolean hasMaskAttachedToFace() {
      return active && tick >= 60 && tick < 230;
   }

   public static boolean shouldHideHeldMask() {
      return active && tick >= 60;
   }

   public static boolean shouldRenderFallingMask() {
      return active && tick >= 230 && tick < 280;
   }

   public static boolean shouldTriggerSpikesThisTick() {
      return active && tick == 66;
   }

   public static boolean shouldFlash() {
      return active && tick >= 146 && tick < 150;
   }

   public static boolean shouldBodyEffect() {
      return active && tick >= 150 && tick < 230;
   }

   public static StoneMaskUseSequence.Phase getPhase() {
      if (!active) {
         return StoneMaskUseSequence.Phase.NONE;
      } else if (tick < 60) {
         return StoneMaskUseSequence.Phase.RIGHT_HAND_TRACK_CAMERA;
      } else if (tick < 100) {
         return StoneMaskUseSequence.Phase.FACE_SIDE_MASK_ANIMATION;
      } else if (tick < 146) {
         return StoneMaskUseSequence.Phase.FRONT_SLOW_ZOOM_OUT;
      } else if (tick < 150) {
         return StoneMaskUseSequence.Phase.FLASH;
      } else if (tick < 230) {
         return StoneMaskUseSequence.Phase.BODY_EFFECT;
      } else if (tick < 270) {
         return StoneMaskUseSequence.Phase.GROUND_ANT_CAMERA_MASK_FALL;
      } else {
         return tick < 280 ? StoneMaskUseSequence.Phase.RESTORE_CAMERA : StoneMaskUseSequence.Phase.END;
      }
   }

   public static float getHandTrackProgress(float partialTick) {
      return getProgress(0, 60, partialTick);
   }

   public static float getFaceSideProgress(float partialTick) {
      return getProgress(60, 100, partialTick);
   }

   public static float getFrontZoomProgress(float partialTick) {
      return getProgress(100, 146, partialTick);
   }

   public static float getFlashProgress(float partialTick) {
      return getProgress(146, 150, partialTick);
   }

   public static float getBodyEffectProgress(float partialTick) {
      return getProgress(150, 230, partialTick);
   }

   public static float getGroundCameraProgress(float partialTick) {
      return getProgress(230, 270, partialTick);
   }

   public static float getRestoreProgress(float partialTick) {
      return getProgress(270, 280, partialTick);
   }

   private static float getProgress(int startTick, int endTick, float partialTick) {
      if (!active) {
         return 0.0F;
      } else {
         float raw = ((float)tick + partialTick - (float)startTick) / (float)(endTick - startTick);
         return smoothStep(clamp(raw, 0.0F, 1.0F));
      }
   }

   @SubscribeEvent(
      priority = EventPriority.HIGHEST
   )
   public static void onClientTick(ClientTickEvent event) {
      if (active) {
         Minecraft minecraft = Minecraft.getInstance();
         if (minecraft.player != null && minecraft.level != null) {
            if (minecraft.screen != null) {
               minecraft.setScreen(null);
            }

            lockPlayerCompletely(minecraft.player);
            forceInputLock(minecraft);
            if (event.phase == net.minecraftforge.event.TickEvent.Phase.END) {
               tick++;
               if (!maskAttachLogged && tick >= 60) {
                  maskAttachLogged = true;
                  JojoMod.LOGGER.info("[StoneMaskCutscene] Mask attached to face");
               }

               if (!spikesLogged && tick >= 66) {
                  spikesLogged = true;
                  JojoMod.LOGGER.info("[StoneMaskCutscene] Spikes animation timing");
               }

               if (!flashLogged && tick >= 146) {
                  flashLogged = true;
                  JojoMod.LOGGER.info("[StoneMaskCutscene] Flash timing");
               }

               if (!bodyEffectLogged && tick >= 150) {
                  bodyEffectLogged = true;
                  JojoMod.LOGGER.info("[StoneMaskCutscene] Body effect timing");
               }

               if (!groundCameraLogged && tick >= 230) {
                  groundCameraLogged = true;
                  JojoMod.LOGGER.info("[StoneMaskCutscene] Ground camera + mask fall timing");
               }

               if (tick >= 280) {
                  reset();
               }
            }
         } else {
            reset();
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
            lockPlayerCompletely(minecraft.player);
            forceInputLock(minecraft);
         }
      }
   }

   @SubscribeEvent(
      priority = EventPriority.HIGHEST
   )
   public static void onInteractionKeyInput(InteractionKeyMappingTriggered event) {
      if (active) {
         event.setSwingHand(false);
         if (event.isCancelable()) {
            event.setCanceled(true);
         }

         forceInputLock(Minecraft.getInstance());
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

         forceInputLock(Minecraft.getInstance());
      }
   }

   @SubscribeEvent(
      priority = EventPriority.HIGHEST
   )
   public static void onMouseInput(MouseButton event) {
      if (active) {
         if (event.isCancelable()) {
            event.setCanceled(true);
         }

         forceInputLock(Minecraft.getInstance());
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

         forceInputLock(Minecraft.getInstance());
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

         forceInputLock(Minecraft.getInstance());
      }
   }

   private static void lockPlayerCompletely(Player player) {
      player.setDeltaMovement(0.0, 0.0, 0.0);
      player.setPos(lockedX, lockedY, lockedZ);
      player.xo = lockedX;
      player.yo = lockedY;
      player.zo = lockedZ;
      player.setYRot(lockedYRot);
      player.setXRot(lockedXRot);
      player.yRotO = lockedYRot;
      player.xRotO = lockedXRot;
      player.setYHeadRot(lockedYRot);
      player.yHeadRotO = lockedYRot;
      player.setYBodyRot(lockedYRot);
      player.yBodyRotO = lockedYRot;
      player.setOldPosAndRot();
   }

   public static void forceInputLock(Minecraft minecraft) {
      if (minecraft != null && minecraft.options != null) {
         if (minecraft.screen != null) {
            minecraft.setScreen(null);
         }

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

   public static void reset() {
      if (active) {
         JojoMod.LOGGER.info("[StoneMaskCutscene] Ended");
      }

      ClientPlayerAnimationStateSync.clear(ClientPlayerAnimationStateSync.Source.ITEM_SEQUENCE);
      active = false;
      tick = 0;
      playerId = null;
      maskAttachLogged = false;
      spikesLogged = false;
      flashLogged = false;
      bodyEffectLogged = false;
      groundCameraLogged = false;
   }

   private static float smoothStep(float value) {
      return value * value * (3.0F - 2.0F * value);
   }

   private static float clamp(float value, float min, float max) {
      if (value < min) {
         return min;
      } else {
         return value > max ? max : value;
      }
   }

   public static enum Phase {
      NONE,
      RIGHT_HAND_TRACK_CAMERA,
      FACE_SIDE_MASK_ANIMATION,
      FRONT_SLOW_ZOOM_OUT,
      FLASH,
      BODY_EFFECT,
      GROUND_ANT_CAMERA_MASK_FALL,
      RESTORE_CAMERA,
      END;
   }
}
