package com.jojo.mod.client.event;

import com.jojo.mod.client.animation.TuskAct1PalmAnchor;
import com.jojo.mod.client.animation.TuskWormholeClientState;
import com.jojo.mod.client.camera.CombatShoulderCamera;
import com.jojo.mod.client.camera.TuskAct4VIntroCutsceneCamera;
import com.jojo.mod.client.effect.TuskAct1SummonVfx;
import com.jojo.mod.client.effect.TuskAct4VHitClientState;
import com.jojo.mod.client.effect.TuskHerbalTeaClientState;
import com.jojo.mod.client.effect.TuskTimeStopHitClientSupport;
import com.jojo.mod.client.effect.VampireBloodsuckingClientEffects;
import com.jojo.mod.client.effect.VampireWeakUltimateClientEffects;
import com.jojo.mod.client.hud.CombatHudClientState;
import com.jojo.mod.client.hud.JCraftHudBridge;
import com.jojo.mod.client.key.ModKeyMappings;
import com.jojo.mod.client.sequence.StandArrowUseSequence;
import com.jojo.mod.client.sequence.StoneMaskUseSequence;
import com.jojo.mod.client.sound.TuskSoundController;
import com.jojo.mod.client.spin.SpinClientData;
import com.jojo.mod.client.stand.ClientTimeStopState;
import com.jojo.mod.client.stand.StandClientState;
import com.jojo.mod.client.stand.TheWorldClientData;
import com.jojo.mod.client.stand.TuskAct4VTimeStopClientData;
import com.jojo.mod.client.stand.TuskClientData;
import com.jojo.mod.client.vampire.VampireClientData;
import com.jojo.mod.network.C2SSpinActionPacket;
import com.jojo.mod.network.C2SStandAttackPacket;
import com.jojo.mod.network.C2SStandGuardPacket;
import com.jojo.mod.network.C2SStandTogglePacket;
import com.jojo.mod.network.C2STheWorldSkillPacket;
import com.jojo.mod.network.C2SToggleVampireCombatPacket;
import com.jojo.mod.network.C2STuskHerbalTeaPacket;
import com.jojo.mod.network.C2STuskSkillPacket;
import com.jojo.mod.network.C2SVampireBasicAttackPacket;
import com.jojo.mod.network.C2SVampireSkillCastPacket;
import com.jojo.mod.network.ModNetwork;
import com.jojo.mod.registry.ModItems;
import com.jojo.mod.stand.entity.AbstractStandEntity;
import com.jojo.mod.stand.entity.TuskStandEntity;
import java.util.Arrays;
import java.util.Optional;
import net.minecraft.client.Camera;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.InputEvent.InteractionKeyMappingTriggered;
import net.minecraftforge.event.TickEvent.ClientTickEvent;
import net.minecraftforge.event.TickEvent.Phase;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus;
import org.joml.Vector3f;

@EventBusSubscriber(
   modid = "jojo",
   bus = Bus.FORGE,
   value = {Dist.CLIENT}
)
public final class ClientInputHandler {
   private static boolean standGuardWasDown;
   private static boolean standAttackWasDown;
   private static boolean skill1WasDown;
   private static boolean skill2WasDown;
   private static boolean skill3WasDown;
   private static boolean skill4WasDown;
   private static boolean skill5WasDown;
   private static boolean spinChargeWasDown;
   private static boolean spinThrowWasDown;
   private static boolean spinPrecisionWasDown;
   private static boolean spinGoldenWasDown;
   private static boolean tuskGoldenChargeWasDown;
   private static final boolean[] tuskSkillWasDown = new boolean[6];
   private static boolean act3ZAct4VBridgeInput;
   private static int lastTuskAct = -1;
   private static int pendingStandSummonInputTicks;
   private static boolean counterTimeStopWasActive;
   private static int counterRushResendTicker;
   private static int tuskAimUpdateTicker;

   private ClientInputHandler() {
   }

