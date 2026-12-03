package com.jojo.mod.client.network;

import com.jojo.mod.client.animation.ClientPlayerAnimationHandler;
import com.jojo.mod.client.animation.TuskWormholeClientState;
import com.jojo.mod.client.animation.VampirePlayerAnimationController;
import com.jojo.mod.client.debug.VampireAttackHitboxDebugRenderer;
import com.jojo.mod.client.effect.StandArrowAwakeningClientEffects;
import com.jojo.mod.client.effect.VampireBloodsuckingClientEffects;
import com.jojo.mod.client.effect.VampireCounterReadyClientEffects;
import com.jojo.mod.client.effect.VampireFreezerHandClientEffects;
import com.jojo.mod.client.effect.VampireFreezerPoseLockClientEffects;
import com.jojo.mod.client.effect.VampireFrozenClientEffects;
import com.jojo.mod.client.effect.VampireLaserClientEffects;
import com.jojo.mod.client.effect.VampireWeakUltimateClientEffects;
import com.jojo.mod.client.sequence.StandArrowUseSequence;
import com.jojo.mod.client.sequence.StoneMaskUseSequence;
import com.jojo.mod.client.spin.SpinClientData;
import com.jojo.mod.client.vampire.VampireClientData;
import com.jojo.mod.network.PlayerAnimationStateNames;
import com.jojo.mod.network.S2CPlayPlayerAnimationPacket;
import com.jojo.mod.network.S2CStandArrowAwakeningVfxPacket;
import com.jojo.mod.network.S2CSyncVampireDataPacket;
import com.jojo.mod.network.S2CVampireAttackHitboxDebugPacket;
import com.jojo.mod.network.S2CVampireBloodsuckingEffectPacket;
import com.jojo.mod.network.S2CVampireCounterReadyEffectPacket;
import com.jojo.mod.network.S2CVampireFreezerHandEffectPacket;
import com.jojo.mod.network.S2CVampireFreezerPoseLockPacket;
import com.jojo.mod.network.S2CVampireFrozenVisualPacket;
import com.jojo.mod.network.S2CVampireLaserAimPacket;
import com.jojo.mod.network.S2CVampireLaserEffectPacket;
import com.jojo.mod.network.S2CVampireStunPacket;
import com.jojo.mod.network.S2CVampireWeakUltimatePacket;
import com.jojo.mod.spin.SpinAnimationNames;
import com.jojo.mod.stand.tusk.TuskAnimationNames;
import com.jojo.mod.vampire.VampireBalance;
import com.jojo.mod.vampire.animation.VampireAnimationNames;
import com.jojo.mod.vampire.skill.impl.BloodsuckingSkill;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;

public final class VampireClientPacketHandlers {
   private VampireClientPacketHandlers() {
   }

   public static void handleSyncVampireData(S2CSyncVampireDataPacket packet) {
      VampireClientData.set(
         packet.vampire(),
         packet.combatMode(),
         packet.comboIndex(),
         packet.attackCooldown(),
         packet.attackMoveLockTicks(),
         packet.skillCooldownTicks(),
         packet.skillCooldownTotalTicks()
      );
      VampirePlayerAnimationController.forceRefreshStateAnimation();
      if (!packet.vampire() || !packet.combatMode()) {
         Minecraft minecraft = Minecraft.getInstance();
         if (minecraft.player != null && !SpinClientData.isPlayerAnimationActive() && !StoneMaskUseSequence.isActive() && !StandArrowUseSequence.isActive()) {
            ClientPlayerAnimationHandler.stopJojoAnimation(minecraft.player);
         }
      }
   }

