package com.jojo.mod.client.animation;

import com.jojo.mod.client.effect.TuskAct1ClientEffects;
import com.jojo.mod.client.effect.TuskAct4VHitClientState;
import com.jojo.mod.client.sequence.StandArrowUseSequence;
import com.jojo.mod.client.sequence.StoneMaskUseSequence;
import com.jojo.mod.client.stand.StandClientState;
import com.jojo.mod.client.stand.TuskAct4VTimeStopClientData;
import com.jojo.mod.client.stand.TuskClientData;
import com.jojo.mod.client.vampire.VampireClientData;
import com.jojo.mod.stand.StandActionState;
import com.jojo.mod.stand.entity.TuskStandEntity;
import com.jojo.mod.stand.tusk.TuskAnimationNames;
import com.jojo.mod.stand.tusk.TuskCombatHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.MovementInputUpdateEvent;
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
public final class TuskPlayerAnimationController {
   private static final int ACT4_FRONT_ROLL_TICKS = 13;
   private static final int MOVEMENT_FADE_TICKS = 3;
   private static final int POST_SHARED_SHOT_IDLE_TICKS = 6;
   private static String lastMovementAnimation = "";
   private static int actionAnimationLockTicks;
   private static int postSharedShotIdleTicks;
   private static boolean wasSharedArmAimActive;
   private static boolean wasAct4FrontRollActive;
   private static boolean wasAct4VShootActive;

   private TuskPlayerAnimationController() {
   }

   @SubscribeEvent(
      priority = EventPriority.HIGHEST
   )
   public static void onMovementInput(MovementInputUpdateEvent event) {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer player = minecraft.player;
      if (player != null && TuskClientData.isOwned() && !player.isPassenger()) {
         disableOnFootSprint(minecraft, player);
         if (TuskAct4VHitClientState.isActiveForAttacker(player)) {
            ClientPlayerAnimationHandler.stopTuskArmAnimation(player);
            event.getInput().forwardImpulse = 0.0F;
            event.getInput().leftImpulse = 0.0F;
            event.getInput().jumping = false;
            event.getInput().shiftKeyDown = false;
            lastMovementAnimation = "";
         } else {
            if (TuskGlideClientState.isActive(player) || TuskAct4VTimeStopClientData.isLocalOwner()) {
               event.getInput().forwardImpulse = 0.0F;
               event.getInput().leftImpulse = 0.0F;
               event.getInput().jumping = false;
               event.getInput().shiftKeyDown = false;
            }
         }
      }
   }

   @SubscribeEvent
   public static void onClientTick(ClientTickEvent event) {
      if (event.phase == Phase.END) {
         Minecraft minecraft = Minecraft.getInstance();
         LocalPlayer player = minecraft.player;
         if (player != null && minecraft.level != null) {
            minecraft.level.players().forEach(ClientPlayerAnimationHandler::tickTuskArmAnimation);
            if (!TuskClientData.isOwned()) {
               clearMovementAnimation(player, true);
               ClientPlayerAnimationHandler.stopTuskArmAnimation(player);
               actionAnimationLockTicks = 0;
               postSharedShotIdleTicks = 0;
               wasSharedArmAimActive = false;
               wasAct4FrontRollActive = false;
               wasAct4VShootActive = false;
            } else {
               disableOnFootSprint(minecraft, player);
               if (TuskAct4VHitClientState.isActiveForAttacker(player)) {
                  ClientPlayerAnimationHandler.stopTuskArmAnimation(player);
                  if (TuskAct4VHitClientState.shouldPlayLastAnimation(player)) {
                     ClientPlayerAnimationHandler.playAnimationIfChanged(player, "tusk_act_4_last");
                  } else {
                     ClientPlayerAnimationHandler.playAnimationIfChanged(player, "tusk_idle");
                  }

                  actionAnimationLockTicks = 0;
                  lastMovementAnimation = "";
               } else {
                  boolean sharedArmAiming = TuskAct1ClientEffects.isLocalSharedArmAimActive(minecraft);
                  if (wasSharedArmAimActive && !sharedArmAiming) {
                     postSharedShotIdleTicks = 6;
                  }

                  wasSharedArmAimActive = sharedArmAiming;
                  boolean forceSharedShotIdle = sharedArmAiming || postSharedShotIdleTicks > 0;
                  if (postSharedShotIdleTicks > 0) {
                     postSharedShotIdleTicks--;
                  }

                  boolean frontRollActive = ClientPlayerAnimationHandler.isAnimationActive(player, "tusk_act4_front_roll");
                  if (frontRollActive && !wasAct4FrontRollActive) {
                     actionAnimationLockTicks = 13;
                  }

                  wasAct4FrontRollActive = frontRollActive;
                  boolean act4VShootActive = ClientPlayerAnimationHandler.isAnimationActive(player, "tusk_act4_shoot");
                  if (act4VShootActive && !wasAct4VShootActive) {
                     actionAnimationLockTicks = Math.max(actionAnimationLockTicks, 10);
                  }

                  wasAct4VShootActive = act4VShootActive;
                  if (TuskAct4VTimeStopClientData.isLocalOwner()) {
                     if (TuskAct4VTimeStopClientData.getActiveAge(0.0F) < (float)Math.max(1, TuskCombatHandler.ACT4_V_INTRO_TICKS)) {
                        alignAct4VBodyWithCamera(player);
                     }

                     ClientPlayerAnimationHandler.stopTuskArmAnimation(player);
                     lastMovementAnimation = "";
                  } else if (actionAnimationLockTicks > 0) {
                     actionAnimationLockTicks--;
                     lastMovementAnimation = "";
                  } else {
                     boolean itemSequenceActive = StoneMaskUseSequence.isActive() || StandArrowUseSequence.isActive();
                     if (itemSequenceActive) {
                        ClientPlayerAnimationHandler.stopTuskArmAnimation(player);
                     }

                     if (itemSequenceActive || VampireClientData.isStateAnimationLocked()) {
                        lastMovementAnimation = "";
                     } else if (TuskWormholeClientState.isAct3HandWormholeActive(player)) {
                        ClientPlayerAnimationHandler.stopTuskArmAnimation(player);
                        if (player.isPassenger()) {
                           if (ClientPlayerAnimationHandler.hasActiveAnimation(player)) {
                              ClientPlayerAnimationHandler.stopJojoAnimation(player);
                           }

                           ClientPlayerAnimationStateSync.clear(ClientPlayerAnimationStateSync.Source.TUSK);
                           lastMovementAnimation = "";
                        } else {
                           if (ClientPlayerAnimationHandler.playAnimationIfChangedWithFade(player, "tusk_idle", 3)) {
                              lastMovementAnimation = "tusk_idle";
                              ClientPlayerAnimationStateSync.publish(ClientPlayerAnimationStateSync.Source.TUSK, "tusk_idle");
                           }
                        }
                     } else if (shouldPauseForWormhole(player)) {
                        lastMovementAnimation = "";
                     } else if (ClientPlayerAnimationHandler.isAnimationActive(player, "tusk_act1_glide")) {
                        lastMovementAnimation = "";
                     } else {
                        if (StandClientState.getLocalStand() instanceof TuskStandEntity tusk
                           && tusk.getAct() == 4
                           && tusk.getActionState() == StandActionState.PUNCH_RUSH) {
                           ClientPlayerAnimationHandler.stopTuskArmAnimation(player);
                           if (ClientPlayerAnimationHandler.playAnimationIfChangedWithFade(player, "tusk_idle", 3)) {
                              lastMovementAnimation = "tusk_idle";
                              ClientPlayerAnimationStateSync.publish(ClientPlayerAnimationStateSync.Source.TUSK, "tusk_idle");
                           }

                           return;
                        }

                        if (!canUseMovementAnimation(player)) {
                           clearMovementAnimation(player, true);
                        } else {
                           String nextAnimation = forceSharedShotIdle ? "tusk_idle" : selectMovementAnimation(minecraft.options);
                           boolean moving = !"tusk_idle".equals(nextAnimation);
                           if (nextAnimation.equals(lastMovementAnimation) && ClientPlayerAnimationHandler.isAnimationActive(player, nextAnimation)) {
                              ClientPlayerAnimationHandler.updateTuskSpinLocomotionVariant(player, moving);
                           } else {
                              if (ClientPlayerAnimationHandler.playAnimationIfChangedWithFade(player, nextAnimation, 3)) {
                                 lastMovementAnimation = nextAnimation;
                                 ClientPlayerAnimationStateSync.publish(ClientPlayerAnimationStateSync.Source.TUSK, nextAnimation);
                                 ClientPlayerAnimationHandler.updateTuskSpinLocomotionVariant(player, moving);
                              }
                           }
                        }
                     }
                  }
               }
            }
         } else {
            reset();
         }
      }
   }