   @SubscribeEvent
   public static void onClientTick(ClientTickEvent event) {
      if (event.phase == Phase.END) {
         Minecraft minecraft = Minecraft.getInstance();
         if (minecraft.player != null && minecraft.level != null) {
            boolean sequenceLocked = StoneMaskUseSequence.isActive() || StandArrowUseSequence.isActive();
            boolean frozenByForeignTimeStop = ClientTimeStopState.isLocalFrozen();
            boolean localAct4V = TuskAct4VTimeStopClientData.isLocalOwner();
            boolean inputLocked = sequenceLocked
               || VampireClientData.isLocallyStunned()
               || VampireBloodsuckingClientEffects.isLocalInputLocked()
               || VampireWeakUltimateClientEffects.isLocalInputLocked()
               || TuskAct4VHitClientState.isLocalSequenceActorLocked()
               || TheWorldClientData.isInputLocked();
            VampireClientData.clientTick();
            TheWorldClientData.clientTick();
            TuskAct4VTimeStopClientData.clientTick();
            TuskClientData.clientTick();
            TuskHerbalTeaClientState.clientTick();
            SpinClientData.clientTick();
            CombatHudClientState.clientTick();
            JCraftHudBridge.clientTick();
            boolean counterTimeStopActive = TheWorldClientData.isLocalTimeStopOwner() && TheWorldClientData.isCounterTimeStop();
            if (counterTimeStopActive && !counterTimeStopWasActive) {
               skill3WasDown = false;
               skill4WasDown = false;
               counterRushResendTicker = 0;
            }

            counterTimeStopWasActive = counterTimeStopActive;
            boolean hasStand = StandClientState.hasLocalStand();
            if (hasStand) {
               pendingStandSummonInputTicks = 0;
            } else if (pendingStandSummonInputTicks > 0) {
               pendingStandSummonInputTicks--;
            }

            boolean standInputAvailable = hasStand || pendingStandSummonInputTicks > 0;
            boolean localTuskActionLocked = isLocalTuskActionLocked();
            boolean standPowerOwnsCombatInput = standInputAvailable;
            boolean standCombatActive = standInputAvailable && VampireClientData.isCombatMode();
            boolean spinTrainingActive = SpinClientData.isLessonTrainingActive();
            boolean spinCombatActive = !standInputAvailable && SpinClientData.isSpinUser() && (VampireClientData.isCombatMode() || spinTrainingActive);
            boolean canReadGameplayKeys = minecraft.screen == null && !inputLocked;
            if (TheWorldClientData.isInputLocked() || localAct4V) {
               lockVanillaGameplayKeys(minecraft);
            }

            if (!frozenByForeignTimeStop) {
               updateStandBasicAttack(minecraft, standCombatActive && !localAct4V && !localTuskActionLocked, canReadGameplayKeys);
            }

            boolean localTuskStandActive = StandClientState.getLocalStand() instanceof TuskStandEntity;

            while (ModKeyMappings.POWER_SPECIAL.consumeClick()) {
               if (canReadGameplayKeys && !frozenByForeignTimeStop && standCombatActive && localTuskStandActive && !localAct4V && !localTuskActionLocked) {
                  ModNetwork.sendToServer(new C2STuskHerbalTeaPacket());
               }
            }

            if (canReadGameplayKeys && !localAct4V && !localTuskActionLocked) {
               for (; ModKeyMappings.STAND_TOGGLE.consumeClick(); ModNetwork.sendToServer(new C2SStandTogglePacket())) {
                  if (!hasStand && !JCraftHudBridge.hasJCraftPower()) {
                     pendingStandSummonInputTicks = 20;
                     standInputAvailable = true;
                     standPowerOwnsCombatInput = true;
                     standCombatActive = VampireClientData.isCombatMode();
                  }
               }
            }

            if (!frozenByForeignTimeStop) {
               boolean var10000;
               label203: {
                  if (StandClientState.getLocalStand() instanceof TuskStandEntity tusk && tusk.getAct() != 4) {
                     var10000 = false;
                     break label203;
                  }

                  var10000 = true;
               }

               boolean standCanGuard = var10000;
               boolean guardDown = canReadGameplayKeys
                  && standCombatActive
                  && !localAct4V
                  && !localTuskActionLocked
                  && standCanGuard
                  && ModKeyMappings.STAND_GUARD.isDown();
               if (standCombatActive && standCanGuard) {
                  minecraft.options.keySwapOffhand.setDown(false);

                  while (minecraft.options.keySwapOffhand.consumeClick()) {
                  }
               }

               if (guardDown != standGuardWasDown) {
                  ModNetwork.sendToServer(new C2SStandGuardPacket(guardDown));
                  standGuardWasDown = guardDown;
               }
            }

            boolean vampireSkillInputEligible = !standPowerOwnsCombatInput
               && VampireClientData.isVampire()
               && VampireClientData.isCombatMode()
               && canReadGameplayKeys
               && !frozenByForeignTimeStop;
            if (!vampireSkillInputEligible) {
               discardQueuedVampireSkillClicks();
            }

            if (minecraft.screen == null && !sequenceLocked && !inputLocked) {
               while (ModKeyMappings.VAMPIRE_COMBAT_TOGGLE.consumeClick()) {
                  if (!localAct4V) {
                     ModNetwork.sendToServer(new C2SToggleVampireCombatPacket());
                  }
               }

               if (JCraftHudBridge.isJCraftHudActive()) {
                  updateStandSkillKeys(false, false);
                  updateSpinSkillKeys(false, false);
               } else if (standPowerOwnsCombatInput) {
                  updateSpinSkillKeys(false, true);
                  updateStandSkillKeys(standCombatActive, true);
               } else {
                  updateStandSkillKeys(false, false);
                  if (!SpinClientData.isSpinUser()) {
                     updateSpinSkillKeys(false, false);
                     if (VampireClientData.isVampire() && VampireClientData.isCombatMode()) {
                        sendVampireSkillClicks(ModKeyMappings.POWER_SKILL_1, 1);
                        sendVampireSkillClicks(ModKeyMappings.POWER_SKILL_2, 2);
                        sendVampireSkillClicks(ModKeyMappings.POWER_SKILL_3, 3);
                        sendVampireSkillClicks(ModKeyMappings.POWER_SKILL_4, 4);
                        sendVampireSkillClicks(ModKeyMappings.POWER_SKILL_5, 5);
                     }
                  } else {
                     updateSpinSkillKeys(spinCombatActive && canReadGameplayKeys && !frozenByForeignTimeStop, true);
                  }
               }
            } else {
               if (!frozenByForeignTimeStop) {
                  updateStandSkillKeys(false, true);
                  updateSpinSkillKeys(false, true);
               } else {
                  updateFrozenAct4NailBarrage(minecraft, sequenceLocked);
               }
            }
         } else {
            resetLocalInputs();
            CombatHudClientState.reset();
            TheWorldClientData.reset();
            TuskAct4VTimeStopClientData.reset();
            TuskClientData.reset();
            TuskHerbalTeaClientState.reset();
            TuskSoundController.reset();
            SpinClientData.reset();
            VampireClientData.reset();
         }
      }
   }