   public static void handlePlayPlayerAnimation(S2CPlayPlayerAnimationPacket packet) {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.level != null) {
         if (minecraft.level.getEntity(packet.entityId()) instanceof Player player) {
            String animationName = packet.animationName();
            if ("the_world_road_roller_stop".equals(animationName)) {
               if ("the_world_road_roller".equals(ClientPlayerAnimationHandler.getActiveAnimationName(player))) {
                  ClientPlayerAnimationHandler.stopJojoAnimation(player);
               }
            } else if (!"the_world_road_roller".equals(ClientPlayerAnimationHandler.getActiveAnimationName(player))
               || "the_world_road_roller".equals(animationName)) {
               if (!shouldProtectWormholePacket(player, animationName)) {
                  if (!"__jojo_state_stop__".equals(animationName)) {
                     if (!"__jojo_stop_player_animation__".equals(animationName)) {
                        if (minecraft.player != null
                           && player.getId() == minecraft.player.getId()
                           && StandArrowUseSequence.isActiveFor(player)
                           && !"stand_arrow_use".equals(animationName)) {
                           return;
                        }

                        if (TuskAnimationNames.isArmAnimation(animationName)) {
                           if ("tusk_arm_stop".equals(animationName)) {
                              ClientPlayerAnimationHandler.stopTuskArmAnimation(player);
                           } else {
                              ClientPlayerAnimationHandler.playTuskArmAnimation(player, animationName, TuskAnimationNames.isArmFire(animationName));
                           }

                           return;
                        }

                        if (SpinAnimationNames.isTuskArmsToken(animationName)) {
                           if (minecraft.player != null
                              && player.getId() == minecraft.player.getId()
                              && SpinAnimationNames.isSteelBallThrow(animationName)) {
                              SpinClientData.beginThrowAnimation();
                           }

                           ClientPlayerAnimationHandler.playArmRotationOnlyAnimation(player, SpinAnimationNames.sourceForTuskArms(animationName), false);
                           return;
                        }

                        if ("tusk_act1_glide_stop".equals(animationName)) {
                           ClientPlayerAnimationHandler.stopJojoAnimation(player);
                           return;
                        }

                        if ("tusk_act_4_sequence_stop".equals(animationName)) {
                           ClientPlayerAnimationHandler.stopJojoAnimation(player);
                           return;
                        }

                        boolean duplicateAnimationPacket = ClientPlayerAnimationHandler.isAnimationActive(player, animationName);
                        if (minecraft.player != null
                           && player.getId() == minecraft.player.getId()
                           && SpinAnimationNames.isSteelBallThrow(animationName)) {
                           SpinClientData.beginThrowAnimation();
                        }

                        if (!duplicateAnimationPacket && VampireAnimationNames.isVampireAction(animationName)) {
                           lockLocalVampireStateAnimationIfNeeded(player, animationName);
                        }

                        ClientPlayerAnimationHandler.playAnimationIfChanged(player, animationName);
                        return;
                     }

                     String activeArmAnimation = ClientPlayerAnimationHandler.getActiveTuskArmAnimationName(player);
                     boolean spinArmAnimationOwned = SpinAnimationNames.isTuskArmSource(activeArmAnimation);
                     boolean spinArmAnimationActive = ClientPlayerAnimationHandler.hasActiveTuskArmAnimation(player) && spinArmAnimationOwned;
                     if (spinArmAnimationOwned) {
                        boolean charging = "spin_steel_ball_charge_right".equals(activeArmAnimation);
                        if (charging || !spinArmAnimationActive) {
                           ClientPlayerAnimationHandler.stopTuskArmAnimation(player);
                        }
                     } else {
                        ClientPlayerAnimationHandler.stopJojoAnimation(player);
                     }

                     if (minecraft.player != null && player.getId() == minecraft.player.getId()) {
                        SpinClientData.stopPlayerAnimation();
                     }

                     return;
                  }

                  if (PlayerAnimationStateNames.isPersistentState(ClientPlayerAnimationHandler.getActiveAnimationName(player))) {
                     ClientPlayerAnimationHandler.stopJojoAnimation(player);
                  }
               }
            }
         }
      }
   }

   private static void lockLocalVampireStateAnimationIfNeeded(Player player, String animationName) {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.player != null && player.getId() == minecraft.player.getId()) {
         int combo = VampireAnimationNames.comboFromBasicPunch(animationName);
         if (combo > 0) {
            VampireClientData.lockStateAnimation(VampireBalance.punchAnimationLockTicks(combo));
            VampirePlayerAnimationController.forceRefreshStateAnimation();
         } else if ("vampire_charge".equals(animationName)) {
            VampireClientData.lockStateAnimation(16);
            VampirePlayerAnimationController.forceRefreshStateAnimation();
         } else if ("vampire_laser".equals(animationName)) {
            VampireClientData.lockStateAnimation(60);
            VampirePlayerAnimationController.forceRefreshStateAnimation();
         } else if ("vampire_freezer_ready".equals(animationName)) {
            VampireClientData.lockStateAnimation(45);
            VampirePlayerAnimationController.forceRefreshStateAnimation();
         } else if ("vampire_freezer".equals(animationName)) {
            VampireClientData.lockStateAnimation(40);
            VampirePlayerAnimationController.forceRefreshStateAnimation();
         } else if ("vampire_bloodsucking_ready".equals(animationName)) {
            VampireClientData.lockStateAnimation(BloodsuckingSkill.READY_END_TICK);
            VampirePlayerAnimationController.forceRefreshStateAnimation();
         } else if ("vampire_bloodsucking".equals(animationName)) {
            VampireClientData.lockStateAnimation(170);
            VampirePlayerAnimationController.forceRefreshStateAnimation();
         } else if ("vampire_weak_ready".equals(animationName)) {
            VampireClientData.lockStateAnimation(62);
            VampirePlayerAnimationController.forceRefreshStateAnimation();
         } else if ("vampire_weak".equals(animationName)) {
            VampireClientData.lockStateAnimation(400);
            VampirePlayerAnimationController.forceRefreshStateAnimation();
         } else if ("vampire_awaken".equals(animationName)) {
            VampireClientData.lockStateAnimation(24);
            VampirePlayerAnimationController.forceRefreshStateAnimation();
         } else {
            if ("vampire_combat_on".equals(animationName) || "vampire_combat_off".equals(animationName)) {
               VampireClientData.lockStateAnimation(8);
               VampirePlayerAnimationController.forceRefreshStateAnimation();
            }
         }
      }
   }

   public static void handleVampireAttackHitboxDebug(S2CVampireAttackHitboxDebugPacket packet) {
      VampireAttackHitboxDebugRenderer.addBox(packet.box(), packet.finisher(), packet.durationTicks());
   }

   public static void handleVampireStun(S2CVampireStunPacket packet) {
      VampireClientData.setLocalStunTicks(packet.stunTicks());
   }

   public static void handleVampireCounterReadyEffect(S2CVampireCounterReadyEffectPacket packet) {
      VampireCounterReadyClientEffects.setCounterReady(packet.entityId(), packet.durationTicks());
   }

   public static void handleVampireFrozenVisual(S2CVampireFrozenVisualPacket packet) {
      VampireFrozenClientEffects.setFrozen(packet);
   }

   public static void handleVampireFreezerHandEffect(S2CVampireFreezerHandEffectPacket packet) {
      VampireFreezerHandClientEffects.start(packet);
   }

   public static void handleVampireFreezerPoseLock(S2CVampireFreezerPoseLockPacket packet) {
      VampireFreezerPoseLockClientEffects.setPoseLock(packet);
   }

   public static void handleVampireLaserEffect(S2CVampireLaserEffectPacket packet) {
      VampireLaserClientEffects.start(packet);
   }

   public static void handleVampireLaserAim(S2CVampireLaserAimPacket packet) {
      VampireLaserClientEffects.updateAim(packet);
   }

   public static void handleVampireBloodsuckingEffect(S2CVampireBloodsuckingEffectPacket packet) {
      VampireBloodsuckingClientEffects.start(packet);
   }

   public static void handleVampireWeakUltimate(S2CVampireWeakUltimatePacket packet) {
      VampireWeakUltimateClientEffects.start(packet);
   }

   public static void handleStandArrowAwakeningVfx(S2CStandArrowAwakeningVfxPacket packet) {
      StandArrowAwakeningClientEffects.start(packet);
   }

   private static boolean shouldProtectWormholePacket(Player var0, String var1) {
      if (var0 == null || var1 == null) {
         return false;
      } else if (TuskAnimationNames.isAct3WormholeBodyAnimation(var1)) {
         return false;
      } else if (!PlayerAnimationStateNames.isPersistentState(var1) && !"__jojo_state_stop__".equals(var1)) {
         return false;
      } else if (TuskWormholeClientState.isActive(var0)) {
         return true;
      } else {
         String var2 = ClientPlayerAnimationHandler.getActiveAnimationName(var0);
         return "tusk_act3_x_ready_right".equals(var2) || "tusk_act3_x_ready_left".equals(var2) || "tusk_act3_x_doing".equals(var2);
      }
   }
}