   private static void disableOnFootSprint(Minecraft minecraft, LocalPlayer player) {
      if (!player.isPassenger()) {
         minecraft.options.keySprint.setDown(false);
         player.setSprinting(false);
      }
   }

   private static void alignAct4VBodyWithCamera(LocalPlayer player) {
      float yaw = player.getYRot();
      float pitch = player.getXRot();
      player.yRotO = yaw;
      player.xRotO = pitch;
      player.setYBodyRot(yaw);
      player.yBodyRotO = yaw;
      player.setYHeadRot(yaw);
      player.yHeadRotO = yaw;
   }

   private static boolean canUseMovementAnimation(LocalPlayer player) {
      return !player.isPassenger() && !player.isSwimming() && !player.isFallFlying();
   }

   private static String selectMovementAnimation(Options options) {
      boolean forward = options.keyUp.isDown();
      boolean back = options.keyDown.isDown();
      boolean left = options.keyLeft.isDown();
      boolean right = options.keyRight.isDown();
      if (forward && !back) {
         return "tusk_walk_w";
      } else if (back && !forward) {
         return "tusk_walk_s";
      } else if (left && !right) {
         return "tusk_walk_a";
      } else {
         return right && !left ? "tusk_walk_d" : "tusk_idle";
      }
   }

   private static void clearMovementAnimation(LocalPlayer player, boolean synchronizeStop) {
      if (!lastMovementAnimation.isBlank()
         && TuskAnimationNames.isMovement(lastMovementAnimation)
         && ClientPlayerAnimationHandler.isAnimationActive(player, lastMovementAnimation)) {
         ClientPlayerAnimationHandler.stopJojoAnimation(player);
      }

      if (synchronizeStop) {
         ClientPlayerAnimationStateSync.clear(ClientPlayerAnimationStateSync.Source.TUSK);
      }

      lastMovementAnimation = "";
   }

   private static void reset() {
      lastMovementAnimation = "";
      actionAnimationLockTicks = 0;
      postSharedShotIdleTicks = 0;
      wasSharedArmAimActive = false;
      wasAct4FrontRollActive = false;
      wasAct4VShootActive = false;
   }

   private static boolean shouldPauseForWormhole(Player var0) {
      if (var0 == null) {
         return false;
      } else if (!TuskWormholeClientState.isActive(var0)
         && !TuskAnimationNames.isAct3WormholeBodyAnimation(ClientPlayerAnimationHandler.getActiveAnimationName(var0))) {
         return false;
      } else {
         ClientPlayerAnimationStateSync.clear(ClientPlayerAnimationStateSync.Source.TUSK);
         return true;
      }
   }
}