   private static void updateStandBasicAttack(Minecraft minecraft, boolean standCombatActive, boolean canReadGameplayKeys) {
      if (TuskClientLeftClickSupport.isTuskLeftClickNailMode()) {
         standAttackWasDown = false;
      } else {
         boolean attackDown = standCombatActive && canReadGameplayKeys && minecraft.options.keyAttack.isDown();
         if (attackDown && !standAttackWasDown) {
            ModNetwork.sendToServer(new C2SStandAttackPacket());
         }

         standAttackWasDown = attackDown;
      }
   }

   private static void updateSpinSkillKeys(boolean active, boolean allowPackets) {
      boolean xKeyDown = active && SpinClientData.canUseSkillSlot(2) && ModKeyMappings.POWER_SKILL_2.isDown();
      boolean z = active && SpinClientData.canUseSkillSlot(1) && !xKeyDown && !SpinClientData.isSteelBallAway() && ModKeyMappings.POWER_SKILL_1.isDown();
      boolean c = active && SpinClientData.canUseSkillSlot(3) && ModKeyMappings.POWER_SKILL_3.isDown();
      boolean v = active && SpinClientData.canUseSkillSlot(4) && ModKeyMappings.POWER_SKILL_4.isDown();
      if (allowPackets) {
         if (z != spinChargeWasDown) {
            if (!z) {
               SpinClientData.releaseCharge();
               ModNetwork.sendToServer(new C2SSpinActionPacket((byte)1));
            } else {
               Minecraft minecraft = Minecraft.getInstance();
               boolean hasSteelBall = minecraft.player != null && minecraft.player.getMainHandItem().is((Item)ModItems.STEEL_BALL.get());
               if (hasSteelBall) {
                  SpinClientData.beginCharge();
               }

               ModNetwork.sendToServer(new C2SSpinActionPacket((byte)0));
            }
         }

         if (xKeyDown && !spinThrowWasDown) {
            if (SpinClientData.isSteelBallAway()) {
               SpinClientData.triggerPress(2);
               ModNetwork.sendToServer(new C2SSpinActionPacket((byte)7));
            } else {
               SpinClientData.beginThrow();
               sendSpinActionWithAim((byte)2);
            }
         }

         if (c != spinPrecisionWasDown) {
            SpinClientData.setPrecisionMode(c);
            ModNetwork.sendToServer(new C2SSpinActionPacket((byte)(c ? 3 : 4)));
         }

         if (v != spinGoldenWasDown) {
            if (v) {
               SpinClientData.beginGoldenRectangle();
            } else {
               SpinClientData.releaseGoldenRectangle();
            }

            ModNetwork.sendToServer(new C2SSpinActionPacket((byte)(v ? 5 : 6)));
         }
      }

      spinChargeWasDown = z;
      spinThrowWasDown = xKeyDown;
      spinPrecisionWasDown = c;
      spinGoldenWasDown = v;
   }

   private static void updateStandSkillKeys(boolean active, boolean allowPackets) {
      boolean localTusk = StandClientState.getLocalStand() instanceof TuskStandEntity;
      if (localTusk || hasHeldTuskSkill()) {
         updateTuskSkillKeys(active && localTusk, allowPackets);
         if (localTusk) {
            skill1WasDown = false;
            skill2WasDown = false;
            skill3WasDown = false;
            skill4WasDown = false;
            skill5WasDown = false;
            return;
         }
      }
      if (tuskGoldenChargeWasDown) {
         tuskGoldenChargeWasDown = false;
         if (allowPackets) {
            SpinClientData.releaseGoldenRectangle();
            ModNetwork.sendToServer(new C2SSpinActionPacket((byte)6));
         }
      }

      boolean z = active && ModKeyMappings.POWER_SKILL_1.isDown();
      boolean x = active && ModKeyMappings.POWER_SKILL_2.isDown();
      boolean c = active && ModKeyMappings.POWER_SKILL_3.isDown();
      boolean v = active && ModKeyMappings.POWER_SKILL_4.isDown();
      boolean g = active && ModKeyMappings.POWER_SKILL_5.isDown();
      boolean stoppedTimeKeys = active && TheWorldClientData.isLocalTimeStopOwner();
      if (allowPackets && active) {
         if (z && !skill1WasDown) {
            sendStandTeleportSkill();
         }

         if (stoppedTimeKeys) {
            sendStoppedTimeKnifeTransition(x, skill2WasDown);
            sendHoldTransitions(3, c, skill3WasDown);
            sendHoldTransitions(4, v, skill4WasDown);
            if (TheWorldClientData.isCounterTimeStop()) {
               counterRushResendTicker++;
               if (counterRushResendTicker >= 3) {
                  counterRushResendTicker = 0;
                  if (c && TheWorldClientData.getRushType() == 0) {
                     sendStandSkill(3, (byte)1);
                  } else if (v && TheWorldClientData.getRushType() == 0) {
                     sendStandSkill(4, (byte)1);
                  }
               }
            } else {
               counterRushResendTicker = 0;
            }

            if (g && !skill5WasDown) {
               sendStandSkill(5, (byte)0);
            }
         } else {
            if (x && !skill2WasDown) {
               sendStandSkill(2, (byte)0);
            }

            sendHoldTransitions(3, c, skill3WasDown);
            sendHoldTransitions(4, v, skill4WasDown);
            sendHoldTransitions(5, g, skill5WasDown);
         }
      } else if (allowPackets) {
         if (skill2WasDown && TheWorldClientData.isLocalTimeStopOwner()) {
            sendStoppedTimeKnifeRelease();
         }

         if (skill3WasDown) {
            sendStandSkill(3, (byte)2);
         }

         if (skill4WasDown) {
            sendStandSkill(4, (byte)2);
         }

         if (skill5WasDown && !TheWorldClientData.isLocalTimeStopOwner()) {
            sendStandSkill(5, (byte)2);
         }
      }

      skill1WasDown = z;
      skill2WasDown = x;
      skill3WasDown = c;
      skill4WasDown = v;
      skill5WasDown = g;
   }

   private static void updateTuskSkillKeys(boolean active, boolean allowPackets) {
      if (!TuskHerbalTeaClientState.isLocalActive() && !TuskClientData.isHerbalTeaSkillLocked()) {
         int currentAct = TuskClientData.getCurrentAct();
         boolean localAct4V = TuskAct4VTimeStopClientData.isLocalOwner();
         boolean physicalZDown = ModKeyMappings.POWER_SKILL_1.isDown();
         boolean evolvedFromHeldAct3Z = currentAct == 4 && lastTuskAct == 3 && tuskSkillWasDown[1] && physicalZDown;
         boolean ownerSyncReachedBeforeActSync = currentAct == 3 && localAct4V && tuskSkillWasDown[1] && physicalZDown;
         if (evolvedFromHeldAct3Z || ownerSyncReachedBeforeActSync) {
            act3ZAct4VBridgeInput = true;
            VampireClientData.beginAct4VSkillHudSuppression();
         }

         TuskStandEntity localTuskStand = StandClientState.getLocalStand() instanceof TuskStandEntity tusk ? tusk : null;
         boolean summonLocked = localTuskStand != null ? TuskAct1SummonVfx.isPresentationActive(localTuskStand) : TuskClientData.isSummonSkillLocked();
         boolean act4XLocked = TuskClientData.isAct4XSkillLocked();
         boolean act4VLocked = localAct4V || TuskClientData.isAct4VSkillLocked();
         boolean anyExclusiveLock = summonLocked || act4XLocked || act4VLocked;
         boolean bridgedAct3Z = act3ZAct4VBridgeInput && physicalZDown;
         boolean zDown = active && !act4XLocked && (!summonLocked && !act4VLocked || bridgedAct3Z) && physicalZDown;
         boolean xDown = active && !summonLocked && !act4VLocked && (!act4XLocked || tuskSkillWasDown[2]) && ModKeyMappings.POWER_SKILL_2.isDown();
         boolean cDown = active && !anyExclusiveLock && ModKeyMappings.POWER_SKILL_3.isDown();
         boolean physicalVDown = ModKeyMappings.POWER_SKILL_4.isDown();
         boolean continuingAct4VHold = tuskSkillWasDown[4] && physicalVDown;
         boolean rearmingOwnedAct4VHold = localAct4V && physicalVDown;
         boolean vDown = active
            && currentAct == 4
            && !act4XLocked
            && (!summonLocked && !act4VLocked || continuingAct4VHold || rearmingOwnedAct4VHold)
            && physicalVDown;
         boolean gDown = active && !anyExclusiveLock && ModKeyMappings.POWER_SKILL_5.isDown();
         boolean tuskGoldenV = active
            && currentAct == 1
            && !anyExclusiveLock
            && SpinClientData.isSpinUser()
            && SpinClientData.canUseSkillSlot(4)
            && physicalVDown;
         if (allowPackets) {
            if (tuskGoldenV != tuskGoldenChargeWasDown) {
               if (tuskGoldenV) {
                  SpinClientData.beginGoldenRectangle();
                  ModNetwork.sendToServer(new C2SSpinActionPacket((byte)5));
               } else {
                  SpinClientData.releaseGoldenRectangle();
                  ModNetwork.sendToServer(new C2SSpinActionPacket((byte)6));
               }
            }
            tuskGoldenChargeWasDown = tuskGoldenV;
         } else {
            tuskGoldenChargeWasDown = false;
         }
         boolean swapAct3XAndC = currentAct == 3;
         boolean[] down = new boolean[]{false, zDown, swapAct3XAndC ? cDown : xDown, swapAct3XAndC ? xDown : cDown, vDown, gDown};
         if (allowPackets) {
            for (int slot = 1; slot <= 4; slot++) {
               if (down[slot] != tuskSkillWasDown[slot]) {
                  if (down[slot]) {
                     TuskClientData.triggerPress(slot);
                     if (slot == 4 && currentAct == 4) {
                        VampireClientData.beginAct4VSkillHudSuppression();
                     }
                  }

                  sendTuskSkillWithAim(slot, (byte)(down[slot] ? 0 : 1));
               }
            }

            if (down[5] && !tuskSkillWasDown[5] && !anyExclusiveLock) {
               TuskClientData.triggerPress(5);
               ModNetwork.sendToServer(new C2STuskSkillPacket(5, (byte)2));
            }

            Minecraft minecraft = Minecraft.getInstance();
            boolean wormholeActive = minecraft.player != null
               && (TuskWormholeClientState.isActive(minecraft.player) || TuskWormholeClientState.isAct3HandWormholeActive(minecraft.player));
            boolean aimingSkillHeld = down[1] || down[2] || down[3] || down[4] || wormholeActive;
            if (active && aimingSkillHeld) {
               int updateInterval = down[4] ? 1 : 2;
               if (++tuskAimUpdateTicker >= updateInterval) {
                  tuskAimUpdateTicker = 0;
                  sendTuskSkillWithAim(0, (byte)3);
               }
            } else {
               tuskAimUpdateTicker = 0;
            }
         }

         boolean releasedBridgedAct3Z = act3ZAct4VBridgeInput && tuskSkillWasDown[1] && !physicalZDown;
         System.arraycopy(down, 0, tuskSkillWasDown, 0, down.length);
         if (releasedBridgedAct3Z) {
            act3ZAct4VBridgeInput = false;
         }

         lastTuskAct = currentAct;
      } else {
         Arrays.fill(tuskSkillWasDown, false);
         tuskAimUpdateTicker = 0;
         if (tuskGoldenChargeWasDown) {
            tuskGoldenChargeWasDown = false;
            if (allowPackets) {
               SpinClientData.releaseGoldenRectangle();
               ModNetwork.sendToServer(new C2SSpinActionPacket((byte)6));
            }
         }
      }
   }

   private static void sendSpinActionWithAim(byte action) {
      ClientInputHandler.AimRay ray = currentCameraAimRay();
      if (ray == null) {
         ModNetwork.sendToServer(new C2SSpinActionPacket(action));
      } else {
         ModNetwork.sendToServer(new C2SSpinActionPacket(action, ray.start(), ray.direction()));
      }
   }

   public static void sendTuskSkillWithAim(int slot, byte action) {
      Minecraft minecraft = Minecraft.getInstance();
      ClientInputHandler.AimRay ray = currentTuskAimRay();
      if (ray == null) {
         ModNetwork.sendToServer(new C2STuskSkillPacket(slot, action));
      } else {
         TuskAct1PalmAnchor.Palms palms;
         if (minecraft.player == null) {
            palms = null;
         } else if (action == 1) {
            palms = TuskAct1PalmAnchor.freezeForRelease(minecraft.player);
         } else {
            palms = TuskAct1PalmAnchor.getFresh(minecraft.player);
         }

         ModNetwork.sendToServer(
            palms == null
               ? new C2STuskSkillPacket(
                  slot,
                  action,
                  ray.start(),
                  ray.direction(),
                  null,
                  null,
                  null,
                  null,
                  null,
                  null,
                  minecraft.player == null ? 0.0F : minecraft.player.input.forwardImpulse,
                  minecraft.player == null ? 0.0F : minecraft.player.input.leftImpulse
               )
               : new C2STuskSkillPacket(
                  slot,
                  action,
                  ray.start(),
                  ray.direction(),
                  palms.right(),
                  palms.left(),
                  palms.rightArmMidpoint(),
                  palms.rightArmMidpointNormal(),
                  palms.leftArmMidpoint(),
                  palms.leftArmMidpointNormal(),
                  palms.rightHead(),
                  palms.rightHeadNormal(),
                  palms.leftHead(),
                  palms.leftHeadNormal(),
                  minecraft.player == null ? 0.0F : minecraft.player.input.forwardImpulse,
                  minecraft.player == null ? 0.0F : minecraft.player.input.leftImpulse
               )
         );
      }
   }

   private static ClientInputHandler.AimRay currentCameraAimRay() {
      Minecraft minecraft = Minecraft.getInstance();
      Camera camera = minecraft.gameRenderer.getMainCamera();
      if (camera != null && camera.isInitialized()) {
         Vector3f look = camera.getLookVector();
         Vec3 direction = new Vec3((double)look.x(), (double)look.y(), (double)look.z());
         if (direction.lengthSqr() < 1.0E-6) {
            if (minecraft.player == null) {
               return null;
            }

            direction = minecraft.player.getViewVector(1.0F);
         }

         return new ClientInputHandler.AimRay(camera.getPosition(), direction.normalize());
      } else {
         return null;
      }
   }

   private static ClientInputHandler.AimRay currentTuskAimRay() {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.player != null && TuskAct4VTimeStopClientData.isLocalOwner() && TuskAct4VIntroCutsceneCamera.isActive()) {
         float yaw = minecraft.player.getYRot();
         float pitch = minecraft.player.getXRot();
         Vec3 start = CombatShoulderCamera.computeCameraTargetForView(minecraft, yaw, pitch, minecraft.getFrameTime());
         Vec3 direction = Vec3.directionFromRotation(pitch, yaw);
         if (start != null && direction.lengthSqr() > 1.0E-6) {
            return new ClientInputHandler.AimRay(start, direction.normalize());
         }
      }

      return currentCameraAimRay();
   }

   private static boolean hasHeldTuskSkill() {
      for (int slot = 1; slot <= 5; slot++) {
         if (tuskSkillWasDown[slot]) {
            return true;
         }
      }

      return false;
   }

   private static void sendHoldTransitions(int slot, boolean down, boolean wasDown) {
      if (down != wasDown) {
         sendStandSkill(slot, (byte)(down ? 1 : 2));
      }
   }

   private static void sendStoppedTimeKnifeTransition(boolean down, boolean wasDown) {
      if (down != wasDown) {
         if (down) {
            sendStandSkill(2, (byte)1);
         } else {
            sendStoppedTimeKnifeRelease();
         }
      }
   }

   private static void sendStoppedTimeKnifeRelease() {
      Minecraft minecraft = Minecraft.getInstance();
      Camera camera = minecraft.gameRenderer.getMainCamera();
      if (camera != null && camera.isInitialized()) {
         Vector3f look = camera.getLookVector();
         Vec3 direction = new Vec3((double)look.x(), (double)look.y(), (double)look.z());
         if (direction.lengthSqr() < 1.0E-6) {
            direction = minecraft.player == null ? new Vec3(0.0, 0.0, 1.0) : minecraft.player.getViewVector(1.0F);
         }

         TheWorldClientData.stopSkillHold(2);
         ModNetwork.sendToServer(new C2STheWorldSkillPacket(2, (byte)2, camera.getPosition(), direction.normalize(), -1));
      } else {
         sendStandSkill(2, (byte)2);
      }
   }

   private static void sendStandTeleportSkill() {
      Minecraft minecraft = Minecraft.getInstance();
      Camera camera = minecraft.gameRenderer.getMainCamera();
      if (camera != null && camera.isInitialized()) {
         Vector3f look = camera.getLookVector();
         Vec3 direction = new Vec3((double)look.x(), (double)look.y(), (double)look.z());
         if (direction.lengthSqr() < 1.0E-6) {
            direction = minecraft.player == null ? new Vec3(0.0, 0.0, 1.0) : minecraft.player.getViewVector(1.0F);
         }

         Vec3 start = camera.getPosition();
         Vec3 normalizedDirection = direction.normalize();
         int aimedEntityId = findTeleportCrosshairEntityId(minecraft, start, normalizedDirection);
         TheWorldClientData.triggerSkillPress(1);
         ModNetwork.sendToServer(new C2STheWorldSkillPacket(1, (byte)0, start, normalizedDirection, aimedEntityId));
      } else {
         sendStandSkill(1, (byte)0);
      }
   }

   private static int findTeleportCrosshairEntityId(Minecraft minecraft, Vec3 start, Vec3 direction) {
      if (minecraft.player != null && minecraft.level != null) {
         Vec3 end = start.add(direction.scale(54.0));
         BlockHitResult blockHit = minecraft.level.clip(new ClipContext(start, end, Block.COLLIDER, Fluid.NONE, minecraft.player));
         double maximumDistanceSqr = blockHit.getType() == Type.MISS ? 2916.0 : start.distanceToSqr(blockHit.getLocation());
         AABB search = new AABB(start, end).inflate(1.25);
         LivingEntity closest = null;
         double closestDistanceSqr = maximumDistanceSqr;

         for (LivingEntity candidate : minecraft.level
            .getEntitiesOfClass(
               LivingEntity.class,
               search,
               living -> living != minecraft.player
                     && living.isAlive()
                     && !living.isSpectator()
                     && (!(living instanceof AbstractStandEntity stand) || !stand.getOwnerUuid().map(minecraft.player.getUUID()::equals).orElse(false))
            )) {
            AABB hitbox = candidate.getBoundingBox().inflate(0.075);
            Optional<Vec3> intersection = hitbox.clip(start, end);
            double distanceSqr;
            if (hitbox.contains(start)) {
               distanceSqr = 0.0;
            } else {
               if (!intersection.isPresent()) {
                  continue;
               }

               distanceSqr = start.distanceToSqr(intersection.get());
            }

            if (distanceSqr <= closestDistanceSqr) {
               closestDistanceSqr = distanceSqr;
               closest = candidate;
            }
         }

         return closest == null ? -1 : closest.getId();
      } else {
         return -1;
      }
   }

   private static void sendStandSkill(int slot, byte action) {
      if (action == 1) {
         TheWorldClientData.startSkillHold(slot);
      } else if (action == 2) {
         TheWorldClientData.stopSkillHold(slot);
      } else {
         TheWorldClientData.triggerSkillPress(slot);
      }

      ModNetwork.sendToServer(new C2STheWorldSkillPacket(slot, action));
   }

   private static void discardQueuedVampireSkillClicks() {
      discardClicks(ModKeyMappings.POWER_SKILL_1);
      discardClicks(ModKeyMappings.POWER_SKILL_2);
      discardClicks(ModKeyMappings.POWER_SKILL_3);
      discardClicks(ModKeyMappings.POWER_SKILL_4);
      discardClicks(ModKeyMappings.POWER_SKILL_5);
   }

   private static void discardClicks(KeyMapping keyMapping) {
      while (keyMapping.consumeClick()) {
      }
   }

   private static void sendVampireSkillClicks(KeyMapping keyMapping, int slot) {
      while (keyMapping.consumeClick()) {
         VampireClientData.triggerSkillPress(slot);
         ModNetwork.sendToServer(new C2SVampireSkillCastPacket(slot));
      }
   }

   private static void lockVanillaGameplayKeys(Minecraft minecraft) {
      lockVanillaMovementKeys(minecraft);
      minecraft.options.keyAttack.setDown(false);
      minecraft.options.keyUse.setDown(false);
   }

   private static void lockVanillaMovementKeys(Minecraft minecraft) {
      minecraft.options.keyUp.setDown(false);
      minecraft.options.keyDown.setDown(false);
      minecraft.options.keyLeft.setDown(false);
      minecraft.options.keyRight.setDown(false);
      minecraft.options.keyJump.setDown(false);
      minecraft.options.keySprint.setDown(false);
      minecraft.options.keyShift.setDown(false);
   }

   private static boolean isLocalTuskActionLocked() {
      if (!TuskHerbalTeaClientState.isLocalActive()
         && !TuskClientData.isHerbalTeaSkillLocked()
         && !TuskAct4VTimeStopClientData.isLocalOwner()
         && !TuskClientData.isAct4XSkillLocked()
         && !TuskClientData.isAct4VSkillLocked()) {
         return StandClientState.getLocalStand() instanceof TuskStandEntity tusk
            ? TuskAct1SummonVfx.isPresentationActive(tusk)
            : TuskClientData.isSummonSkillLocked();
      } else {
         return true;
      }
   }

   private static void resetLocalInputs() {
      standGuardWasDown = false;
      standAttackWasDown = false;
      skill1WasDown = false;
      skill2WasDown = false;
      skill3WasDown = false;
      skill4WasDown = false;
      skill5WasDown = false;
      spinChargeWasDown = false;
      spinThrowWasDown = false;
      spinPrecisionWasDown = false;
      spinGoldenWasDown = false;
      tuskGoldenChargeWasDown = false;
      Arrays.fill(tuskSkillWasDown, false);
      act3ZAct4VBridgeInput = false;
      lastTuskAct = -1;
      tuskAimUpdateTicker = 0;
      pendingStandSummonInputTicks = 0;
      counterTimeStopWasActive = false;
      counterRushResendTicker = 0;
   }

   @SubscribeEvent(
      priority = EventPriority.HIGHEST
   )
   public static void onAttackInput(InteractionKeyMappingTriggered event) {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.player != null && minecraft.level != null && minecraft.screen == null) {
         if (StoneMaskUseSequence.isActive()
            || StandArrowUseSequence.isActive()
            || VampireWeakUltimateClientEffects.isLocalInputLocked()
            || TuskAct4VHitClientState.isLocalSequenceActorLocked()
            || TuskHerbalTeaClientState.isLocalActive()
            || TheWorldClientData.isInputLocked()
            || TuskAct4VTimeStopClientData.isLocalOwner()) {
            cancelAttack(event);
         } else if (event.isAttack()) {
            if (TuskClientLeftClickSupport.handleAttackInput(event)) {
               standAttackWasDown = true;
            } else if (!StandClientState.hasLocalStand() && pendingStandSummonInputTicks <= 0) {
               if (VampireClientData.shouldInterceptAttack()) {
                  cancelAttack(event);
                  ModNetwork.sendToServer(new C2SVampireBasicAttackPacket());
               }
            } else {
               if (VampireClientData.isCombatMode()) {
                  cancelAttack(event);
                  if (!standAttackWasDown) {
                     ModNetwork.sendToServer(new C2SStandAttackPacket());
                  }

                  standAttackWasDown = true;
               }
            }
         }
      }
   }

   private static void cancelAttack(InteractionKeyMappingTriggered event) {
      event.setSwingHand(false);
      if (event.isCancelable()) {
         event.setCanceled(true);
      }
   }

   private static void updateFrozenAct4NailBarrage(Minecraft var0, boolean var1) {
      boolean var2 = TuskTimeStopHitClientSupport.canPressAct4NailBarrageInTimeStop(var0, var1);
      boolean var3 = tuskSkillWasDown[2];
      boolean var4 = var2 && (!TuskClientData.isAct4XSkillLocked() || var3) && ModKeyMappings.POWER_SKILL_2.isDown();
      if (var4 != var3) {
         if (var4) {
            TuskClientData.triggerPress(2);
         }

         sendTuskSkillWithAim(2, (byte)(var4 ? 0 : 1));
         tuskSkillWasDown[2] = var4;
      }

      if (var2) {
         if (var4 && ++tuskAimUpdateTicker >= 2) {
            tuskAimUpdateTicker = 0;
            sendTuskSkillWithAim(0, (byte)3);
         }
      } else {
         tuskAimUpdateTicker = 0;
      }
   }

   private static record AimRay(Vec3 start, Vec3 direction) {
   }
}
