package com.jojo.mod.stand.tusk;

import com.jojo.mod.cinematic.RaceCinematicManager;
import com.jojo.mod.combat.CombatModeData;
import com.jojo.mod.combat.CombatTargetRules;
import com.jojo.mod.combat.ServerPlayerMovementLock;
import com.jojo.mod.entity.TuskRotationHoleEntity;
import com.jojo.mod.entity.projectile.TuskNailProjectile;
import com.jojo.mod.network.ModNetwork;
import com.jojo.mod.spin.SpinDamageSources;
import com.jojo.mod.spin.SpinData;
import com.jojo.mod.spin.SpinHorseController;
import com.jojo.mod.spin.SpinManager;
import com.jojo.mod.spin.SpinRuntime;
import com.jojo.mod.stand.StandActionState;
import com.jojo.mod.stand.StandManager;
import com.jojo.mod.stand.StandType;
import com.jojo.mod.stand.entity.AbstractStandEntity;
import com.jojo.mod.stand.entity.TuskStandEntity;
import com.jojo.mod.stand.mining.StandBarrageMiningSystem;
import com.jojo.mod.stand.theworld.TheWorldCombatHandler;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.arna.jcraft.api.component.entity.CommonTimeStopComponent;
import net.arna.jcraft.platform.JComponentPlatformUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import net.minecraft.world.phys.shapes.VoxelShape;

public final class TuskCombatHandler {
   private static final int WORMHOLE_NONE = 0;
   private static final int WORMHOLE_READY = 1;
   private static final int WORMHOLE_DOING = 2;
   private static final int WORMHOLE_EXIT = 3;
   private static final int ACT3_HEAD_SHOT_TICK = 30;
   private static final int ACT3_HIDE_TICK = 54;
   public static double ACT4_V_PLAYER_FORWARD_FROM_HORSE = 3.25;
   public static double ACT4_V_PLAYER_RIGHT_FROM_HORSE = 0.0;
   public static double ACT4_V_PLAYER_UP_FROM_RIDER = 0.55;
   public static int ACT4_V_DASH_TICKS = 10;
   public static Vec3 ACT4_V_DESCENT_VECTOR = new Vec3(0.0, -0.006, 0.0);
   public static int ACT4_V_STAND_REVEAL_TICK = 16;
   public static int ACT4_V_INTRO_TICKS = 40;
   public static int ACT4_V_AIM_AUTO_FIRE_TICKS = 100;
   public static int ACT4_V_RELEASE_POSITION_LOCK_TICKS = 4;
   public static double ACT4_V_RELEASE_INITIAL_FALL_SPEED = -0.045;
   public static int ACT4_V_HIT_ENEMY_INTRO_TICKS = 74;
   public static int ACT4_V_HIT_ENEMY_SNAP_TICK = 20;
   public static int ACT4_V_HIT_ENEMY_SHATTER_TICK = 48;
   public static int ACT4_V_HIT_PLAYER_INTRO_START_TICK = 74;
   public static int ACT4_V_HIT_PLAYER_CLOSEUP_ARRIVE_TICK = 92;
   public static int ACT4_V_HIT_INTRO_FIRE_TICK = 136;
   public static int ACT4_V_HIT_INTRO_NAIL_IMPACT_TICK = 164;
   public static int ACT4_V_HIT_EMERGENCE_START_TICK = 186;
   public static int ACT4_V_HIT_STEP_IN_START_TICK = 232;
   public static int ACT4_V_HIT_STEP_IN_PLANT_TICK = 248;
   public static int ACT4_V_HIT_NANI_START_TICK = 253;
   public static double ACT4_V_HIT_STEP_FORWARD_DISTANCE = 0.90;
   public static int ACT4_V_HIT_BARRAGE_START_TICK = 276;
   public static int ACT4_V_HIT_VFX_START_TICK = 276;
   public static int ACT4_V_HIT_PLAYER_CAMERA_TICK = 455;
   public static int ACT4_V_HIT_SKY_CAMERA_TICK = 635;
   public static int ACT4_V_HIT_END_TICK = 803;
   public static int ACT4_V_HIT_EXECUTION_TICKS = 0;
   public static float ACT4_V_HIT_EXECUTION_ROTATIONS = 14.0F;
   public static int ACT4_V_HIT_EXECUTION_END_TICK = ACT4_V_HIT_END_TICK + ACT4_V_HIT_EXECUTION_TICKS;
   public static int ACT4_V_FALL_DAMAGE_IMMUNITY_TICKS = 1050;
   public static float ACT4_V_HIT_DAMAGE_PER_TICK = 0.35F;
   public static float ACT4_V_HIT_NONLETHAL_MIN_HEALTH = 4.0F;
   public static double ACT4_V_HIT_HOLE_FORWARD = 2.75;
   public static double ACT4_V_HIT_STAND_BURIED_DEPTH = 1.45;
   public static double ACT4_V_HIT_MIN_OWNER_DISTANCE = 6.8;
   private static final Map<UUID, UUID> ACT4_V_SEQUENCE_VICTIMS = new HashMap<>();

   private TuskCombatHandler() {
   }

   public static byte getSkillLockState(ServerPlayer player) {
      return player != null && StandManager.getStandType(player).orElse(null) == StandType.TUSK ? getSkillLockState(player, TuskRuntime.state(player)) : 0;
   }

   public static boolean isSkillInputLocked(ServerPlayer player) {
      return getSkillLockState(player) != 0;
   }

   private static byte getSkillLockState(ServerPlayer player, TuskRuntime.State runtime) {
      if (runtime.herbalTeaActive) {
         return 4;
      } else if (isAct4VActionActive(player, runtime)) {
         return 3;
      } else if (isAct4XActionActive(player, runtime)) {
         return 2;
      } else {
         if (StandManager.findOwnedStand(player) instanceof TuskStandEntity tusk && tusk.isSummonPresentationActive()) {
            return 1;
         }

         return 0;
      }
   }

   private static boolean isAct4XActionActive(ServerPlayer player, TuskRuntime.State runtime) {
      return runtime.act4RemoteRushArmed
         || runtime.act4RemoteRushProjectile != null
         || runtime.act4RemoteRushHole != null
         || isAct4RemoteRushShotActive(player, runtime)
         || runtime.remoteRushTarget != null
         || runtime.rushTicks > 0;
   }

   private static boolean isAct4VActionActive(ServerPlayer player, TuskRuntime.State runtime) {
      return runtime.act4VActive
         || runtime.act4VRemoteRushArmed
         || runtime.act4VRemoteRushProjectile != null
         || runtime.act4VRemoteRushHole != null
         || isAct4VRemoteRushShotActive(player, runtime)
         || runtime.act4VRemoteRushTarget != null
         || runtime.act4VRushTicks > 0
         || runtime.act4VHitSequenceActive;
   }

   private static void clearBlockedStop(TuskRuntime.State runtime, int slot, byte action) {
      if (action == 1 && slot >= 1 && slot < runtime.held.length) {
         runtime.held[slot] = false;
         if (slot == 1 && runtime.act3ZAct4VBridge) {
            runtime.act3ZAct4VBridge = false;
         }
      }
   }

   private static void keepOnlyHeldSlots(TuskRuntime.State runtime, int first, int second) {
      for (int slot = 1; slot < runtime.held.length; slot++) {
         if (slot != first && slot != second) {
            runtime.held[slot] = false;
         }
      }
   }

   public static void handleSkill(
      ServerPlayer player,
      int slot,
      byte action,
      Vec3 requestedAimStart,
      Vec3 requestedAimDirection,
      Vec3 requestedRightPalm,
      Vec3 requestedLeftPalm,
      Vec3 requestedRightArmMidpoint,
      Vec3 requestedRightArmMidpointNormal,
      Vec3 requestedLeftArmMidpoint,
      Vec3 requestedLeftArmMidpointNormal,
      Vec3 requestedRightHead,
      Vec3 requestedRightHeadNormal,
      Vec3 requestedLeftHead,
      Vec3 requestedLeftHeadNormal,
      float requestedForwardInput,
      float requestedLeftInput
   ) {
      if (isUsableTusk(player)) {
         if (action == 3) {
            if (CombatModeData.isCombatMode(player)) {
               TuskRuntime.State runtime = TuskRuntime.state(player);
               updateAimRay(player, runtime, requestedAimStart, requestedAimDirection);
               updateWormholeMovementInput(runtime, requestedForwardInput, requestedLeftInput);
               updateAct1PalmAnchors(player, runtime, requestedRightPalm, requestedLeftPalm);
               updateAct3ArmMidpointAnchors(
                  player, runtime, requestedRightArmMidpoint, requestedRightArmMidpointNormal, requestedLeftArmMidpoint, requestedLeftArmMidpointNormal
               );
               updateAct3HeadAnchors(player, runtime, requestedRightHead, requestedRightHeadNormal, requestedLeftHead, requestedLeftHeadNormal);
            }
         } else if (slot == 0 && action == 2) {
            handleLeftClickNail(player, requestedAimStart, requestedAimDirection);
         } else if (slot >= 1 && slot <= 5) {
            if (action == 0 || action == 1 || action == 2) {
               TuskRuntime.State runtime = TuskRuntime.state(player);
               byte skillLock = getSkillLockState(player, runtime);
               if (skillLock == 4) {
                  clearBlockedStop(runtime, slot, action);
               } else if (skillLock == 1) {
                  clearBlockedStop(runtime, slot, action);
               } else {
                  if (skillLock == 2) {
                     boolean releasingOwnedX = slot == 2 && action == 1 && runtime.held[2];
                     if (!releasingOwnedX) {
                        clearBlockedStop(runtime, slot, action);
                        return;
                     }
                  }

                  if (skillLock == 3) {
                     boolean liveVHold = runtime.act4VActive && slot == 4;
                     boolean bridgedZStop = runtime.act3ZAct4VBridge && slot == 1 && action == 1;
                     if (!liveVHold && !bridgedZStop) {
                        clearBlockedStop(runtime, slot, action);
                        return;
                     }
                  }

                  if (runtime.wormholePhase == 0 || slot == 2) {
                     if (!runtime.act3HandWormholeActive || slot == 3) {
                        if (slot != 5) {
                           if (CombatModeData.isCombatMode(player)) {
                              updateAimRay(player, runtime, requestedAimStart, requestedAimDirection);
                              updateWormholeMovementInput(runtime, requestedForwardInput, requestedLeftInput);
                              updateAct1PalmAnchors(player, runtime, requestedRightPalm, requestedLeftPalm);
                              updateAct3ArmMidpointAnchors(
                                 player,
                                 runtime,
                                 requestedRightArmMidpoint,
                                 requestedRightArmMidpointNormal,
                                 requestedLeftArmMidpoint,
                                 requestedLeftArmMidpointNormal
                              );
                              updateAct3HeadAnchors(player, runtime, requestedRightHead, requestedRightHeadNormal, requestedLeftHead, requestedLeftHeadNormal);
                              int act = TuskData.getCurrentAct(player);
                              if (action == 2) {
                                 handleStart(player, runtime, act, slot);
                                 handleStop(player, runtime, act, slot);
                              } else {
                                 boolean start = action == 0;
                                 if (slot == 4 && start && runtime.act4VActive) {
                                    runtime.act4VExplicitVInputSeen = true;
                                    runtime.act4VReleaseQueued = false;
                                    runtime.held[4] = true;
                                 } else if (runtime.held[slot] != start) {
                                    runtime.held[slot] = start;
                                    if (start) {
                                       handleStart(player, runtime, act, slot);
                                    } else {
                                       handleStop(player, runtime, act, slot);
                                    }
                                 }
                              }
                           }
                        } else {
                           if (action == 2 || action == 0) {
                              TuskManager.cycleAct(player);
                           }
                        }
                     }
                  }
               }
            }
         }
      }
   }

   public static void tickPlayer(ServerPlayer player) {
      TuskRuntime.State runtime = TuskRuntime.state(player);
      recoverPersistedTuskGravity(player, runtime);
      StandBarrageMiningSystem.tickSavedCracks(player);
      if (runtime.act4VFallDamageImmunityTicks > 0) {
         runtime.act4VFallDamageImmunityTicks--;
      }

      tickAct4VReleasePositionLock(player, runtime);
      if (runtime.act4VHitSequenceActive) {
         tickAct4VRemoteRush(player, runtime);
      } else {
         if (runtime.act4BarrageCooldownTicks > 0) {
            runtime.act4BarrageCooldownTicks--;
         }

         if (runtime.act4RemoteRushCooldownTicks > 0) {
            runtime.act4RemoteRushCooldownTicks--;
         }

         boolean usableTusk = isUsableTusk(player);
         int act = TuskData.getCurrentAct(player);
         boolean combatMode = CombatModeData.isCombatMode(player);
         tickWormholeTravel(player, runtime, act, usableTusk, combatMode);
         tickAct3HandWormhole(player, runtime, act, usableTusk, combatMode);
         if (!usableTusk) {
            cancelAct4V(player, runtime, true);
            cancelAct4VRemoteRush(player, runtime);
            stopAct4Barrage(player, runtime, false);
            cancelAct4RemoteRush(player, runtime);
            runtime.held[3] = false;
            cancelAct1AttackStates(player, runtime, false, true);
            cancelAct2States(player, runtime, true);
            cancelAct3PrimaryAim(player, runtime, true);
            finishAct3HandWormhole(player, runtime, true);
            cancelNailGlide(player, runtime, false);
         } else {
            tickNailSkillCooldowns(player, runtime);
            if (act != 1 || !combatMode) {
               cancelAct1AttackStates(player, runtime, false, !combatMode);
            }

            if (act != 2 || !combatMode) {
               cancelAct2States(player, runtime, !combatMode);
            }

            if (act != 3 || !combatMode) {
               cancelAct3PrimaryAim(player, runtime, !combatMode);
               finishAct3HandWormhole(player, runtime, true);
            }

            if (act != 1 && act != 2 || !combatMode) {
               cancelNailGlide(player, runtime, false);
            }

            if (act != 4 || !combatMode) {
               cancelAct4V(player, runtime, true);
               cancelAct4VRemoteRush(player, runtime);
               stopAct4Barrage(player, runtime, false);
               cancelAct4RemoteRush(player, runtime);
               runtime.held[4] = false;
            }

            tickAct1Volley(player, runtime, act);
            tickAct2Volley(player, runtime, act);
            faceSharedNailAim(player, runtime, act);
            limitSharedNailAimMovement(player, runtime, act);
            tickNailGlide(player, runtime, act);
            tickArmAnimation(player, runtime, act);
            tickAct4V(player, runtime, act, combatMode);
            tickRemoteRush(player, runtime);
            tickAct4VRemoteRush(player, runtime);
            tickAct4Barrage(player, runtime, act, combatMode);
         }
      }
   }

   private static void recoverPersistedTuskGravity(ServerPlayer player, TuskRuntime.State runtime) {
      if (!runtime.staleGravityRecoveryChecked) {
         runtime.staleGravityRecoveryChecked = true;
         boolean tuskOwnsGravity = runtime.act1GlideActive || runtime.wormholePhase != 0 || runtime.act4VActive;
         if (!tuskOwnsGravity && player.isNoGravity() && !player.isSpectator() && !player.getAbilities().flying) {
            player.setNoGravity(false);
            Vec3 movement = player.getDeltaMovement();
            player.setDeltaMovement(movement.x, Math.min(0.0, movement.y), movement.z);
            player.fallDistance = 0.0F;
            player.hurtMarked = true;
         }
      }
   }

   private static void handleStart(ServerPlayer player, TuskRuntime.State runtime, int act, int slot) {
      if (act == 1) {
         if (slot == 1) {
            beginAct1PrimaryAim(player, runtime);
            return;
         }

         if (slot == 2) {
            beginAct1Volley(player, runtime);
            return;
         }

         if (slot == 3) {
            beginAct1Glide(player, runtime);
            return;
         }
      }

      if (act == 2) {
         if (slot == 1) {
            beginAct2PrimaryAim(player, runtime);
         } else if (slot == 2) {
            beginAct2Volley(player, runtime);
         } else if (slot == 3) {
            beginAct1Glide(player, runtime);
         }
      } else if (act == 3 && slot == 1) {
         if (!tryBeginAct3CompleteSpinV(player, runtime)) {
            beginAct3PrimaryAim(player, runtime);
         }
      } else if (act == 3 && slot == 3) {
         beginAct3HandWormhole(player, runtime);
      } else if (act == 4 && slot == 2) {
         beginAct4RemoteRushMarker(player, runtime);
      } else if (act == 4 && slot == 4) {
         if (runtime.act4VActive) {
            runtime.act4VReleaseQueued = false;
         } else {
            beginAct4V(player, runtime);
         }
      } else if (usesSharedZArmAnimation(act, slot)) {
         if (TuskData.getTotalNails(player) > 0) {
            playAct1AimAnimation(player);
         }
      } else if (slot == 2 && act == 3) {
         beginWormholeTravel(player, runtime);
      } else if (slot == 3 && act == 4) {
         beginAct4Barrage(player, runtime);
      }
   }

   private static void handleStop(ServerPlayer player, TuskRuntime.State runtime, int act, int slot) {
      if (slot == 1 && runtime.act3ZAct4VBridge) {
         runtime.act3ZAct4VBridge = false;
         if (runtime.act4VActive) {
            runtime.held[4] = false;
            requestAct4VRelease(player, runtime);
         }
      } else {
         if (act == 1) {
            if (slot == 1) {
               releaseAct1Primary(player, runtime);
               return;
            }

            if (slot == 2) {
               endAct1Volley(player, runtime, true);
               return;
            }

            if (slot == 3) {
               endAct1Glide(player, runtime, true);
               return;
            }
         }

         if (act == 2) {
            if (slot == 1) {
               releaseAct2Primary(player, runtime);
            } else if (slot == 2) {
               endAct2Volley(player, runtime);
            } else if (slot == 3) {
               endAct1Glide(player, runtime, true);
            }
         } else if (act == 3 && slot == 1) {
            releaseAct3Primary(player, runtime);
         } else if (act == 3 && slot == 3) {
            releaseAct3HandWormhole(player, runtime);
         } else if (act == 4 && slot == 4) {
            requestAct4VRelease(player, runtime);
         } else {
            switch (slot) {
               case 1:
                  firePrimaryNail(player, act);
                  break;
               case 2:
                  if (act == 3) {
                     requestEndWormholeTravel(player, runtime);
                  } else if (act == 4) {
                     releaseAct4RemoteRushMarker(player, runtime);
                  } else {
                     fireNail(player, act, 3, 4.0F, false, 1);
                  }
                  break;
               case 3:
                  if (act == 4) {
                     stopAct4Barrage(player, runtime, true);
                  }
            }

            if (usesSharedZArmAnimation(act, slot) && runtime.armAnimationRestoreTicks <= 0) {
               stopAct1ArmAnimation(player);
            }
         }
      }
   }

   private static boolean firePrimaryNail(ServerPlayer player, int act) {
      int projectileAct = act;
      int mode = act >= 2 ? 1 : 0;
      float damage = act >= 2 ? 15.0F : 4.0F;
      boolean goldenRectangleMax = SpinRuntime.state(player).isGoldenRectangleReady() || SpinData.getSpinGauge(player) >= 900;
      boolean lesson4PassUnlocked = SpinData.hasCompletedLesson(player, 4)
         || SpinData.getCompletedLessons(player) >= 2 && SpinData.hasObservedSunflower(player) && SpinData.hasObservedNautilus(player);
      boolean consumeGoldenRectangle = act == 1 && lesson4PassUnlocked && goldenRectangleMax;
      if (consumeGoldenRectangle) {
         if (TuskData.getUnlockedAct(player) < 2) {
            boolean mountedOnHorse = player.getVehicle() instanceof Horse horse && horse.getControllingPassenger() == player;
            boolean horseMoving = mountedOnHorse && (
               ((Horse)player.getVehicle()).getDeltaMovement().horizontalDistanceSqr() > 0.0012
                  || Math.abs(SpinRuntime.state(player).getSmoothedHorseSpeed()) > 0.04
                  || SpinHorseController.isNaturalSpinSprintActive(player)
            );
            if (mountedOnHorse && horseMoving && !RaceCinematicManager.isInCinematic(player)) {
               if (!SpinData.hasCompletedLesson(player, 4)) {
                  SpinManager.completeLesson(player, 4);
               }
               RaceCinematicManager.startTuskAct2EvolutionCinematic(player, false);
               return true;
            }
            if (!mountedOnHorse || !horseMoving) {
               consumeGoldenRectangle = false;
            }
         } else if (!SpinData.hasCompletedLesson(player, 4)) {
            consumeGoldenRectangle = false;
         }
         if (consumeGoldenRectangle) {
            projectileAct = 2;
            mode = 1;
            damage = 15.0F;
         }
      }

      boolean fired = fireNail(player, projectileAct, mode, damage, false, 1);
      if (fired && consumeGoldenRectangle) {
         TuskSoundManager.playAct2NailCue(player);
         SpinManager.consumePreparedSpin(player);
         TuskRuntime.State runtime = TuskRuntime.state(player);
         runtime.act2PrimaryCooldownEndTick = player.serverLevel().getGameTime() + 20L;
         runtime.act2PrimaryCooldownTicks = 20;
         TuskManager.unlockAndSelectAct2(player);
      }

      return fired;
   }

   public static boolean fireCinematicAct2EvolutionNail(ServerPlayer player, Vec3 forwardDir) {
      if (player == null) {
         return false;
      }
      Vec3 dir = forwardDir != null && forwardDir.lengthSqr() > 1.0E-5
         ? new Vec3(forwardDir.x, 0.0, forwardDir.z).normalize()
         : player.getLookAngle().normalize();
      Vec3 horiz = new Vec3(dir.x, 0.0, dir.z);
      Vec3 horizNorm = horiz.lengthSqr() > 1.0E-5 ? horiz.normalize() : new Vec3(0.0, 0.0, 1.0);
      Vec3 right = new Vec3(-horizNorm.z, 0.0, horizNorm.x);
      Vec3 spawn = player.getEyePosition().add(horizNorm.scale(0.85)).add(right.scale(0.32)).add(0.0, -0.25, 0.0);

      TuskData.FiringArm consumedArm = TuskData.consumeNail(player);
      TuskNailProjectile projectile = new TuskNailProjectile(player.level(), player);
      projectile.configure(2, 1, 15.0F, false);
      projectile.setVisualStyle(1);
      projectile.setFiringRight(consumedArm != TuskData.FiringArm.LEFT);
      projectile.setVisualOrigin(spawn);
      projectile.setPos(spawn.x, spawn.y, spawn.z);
      projectile.shoot(dir.x, dir.y, dir.z, 9.0F, 0.0F);
      if (!player.level().addFreshEntity(projectile)) {
         if (consumedArm != TuskData.FiringArm.NONE) {
            restoreConsumedNail(player, consumedArm);
         }
         return false;
      }
      ModNetwork.sendTuskAct1ShotVfxToTracking(player, spawn, spawn.add(dir.scale(26.0)), false, 1.35F, consumedArm != TuskData.FiringArm.LEFT);
      TuskSoundManager.playNailShot(player, 1);
      TuskManager.sendSync(player);
      return true;
   }

   private static boolean fireNail(ServerPlayer player, int act, int mode, float damage) {
      return fireNail(player, act, mode, damage, false, 0);
   }

   private static boolean fireNail(ServerPlayer player, int act, int mode, float damage, boolean bypassHurtInvulnerability) {
      return fireNail(player, act, mode, damage, bypassHurtInvulnerability, 0);
   }

   private static boolean fireNail(ServerPlayer player, int act, int mode, float damage, boolean bypassHurtInvulnerability, int visualStyle) {
      return fireNail(player, act, mode, damage, bypassHurtInvulnerability, visualStyle, 1.0F);
   }

   private static boolean fireNail(
      ServerPlayer player, int act, int mode, float damage, boolean bypassHurtInvulnerability, int visualStyle, float originSphereScale
   ) {
      return fireNail(player, act, mode, damage, bypassHurtInvulnerability, visualStyle, originSphereScale, null);
   }

   private static boolean fireNail(
      ServerPlayer player, int act, int mode, float damage, boolean bypassHurtInvulnerability, int visualStyle, float originSphereScale, Vec3 forcedTarget
   ) {
      return fireNail(player, act, mode, damage, bypassHurtInvulnerability, visualStyle, originSphereScale, forcedTarget, false);
   }

   private static boolean fireNail(
      ServerPlayer player,
      int act,
      int mode,
      float damage,
      boolean bypassHurtInvulnerability,
      int visualStyle,
      float originSphereScale,
      Vec3 forcedTarget,
      boolean act2ZEvolutionTrigger
   ) {
      return fireNail(player, act, mode, damage, bypassHurtInvulnerability, visualStyle, originSphereScale, forcedTarget, act2ZEvolutionTrigger, null, null);
   }

   private static boolean fireNail(
      ServerPlayer player,
      int act,
      int mode,
      float damage,
      boolean bypassHurtInvulnerability,
      int visualStyle,
      float originSphereScale,
      Vec3 forcedTarget,
      boolean act2ZEvolutionTrigger,
      TuskData.FiringArm forcedArm,
      Vec3 forcedOrigin
   ) {
      return fireNail(
         player,
         act,
         mode,
         damage,
         bypassHurtInvulnerability,
         visualStyle,
         originSphereScale,
         forcedTarget,
         act2ZEvolutionTrigger,
         forcedArm,
         forcedOrigin,
         null
      );
   }

   private static boolean fireNail(
      ServerPlayer player,
      int act,
      int mode,
      float damage,
      boolean bypassHurtInvulnerability,
      int visualStyle,
      float originSphereScale,
      Vec3 forcedTarget,
      boolean act2ZEvolutionTrigger,
      TuskData.FiringArm forcedArm,
      Vec3 forcedOrigin,
      LivingEntity guidedTarget
   ) {
      TuskData.FiringArm arm;
      if (forcedArm == null) {
         arm = TuskData.consumeNail(player);
      } else {
         arm = forcedArm;
         if (!TuskData.consumeNailFromArm(player, forcedArm)) {
            return false;
         }
      }

      if (arm == TuskData.FiringArm.NONE) {
         return false;
      } else {
         TuskNailProjectile projectile = new TuskNailProjectile(player.level(), player);
         projectile.configure(act, mode, damage, bypassHurtInvulnerability);
         projectile.setVisualStyle(visualStyle);
         projectile.setAct2ZEvolutionTrigger(act2ZEvolutionTrigger);
         projectile.setGuidedTarget(guidedTarget);
         boolean firingRight = arm == TuskData.FiringArm.RIGHT;
         projectile.setFiringRight(firingRight);
         boolean mangaShot = visualStyle == 1;
         Vec3 spawn = isFinite(forcedOrigin)
            ? forcedOrigin
            : (mangaShot ? act1PalmPosition(player, TuskRuntime.state(player), firingRight) : player.getEyePosition().add(0.0, -0.12, 0.0));
         projectile.setVisualOrigin(spawn);
         projectile.setPos(spawn.x, spawn.y, spawn.z);
         float velocity = mangaShot ? 9.0F : (mode == 2 ? 1.65F : 2.35F);
         float inaccuracy = 0.0F;
         TuskCombatHandler.CrosshairLaunch launch;
         if (isFinite(forcedTarget) && forcedTarget.subtract(spawn).lengthSqr() > 0.0625) {
            Vec3 forcedDirection = forcedTarget.subtract(spawn).normalize();
            launch = new TuskCombatHandler.CrosshairLaunch(forcedTarget, forcedDirection);
         } else {
            launch = resolveCrosshairLaunch(player, TuskRuntime.state(player), spawn, 96.0);
         }

         projectile.shoot(launch.direction.x, launch.direction.y, launch.direction.z, velocity, inaccuracy);
         if (!player.level().addFreshEntity(projectile)) {
            restoreConsumedNail(player, arm);
            return false;
         } else {
            if (act == 4 && mode == 3) {
               TuskRuntime.State markerRuntime = TuskRuntime.state(player);
               markerRuntime.act4RemoteRushShotEntity = projectile.getUUID();
               markerRuntime.act4RemoteRushCooldownTicks = Math.max(markerRuntime.act4RemoteRushCooldownTicks, 90);
               if (markerRuntime.act4RemoteRushArmed) {
                  markerRuntime.act4RemoteRushProjectile = projectile.getUUID();
                  markerRuntime.act4RemoteRushHole = null;
                  markerRuntime.act4RemoteRushAwaitTicks = 101;
               }
            }

            if (act == 4 && mode == 5) {
               TuskRuntime.State markerRuntime = TuskRuntime.state(player);
               markerRuntime.act4VRemoteRushShotEntity = projectile.getUUID();
               if (markerRuntime.act4VRemoteRushArmed) {
                  markerRuntime.act4VRemoteRushProjectile = projectile.getUUID();
                  markerRuntime.act4VRemoteRushHole = null;
                  markerRuntime.act4VRemoteRushAwaitTicks = 101;
               }
            }

            InteractionHand firingHand = player.getMainArm() == HumanoidArm.RIGHT == firingRight ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
            TuskRuntime.State runtime = TuskRuntime.state(player);
            boolean automaticVolleyShot = act == 1 && runtime.act1VolleyActive
               || act == 2 && runtime.act2VolleyActive
               || runtime.wormholePhase == 3 && runtime.wormholeTimedOut && runtime.wormholeShotsRemaining > 0
               || runtime.act3HandWormholeReleasing;
            boolean usesSharedRecoil = mangaShot && (act <= 3 || act == 4 && mode != 4 && mode != 5) && !automaticVolleyShot;
            if (usesSharedRecoil) {
               playAct1FireAnimation(player, runtime, firingRight);
            } else if (!automaticVolleyShot) {
               player.swing(firingHand, true);
            }

            if (mangaShot) {
               Vec3 visualTarget = guidedTarget == null ? launch.target : heartAimPoint(guidedTarget);
               ModNetwork.sendTuskAct1ShotVfxToTracking(player, spawn, visualTarget, act == 1, originSphereScale, firingRight);
            }

            TuskSoundManager.playNailShot(player, mode);
            TuskManager.sendSync(player);
            return true;
         }
      }
   }

   private static void restoreConsumedNail(ServerPlayer player, TuskData.FiringArm arm) {
      if (arm == TuskData.FiringArm.RIGHT) {
         TuskData.setRightNails(player, TuskData.getRightNails(player) + 1);
      } else if (arm == TuskData.FiringArm.LEFT) {
         TuskData.setLeftNails(player, TuskData.getLeftNails(player) + 1);
      }
   }

   private static void tickAct1Volley(ServerPlayer player, TuskRuntime.State runtime, int act) {
      if (runtime.act1VolleyActive) {
         if (act != 1 || !runtime.held[2] || !player.isAlive() || TuskData.getTotalNails(player) <= 0) {
            endAct1Volley(player, runtime, true);
         } else if (runtime.act1VolleyIntervalTicks > 0) {
            runtime.act1VolleyIntervalTicks--;
         } else if (runtime.act1VolleyPalmWarmupTicks > 0 && !hasFreshAct1PalmAnchors(player, runtime)) {
            runtime.act1VolleyPalmWarmupTicks--;
         } else {
            runtime.act1VolleyPalmWarmupTicks = 0;
            syncAct1VolleyAnimation(player, runtime);
            if (!fireNail(player, 1, 0, 5.0F, true, 1, 0.5F)) {
               endAct1Volley(player, runtime, true);
            } else {
               runtime.act1VolleyUsed = true;
               runtime.act1VolleyIntervalTicks = 1;
            }
         }
      }
   }

   private static void beginAct2PrimaryAim(ServerPlayer player, TuskRuntime.State runtime) {
      if (runtime.act2PrimaryCooldownTicks <= 0
         && !runtime.act2PrimaryAiming
         && !runtime.act2VolleyActive
         && !runtime.act1GlideActive
         && TuskData.getTotalNails(player) > 0) {
         runtime.act2PrimaryAiming = true;
         TuskSoundManager.playAct2NailCue(player);
         playAct1AimAnimation(player);
      }
   }

   private static void releaseAct2Primary(ServerPlayer player, TuskRuntime.State runtime) {
      if (runtime.act2PrimaryAiming) {
         runtime.act2PrimaryAiming = false;
         boolean fired = runtime.act2PrimaryCooldownTicks <= 0 && fireNail(player, 2, 1, 15.0F, false, 1, 1.0F, null, true);
         if (fired) {
            runtime.act2PrimaryCooldownEndTick = player.serverLevel().getGameTime() + 20L;
            runtime.act2PrimaryCooldownTicks = 20;
         } else {
            stopAct1ArmAnimation(player);
         }

         TuskManager.sendSync(player);
      }
   }

   private static void beginAct3PrimaryAim(ServerPlayer player, TuskRuntime.State runtime) {
      if (runtime.act2PrimaryCooldownTicks <= 0 && !runtime.act3PrimaryAiming && runtime.wormholePhase == 0 && TuskData.getTotalNails(player) > 0) {
         runtime.act3PrimaryAiming = true;
         playAct1AimAnimation(player);
         TuskManager.sendSync(player);
      }
   }

   private static void releaseAct3Primary(ServerPlayer player, TuskRuntime.State runtime) {
      if (!runtime.act3PrimaryAiming) {
         if (runtime.armAnimationRestoreTicks <= 0) {
            stopAct1ArmAnimation(player);
         }
      } else {
         runtime.act3PrimaryAiming = false;
         boolean fired = runtime.act2PrimaryCooldownTicks <= 0 && firePrimaryNail(player, 3);
         if (fired) {
            runtime.act2PrimaryCooldownEndTick = player.serverLevel().getGameTime() + 20L;
            runtime.act2PrimaryCooldownTicks = 20;
         } else if (runtime.armAnimationRestoreTicks <= 0) {
            stopAct1ArmAnimation(player);
         }

         TuskManager.sendSync(player);
      }
   }

   private static void beginAct2Volley(ServerPlayer player, TuskRuntime.State runtime) {
      if (runtime.act2VolleyCooldownTicks <= 0
         && !runtime.act2PrimaryAiming
         && !runtime.act2VolleyActive
         && !runtime.act1GlideActive
         && TuskData.getTotalNails(player) > 0) {
         runtime.act2VolleyActive = true;
         TuskSoundManager.playAct2NailCue(player);
         runtime.act2VolleyUsed = false;
         runtime.act2VolleyIntervalTicks = 0;
         runtime.act2VolleyPalmWarmupTicks = 3;
         runtime.act2VolleyAnimationInitialized = false;
         runtime.armAnimationRestoreTicks = 0;
         runtime.act1PalmAnchorTick = -9223372036854775808L;
         runtime.act3ArmMidpointAnchorTick = -9223372036854775808L;
         syncAct2VolleyAnimation(player, runtime);
      }
   }

   private static void tickAct2Volley(ServerPlayer player, TuskRuntime.State runtime, int act) {
      if (runtime.act2VolleyActive) {
         if (act != 2 || !CombatModeData.isCombatMode(player) || !runtime.held[2] || !player.isAlive() || TuskData.getTotalNails(player) <= 0) {
            endAct2Volley(player, runtime);
         } else if (runtime.act2VolleyIntervalTicks > 0) {
            runtime.act2VolleyIntervalTicks--;
         } else if (runtime.act2VolleyPalmWarmupTicks > 0 && !hasFreshAct1PalmAnchors(player, runtime)) {
            runtime.act2VolleyPalmWarmupTicks--;
         } else {
            runtime.act2VolleyPalmWarmupTicks = 0;
            syncAct2VolleyAnimation(player, runtime);
            if (!fireNail(player, 2, 1, 20.0F, true, 1, 0.5F)) {
               endAct2Volley(player, runtime);
            } else {
               runtime.act2VolleyUsed = true;
               if (TuskData.getTotalNails(player) <= 0) {
                  endAct2Volley(player, runtime);
               } else {
                  runtime.act2VolleyIntervalTicks = 1;
               }
            }
         }
      }
   }

   private static void endAct2Volley(ServerPlayer player, TuskRuntime.State runtime) {
      if (runtime.act2VolleyActive) {
         boolean used = runtime.act2VolleyUsed;
         runtime.act2VolleyActive = false;
         runtime.act2VolleyUsed = false;
         runtime.act2VolleyIntervalTicks = 0;
         runtime.act2VolleyPalmWarmupTicks = 0;
         runtime.act2VolleyAnimationInitialized = false;
         stopAct1ArmAnimation(player);
         if (used) {
            runtime.act2VolleyCooldownEndTick = player.serverLevel().getGameTime() + 100L;
            runtime.act2VolleyCooldownTicks = 100;
         }

         TuskManager.sendSync(player);
      }
   }

   private static void tickNailGlide(ServerPlayer player, TuskRuntime.State runtime, int act) {
      if (act == 1 || act == 2) {
         tickAct1Rush(player, runtime);
      }
   }

   private static void tickNailSkillCooldowns(ServerPlayer player, TuskRuntime.State runtime) {
      long gameTime = player.serverLevel().getGameTime();
      runtime.act1PrimaryCooldownTicks = remainingCooldownTicks(runtime.act1PrimaryCooldownEndTick, gameTime);
      runtime.act1VolleyCooldownTicks = remainingCooldownTicks(runtime.act1VolleyCooldownEndTick, gameTime);
      runtime.act1GlideCooldownTicks = remainingCooldownTicks(runtime.act1GlideCooldownEndTick, gameTime);
      runtime.act2PrimaryCooldownTicks = remainingCooldownTicks(runtime.act2PrimaryCooldownEndTick, gameTime);
      runtime.act2VolleyCooldownTicks = remainingCooldownTicks(runtime.act2VolleyCooldownEndTick, gameTime);
   }

   private static void beginAct1PrimaryAim(ServerPlayer player, TuskRuntime.State runtime) {
      if (runtime.act1PrimaryCooldownTicks <= 0 && !runtime.act1VolleyActive && !runtime.act1GlideActive && TuskData.getTotalNails(player) > 0) {
         runtime.act1PrimaryAiming = true;
         playAct1AimAnimation(player);
         TuskManager.sendSync(player);
      }
   }

   private static void releaseAct1Primary(ServerPlayer player, TuskRuntime.State runtime) {
      if (!runtime.act1PrimaryAiming) {
         restoreAct1ArmAnimation(player, runtime);
      } else {
         runtime.act1PrimaryAiming = false;
         boolean fired = runtime.act1PrimaryCooldownTicks <= 0 && firePrimaryNail(player, 1);
         if (fired) {
            runtime.act1PrimaryCooldownEndTick = player.serverLevel().getGameTime() + 6L;
            runtime.act1PrimaryCooldownTicks = 6;
         } else {
            restoreAct1ArmAnimation(player, runtime);
         }

         TuskManager.sendSync(player);
      }
   }

   private static void beginAct1Volley(ServerPlayer player, TuskRuntime.State runtime) {
      if (runtime.act1VolleyCooldownTicks <= 0 && !runtime.act1VolleyActive && !runtime.act1GlideActive && TuskData.getTotalNails(player) > 0) {
         runtime.act1PrimaryAiming = false;
         runtime.act1VolleyActive = true;
         runtime.act1VolleyUsed = false;
         runtime.act1VolleyIntervalTicks = 0;
         runtime.act1VolleyPalmWarmupTicks = 3;
         runtime.act1VolleyAnimationInitialized = false;
         runtime.armAnimationRestoreTicks = 0;
         runtime.act1PalmAnchorTick = -9223372036854775808L;
         runtime.act3ArmMidpointAnchorTick = -9223372036854775808L;
         syncAct1VolleyAnimation(player, runtime);
         TuskManager.sendSync(player);
      }
   }

   private static void endAct1Volley(ServerPlayer player, TuskRuntime.State runtime, boolean applyCooldown) {
      if (runtime.act1VolleyActive) {
         boolean used = runtime.act1VolleyUsed;
         runtime.act1VolleyActive = false;
         runtime.act1VolleyUsed = false;
         runtime.act1VolleyIntervalTicks = 0;
         runtime.act1VolleyPalmWarmupTicks = 0;
         runtime.act1VolleyAnimationInitialized = false;
         if (applyCooldown && used) {
            runtime.act1VolleyCooldownEndTick = player.serverLevel().getGameTime() + 40L;
            runtime.act1VolleyCooldownTicks = 40;
         }

         if (runtime.held[1] && runtime.act1PrimaryCooldownTicks <= 0 && TuskData.getTotalNails(player) > 0) {
            runtime.act1PrimaryAiming = true;
         }

         if (runtime.armAnimationRestoreTicks <= 0) {
            restoreAct1ArmAnimation(player, runtime);
         }

         TuskManager.sendSync(player);
      }
   }

   private static void beginAct1Glide(ServerPlayer player, TuskRuntime.State runtime) {
      if (!runtime.act1GlideActive
         && runtime.act1GlideCooldownTicks <= 0
         && !runtime.act1PrimaryAiming
         && !runtime.act1VolleyActive
         && !runtime.act2PrimaryAiming
         && !runtime.act2VolleyActive
         && !player.isPassenger()) {
         runtime.act1GlideTicks = 0;
         runtime.act1GlideClimbingWall = false;
         runtime.act1GlideUnsupportedTicks = 0;
         runtime.act1GlideWallExitCarryTicks = 0;
         runtime.act1GlideStepUpTicks = 0;
         runtime.act1GlideWallDirection = Vec3.ZERO;
         runtime.act1GlideStepDirection = Vec3.ZERO;
         runtime.act1GlideActive = true;
         Vec3 initialDirection = act1RushCameraDirection(player, runtime);
         ModNetwork.sendTuskGlideStateToTracking(player, true, new Vec3(0.0, 1.0, 0.0), initialDirection, Vec3.ZERO);
         ModNetwork.sendPlayerAnimationToTracking(player, "tusk_act1_glide");
         TuskManager.sendSync(player);
      }
   }

   private static void tickAct1Rush(ServerPlayer player, TuskRuntime.State runtime) {
      if (runtime.act1GlideActive) {
         if (runtime.held[3] && !player.isPassenger() && player.isAlive() && runtime.act1GlideTicks < 100) {
            boolean grounded = hasAct1GroundSupport(player);
            if (grounded) {
               runtime.act1GlideWallExitCarryTicks = 0;
               runtime.act1GlideStepUpTicks = 0;
            }

            Vec3 cameraDirection = act1RushCameraDirection(player, runtime);
            Vec3 lockedWallDirection = horizontalUnit(runtime.act1GlideWallDirection);
            boolean usingLockedWallDirection = lockedWallDirection.lengthSqr() > 1.0E-6
               && (runtime.act1GlideClimbingWall || runtime.act1GlideWallExitCarryTicks > 0);
            Vec3 lockedStepDirection = horizontalUnit(runtime.act1GlideStepDirection);
            boolean usingLockedStepDirection = lockedStepDirection.lengthSqr() > 1.0E-6 && runtime.act1GlideStepUpTicks > 0;
            Vec3 contactDirection = usingLockedWallDirection ? lockedWallDirection : (usingLockedStepDirection ? lockedStepDirection : cameraDirection);
            TuskCombatHandler.Act1ObstacleContact obstacle = findAct1ForwardObstacle(player, contactDirection);
            if (!obstacle.blocked() && player.horizontalCollision) {
               obstacle = new TuskCombatHandler.Act1ObstacleContact(true, 1.25);
            }

            boolean wasClimbing = runtime.act1GlideClimbingWall;
            boolean lowStep = obstacle.blocked() && obstacle.heightAboveFeet() <= 1.25;
            boolean startingStep = lowStep && !wasClimbing && runtime.act1GlideStepUpTicks <= 0;
            if (startingStep) {
               runtime.act1GlideStepUpTicks = 4;
               runtime.act1GlideStepDirection = contactDirection;
               lockedStepDirection = contactDirection;
            }

            boolean stepping = runtime.act1GlideStepUpTicks > 0;
            boolean climbing = obstacle.blocked() && (wasClimbing || !lowStep) && !stepping;
            if (climbing && !wasClimbing) {
               runtime.act1GlideWallDirection = contactDirection;
               lockedWallDirection = contactDirection;
            }

            if (climbing && wasClimbing && player.verticalCollision && !grounded) {
               endAct1Glide(player, runtime, true);
            } else {
               if (climbing) {
                  runtime.act1GlideClimbingWall = true;
                  runtime.act1GlideWallExitCarryTicks = 0;
                  runtime.act1GlideStepUpTicks = 0;
                  runtime.act1GlideStepDirection = Vec3.ZERO;
                  runtime.act1GlideUnsupportedTicks = 0;
               } else {
                  runtime.act1GlideClimbingWall = false;
                  if (wasClimbing && !grounded && !stepping) {
                     runtime.act1GlideWallExitCarryTicks = 4;
                  }

                  if (grounded) {
                     runtime.act1GlideWallExitCarryTicks = 0;
                     runtime.act1GlideUnsupportedTicks = 0;
                  } else {
                     runtime.act1GlideUnsupportedTicks++;
                     if (runtime.act1GlideUnsupportedTicks >= 5) {
                        endAct1Glide(player, runtime, true);
                        return;
                     }
                  }
               }

               Vec3 visualNormal = new Vec3(0.0, 1.0, 0.0);
               Vec3 movementDirection;
               Vec3 rushVelocity;
               if (climbing) {
                  movementDirection = new Vec3(0.0, 1.0, 0.0);
                  visualNormal = lockedWallDirection.scale(-1.0);
                  rushVelocity = movementDirection.scale(0.46).add(lockedWallDirection.scale(0.075));
               } else if (stepping && lockedStepDirection.lengthSqr() > 1.0E-6) {
                  movementDirection = lockedStepDirection;
                  rushVelocity = lockedStepDirection.scale(0.46).add(0.0, 0.27, 0.0);
                  runtime.act1GlideStepUpTicks--;
               } else if (runtime.act1GlideWallExitCarryTicks > 0 && lockedWallDirection.lengthSqr() > 1.0E-6) {
                  movementDirection = lockedWallDirection;
                  double retainedUpwardSpeed = Mth.clamp(Math.max(0.0, player.getDeltaMovement().y) * 0.55, 0.08, 0.2);
                  rushVelocity = lockedWallDirection.scale(0.46).add(0.0, retainedUpwardSpeed, 0.0);
                  runtime.act1GlideWallExitCarryTicks--;
               } else {
                  movementDirection = cameraDirection;
                  rushVelocity = cameraDirection.scale(0.46);
                  if (grounded) {
                     rushVelocity = rushVelocity.add(0.0, -0.075, 0.0);
                     runtime.act1GlideWallDirection = Vec3.ZERO;
                  }
               }

               runtime.act1GlideTicks++;
               player.setNoGravity(true);
               player.setDeltaMovement(rushVelocity);
               player.fallDistance = 0.0F;
               player.hurtMarked = true;
               ModNetwork.sendTuskGlideStateToTracking(player, true, visualNormal, movementDirection, rushVelocity);
               if (runtime.act1GlideTicks >= 100) {
                  endAct1Glide(player, runtime, true);
               }
            }
         } else {
            endAct1Glide(player, runtime, true);
         }
      }
   }

   private static void endAct1Glide(ServerPlayer player, TuskRuntime.State runtime, boolean applyCooldown) {
      if (runtime.act1GlideActive) {
         boolean used = runtime.act1GlideTicks > 0;
         runtime.act1GlideActive = false;
         runtime.act1GlideTicks = 0;
         runtime.act1GlideClimbingWall = false;
         runtime.act1GlideUnsupportedTicks = 0;
         runtime.act1GlideWallExitCarryTicks = 0;
         runtime.act1GlideStepUpTicks = 0;
         runtime.act1GlideWallDirection = Vec3.ZERO;
         runtime.act1GlideStepDirection = Vec3.ZERO;
         player.setNoGravity(false);
         player.fallDistance = 0.0F;
         Vec3 movement = player.getDeltaMovement();
         player.setDeltaMovement(movement.x * 0.25, Math.min(0.0, movement.y), movement.z * 0.25);
         player.hurtMarked = true;
         ModNetwork.sendTuskGlideStateToTracking(player, false, Vec3.ZERO, Vec3.ZERO, Vec3.ZERO);
         ModNetwork.sendPlayerAnimationToTracking(player, "tusk_act1_glide_stop");
         if (applyCooldown && used) {
            runtime.act1GlideCooldownEndTick = player.serverLevel().getGameTime() + 100L;
            runtime.act1GlideCooldownTicks = 100;
         }

         TuskManager.sendSync(player);
      }
   }

   private static boolean hasAct1GroundSupport(ServerPlayer player) {
      if (player.onGround()) {
         return true;
      } else {
         AABB playerBox = player.getBoundingBox();
         double inset = 0.05;
         AABB groundProbe = new AABB(
            playerBox.minX + inset,
            playerBox.minY - 0.2,
            playerBox.minZ + inset,
            playerBox.maxX - inset,
            playerBox.minY + 0.04,
            playerBox.maxZ - inset
         );
         return player.level().getBlockCollisions(player, groundProbe).iterator().hasNext();
      }
   }

   private static TuskCombatHandler.Act1ObstacleContact findAct1ForwardObstacle(ServerPlayer player, Vec3 direction) {
      Vec3 horizontal = horizontalUnit(direction);
      if (horizontal.lengthSqr() < 1.0E-6) {
         return TuskCombatHandler.Act1ObstacleContact.NONE;
      } else {
         AABB playerBox = player.getBoundingBox();
         double horizontalInset = 0.05;
         double verticalInset = 0.02;
         AABB bodyHitbox = new AABB(
            playerBox.minX + horizontalInset,
            playerBox.minY + verticalInset,
            playerBox.minZ + horizontalInset,
            playerBox.maxX - horizontalInset,
            playerBox.maxY - verticalInset,
            playerBox.maxZ - horizontalInset
         );
         AABB forwardHitbox = bodyHitbox.expandTowards(horizontal.scale(0.54));
         boolean blocked = false;
         double highestObstacle = -1.0 / 0.0;

         for (VoxelShape shape : player.level().getBlockCollisions(player, forwardHitbox)) {
            for (AABB solid : shape.toAabbs()) {
               if (solid.intersects(forwardHitbox) && !(solid.maxY <= playerBox.minY + 0.04)) {
                  blocked = true;
                  highestObstacle = Math.max(highestObstacle, solid.maxY - playerBox.minY);
               }
            }
         }

         return blocked ? new TuskCombatHandler.Act1ObstacleContact(true, highestObstacle) : TuskCombatHandler.Act1ObstacleContact.NONE;
      }
   }

   private static Vec3 act1RushCameraDirection(ServerPlayer player, TuskRuntime.State runtime) {
      Vec3 direction = horizontalUnit(player.getViewVector(1.0F));
      if (direction.lengthSqr() < 1.0E-6) {
         direction = horizontalUnit(runtime.aimDirection);
      }

      return direction.lengthSqr() < 1.0E-6 ? horizontalLook(player) : direction;
   }

   private static Vec3 horizontalUnit(Vec3 vector) {
      if (vector != null && isFinite(vector)) {
         Vec3 horizontal = new Vec3(vector.x, 0.0, vector.z);
         return horizontal.lengthSqr() < 1.0E-6 ? Vec3.ZERO : horizontal.normalize();
      } else {
         return Vec3.ZERO;
      }
   }

   private static Vec3 act1PalmPosition(ServerPlayer player, TuskRuntime.State runtime, boolean rightArm) {
      Vec3 capturedPalm = rightArm ? runtime.act1RightPalm : runtime.act1LeftPalm;
      long anchorAge = player.serverLevel().getGameTime() - runtime.act1PalmAnchorTick;
      if (anchorAge >= 0L && anchorAge <= 4L && isValidAct1Palm(player, capturedPalm)) {
         return capturedPalm;
      } else {
         float bodyYaw = player.yBodyRot * 0.017453292F;
         Vec3 forward = new Vec3((double)(-Mth.sin(bodyYaw)), 0.0, (double)Mth.cos(bodyYaw));
         Vec3 right = forward.cross(new Vec3(0.0, 1.0, 0.0));
         return player.position()
            .add(0.0, 1.18, 0.0)
            .add(forward.scale(0.56))
            .add(right.scale(rightArm ? 0.34 : -0.34))
            .add(0.0, rightArm ? 0.0 : 0.02, 0.0);
      }
   }

   private static void updateAct1PalmAnchors(ServerPlayer player, TuskRuntime.State runtime, Vec3 requestedRightPalm, Vec3 requestedLeftPalm) {
      if (isValidAct1Palm(player, requestedRightPalm) && isValidAct1Palm(player, requestedLeftPalm)) {
         runtime.act1RightPalm = requestedRightPalm;
         runtime.act1LeftPalm = requestedLeftPalm;
         runtime.act1PalmAnchorTick = player.serverLevel().getGameTime();
      }
   }

   private static boolean isValidAct1Palm(ServerPlayer player, Vec3 palm) {
      return isFinite(palm) && palm.distanceToSqr(player.position()) <= 9.0 && palm.y >= player.getY() - 1.0 && palm.y <= player.getY() + 3.0;
   }

   private static void updateAct3ArmMidpointAnchors(
      ServerPlayer player,
      TuskRuntime.State runtime,
      Vec3 requestedRightArmMidpoint,
      Vec3 requestedRightArmMidpointNormal,
      Vec3 requestedLeftArmMidpoint,
      Vec3 requestedLeftArmMidpointNormal
   ) {
      if (isValidAct3ArmMidpoint(player, requestedRightArmMidpoint)
         && isValidAct3ArmMidpointNormal(requestedRightArmMidpointNormal)
         && isValidAct3ArmMidpoint(player, requestedLeftArmMidpoint)
         && isValidAct3ArmMidpointNormal(requestedLeftArmMidpointNormal)) {
         runtime.act3RightArmMidpoint = requestedRightArmMidpoint;
         runtime.act3RightArmMidpointNormal = requestedRightArmMidpointNormal.normalize();
         runtime.act3LeftArmMidpoint = requestedLeftArmMidpoint;
         runtime.act3LeftArmMidpointNormal = requestedLeftArmMidpointNormal.normalize();
         runtime.act3ArmMidpointAnchorTick = player.serverLevel().getGameTime();
      }
   }

   private static boolean isValidAct3ArmMidpoint(ServerPlayer player, Vec3 midpoint) {
      return isFinite(midpoint)
         && midpoint.distanceToSqr(player.position()) <= 9.0
         && midpoint.y >= player.getY() - 1.0
         && midpoint.y <= player.getY() + 3.0;
   }

   private static boolean isValidAct3ArmMidpointNormal(Vec3 normal) {
      return isFinite(normal) && normal.lengthSqr() > 1.0E-6;
   }

   private static boolean hasFreshAct3ArmMidpointAnchors(ServerPlayer player, TuskRuntime.State runtime) {
      long age = player.serverLevel().getGameTime() - runtime.act3ArmMidpointAnchorTick;
      return age >= 0L
         && age <= 4L
         && isValidAct3ArmMidpoint(player, runtime.act3RightArmMidpoint)
         && isValidAct3ArmMidpointNormal(runtime.act3RightArmMidpointNormal)
         && isValidAct3ArmMidpoint(player, runtime.act3LeftArmMidpoint)
         && isValidAct3ArmMidpointNormal(runtime.act3LeftArmMidpointNormal);
   }

   private static boolean hasFreshAct1PalmAnchors(ServerPlayer player, TuskRuntime.State runtime) {
      long age = player.serverLevel().getGameTime() - runtime.act1PalmAnchorTick;
      return age >= 0L && age <= 4L && isValidAct1Palm(player, runtime.act1RightPalm) && isValidAct1Palm(player, runtime.act1LeftPalm);
   }

   private static boolean hasFreshAct1PalmAnchor(ServerPlayer player, TuskRuntime.State runtime, boolean rightArm) {
      long age = player.serverLevel().getGameTime() - runtime.act1PalmAnchorTick;
      Vec3 palm = rightArm ? runtime.act1RightPalm : runtime.act1LeftPalm;
      return age >= 0L && age <= 4L && isValidAct1Palm(player, palm);
   }

   private static void updateAct3HeadAnchors(
      ServerPlayer player,
      TuskRuntime.State runtime,
      Vec3 requestedRightHead,
      Vec3 requestedRightHeadNormal,
      Vec3 requestedLeftHead,
      Vec3 requestedLeftHeadNormal
   ) {
      if (isValidAct3HeadAnchor(player, requestedRightHead, requestedRightHeadNormal)
         && isValidAct3HeadAnchor(player, requestedLeftHead, requestedLeftHeadNormal)) {
         runtime.act3RightHead = requestedRightHead;
         runtime.act3RightHeadNormal = requestedRightHeadNormal.normalize();
         runtime.act3LeftHead = requestedLeftHead;
         runtime.act3LeftHeadNormal = requestedLeftHeadNormal.normalize();
         runtime.act3HeadAnchorTick = player.serverLevel().getGameTime();
      }
   }

   private static boolean isValidAct3HeadAnchor(ServerPlayer player, Vec3 position, Vec3 normal) {
      return isValidAct1Palm(player, position) && isFinite(normal) && normal.lengthSqr() >= 0.25 && normal.lengthSqr() <= 2.25;
   }

   private static boolean hasFreshAct3HeadAnchor(ServerPlayer player, TuskRuntime.State runtime, boolean rightSide) {
      long age = player.serverLevel().getGameTime() - runtime.act3HeadAnchorTick;
      Vec3 position = rightSide ? runtime.act3RightHead : runtime.act3LeftHead;
      Vec3 normal = rightSide ? runtime.act3RightHeadNormal : runtime.act3LeftHeadNormal;
      return age >= 0L && age <= 4L && isValidAct3HeadAnchor(player, position, normal);
   }

   private static TuskCombatHandler.Act3HeadAttachment act3HeadAttachment(ServerPlayer player, TuskRuntime.State runtime) {
      Vec3 capturedPosition = runtime.wormholeHeadShotRight ? runtime.act3RightHead : runtime.act3LeftHead;
      Vec3 capturedNormal = runtime.wormholeHeadShotRight ? runtime.act3RightHeadNormal : runtime.act3LeftHeadNormal;
      long anchorAge = player.serverLevel().getGameTime() - runtime.act3HeadAnchorTick;
      if (anchorAge >= 0L && anchorAge <= 4L && isValidAct3HeadAnchor(player, capturedPosition, capturedNormal)) {
         return new TuskCombatHandler.Act3HeadAttachment(capturedPosition, capturedNormal.normalize());
      } else {
         Vec3 forward = horizontalLook(player);
         Vec3 right = forward.cross(new Vec3(0.0, 1.0, 0.0));
         Vec3 normal = runtime.wormholeHeadShotRight ? right : right.scale(-1.0);
         return new TuskCombatHandler.Act3HeadAttachment(player.getEyePosition().add(0.0, 0.13, 0.0).add(normal.scale(0.255)), normal);
      }
   }

   private static void faceSharedNailAim(ServerPlayer player, TuskRuntime.State runtime, int act) {
      if (!player.isPassenger() && isSharedNailAimActive(player, runtime, act)) {
         Vec3 aim = runtime.aimDirection.lengthSqr() > 1.0E-6 ? runtime.aimDirection : player.getViewVector(1.0F);
         Vec3 horizontal = new Vec3(aim.x, 0.0, aim.z);
         if (!(horizontal.lengthSqr() < 1.0E-6)) {
            float bodyYaw = (float)(Mth.atan2(-horizontal.x, horizontal.z) * 57.2957763671875);
            player.setYBodyRot(bodyYaw);
            player.yBodyRotO = bodyYaw;
         }
      }
   }

   private static void limitSharedNailAimMovement(ServerPlayer player, TuskRuntime.State runtime, int act) {
      if (!player.isPassenger() && isSharedNailAimActive(player, runtime, act)) {
         Vec3 movement = player.getDeltaMovement();
         player.setDeltaMovement(movement.x * 0.3799999952316284, movement.y, movement.z * 0.3799999952316284);
         player.hurtMarked = true;
      }
   }

   private static boolean isSharedNailAimActive(ServerPlayer player, TuskRuntime.State runtime, int act) {
      if (TuskData.getTotalNails(player) <= 0) {
         return false;
      } else {
         return switch (act) {
            case 1 -> runtime.act1PrimaryAiming || runtime.act1VolleyActive;
            case 2 -> runtime.act2PrimaryAiming || runtime.act2VolleyActive;
            case 3 -> runtime.act3PrimaryAiming || runtime.held[3] || runtime.act3HandWormholeActive;
            case 4 -> runtime.held[1] || runtime.held[2];
            default -> false;
         };
      }
   }

   private static void playAct1AimAnimation(ServerPlayer player) {
      ModNetwork.sendPlayerAnimationToTracking(player, TuskAnimationNames.act1Aim(TuskData.isActiveRightArm(player)));
   }

   private static boolean usesSharedZArmAnimation(int act, int slot) {
      return act == 3 && (slot == 1 || slot == 3) || act == 4 && (slot == 1 || slot == 2);
   }

   private static void playAct1FireAnimation(ServerPlayer player, TuskRuntime.State runtime, boolean rightArm) {
      ModNetwork.sendPlayerAnimationToTracking(player, TuskAnimationNames.act1Fire(rightArm));
      runtime.armAnimationRestoreTicks = 3;
   }

   private static void syncAct1VolleyAnimation(ServerPlayer player, TuskRuntime.State runtime) {
      boolean rightArm = nextAct1VolleyArmIsRight(player);
      if (!runtime.act1VolleyAnimationInitialized || runtime.act1VolleyAnimationRight != rightArm) {
         ModNetwork.sendPlayerAnimationToTracking(player, TuskAnimationNames.act1X(rightArm));
         runtime.act1VolleyAnimationInitialized = true;
         runtime.act1VolleyAnimationRight = rightArm;
      }
   }

   private static void syncAct2VolleyAnimation(ServerPlayer player, TuskRuntime.State runtime) {
      boolean rightArm = nextAct1VolleyArmIsRight(player);
      if (!runtime.act2VolleyAnimationInitialized || runtime.act2VolleyAnimationRight != rightArm) {
         ModNetwork.sendPlayerAnimationToTracking(player, TuskAnimationNames.act1X(rightArm));
         runtime.act2VolleyAnimationInitialized = true;
         runtime.act2VolleyAnimationRight = rightArm;
      }
   }

   private static boolean nextAct1VolleyArmIsRight(ServerPlayer player) {
      boolean rightArm = TuskData.isActiveRightArm(player);
      if (rightArm && TuskData.getRightNails(player) <= 0) {
         return false;
      } else {
         return !rightArm && TuskData.getLeftNails(player) <= 0 ? true : rightArm;
      }
   }

   private static void tickArmAnimation(ServerPlayer player, TuskRuntime.State runtime, int act) {
      if (runtime.armAnimationRestoreTicks > 0) {
         runtime.armAnimationRestoreTicks--;
         if (runtime.armAnimationRestoreTicks == 0) {
            if (act == 1) {
               restoreAct1ArmAnimation(player, runtime);
            } else {
               stopAct1ArmAnimation(player);
            }
         }
      }
   }

   private static void restoreAct1ArmAnimation(ServerPlayer player, TuskRuntime.State runtime) {
      if (runtime.act1PrimaryAiming && runtime.held[1]) {
         playAct1AimAnimation(player);
      } else if (runtime.act1VolleyActive && runtime.held[2]) {
         syncAct1VolleyAnimation(player, runtime);
      } else {
         stopAct1ArmAnimation(player);
      }
   }

   private static void stopAct1ArmAnimation(ServerPlayer player) {
      ModNetwork.sendPlayerAnimationToTracking(player, "tusk_arm_stop");
   }

   private static void cancelAct1AttackStates(ServerPlayer player, TuskRuntime.State runtime, boolean applyCooldowns, boolean cancelSharedArmAnimation) {
      boolean hadAct1ArmState = runtime.act1PrimaryAiming || runtime.act1VolleyActive;
      boolean hadSharedRecoil = runtime.armAnimationRestoreTicks > 0;
      runtime.act1PrimaryAiming = false;
      if (runtime.act1VolleyActive) {
         endAct1Volley(player, runtime, applyCooldowns);
      }

      if (hadAct1ArmState || cancelSharedArmAnimation && hadSharedRecoil) {
         runtime.armAnimationRestoreTicks = 0;
         stopAct1ArmAnimation(player);
      }
   }

   private static void cancelAct2States(ServerPlayer player, TuskRuntime.State runtime, boolean cancelSharedArmAnimation) {
      boolean hadAct2ArmState = runtime.act2PrimaryAiming || runtime.act2VolleyActive;
      boolean hadSharedRecoil = runtime.armAnimationRestoreTicks > 0;
      runtime.act2PrimaryAiming = false;
      if (runtime.act2VolleyActive) {
         endAct2Volley(player, runtime);
      }

      if (hadAct2ArmState || cancelSharedArmAnimation && hadSharedRecoil) {
         runtime.armAnimationRestoreTicks = 0;
         stopAct1ArmAnimation(player);
      }
   }

   private static void cancelAct3PrimaryAim(ServerPlayer player, TuskRuntime.State runtime, boolean cancelSharedArmAnimation) {
      if (runtime.act3PrimaryAiming) {
         runtime.act3PrimaryAiming = false;
         if (cancelSharedArmAnimation || runtime.armAnimationRestoreTicks <= 0) {
            runtime.armAnimationRestoreTicks = 0;
            stopAct1ArmAnimation(player);
         }
      }
   }

   private static void cancelNailGlide(ServerPlayer player, TuskRuntime.State runtime, boolean applyCooldown) {
      if (runtime.act1GlideActive) {
         endAct1Glide(player, runtime, applyCooldown);
      }
   }

   private static int remainingCooldownTicks(long endTick, long gameTime) {
      return (int)Math.max(0L, Math.min(2147483647L, endTick - gameTime));
   }

   private static void beginAct3HandWormhole(ServerPlayer player, TuskRuntime.State runtime) {
      if (!runtime.act3HandWormholeActive
         && runtime.wormholePhase == 0
         && !runtime.act3PrimaryAiming
         && !runtime.held[1]
         && !runtime.held[2]
         && (player.isPassenger() || player.onGround())) {
         TuskData.FiringArm firingArm = TuskData.getActiveFiringArm(player);
         if (firingArm != TuskData.FiringArm.NONE) {
            boolean firingRight = firingArm == TuskData.FiringArm.RIGHT;
            TuskCombatHandler.Act3HandAttachment entryAttachment = act3HandAttachment(player, runtime, firingRight);
            Vec3 forward = horizontalAim(runtime, player);
            TuskCombatHandler.WormholeSurface floorSurface = findAct3HandGroundSurface(player, player.position().add(forward.scale(0.72)));
            if (floorSurface == null) {
               floorSurface = findInitialWormholeSurface(player);
            }

            if (floorSurface != null) {
               TuskRotationHoleEntity entryHole = spawnWormholeHole(
                  player, entryAttachment.position(), player, entryAttachment.normal(), 4, floorSurface.color()
               );
               TuskRotationHoleEntity exitHole = spawnWormholeHole(player, floorSurface.position(), floorSurface.normal(), 5, floorSurface.color());
               if (entryHole != null && exitHole != null) {
                  entryHole.configureAct3Hand(firingRight);
                  exitHole.configureAct3Hand(firingRight);
                  runtime.act3HandWormholeActive = true;
                  runtime.act3HandWormholeReleasing = false;
                  runtime.act3HandWormholeRight = firingRight;
                  runtime.act3HandWormholeShotsRemaining = 0;
                  runtime.act3HandWormholeShotIntervalTicks = 0;
                  runtime.act3HandWormholeReleaseTicks = 0;
                  runtime.act3HandWormholeEntryHole = entryHole.getUUID();
                  runtime.act3HandWormholeExitHole = exitHole.getUUID();
                  runtime.act3HandWormholeTarget = null;
                  runtime.act3HandWormholeSurfacePosition = exitHole.position();
                  runtime.act3HandWormholeSurfaceNormal = exitHole.getSurfaceNormal();
                  TuskSoundManager.playAct2NailCue(player);
                  runtime.armAnimationRestoreTicks = 0;
                  stopAct1ArmAnimation(player);
                  ModNetwork.sendPlayerAnimationToTracking(player, player.isPassenger() ? "__jojo_stop_player_animation__" : "tusk_idle");
                  TuskManager.sendSync(player);
               } else {
                  if (entryHole != null) {
                     entryHole.discard();
                  }

                  if (exitHole != null) {
                     exitHole.discard();
                  }
               }
            }
         }
      }
   }

   private static void releaseAct3HandWormhole(ServerPlayer player, TuskRuntime.State runtime) {
      if (runtime.act3HandWormholeActive && !runtime.act3HandWormholeReleasing) {
         TuskData.FiringArm arm = runtime.act3HandWormholeRight ? TuskData.FiringArm.RIGHT : TuskData.FiringArm.LEFT;
         runtime.act3HandWormholeReleasing = true;
         runtime.act3HandWormholeShotsRemaining = Math.min(10, TuskData.getTotalNails(player));
         runtime.act3HandWormholeShotIntervalTicks = 4;
         runtime.act3HandWormholeReleaseTicks = 0;
         TuskRotationHoleEntity exitHole = resolveWormholeHole(player, runtime.act3HandWormholeExitHole);
         if (exitHole != null && exitHole.isAct3HandExitHole()) {
            exitHole.setAct3HandReleased(true);
            LivingEntity target = findAct3HeartTarget(player, act3CameraAimOrigin(player, runtime), runtime.aimDirection);
            runtime.act3HandWormholeTarget = target == null ? null : target.getUUID();
         }

         if (runtime.act3HandWormholeShotsRemaining <= 0) {
            runtime.act3HandWormholeReleaseTicks = 10;
         }
      } else {
         if (runtime.armAnimationRestoreTicks <= 0 && !runtime.act3HandWormholeActive) {
            stopAct1ArmAnimation(player);
         }
      }
   }

   private static void tickAct3HandWormhole(ServerPlayer player, TuskRuntime.State runtime, int act, boolean usableTusk, boolean combatMode) {
      if (runtime.act3HandWormholeActive) {
         if (act == 3 && usableTusk && combatMode && player.isAlive()) {
            TuskRotationHoleEntity entryHole = resolveWormholeHole(player, runtime.act3HandWormholeEntryHole);
            TuskRotationHoleEntity exitHole = resolveWormholeHole(player, runtime.act3HandWormholeExitHole);
            if (entryHole != null && entryHole.isAct3HandEntryHole() && exitHole != null && exitHole.isAct3HandExitHole()) {
               TuskCombatHandler.Act3HandAttachment attachment = act3HandAttachment(player, runtime, runtime.act3HandWormholeRight);
               entryHole.updateAct3HeadAttachment(player, attachment.position(), attachment.normal());
               if (!runtime.act3HandWormholeReleasing) {
                  if (!runtime.held[3]) {
                     releaseAct3HandWormhole(player, runtime);
                  } else {
                     exitHole.moveAct3HandAcrossSurface(runtime.aimDirection, 0.24);
                     runtime.act3HandWormholeSurfacePosition = exitHole.position();
                     runtime.act3HandWormholeSurfaceNormal = exitHole.getSurfaceNormal();
                  }
               } else if (runtime.act3HandWormholeShotsRemaining <= 0) {
                  runtime.act3HandWormholeReleaseTicks++;
                  if (runtime.act3HandWormholeReleaseTicks >= 10) {
                     finishAct3HandWormhole(player, runtime, false);
                  }
               } else if (runtime.act3HandWormholeShotIntervalTicks > 0) {
                  runtime.act3HandWormholeShotIntervalTicks--;
               } else {
                  TuskData.FiringArm arm = runtime.act3HandWormholeRight ? TuskData.FiringArm.RIGHT : TuskData.FiringArm.LEFT;
                  arm = resolveAct3HandFiringArm(player, runtime.act3HandWormholeRight);
                  Vec3 normal = exitHole.getSurfaceNormal();
                  Vec3 origin = exitHole.getSmoothedAct3SurfacePosition(1.0F).add(normal.scale(0.32));
                  Vec3 cameraDirection = runtime.aimDirection.lengthSqr() > 1.0E-8 ? runtime.aimDirection.normalize() : player.getViewVector(1.0F).normalize();
                  LivingEntity guidedTarget = findLivingByUuid(player.serverLevel(), runtime.act3HandWormholeTarget);
                  if (!isValidWormholeTarget(player, guidedTarget)) {
                     guidedTarget = findAct3HeartTarget(player, act3CameraAimOrigin(player, runtime), cameraDirection);
                     runtime.act3HandWormholeTarget = guidedTarget == null ? null : guidedTarget.getUUID();
                  }

                  Vec3 launchDirection = surfaceSafeAct3LaunchDirection(cameraDirection, normal);
                  Vec3 launchTarget = origin.add(launchDirection.scale(48.0));
                  Vec3 guidedLaunchTarget = guidedTarget == null ? launchTarget : heartAimPoint(guidedTarget);
                  boolean fired = fireNail(player, 3, 2, 7.5F, true, 1, 0.5F, guidedLaunchTarget, false, arm, origin, guidedTarget);
                  if (!fired) {
                     runtime.act3HandWormholeShotsRemaining = 0;
                  } else {
                     runtime.act3HandWormholeShotsRemaining--;
                     runtime.act3HandWormholeShotIntervalTicks = 1;
                  }
               }
            } else {
               finishAct3HandWormhole(player, runtime, true);
            }
         } else {
            finishAct3HandWormhole(player, runtime, true);
         }
      }
   }

   private static void finishAct3HandWormhole(ServerPlayer player, TuskRuntime.State runtime, boolean interrupted) {
      if (runtime.act3HandWormholeActive) {
         collapseWormholeHole(player, runtime.act3HandWormholeEntryHole);
         collapseWormholeHole(player, runtime.act3HandWormholeExitHole);
         runtime.act3HandWormholeActive = false;
         runtime.act3HandWormholeReleasing = false;
         runtime.act3HandWormholeShotsRemaining = 0;
         runtime.act3HandWormholeShotIntervalTicks = 0;
         runtime.act3HandWormholeReleaseTicks = 0;
         runtime.act3HandWormholeEntryHole = null;
         runtime.act3HandWormholeExitHole = null;
         runtime.act3HandWormholeTarget = null;
         stopAct1ArmAnimation(player);
         if (player.isAlive()) {
            ModNetwork.sendPlayerAnimationToTracking(player, player.isPassenger() ? "__jojo_stop_player_animation__" : "tusk_idle");
         }

         TuskManager.sendSync(player);
      }
   }

   private static TuskCombatHandler.Act3HandAttachment act3HandAttachment(ServerPlayer player, TuskRuntime.State runtime, boolean rightArm) {
      Vec3 palm = act1PalmPosition(player, runtime, rightArm);
      if (hasFreshAct3ArmMidpointAnchors(player, runtime)) {
         Vec3 exactMidpoint = rightArm ? runtime.act3RightArmMidpoint : runtime.act3LeftArmMidpoint;
         Vec3 exactNormal = rightArm ? runtime.act3RightArmMidpointNormal : runtime.act3LeftArmMidpointNormal;
         if (isValidAct3ArmMidpointNormal(exactNormal)) {
            return new TuskCombatHandler.Act3HandAttachment(exactMidpoint, exactNormal.normalize());
         }
      }

      float bodyYaw = player.yBodyRot * 0.017453292F;
      Vec3 bodyForward = new Vec3((double)(-Mth.sin(bodyYaw)), 0.0, (double)Mth.cos(bodyYaw));
      Vec3 bodyRight = bodyForward.cross(new Vec3(0.0, 1.0, 0.0));
      Vec3 shoulder = player.position().add(0.0, 1.46, 0.0).add(bodyRight.scale(rightArm ? 0.31 : -0.31));
      Vec3 towardShoulder = shoulder.subtract(palm);
      Vec3 normal = towardShoulder.lengthSqr() > 1.0E-8 ? towardShoulder.normalize() : new Vec3(0.0, 1.0, 0.0);
      Vec3 exactArmMidpoint = palm.add(normal.scale(0.221875));
      return new TuskCombatHandler.Act3HandAttachment(exactArmMidpoint, normal);
   }

   private static TuskCombatHandler.WormholeSurface findAct3HandGroundSurface(ServerPlayer player, Vec3 desiredPosition) {
      double upwardProbe = player.isPassenger() ? 1.8 : 1.1;
      double downwardProbe = player.isPassenger() ? 4.75 : 2.25;
      Vec3 start = desiredPosition.add(0.0, upwardProbe, 0.0);
      Vec3 end = desiredPosition.add(0.0, -downwardProbe, 0.0);
      BlockHitResult result = player.level().clip(new ClipContext(start, end, Block.COLLIDER, Fluid.NONE, player));
      if (result.getType() != Type.BLOCK) {
         return null;
      } else {
         Vec3 normal = Vec3.atLowerCornerOf(result.getDirection().getNormal());
         if (normal.y < 0.75) {
            return null;
         } else {
            BlockState state = player.level().getBlockState(result.getBlockPos());
            int color = state.getMapColor(player.level(), result.getBlockPos()).col & 16777215;
            if (color == 0) {
               color = 7892834;
            }

            return new TuskCombatHandler.WormholeSurface(result.getLocation(), normal, color);
         }
      }
   }

   public static boolean beginAct3Evolution(ServerPlayer player, Vec3 impact, boolean firingRight) {
      if (player != null
         && SpinData.hasCompletedLesson(player, 4)
         && TuskData.getUnlockedAct(player) >= 2
         && TuskData.getCurrentAct(player) == 2
         && !(player.getHealth() > player.getMaxHealth() * 0.3F)
         && impact != null
         && !(player.distanceToSqr(impact) > 16.0)
         && player.onGround()
         && !player.isPassenger()) {
         TuskRuntime.State runtime = TuskRuntime.state(player);
         if (runtime.wormholePhase != 0 || runtime.act3PrimaryAiming || runtime.held[1] || runtime.held[3] || findInitialWormholeSurface(player) == null) {
            return false;
         } else if (TuskData.getUnlockedAct(player) < 3 && !RaceCinematicManager.isInCinematic(player)) {
            TuskSoundManager.stopAct2NailCue(player);
            RaceCinematicManager.startTuskAct3EvolutionCinematic(player, firingRight, false);
            return true;
         } else if (!TuskManager.unlockAndSelectAct3(player)) {
            return false;
         } else {
            TuskSoundManager.stopAct2NailCue(player);
            TuskData.FiringArm firingArm = firingRight ? TuskData.FiringArm.RIGHT : TuskData.FiringArm.LEFT;
            if (beginWormholeTravel(player, runtime, firingArm)) {
               runtime.wormholeEvolutionShiftHold = true;
               return true;
            } else {
               return false;
            }
         }
      } else {
         return false;
      }
   }

   private static boolean beginWormholeTravel(ServerPlayer player, TuskRuntime.State runtime) {
      return beginWormholeTravel(player, runtime, null);
   }

   private static boolean beginWormholeTravel(ServerPlayer player, TuskRuntime.State runtime, TuskData.FiringArm spentFiringArm) {
      if (runtime.wormholePhase == 0 && !runtime.act3PrimaryAiming && !runtime.held[1] && !runtime.held[3] && player.onGround() && !player.isPassenger()) {
         TuskCombatHandler.WormholeSurface surface = findInitialWormholeSurface(player);
         if (surface == null) {
            return false;
         } else {
            TuskData.FiringArm firingArm = spentFiringArm == null ? TuskData.consumeNail(player) : spentFiringArm;
            if (firingArm == TuskData.FiringArm.NONE) {
               return false;
            } else {
               runtime.wormholePhase = 1;
               runtime.wormholePhaseTicks = 0;
               runtime.wormholeDoingTicks = 0;
               runtime.wormholeShotsRemaining = 0;
               runtime.wormholeShotIntervalTicks = 0;
               runtime.wormholeTimedOut = false;
               runtime.wormholeHeadShotRight = firingArm == TuskData.FiringArm.RIGHT;
               runtime.act1PalmAnchorTick = -9223372036854775808L;
               runtime.act3ArmMidpointAnchorTick = -9223372036854775808L;
               runtime.act3HeadAnchorTick = -9223372036854775808L;
               runtime.wormholeHeadHoleSpawned = false;
               runtime.wormholeVolleyAnimationInitialized = false;
               runtime.wormholeEvolutionShiftHold = false;
               runtime.wormholeSurfacePosition = surface.position;
               runtime.wormholeSurfaceNormal = surface.normal;
               runtime.wormholeExitPosition = player.position();
               runtime.wormholeSurfaceColor = surface.color;
               runtime.wormholeTravelHole = null;
               runtime.wormholeHeadHole = null;
               runtime.wormholeTarget = null;
               runtime.wormholeSavedInvisible = player.isInvisible();
               runtime.wormholeSavedNoPhysics = player.noPhysics;
               runtime.wormholeSavedNoGravity = player.isNoGravity();
               runtime.armAnimationRestoreTicks = 0;
               stopAct1ArmAnimation(player);
               player.stopRiding();
               maintainWormholeProtection(player, runtime, false);
               ModNetwork.sendPlayerAnimationToTracking(player, TuskAnimationNames.act3Ready(runtime.wormholeHeadShotRight));
               TuskSoundManager.playWormholeOpen(player, surface.position);
               syncWormholePresentation(player, runtime);
               TuskManager.sendSync(player);
               return true;
            }
         }
      } else {
         return false;
      }
   }

   private static void requestEndWormholeTravel(ServerPlayer player, TuskRuntime.State runtime) {
      if (runtime.wormholePhase == 2) {
         beginWormholeExit(player, runtime, false);
      }
   }

   private static void tickWormholeTravel(ServerPlayer player, TuskRuntime.State runtime, int act, boolean usableTusk, boolean combatMode) {
      if (runtime.wormholePhase != 0) {
         if (!player.isAlive()) {
            finishWormholeImmediately(player, runtime);
         } else if (runtime.wormholePhase == 1) {
            tickWormholeReady(player, runtime);
         } else if (runtime.wormholePhase == 2) {
            if (act == 3 && usableTusk && combatMode && isWormholeHoldActive(player, runtime)) {
               tickWormholeDoing(player, runtime);
            } else {
               beginWormholeExit(player, runtime, false);
            }
         } else {
            if (runtime.wormholePhase == 3) {
               tickWormholeExit(player, runtime);
            }
         }
      }
   }

   private static void tickWormholeReady(ServerPlayer player, TuskRuntime.State runtime) {
      runtime.wormholePhaseTicks++;
      player.teleportTo(runtime.wormholeExitPosition.x, runtime.wormholeExitPosition.y, runtime.wormholeExitPosition.z);
      maintainWormholeProtection(player, runtime, runtime.wormholePhaseTicks >= 54);
      syncWormholePresentation(player, runtime);
      if (runtime.wormholePhaseTicks >= 30 && !runtime.wormholeHeadHoleSpawned) {
         boolean exactAnchorsReady = hasFreshAct1PalmAnchor(player, runtime, runtime.wormholeHeadShotRight)
            && hasFreshAct3HeadAnchor(player, runtime, runtime.wormholeHeadShotRight);
         boolean forceFallback = runtime.wormholePhaseTicks >= 58;
         if (exactAnchorsReady || forceFallback) {
            TuskRotationHoleEntity travelHole = ensureWormholeTravelHole(player, runtime);
            if (travelHole == null) {
               finishWormholeImmediately(player, runtime);
               return;
            }

            spawnWormholeHeadEffect(player, runtime);
         }
      }

      if (runtime.wormholeHeadHoleSpawned) {
         updateWormholeHeadAttachment(player, runtime);
      }

      if (runtime.wormholePhaseTicks >= 60) {
         collapseWormholeHole(player, runtime.wormholeHeadHole);
         runtime.wormholeHeadHole = null;
         runtime.wormholePhase = 2;
         runtime.wormholePhaseTicks = 0;
         runtime.wormholeDoingTicks = 0;
         maintainWormholeProtection(player, runtime, true);
         ModNetwork.sendPlayerAnimationToTracking(player, "tusk_act3_x_doing");
         if (!isWormholeHoldActive(player, runtime)) {
            beginWormholeExit(player, runtime, false);
         }
      }
   }

   private static void tickWormholeDoing(ServerPlayer player, TuskRuntime.State runtime) {
      TuskRotationHoleEntity travelHole = ensureWormholeTravelHole(player, runtime);
      if (travelHole == null) {
         beginWormholeExit(player, runtime, false);
      } else {
         travelHole.moveAct3AcrossSurface(runtime.wormholeForwardInput, runtime.wormholeLeftInput, runtime.aimDirection, 0.32);
         runtime.wormholeSurfacePosition = travelHole.position();
         runtime.wormholeSurfaceNormal = travelHole.getSurfaceNormal();
         Vec3 hiddenPosition = hiddenWormholePlayerPosition(player, runtime.wormholeSurfacePosition, runtime.wormholeSurfaceNormal);
         player.teleportTo(hiddenPosition.x, hiddenPosition.y, hiddenPosition.z);
         maintainWormholeProtection(player, runtime, true);
         syncWormholePresentation(player, runtime);
         runtime.wormholeDoingTicks++;
         if (runtime.wormholeDoingTicks >= 160) {
            beginWormholeExit(player, runtime, true);
         }
      }
   }

   private static void beginWormholeExit(ServerPlayer player, TuskRuntime.State runtime, boolean timedOut) {
      if (runtime.wormholePhase != 3 && runtime.wormholePhase != 0) {
         LivingEntity target = timedOut && TuskData.getTotalNails(player) >= 1 ? findNearestWormholeTarget(player) : null;
         boolean automaticVolley = target != null;
         runtime.wormholePhase = 3;
         runtime.wormholePhaseTicks = 0;
         runtime.wormholeTimedOut = automaticVolley;
         runtime.wormholeShotsRemaining = automaticVolley ? Math.min(TuskData.getTotalNails(player), 10) : 0;
         runtime.wormholeShotIntervalTicks = 0;
         runtime.wormholeVolleyAnimationInitialized = false;
         runtime.wormholeEvolutionShiftHold = false;
         runtime.wormholeTarget = target == null ? null : target.getUUID();
         runtime.wormholeExitPosition = findWormholeExitPosition(player, runtime.wormholeSurfacePosition, runtime.wormholeSurfaceNormal);
         restoreWormholePlayerState(player, runtime);
         player.teleportTo(runtime.wormholeExitPosition.x, runtime.wormholeExitPosition.y, runtime.wormholeExitPosition.z);
         player.refreshDimensions();
         player.setDeltaMovement(Vec3.ZERO);
         player.fallDistance = 0.0F;
         player.hurtMarked = true;
         if (automaticVolley) {
            boolean rightArm = nextAct1VolleyArmIsRight(player);
            ModNetwork.sendPlayerAnimationToTracking(player, TuskAnimationNames.act3ShootExit(rightArm));
         } else {
            ModNetwork.sendPlayerAnimationToTracking(player, "tusk_act3_x_done");
         }

         syncWormholePresentation(player, runtime);
      }
   }

   private static void tickWormholeExit(ServerPlayer player, TuskRuntime.State runtime) {
      runtime.wormholePhaseTicks++;
      player.teleportTo(runtime.wormholeExitPosition.x, runtime.wormholeExitPosition.y, runtime.wormholeExitPosition.z);
      player.setDeltaMovement(Vec3.ZERO);
      player.fallDistance = 0.0F;
      syncWormholePresentation(player, runtime);
      if (runtime.wormholeTimedOut) {
         tickWormholeExitVolley(player, runtime);
      }

      int exitDuration = runtime.wormholeTimedOut ? 54 : 26;
      if (runtime.wormholePhaseTicks >= exitDuration) {
         finishWormholeExit(player, runtime);
      }
   }

   private static void tickWormholeExitVolley(ServerPlayer player, TuskRuntime.State runtime) {
      if (runtime.wormholeShotsRemaining > 0 && runtime.wormholePhaseTicks >= 16) {
         if (runtime.wormholeShotIntervalTicks > 0) {
            runtime.wormholeShotIntervalTicks--;
         } else {
            LivingEntity target = findLivingByUuid((ServerLevel)player.level(), runtime.wormholeTarget);
            if (!isValidWormholeTarget(player, target)) {
               target = findNearestWormholeTarget(player);
               runtime.wormholeTarget = target == null ? null : target.getUUID();
            }

            if (target == null) {
               runtime.wormholeShotsRemaining = 0;
               stopAct1ArmAnimation(player);
            } else {
               TuskData.FiringArm firingArm = TuskData.getActiveFiringArm(player);
               if (firingArm == TuskData.FiringArm.NONE) {
                  runtime.wormholeShotsRemaining = 0;
                  stopAct1ArmAnimation(player);
               } else {
                  boolean firingRight = firingArm == TuskData.FiringArm.RIGHT;
                  if (hasFreshAct1PalmAnchor(player, runtime, firingRight)) {
                     Vec3 shotOrigin = act1PalmPosition(player, runtime, firingRight);
                     syncWormholeVolleyAnimation(player, runtime, firingRight);
                     boolean fired = fireNail(player, 3, 1, 20.0F, true, 1, 0.5F, heartAimPoint(target), false, firingArm, shotOrigin, target);
                     if (!fired) {
                        runtime.wormholeShotsRemaining = 0;
                        stopAct1ArmAnimation(player);
                     } else {
                        runtime.wormholeShotsRemaining--;
                        runtime.wormholeShotIntervalTicks = 1;
                        if (runtime.wormholeShotsRemaining <= 0) {
                           stopAct1ArmAnimation(player);
                        }
                     }
                  }
               }
            }
         }
      }
   }

   private static void syncWormholeVolleyAnimation(ServerPlayer player, TuskRuntime.State runtime, boolean rightArm) {
      if (!runtime.wormholeVolleyAnimationInitialized || runtime.wormholeVolleyAnimationRight != rightArm) {
         ModNetwork.sendPlayerAnimationToTracking(player, TuskAnimationNames.act1X(rightArm));
         runtime.wormholeVolleyAnimationInitialized = true;
         runtime.wormholeVolleyAnimationRight = rightArm;
      }
   }

   private static void finishWormholeExit(ServerPlayer player, TuskRuntime.State runtime) {
      collapseWormholeHole(player, runtime.wormholeTravelHole);
      collapseWormholeHole(player, runtime.wormholeHeadHole);
      stopAct1ArmAnimation(player);
      ModNetwork.sendTuskWormholeStateToTracking(player, false, runtime.wormholeSurfaceNormal, -1);
      ModNetwork.sendPlayerAnimationToTracking(player, "tusk_idle");
      clearWormholeRuntime(runtime);
      TuskManager.sendSync(player);
   }

   private static void finishWormholeImmediately(ServerPlayer player, TuskRuntime.State runtime) {
      restoreWormholePlayerState(player, runtime);
      collapseWormholeHole(player, runtime.wormholeTravelHole);
      collapseWormholeHole(player, runtime.wormholeHeadHole);
      stopAct1ArmAnimation(player);
      ModNetwork.sendTuskWormholeStateToTracking(player, false, runtime.wormholeSurfaceNormal, -1);
      clearWormholeRuntime(runtime);
   }

   private static void maintainWormholeProtection(ServerPlayer player, TuskRuntime.State runtime, boolean hidden) {
      player.noPhysics = true;
      player.setNoGravity(true);
      player.setInvisible(hidden || runtime.wormholeSavedInvisible);
      player.setDeltaMovement(Vec3.ZERO);
      player.fallDistance = 0.0F;
      Vec3 position = player.position();
      player.setBoundingBox(new AABB(position.x, position.y, position.z, position.x, position.y, position.z));
      player.hurtMarked = true;
   }

   private static void restoreWormholePlayerState(ServerPlayer player, TuskRuntime.State runtime) {
      player.noPhysics = runtime.wormholeSavedNoPhysics;
      player.setNoGravity(runtime.wormholeSavedNoGravity);
      player.setInvisible(runtime.wormholeSavedInvisible);
      player.refreshDimensions();
      player.setDeltaMovement(Vec3.ZERO);
      player.fallDistance = 0.0F;
   }

   private static void clearWormholeRuntime(TuskRuntime.State runtime) {
      runtime.wormholePhase = 0;
      runtime.wormholePhaseTicks = 0;
      runtime.wormholeDoingTicks = 0;
      runtime.wormholeShotsRemaining = 0;
      runtime.wormholeShotIntervalTicks = 0;
      runtime.wormholeTimedOut = false;
      runtime.wormholeHeadHoleSpawned = false;
      runtime.wormholeVolleyAnimationInitialized = false;
      runtime.wormholeEvolutionShiftHold = false;
      runtime.wormholeForwardInput = 0.0F;
      runtime.wormholeLeftInput = 0.0F;
      runtime.wormholeHeadHole = null;
      runtime.wormholeTravelHole = null;
      runtime.wormholeTarget = null;
   }

   private static boolean isWormholeHoldActive(ServerPlayer player, TuskRuntime.State runtime) {
      return runtime.held[2] || runtime.wormholeEvolutionShiftHold;
   }

   static boolean isWormholeAmmoReservationActive(TuskRuntime.State runtime) {
      return runtime != null && (runtime.wormholePhase != 0 || runtime.act3HandWormholeActive || runtime.act3HandWormholeReleasing);
   }

   public static boolean isWormholeProtected(ServerPlayer player) {
      if (player != null && StandManager.getStandType(player).orElse(null) == StandType.TUSK) {
         int phase = TuskRuntime.state(player).wormholePhase;
         return phase == 1 || phase == 2;
      } else {
         return false;
      }
   }

   private static void spawnWormholeHeadEffect(ServerPlayer player, TuskRuntime.State runtime) {
      if (!runtime.wormholeHeadHoleSpawned) {
         runtime.wormholeHeadHoleSpawned = true;
         TuskCombatHandler.Act3HeadAttachment attachment = act3HeadAttachment(player, runtime);
         Vec3 target = attachment.position();
         Vec3 origin = act1PalmPosition(player, runtime, runtime.wormholeHeadShotRight);
         ModNetwork.sendTuskAct1ShotVfxToTracking(player, origin, target, false, 0.5F, runtime.wormholeHeadShotRight);
         TuskRotationHoleEntity headHole = spawnWormholeHole(player, target, player, attachment.normal(), 2, runtime.wormholeSurfaceColor);
         if (headHole != null) {
            headHole.configureAct3Hand(runtime.wormholeHeadShotRight);
            runtime.wormholeHeadHole = headHole.getUUID();
         }
      }
   }

   private static void updateWormholeHeadAttachment(ServerPlayer player, TuskRuntime.State runtime) {
      TuskRotationHoleEntity headHole = resolveWormholeHole(player, runtime.wormholeHeadHole);
      if (headHole != null && headHole.isAct3HeadHole()) {
         TuskCombatHandler.Act3HeadAttachment attachment = act3HeadAttachment(player, runtime);
         headHole.updateAct3HeadAttachment(player, attachment.position(), attachment.normal());
      }
   }

   private static TuskRotationHoleEntity ensureWormholeTravelHole(ServerPlayer player, TuskRuntime.State runtime) {
      TuskRotationHoleEntity travelHole = resolveWormholeHole(player, runtime.wormholeTravelHole);
      if (travelHole != null && travelHole.isAct3TravelHole()) {
         return travelHole;
      } else {
         travelHole = spawnWormholeHole(player, runtime.wormholeSurfacePosition, runtime.wormholeSurfaceNormal, 3, runtime.wormholeSurfaceColor);
         if (travelHole != null) {
            runtime.wormholeTravelHole = travelHole.getUUID();
            runtime.wormholeSurfacePosition = travelHole.position();
            runtime.wormholeSurfaceNormal = travelHole.getSurfaceNormal();
         }

         return travelHole;
      }
   }

   private static TuskRotationHoleEntity spawnWormholeHole(ServerPlayer player, Vec3 position, Vec3 normal, int role, int color) {
      return spawnWormholeHole(player, position, null, normal, role, color);
   }

   private static TuskRotationHoleEntity spawnWormholeHole(ServerPlayer player, Vec3 position, LivingEntity target, Vec3 normal, int role, int color) {
      TuskRotationHoleEntity hole = new TuskRotationHoleEntity(player.level(), player, position, target, normal, role, color);
      return player.level().addFreshEntity(hole) ? hole : null;
   }

   private static TuskRotationHoleEntity resolveWormholeHole(ServerPlayer player, UUID uuid) {
      if (player != null && uuid != null) {
         return player.serverLevel().getEntity(uuid) instanceof TuskRotationHoleEntity hole ? hole : null;
      } else {
         return null;
      }
   }

   private static void collapseWormholeHole(ServerPlayer player, UUID uuid) {
      TuskRotationHoleEntity hole = resolveWormholeHole(player, uuid);
      if (hole != null) {
         hole.beginAct3Collapse();
      }
   }

   private static TuskCombatHandler.WormholeSurface findInitialWormholeSurface(ServerPlayer player) {
      Vec3 start = player.position().add(0.0, 0.35, 0.0);
      Vec3 end = start.add(0.0, -2.5, 0.0);
      BlockHitResult result = player.level().clip(new ClipContext(start, end, Block.COLLIDER, Fluid.NONE, player));
      if (result.getType() != Type.BLOCK) {
         return null;
      } else {
         Vec3 normal = Vec3.atLowerCornerOf(result.getDirection().getNormal());
         if (normal.y < 0.5) {
            return null;
         } else {
            BlockState state = player.level().getBlockState(result.getBlockPos());
            int color = state.getMapColor(player.level(), result.getBlockPos()).col & 16777215;
            if (color == 0) {
               color = 7892834;
            }

            return new TuskCombatHandler.WormholeSurface(result.getLocation(), normal, color);
         }
      }
   }

   private static Vec3 hiddenWormholePlayerPosition(ServerPlayer player, Vec3 surfacePosition, Vec3 normal) {
      if (normal.y < -0.75) {
         return surfacePosition.add(normal.scale((double)player.getEyeHeight() + 0.15));
      } else {
         return Math.abs(normal.y) < 0.75
            ? surfacePosition.add(normal.scale(0.48)).add(0.0, (double)(-player.getEyeHeight()) * 0.5, 0.0)
            : surfacePosition.add(normal.scale(0.04));
      }
   }

   private static Vec3 findWormholeExitPosition(ServerPlayer player, Vec3 surfacePosition, Vec3 normal) {
      double height = (double)player.getBbHeight();
      double halfWidth = (double)player.getBbWidth() * 0.5;
      Vec3 desired;
      if (normal.y < -0.75) {
         desired = surfacePosition.add(0.0, -height - 0.08, 0.0);
      } else if (Math.abs(normal.y) < 0.75) {
         desired = surfacePosition.add(normal.scale(halfWidth + 0.12)).add(0.0, -height * 0.5, 0.0);
      } else {
         desired = surfacePosition.add(0.0, 0.04, 0.0);
      }

      Vec3 nearestSafe = null;
      double nearestDistanceSqr = 1.0 / 0.0;

      for (int outwardStep = 0; outwardStep <= 8; outwardStep++) {
         Vec3 outward = normal.scale((double)outwardStep * 0.2);

         for (int verticalStep = -10; verticalStep <= 10; verticalStep++) {
            Vec3 candidate = desired.add(outward).add(0.0, (double)verticalStep * 0.2, 0.0);
            AABB box = new AABB(
               candidate.x - halfWidth,
               candidate.y,
               candidate.z - halfWidth,
               candidate.x + halfWidth,
               candidate.y + height,
               candidate.z + halfWidth
            );
            if (player.level().noCollision(player, box)) {
               double distanceSqr = candidate.distanceToSqr(desired);
               if (distanceSqr < nearestDistanceSqr) {
                  nearestSafe = candidate;
                  nearestDistanceSqr = distanceSqr;
               }
            }
         }
      }

      return nearestSafe != null ? nearestSafe : findSafeExit(player, desired);
   }

   private static Vec3 act3CameraAimOrigin(ServerPlayer player, TuskRuntime.State runtime) {
      Vec3 eye = player.getEyePosition();
      Vec3 start = runtime.aimStart;
      return isFinite(start) && start.distanceToSqr(eye) <= 36.0 ? start : eye;
   }

   private static Vec3 surfaceSafeAct3LaunchDirection(Vec3 requestedDirection, Vec3 surfaceNormal) {
      Vec3 normal = isFinite(surfaceNormal) && surfaceNormal.lengthSqr() > 1.0E-8 ? surfaceNormal.normalize() : new Vec3(0.0, 1.0, 0.0);
      Vec3 direction = isFinite(requestedDirection) && requestedDirection.lengthSqr() > 1.0E-8 ? requestedDirection.normalize() : normal;
      double outwardDot = direction.dot(normal);
      double minimumOutward = 0.2;
      if (outwardDot >= minimumOutward) {
         return direction;
      } else {
         Vec3 tangent = direction.subtract(normal.scale(outwardDot));
         if (tangent.lengthSqr() <= 1.0E-8) {
            tangent = Math.abs(normal.y) < 0.95 ? normal.cross(new Vec3(0.0, 1.0, 0.0)) : normal.cross(new Vec3(1.0, 0.0, 0.0));
         }

         tangent = tangent.normalize();
         double tangentScale = Math.sqrt(Math.max(0.0, 1.0 - minimumOutward * minimumOutward));
         return tangent.scale(tangentScale).add(normal.scale(minimumOutward)).normalize();
      }
   }

   private static LivingEntity findAct3HeartTarget(ServerPlayer player, Vec3 origin, Vec3 requestedDirection) {
      if (player != null && origin != null) {
         Vec3 aim = requestedDirection != null && requestedDirection.lengthSqr() > 1.0E-8 ? requestedDirection.normalize() : player.getViewVector(1.0F).normalize();
         double range = 48.0;
         AABB search = new AABB(origin, origin).inflate(range);
         LivingEntity best = null;
         double bestScore = 1.0 / 0.0;

         for (LivingEntity candidate : player.level().getEntitiesOfClass(LivingEntity.class, search, entity -> isValidWormholeTarget(player, entity))) {
            Vec3 toHeart = heartAimPoint(candidate).subtract(origin);
            double distanceSqr = toHeart.lengthSqr();
            if (!(distanceSqr <= 1.0E-8) && !(distanceSqr > range * range)) {
               double dot = toHeart.normalize().dot(aim);
               if (!(dot < 0.0)) {
                  double score = (1.0 - dot) * range * range + distanceSqr * 0.035;
                  if (score < bestScore) {
                     best = candidate;
                     bestScore = score;
                  }
               }
            }
         }

         return best;
      } else {
         return null;
      }
   }

   private static Vec3 heartAimPoint(LivingEntity target) {
      if (target == null) {
         return Vec3.ZERO;
      } else {
         double height = Math.max(0.1, Math.min((double)target.getBbHeight() - 0.05, (double)target.getBbHeight() * 0.68));
         double yaw = (double)(target.yBodyRot * 0.017453292F);
         Vec3 bodyForward = new Vec3(-Math.sin(yaw), 0.0, Math.cos(yaw));
         Vec3 bodyRight = bodyForward.cross(new Vec3(0.0, 1.0, 0.0));
         double leftOffset = Math.min(0.11, (double)target.getBbWidth() * 0.14);
         return target.position().add(0.0, height, 0.0).subtract(bodyRight.scale(leftOffset));
      }
   }

   private static LivingEntity findNearestWormholeTarget(ServerPlayer player) {
      double range = 48.0;
      return player.level()
         .getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(range), candidate -> isValidWormholeTarget(player, candidate))
         .stream()
         .min(Comparator.comparingDouble(player::distanceToSqr))
         .orElse(null);
   }

   private static boolean isValidWormholeTarget(ServerPlayer player, LivingEntity candidate) {
      return candidate != null
         && candidate != player
         && candidate != player.getVehicle()
         && !candidate.isPassengerOfSameVehicle(player)
         && candidate.isAlive()
         && !candidate.isRemoved()
         && !(candidate instanceof AbstractStandEntity)
         && (!(candidate instanceof Horse horse) || !horse.isTamed())
         && !player.isAlliedTo(candidate)
         && CombatTargetRules.canReceiveJojoAttack(player, candidate);
   }

   private static void syncWormholePresentation(ServerPlayer player, TuskRuntime.State runtime) {
      LivingEntity target = findLivingByUuid(player.serverLevel(), runtime.wormholeTarget);
      ModNetwork.sendTuskWormholeStateToTracking(player, true, runtime.wormholeSurfaceNormal, target == null ? -1 : target.getId());
   }

   private static void updateWormholeMovementInput(TuskRuntime.State runtime, float forwardInput, float leftInput) {
      runtime.wormholeForwardInput = Float.isFinite(forwardInput) ? Mth.clamp(forwardInput, -1.0F, 1.0F) : 0.0F;
      runtime.wormholeLeftInput = Float.isFinite(leftInput) ? Mth.clamp(leftInput, -1.0F, 1.0F) : 0.0F;
   }

   private static boolean beginAct4V(ServerPlayer player, TuskRuntime.State runtime) {
      if (!canBeginAct4V(player, runtime)) {
         return false;
      } else {
         Horse horse = (Horse)player.getVehicle();
         AbstractStandEntity standEntity = StandManager.findOwnedStand(player);
         TuskStandEntity stand = (TuskStandEntity)standEntity;
         float horseYaw = horse.getYRot();
         float yawRadians = horseYaw * 0.017453292F;
         Vec3 forward = new Vec3((double)(-Mth.sin(yawRadians)), 0.0, (double)Mth.cos(yawRadians));
         Vec3 right = new Vec3(forward.z, 0.0, -forward.x);
         Vec3 mountedDashOrigin = player.position();
         Vec3 floatingPosition = new Vec3(horse.getX(), mountedDashOrigin.y, horse.getZ())
            .add(forward.scale(ACT4_V_PLAYER_FORWARD_FROM_HORSE))
            .add(right.scale(ACT4_V_PLAYER_RIGHT_FROM_HORSE))
            .add(0.0, ACT4_V_PLAYER_UP_FROM_RIDER, 0.0);
         keepOnlyHeldSlots(runtime, 4, runtime.act3ZAct4VBridge ? 1 : -1);
         runtime.act4VActive = true;
         runtime.act4VExplicitVInputSeen = !runtime.act3ZAct4VBridge;
         runtime.act4VReleaseQueued = false;
         runtime.act4VTicks = 0;
         runtime.act4VDashTarget = floatingPosition;
         runtime.act4VDashTicksRemaining = Math.max(1, ACT4_V_DASH_TICKS);
         runtime.act4VLockedYaw = horseYaw;
         runtime.act4VHorse = horse.getUUID();
         clearAct4VReleasePositionLock(runtime);
         StandManager.setBlocking(player, false);
         stand.setRemoteRushPositioned(false);
         stand.setAct4VReadyPositioned(false);
         stand.setActionState(StandActionState.IDLE);
         stand.setVisuallyHidden(true);
         stabilizeAct4VHorse(horse);
         forceAct4VDismount(player);
         if (!TuskAct4VTimeStopManager.start(player)) {
            runtime.act4VActive = false;
            runtime.act4VExplicitVInputSeen = false;
            runtime.act4VDashTarget = Vec3.ZERO;
            runtime.act4VDashTicksRemaining = 0;
            runtime.act4VHorse = null;
            stand.setVisuallyHidden(false);
            return false;
         } else {
            stand.restartSummonPresentationForAct4V();
            beginAct4VDash(player, runtime);
            ModNetwork.sendPlayerAnimationToTracking(player, "tusk_act_4");
            TuskSoundManager.playAct4VReady(player);
            if (SpinData.hasReadLessonFive(player) && SpinData.getCompletedLessons(player) == 4) {
               SpinManager.completeLesson(player, 5);
            }

            SpinManager.consumePreparedSpin(player);
            return true;
         }
      }
   }

   private static boolean canBeginAct4V(ServerPlayer player, TuskRuntime.State runtime) {
      if (player != null
         && runtime != null
         && !runtime.act4VActive
         && !isAct4VRemoteRushShotActive(player, runtime)
         && !runtime.act4VRemoteRushArmed
         && runtime.act4VRemoteRushTarget == null
         && runtime.act4VRushTicks <= 0
         && !isAct4RemoteRushShotActive(player, runtime)
         && !runtime.act4RemoteRushArmed
         && runtime.remoteRushTarget == null
         && runtime.rushTicks <= 0
         && !runtime.act4BarrageActive
         && TuskData.getTotalNails(player) > 0
         && SpinData.getSpinGauge(player) >= 1000
         && player.getVehicle() instanceof Horse) {
         AbstractStandEntity standEntity = StandManager.findOwnedStand(player);
         return standEntity instanceof TuskStandEntity && TuskAct4VTimeStopManager.canStart(player);
      } else {
         return false;
      }
   }

   private static boolean tryBeginAct3CompleteSpinV(ServerPlayer player, TuskRuntime.State runtime) {
      if (SpinData.getSpinGauge(player) < 1000) {
         return false;
      } else if (runtime.act2PrimaryCooldownTicks > 0 || !canBeginAct4V(player, runtime)) {
         return true;
      } else if (!TuskManager.unlockAndSelectAct4(player)) {
         return true;
      } else {
         runtime.act3ZAct4VBridge = true;
         runtime.held[4] = true;
         boolean started = beginAct4V(player, runtime);
         if (!started) {
            runtime.held[4] = false;
         } else {
            runtime.act2PrimaryCooldownEndTick = player.serverLevel().getGameTime() + 20L;
            runtime.act2PrimaryCooldownTicks = 20;
            TuskManager.sendSync(player);
         }

         return true;
      }
   }

   private static void requestAct4VRelease(ServerPlayer player, TuskRuntime.State runtime) {
      if (runtime.act4VActive) {
         if (runtime.act4VTicks < ACT4_V_INTRO_TICKS) {
            runtime.act4VReleaseQueued = true;
         } else {
            releaseAct4V(player, runtime);
         }
      }
   }

   private static void tickAct4V(ServerPlayer player, TuskRuntime.State runtime, int act, boolean combatMode) {
      if (runtime.act4VActive) {
         if (act == 4
            && combatMode
            && player.isAlive()
            && TuskAct4VTimeStopManager.isOwner(player)
            && StandManager.findOwnedStand(player) instanceof TuskStandEntity stand) {
            tickAct4VPlayerMotion(player, runtime);
            runtime.act4VTicks++;
            boolean standReady = runtime.act4VTicks >= ACT4_V_STAND_REVEAL_TICK;
            stand.setAct4VReadyPositioned(standReady);
            stand.setVisuallyHidden(!standReady);
            if (standReady) {
               stand.lockAct4VReadyTransform(player);
            }

            if (standReady && stand.getActionState() != StandActionState.TUSK_ACT4_V_READY) {
               stand.setActionState(StandActionState.TUSK_ACT4_V_READY);
            }

            if (runtime.act4VTicks >= ACT4_V_INTRO_TICKS) {
               if (!runtime.held[4]) {
                  releaseAct4V(player, runtime);
               } else {
                  if (runtime.act4VTicks == ACT4_V_INTRO_TICKS) {
                     ModNetwork.sendPlayerAnimationToTracking(player, "tusk_act4_shoot_ready");
                     TuskSoundManager.startAct4VAim(player);
                  }

                  int aimHoldTicks = runtime.act4VTicks - ACT4_V_INTRO_TICKS + 1;
                  if (aimHoldTicks >= Math.max(1, ACT4_V_AIM_AUTO_FIRE_TICKS)) {
                     releaseAct4V(player, runtime);
                  }
               }
            }
         } else {
            cancelAct4V(player, runtime, true);
         }
      }
   }

   private static void beginAct4VDash(ServerPlayer player, TuskRuntime.State runtime) {
      applyAct4VAimRotation(player, runtime);
      player.setNoGravity(true);
      Vec3 dash = runtime.act4VDashTarget.subtract(player.position()).scale(1.0 / (double)Math.max(1, runtime.act4VDashTicksRemaining));
      moveAct4VPlayer(player, dash);
   }

   private static void tickAct4VPlayerMotion(ServerPlayer player, TuskRuntime.State runtime) {
      applyAct4VAimRotation(player, runtime);
      player.setNoGravity(true);
      if (runtime.act4VDashTicksRemaining > 0) {
         runtime.act4VDashTicksRemaining--;
      }

      Vec3 motion;
      if (runtime.act4VDashTicksRemaining > 0) {
         motion = runtime.act4VDashTarget.subtract(player.position()).scale(1.0 / (double)runtime.act4VDashTicksRemaining);
      } else {
         motion = act4VDescentVector();
      }

      moveAct4VPlayer(player, motion);
   }

   private static void moveAct4VPlayer(ServerPlayer player, Vec3 motion) {
      player.setDeltaMovement(motion);
      player.move(MoverType.SELF, motion);
      player.connection.resetPosition();
      player.fallDistance = 0.0F;
      player.hurtMarked = true;
   }

   private static void applyAct4VAimRotation(ServerPlayer player, TuskRuntime.State runtime) {
      Vec3 aim = isFinite(runtime.aimDirection) && runtime.aimDirection.lengthSqr() > 1.0E-6
         ? runtime.aimDirection.normalize()
         : player.getViewVector(1.0F).normalize();
      Vec3 horizontal = new Vec3(aim.x, 0.0, aim.z);
      float yaw = horizontal.lengthSqr() > 1.0E-6 ? (float)(Mth.atan2(-horizontal.x, horizontal.z) * 57.2957763671875) : runtime.act4VLockedYaw;
      float pitch = (float)(-Math.asin(Mth.clamp(aim.y, -1.0, 1.0)) * 57.2957763671875);
      runtime.act4VLockedYaw = yaw;
      player.setYRot(yaw);
      player.yRotO = yaw;
      player.setXRot(pitch);
      player.xRotO = pitch;
      player.yBodyRot = yaw;
      player.yBodyRotO = yaw;
      player.setYHeadRot(yaw);
      player.yHeadRotO = yaw;
   }

   private static Vec3 act4VDescentVector() {
      return isFinite(ACT4_V_DESCENT_VECTOR) ? ACT4_V_DESCENT_VECTOR : new Vec3(0.0, -0.012, 0.0);
   }

   private static void releaseAct4V(ServerPlayer player, TuskRuntime.State runtime) {
      if (runtime.act4VActive) {
         TuskSoundManager.stopAct4VAim(player);
         forceAct4VDismount(player);
         applyAct4VAimRotation(player, runtime);
         player.connection.teleport(player.getX(), player.getY(), player.getZ(), player.getYRot(), player.getXRot());
         stabilizeAct4VHorse(player, runtime.act4VHorse);
         runtime.act4VActive = false;
         runtime.act4VExplicitVInputSeen = false;
         runtime.act4VReleaseQueued = false;
         runtime.act4VTicks = 0;
         runtime.act4VDashTarget = Vec3.ZERO;
         runtime.act4VDashTicksRemaining = 0;
         runtime.act4VHorse = null;
         beginAct4VReleasePositionLock(player, runtime);
         player.fallDistance = 0.0F;
         runtime.act4VFallDamageImmunityTicks = Math.max(runtime.act4VFallDamageImmunityTicks, Math.max(1, ACT4_V_FALL_DAMAGE_IMMUNITY_TICKS));
         player.connection.resetPosition();
         if (StandManager.findOwnedStand(player) instanceof TuskStandEntity stand) {
            stand.setAct4VReadyPositioned(false);
            stand.setRemoteRushPositioned(false);
            stand.setActionState(StandActionState.IDLE);
            stand.setVisuallyHidden(true);
            runtime.act4VRemoteRushArmed = true;
            runtime.act4VRemoteRushAwaitTicks = 0;
            runtime.act4VRemoteRushProjectile = null;
            runtime.act4VRemoteRushHole = null;
            ModNetwork.sendPlayerAnimationToTracking(player, "tusk_act4_shoot");
            boolean fired = fireNail(player, 4, 5, 0.0F, false, 1, 1.0F, null, false, null, null);
            TuskAct4VTimeStopManager.finish(player);
            if (!fired) {
               cancelAct4VRemoteRush(player, runtime);
            }
         } else {
            TuskAct4VTimeStopManager.finish(player);
         }
      }
   }

   private static void beginAct4VReleasePositionLock(ServerPlayer player, TuskRuntime.State runtime) {
      Vec3 anchor = player.position();
      runtime.act4VReleaseLockPosition = anchor;
      runtime.act4VReleasePositionLockTicks = Math.max(1, ACT4_V_RELEASE_POSITION_LOCK_TICKS);
      player.setNoGravity(true);
      player.setDeltaMovement(Vec3.ZERO);
      player.fallDistance = 0.0F;
      player.hurtMarked = true;
   }

   private static void tickAct4VReleasePositionLock(ServerPlayer player, TuskRuntime.State runtime) {
      if (runtime.act4VReleasePositionLockTicks > 0) {
         Vec3 anchor = runtime.act4VReleaseLockPosition;
         if (!isFinite(anchor)) {
            clearAct4VReleasePositionLock(runtime);
            player.setNoGravity(false);
         } else {
            player.setNoGravity(true);
            player.setPos(anchor.x, anchor.y, anchor.z);
            player.setDeltaMovement(Vec3.ZERO);
            player.fallDistance = 0.0F;
            player.connection.resetPosition();
            player.hurtMarked = true;
            runtime.act4VReleasePositionLockTicks--;
            if (runtime.act4VReleasePositionLockTicks <= 0) {
               runtime.act4VReleaseLockPosition = Vec3.ZERO;
               player.setNoGravity(false);
               player.setDeltaMovement(0.0, Math.min(-0.001, ACT4_V_RELEASE_INITIAL_FALL_SPEED), 0.0);
               player.fallDistance = 0.0F;
               player.connection.resetPosition();
               player.hurtMarked = true;
            }
         }
      }
   }

   private static void clearAct4VReleasePositionLock(TuskRuntime.State runtime) {
      runtime.act4VReleasePositionLockTicks = 0;
      runtime.act4VReleaseLockPosition = Vec3.ZERO;
   }

   public static boolean isAct4VReleasePositionLocked(ServerPlayer player) {
      return player != null && TuskRuntime.state(player).act4VReleasePositionLockTicks > 0;
   }

   private static void forceAct4VDismount(ServerPlayer player) {
      if (player.isPassenger()) {
         player.removeVehicle();
      }

      SpinHorseController.cancelPendingDismount(player);
   }

   private static void stabilizeAct4VHorse(ServerPlayer player, UUID horseUuid) {
      if (player != null && horseUuid != null) {
         if (player.serverLevel().getEntity(horseUuid) instanceof Horse horse) {
            stabilizeAct4VHorse(horse);
         }
      }
   }

   private static void stabilizeAct4VHorse(Horse horse) {
      if (horse != null) {
         horse.setDeltaMovement(Vec3.ZERO);
         horse.setSprinting(false);
         horse.fallDistance = 0.0F;
         horse.hurtMarked = true;
      }
   }

   private static void cancelAct4V(ServerPlayer player, TuskRuntime.State runtime, boolean restoreStand) {
      if (runtime.act4VActive) {
         TuskSoundManager.stopAct4VAim(player);
         runtime.act4VActive = false;
         runtime.act4VExplicitVInputSeen = false;
         runtime.act4VReleaseQueued = false;
         runtime.act4VTicks = 0;
         runtime.act4VDashTarget = Vec3.ZERO;
         runtime.act4VDashTicksRemaining = 0;
         stabilizeAct4VHorse(player, runtime.act4VHorse);
         runtime.act4VHorse = null;
         clearAct4VReleasePositionLock(runtime);
         runtime.held[4] = false;
         player.setNoGravity(false);
         player.setDeltaMovement(Vec3.ZERO);
         player.fallDistance = 0.0F;
         TuskAct4VTimeStopManager.finish(player);
         if (StandManager.findOwnedStand(player) instanceof TuskStandEntity stand) {
            stand.setAct4VReadyPositioned(false);
            if (restoreStand) {
               stand.setVisuallyHidden(false);
            }

            if (stand.getActionState() == StandActionState.TUSK_ACT4_V_READY) {
               stand.setActionState(StandActionState.IDLE);
            }
         }

         ModNetwork.sendPlayerAnimationToTracking(player, "tusk_idle");
      }
   }

   public static void cancelAct4VForLogout(ServerPlayer player) {
      if (player != null) {
         TuskRuntime.State runtime = TuskRuntime.state(player);
         cancelAct4V(player, runtime, true);
         cancelAct4VRemoteRush(player, runtime);
      }
   }

   public static void resetForPowerChange(ServerPlayer player) {
      if (player != null) {
         TuskRuntime.State runtime = TuskRuntime.state(player);
         recoverPersistedTuskGravity(player, runtime);
         TuskHerbalTeaSequence.forceStop(player);
         cancelAct4V(player, runtime, false);
         cancelAct4VRemoteRush(player, runtime);
         cancelAct4RemoteRush(player, runtime);
         stopAct4Barrage(player, runtime, false);
         cancelAct1AttackStates(player, runtime, false, true);
         cancelAct2States(player, runtime, true);
         cancelAct3PrimaryAim(player, runtime, true);
         finishAct3HandWormhole(player, runtime, true);
         cancelNailGlide(player, runtime, false);
         if (runtime.wormholePhase != 0) {
            finishWormholeImmediately(player, runtime);
         }

         clearAct4VReleasePositionLock(runtime);
         Arrays.fill(runtime.held, false);
         ServerPlayerMovementLock.release(player);
         StandBarrageMiningSystem.pause(player);
         TuskSoundManager.stopAct2NailCue(player);
         TuskSoundManager.stopAct4VAim(player);
         TuskSoundManager.stopAct4VHit(player);
         if (StandManager.findOwnedStand(player) instanceof TuskStandEntity stand) {
            TuskSoundManager.stopBarrage(player, stand);
            stand.setRemoteRushPositioned(false);
            stand.setAct4VReadyPositioned(false);
            stand.setVisuallyHidden(false);
            stand.cancelCombatActions();
            stand.finishSummonPresentation();
         }

         ModNetwork.sendTuskGlideStateToTracking(player, false, Vec3.ZERO, Vec3.ZERO, Vec3.ZERO);
         ModNetwork.sendTuskWormholeStateToTracking(player, false, Vec3.ZERO, -1);
         ModNetwork.sendPlayerAnimationToTracking(player, "tusk_arm_stop");
         player.fallDistance = 0.0F;
         player.hurtMarked = true;
      }
   }

   public static boolean consumeAct4VFallDamageImmunity(ServerPlayer player) {
      if (player == null) {
         return false;
      } else {
         TuskRuntime.State runtime = TuskRuntime.state(player);
         if (runtime.act4VFallDamageImmunityTicks <= 0) {
            return false;
         } else {
            runtime.act4VFallDamageImmunityTicks = 0;
            player.fallDistance = 0.0F;
            return true;
         }
      }
   }

   public static boolean isAct4VInvulnerable(ServerPlayer player) {
      if (player == null) {
         return false;
      } else {
         TuskRuntime.State runtime = TuskRuntime.state(player);
         return runtime.act4VActive
            || runtime.act4VRemoteRushArmed
            || runtime.act4VRemoteRushTarget != null
            || runtime.act4VRushTicks > 0
            || runtime.act4VHitSequenceActive;
      }
   }

   private static void beginAct4RemoteRushMarker(ServerPlayer player, TuskRuntime.State runtime) {
      if (!isAct4RemoteRushShotActive(player, runtime)
         && !runtime.act4RemoteRushArmed
         && runtime.act4RemoteRushCooldownTicks <= 0
         && runtime.remoteRushTarget == null
         && !runtime.act4VActive
         && !runtime.act4VHitSequenceActive
         && !runtime.act4BarrageActive
         && TuskData.getTotalNails(player) > 0) {
         if (StandManager.findOwnedStand(player) instanceof TuskStandEntity tuskStand) {
            if (!TuskTimeStopNailBarrageSupport.tryTriggerImmediateAct4TimeStopHit(player, runtime)) {
               keepOnlyHeldSlots(runtime, 2, -1);
               StandManager.setBlocking(player, false);
               tuskStand.cancelCombatActions();
               runtime.act4RemoteRushArmed = true;
               runtime.act4RemoteRushAwaitTicks = 0;
               runtime.act4RemoteRushProjectile = null;
               runtime.act4RemoteRushHole = null;
               tuskStand.setRemoteRushPositioned(false);
               tuskStand.setVisuallyHidden(true);
               playAct1AimAnimation(player);
            }
         }
      }
   }

   private static void releaseAct4RemoteRushMarker(ServerPlayer player, TuskRuntime.State runtime) {
      if (runtime.act4RemoteRushArmed) {
         boolean fired = fireNail(player, 4, 3, 4.0F, false, 1);
         TuskTimeStopNailBarrageSupport.onRemoteRushNailFired(player, fired);
         if (!fired) {
            cancelAct4RemoteRush(player, runtime);
         }
      }
   }

   public static void registerAct4RemoteRushHole(ServerPlayer owner, TuskRotationHoleEntity hole) {
      if (owner != null && hole != null && hole.isOwnedBy(owner)) {
         TuskRuntime.State runtime = TuskRuntime.state(owner);
         runtime.act4RemoteRushShotEntity = hole.getUUID();
         if (runtime.act4RemoteRushArmed && TuskData.getCurrentAct(owner) == 4) {
            runtime.act4RemoteRushProjectile = null;
            runtime.act4RemoteRushHole = hole.getUUID();
            runtime.act4RemoteRushAwaitTicks = 161;
         }
      }
   }

   public static boolean beginRemoteRush(ServerPlayer owner, LivingEntity target, TuskRotationHoleEntity sourceHole) {
      return beginRemoteRush(owner, target, sourceHole, false);
   }

   public static boolean beginRemoteRushFromProjectile(ServerPlayer owner, LivingEntity target, TuskRotationHoleEntity sourceHole) {
      return beginRemoteRush(owner, target, sourceHole, true);
   }

   private static boolean beginRemoteRush(ServerPlayer owner, LivingEntity target, TuskRotationHoleEntity sourceHole, boolean directProjectileHit) {
      if (owner != null
         && target != null
         && sourceHole != null
         && sourceHole.isOwnedBy(owner)
         && TuskData.getCurrentAct(owner) == 4
         && CombatModeData.isCombatMode(owner)
         && target.isAlive()
         && target != owner
         && !owner.isAlliedTo(target)
         && CombatTargetRules.canReceiveJojoAttack(owner, target)) {
         TuskRuntime.State runtime = TuskRuntime.state(owner);
         if (runtime.act4RemoteRushArmed
            && !runtime.act4BarrageActive
            && runtime.act4RemoteRushHole != null
            && runtime.act4RemoteRushHole.equals(sourceHole.getUUID())) {
            if (StandManager.findOwnedStand(owner) instanceof TuskStandEntity stand) {
               if (TuskTimeStopNailBarrageSupport.consumeTimeStopChumimin(owner)) {
                  return beginAct4VHitSequence(owner, target, sourceHole);
               } else {
                  Vec3 outward = sourceHole.getSurfaceNormal().multiply(1.0, 0.0, 1.0);
                  if (outward.lengthSqr() <= 1.0E-8) {
                     outward = owner.position().subtract(target.position()).multiply(1.0, 0.0, 1.0);
                  }

                  if (outward.lengthSqr() <= 1.0E-8) {
                     outward = new Vec3(0.0, 0.0, 1.0);
                  }

                  outward = outward.normalize();
                  double feetY = Mth.clamp(sourceHole.getY() - (double)stand.getBbHeight() * 0.45, target.getY() - 0.2, target.getY() + 0.35);
                  Vec3 emergence = new Vec3(sourceHole.getX(), feetY, sourceHole.getZ()).add(outward.scale(1.65));
                  runtime.act4RemoteRushArmed = false;
                  runtime.act4RemoteRushAwaitTicks = 0;
                  runtime.act4RemoteRushProjectile = null;
                  runtime.act4RemoteRushHole = null;
                  runtime.remoteRushTarget = target.getUUID();
                  runtime.remoteRushPosition = emergence;
                  runtime.rushTicks = directProjectileHit ? 100 : 40;
                  stand.setRemoteRushPositioned(true);
                  stand.setPos(emergence.x, emergence.y, emergence.z);
                  stand.setOldPosAndRot();
                  faceRemoteRushTarget(stand, target);
                  stand.setActionState(StandActionState.PUNCH_RUSH);
                  stand.setVisuallyHidden(false);
                  TuskSoundManager.startBarrage(owner, stand);
                  return true;
               }
            } else {
               return false;
            }
         } else {
            return false;
         }
      } else {
         return false;
      }
   }

   private static void tickRemoteRush(ServerPlayer player, TuskRuntime.State runtime) {
      isAct4RemoteRushShotActive(player, runtime);
      if (runtime.act4RemoteRushArmed
         && (runtime.act4RemoteRushProjectile != null || runtime.act4RemoteRushHole != null)
         && runtime.act4RemoteRushAwaitTicks > 0
         && --runtime.act4RemoteRushAwaitTicks <= 0) {
         cancelAct4RemoteRush(player, runtime);
      } else if (runtime.rushTicks > 0 && runtime.remoteRushTarget != null) {
         LivingEntity target = findLivingByUuid(player.serverLevel(), runtime.remoteRushTarget);
         if (target != null && target.isAlive() && StandManager.findOwnedStand(player) instanceof TuskStandEntity stand && stand.isRemoteRushPositioned()) {
            Vec3 current = stand.position();
            Vec3 horizontal = target.position().subtract(current).multiply(1.0, 0.0, 1.0);
            if (horizontal.lengthSqr() <= 1.0E-8) {
               horizontal = player.getViewVector(1.0F).multiply(1.0, 0.0, 1.0);
            }

            if (horizontal.lengthSqr() <= 1.0E-8) {
               horizontal = new Vec3(0.0, 0.0, 1.0);
            }

            Vec3 forward = horizontal.normalize();
            Vec3 desired = target.position().subtract(forward.scale(0.78));
            Vec3 movement = desired.subtract(current);
            if (movement.lengthSqr() > 0.09) {
               movement = movement.normalize().scale(0.3);
            }

            Vec3 next = current.add(movement);
            runtime.remoteRushPosition = next;
            stand.setPos(next.x, next.y, next.z);
            faceRemoteRushTarget(stand, target);
            if (runtime.rushTicks % 1 == 0) {
               TheWorldCombatHandler.executeRushHit(player, false, 1.1F);
            }

            runtime.rushTicks--;
            if (runtime.rushTicks <= 0) {
               cancelAct4RemoteRush(player, runtime);
            }

            return;
         }

         cancelAct4RemoteRush(player, runtime);
      }
   }

   private static boolean isAct4RemoteRushShotActive(ServerPlayer player, TuskRuntime.State runtime) {
      if (runtime.act4RemoteRushShotEntity == null) {
         return false;
      } else {
         Entity entity = player.serverLevel().getEntity(runtime.act4RemoteRushShotEntity);
         boolean active = entity != null
            && !entity.isRemoved()
            && (
               entity instanceof TuskNailProjectile projectile && projectile.getMode() == 3 && projectile.getOwner() == player
                  || entity instanceof TuskRotationHoleEntity hole && hole.isOwnedBy(player)
            );
         if (!active) {
            runtime.act4RemoteRushShotEntity = null;
         }

         return active;
      }
   }

   private static void faceRemoteRushTarget(TuskStandEntity stand, LivingEntity target) {
      Vec3 horizontal = target.position().subtract(stand.position()).multiply(1.0, 0.0, 1.0);
      if (!(horizontal.lengthSqr() <= 1.0E-8)) {
         float yaw = (float)(Mth.atan2(-horizontal.x, horizontal.z) * 57.2957763671875);
         stand.setYRot(yaw);
         stand.yRotO = yaw;
         stand.yBodyRot = yaw;
         stand.yBodyRotO = yaw;
         stand.setYHeadRot(yaw);
         stand.yHeadRotO = yaw;
      }
   }

   private static void cancelAct4RemoteRush(ServerPlayer player, TuskRuntime.State runtime) {
      TuskTimeStopNailBarrageSupport.clearRemoteRushTimeStopFlag(player);
      boolean wasInvolved = runtime.act4RemoteRushArmed
         || runtime.act4RemoteRushProjectile != null
         || runtime.act4RemoteRushHole != null
         || runtime.remoteRushTarget != null
         || runtime.rushTicks > 0;
      if (wasInvolved) {
         runtime.act4RemoteRushArmed = false;
         runtime.act4RemoteRushAwaitTicks = 0;
         runtime.act4RemoteRushProjectile = null;
         runtime.act4RemoteRushHole = null;
         runtime.remoteRushTarget = null;
         runtime.remoteRushPosition = Vec3.ZERO;
         runtime.rushTicks = 0;
         if (StandManager.findOwnedStand(player) instanceof TuskStandEntity stand) {
            TuskSoundManager.stopBarrage(player, stand);
            stand.setRemoteRushPositioned(false);
            stand.setVisuallyHidden(false);
            if (stand.getActionState() == StandActionState.PUNCH_RUSH || stand.getActionState() == StandActionState.BARRAGE) {
               stand.setActionState(StandActionState.IDLE);
            }

            if (stand.getAct() == 4) {
               stand.restartSummonPresentation();
            }
         }
      }
   }

   public static void registerAct4VRemoteRushHole(ServerPlayer owner, TuskRotationHoleEntity hole) {
      if (owner != null && hole != null && hole.isOwnedBy(owner) && hole.isAct4VRushMarker()) {
         TuskRuntime.State runtime = TuskRuntime.state(owner);
         runtime.act4VRemoteRushShotEntity = hole.getUUID();
         if (runtime.act4VRemoteRushArmed && TuskData.getCurrentAct(owner) == 4) {
            runtime.act4VRemoteRushProjectile = null;
            runtime.act4VRemoteRushHole = hole.getUUID();
            runtime.act4VRemoteRushAwaitTicks = 161;
         }
      }
   }

   public static boolean beginAct4VRemoteRush(ServerPlayer owner, LivingEntity target, TuskRotationHoleEntity sourceHole) {
      return beginAct4VRemoteRush(owner, target, sourceHole, false);
   }

   public static boolean beginAct4VRemoteRushFromProjectile(ServerPlayer owner, LivingEntity target, TuskRotationHoleEntity sourceHole) {
      return beginAct4VRemoteRush(owner, target, sourceHole, true);
   }

   private static boolean beginAct4VRemoteRush(ServerPlayer owner, LivingEntity target, TuskRotationHoleEntity sourceHole, boolean directProjectileHit) {
      if (owner != null
         && target != null
         && sourceHole != null
         && sourceHole.isOwnedBy(owner)
         && sourceHole.isAct4VRushMarker()
         && TuskData.getCurrentAct(owner) == 4
         && CombatModeData.isCombatMode(owner)
         && target.isAlive()
         && target != owner
         && !owner.isAlliedTo(target)
         && CombatTargetRules.canReceiveJojoAttack(owner, target)) {
         TuskRuntime.State runtime = TuskRuntime.state(owner);
         return runtime.act4VRemoteRushArmed
               && !runtime.act4VHitSequenceActive
               && !runtime.act4BarrageActive
               && runtime.act4VRemoteRushHole != null
               && runtime.act4VRemoteRushHole.equals(sourceHole.getUUID())
            ? beginAct4VHitSequence(owner, target, sourceHole)
            : false;
      } else {
         return false;
      }
   }

   public static boolean isActiveAct4VHitVictim(Entity entity) {
      if (entity instanceof LivingEntity victim && entity.level() instanceof ServerLevel serverLevel) {
         UUID ownerUuid = ACT4_V_SEQUENCE_VICTIMS.get(victim.getUUID());
         if (ownerUuid == null) {
            return false;
         }

         ServerPlayer owner = serverLevel.getServer().getPlayerList().getPlayer(ownerUuid);
         if (owner != null && owner.serverLevel() == serverLevel) {
            TuskRuntime.State runtime = TuskRuntime.state(owner);
            return runtime.act4VHitSequenceActive && runtime.act4VRemoteRushTarget != null && runtime.act4VRemoteRushTarget.equals(victim.getUUID());
         }

         return false;
      }

      return false;
   }

   private static boolean beginAct4VHitSequence(ServerPlayer owner, LivingEntity target, TuskRotationHoleEntity sourceHole) {
      if (owner != null) {
         Optional var10000 = JComponentPlatformUtils.getTimeStopData(owner);
         if (var10000.isPresent()) {
            ((CommonTimeStopComponent)var10000.get()).setTicks(0);
         }
      }

      if (target != null) {
         Optional var12 = JComponentPlatformUtils.getTimeStopData(target);
         if (var12.isPresent()) {
            ((CommonTimeStopComponent)var12.get()).setTicks(0);
         }
      }

      if (sourceHole != null) {
         Optional var13 = JComponentPlatformUtils.getTimeStopData(sourceHole);
         if (var13.isPresent()) {
            ((CommonTimeStopComponent)var13.get()).setTicks(0);
         }
      }

      if (owner != null) {
         AbstractStandEntity runtime = StandManager.findOwnedStand(owner);
         if (runtime != null) {
            Optional var14 = JComponentPlatformUtils.getTimeStopData(runtime);
            if (var14.isPresent()) {
               ((CommonTimeStopComponent)var14.get()).setTicks(0);
            }
         }
      }

      if (owner != null
         && target != null
         && CombatModeData.isCombatMode(owner)
         && target.isAlive()
         && target != owner
         && !owner.isAlliedTo(target)
         && CombatTargetRules.canReceiveJojoAttack(owner, target)) {
         TuskRuntime.State runtime = TuskRuntime.state(owner);
         if (!runtime.act4VHitSequenceActive && !runtime.act4BarrageActive) {
            UUID existingOwner = ACT4_V_SEQUENCE_VICTIMS.get(target.getUUID());
            if (existingOwner != null && !existingOwner.equals(owner.getUUID())) {
               return false;
            } else if (StandManager.findOwnedStand(owner) instanceof TuskStandEntity stand) {
               cancelAct4RemoteRush(owner, runtime);
               clearAct4VReleasePositionLock(runtime);
               TuskCombatHandler.GroundHolePlacement placement = findAct4VGroundHolePlacement(owner, target);
               TuskRotationHoleEntity cinematicHole = new TuskRotationHoleEntity(
                  owner.level(), owner, placement.surfacePosition, null, new Vec3(0.0, 1.0, 0.0), 1, placement.surfaceColor
               );
               cinematicHole.setAct4VRushMarker(true);
               if (!owner.level().addFreshEntity(cinematicHole)) {
                  return false;
               } else {
                  if (sourceHole != null) {
                     sourceHole.discard();
                  }

                  if (target.isPassenger()) {
                     target.stopRiding();
                  }

                  if (owner.isPassenger()) {
                     forceAct4VDismount(owner);
                  }

                  boolean var10001;
                  label67: {
                     ACT4_V_SEQUENCE_VICTIMS.put(target.getUUID(), owner.getUUID());
                     runtime.act4VRemoteRushArmed = false;
                     runtime.act4VRemoteRushAwaitTicks = 0;
                     runtime.act4VRemoteRushProjectile = null;
                     runtime.act4VRemoteRushHole = null;
                     runtime.act4VRemoteRushTarget = target.getUUID();
                     runtime.act4VRemoteRushPosition = placement.surfacePosition;
                     runtime.act4VRemoteRushShotEntity = cinematicHole.getUUID();
                     runtime.act4VRushTicks = 0;
                     runtime.act4VHitSequenceActive = true;
                     runtime.act4VHitSequenceTicks = 0;
                     runtime.act4VHitCinematicFinished = false;
                     runtime.act4VHitSequenceHole = cinematicHole.getUUID();
                     runtime.act4VHitStandSurfacePosition = placement.surfacePosition;
                     runtime.act4VHitVictimLockPosition = target.position();
                     runtime.act4VHitVictimYaw = target.getYRot();
                     runtime.act4VHitVictimPitch = target.getXRot();
                     runtime.act4VHitVictimHadNoGravity = target.isNoGravity();
                     if (target instanceof Mob mob && mob.isNoAi()) {
                        var10001 = true;
                        break label67;
                     }

                     var10001 = false;
                  }

                  runtime.act4VHitVictimHadNoAi = var10001;
                  target.setNoGravity(true);
                  if (target instanceof Mob mob) {
                     mob.setNoAi(true);
                  }

                  Vec3 toVictim = runtime.act4VHitVictimLockPosition.subtract(placement.surfacePosition).multiply(1.0, 0.0, 1.0);
                  toVictim = toVictim.lengthSqr() > 1.0E-6 ? toVictim.normalize() : horizontalLook(owner);
                  Vec3 ownerLockPos = resolveSequenceOwnerPosition(owner.serverLevel(), owner, runtime.act4VHitVictimLockPosition, toVictim);
                  runtime.act4VHitOwnerHadNoGravity = false;
                  runtime.act4VHitOwnerLockPosition = ownerLockPos;
                  owner.setNoGravity(false);
                  ServerPlayerMovementLock.apply(owner, ownerLockPos.x, ownerLockPos.y, ownerLockPos.z);
                  owner.connection.teleport(ownerLockPos.x, ownerLockPos.y, ownerLockPos.z, owner.getYRot(), owner.getXRot());
                  lockOwnerDuringSequence(owner, runtime.act4VHitOwnerLockPosition, runtime.act4VHitStandSurfacePosition, runtime.act4VHitVictimLockPosition, 0);
                  ModNetwork.sendPlayerAnimationToTracking(owner, "tusk_idle");

                  lockAct4VHitVictim(target, runtime, 0);
                  stand.setAct4VReadyPositioned(false);
                  stand.setRemoteRushPositioned(true);
                  stand.setPos(
                     placement.surfacePosition.x, placement.surfacePosition.y - ACT4_V_HIT_STAND_BURIED_DEPTH, placement.surfacePosition.z
                  );
                  stand.setOldPosAndRot();
                  faceRemoteRushTarget(stand, target);
                  stand.setActionState(StandActionState.IDLE);
                  stand.setVisuallyHidden(true);
                  ModNetwork.sendTuskAct4VHitSequenceToTracking(owner, target, stand, cinematicHole, ACT4_V_HIT_EXECUTION_END_TICK);
                  if (target instanceof com.jojo.mod.mob.DioBossEntity dio) {
                     com.jojo.mod.mob.StandMobSupport.playSound(
                        owner.serverLevel(), dio, (net.minecraft.sounds.SoundEvent)com.jojo.mod.registry.ModSounds.THE_WORLD_TIME_STOP.get(), 2.0F, 1.0F
                     );
                     for (com.jojo.mod.stand.entity.TheWorldStandEntity dioStand : owner.serverLevel().getEntitiesOfClass(
                        com.jojo.mod.stand.entity.TheWorldStandEntity.class,
                        dio.getBoundingBox().inflate(32.0),
                        s -> dio.getUUID().equals(s.getOwnerUuid().orElse(null))
                     )) {
                        dioStand.setActionState(StandActionState.TIME_STOP_CAST);
                     }
                  }
                  return true;
               }
            } else {
               return false;
            }
         } else {
            return false;
         }
      } else {
         return false;
      }
   }

   private static void tickAct4VRemoteRush(ServerPlayer player, TuskRuntime.State runtime) {
      if (runtime.act4VHitSequenceActive) {
         tickAct4VHitSequence(player, runtime);
      } else {
         isAct4VRemoteRushShotActive(player, runtime);
         if (runtime.act4VRemoteRushArmed
            && (runtime.act4VRemoteRushProjectile != null || runtime.act4VRemoteRushHole != null)
            && runtime.act4VRemoteRushAwaitTicks > 0
            && --runtime.act4VRemoteRushAwaitTicks <= 0) {
            cancelAct4VRemoteRush(player, runtime);
         } else if (runtime.act4VRushTicks > 0 && runtime.act4VRemoteRushTarget != null) {
            LivingEntity target = findLivingByUuid(player.serverLevel(), runtime.act4VRemoteRushTarget);
            if (target != null && target.isAlive() && StandManager.findOwnedStand(player) instanceof TuskStandEntity stand && stand.isRemoteRushPositioned()) {
               Vec3 current = stand.position();
               Vec3 horizontal = target.position().subtract(current).multiply(1.0, 0.0, 1.0);
               if (horizontal.lengthSqr() <= 1.0E-8) {
                  horizontal = player.getViewVector(1.0F).multiply(1.0, 0.0, 1.0);
               }

               if (horizontal.lengthSqr() <= 1.0E-8) {
                  horizontal = new Vec3(0.0, 0.0, 1.0);
               }

               Vec3 desired = target.position().subtract(horizontal.normalize().scale(0.78));
               Vec3 movement = desired.subtract(current);
               double maximumStep = 0.3;
               if (movement.lengthSqr() > maximumStep * maximumStep) {
                  movement = movement.normalize().scale(maximumStep);
               }

               Vec3 next = current.add(movement);
               runtime.act4VRemoteRushPosition = next;
               stand.setPos(next.x, next.y, next.z);
               faceRemoteRushTarget(stand, target);
               if (runtime.act4VRushTicks % 1 == 0) {
                  TheWorldCombatHandler.executeRushHit(player, false, 1.1F);
               }

               runtime.act4VRushTicks--;
               if (runtime.act4VRushTicks <= 0) {
                  cancelAct4VRemoteRush(player, runtime);
               }

               return;
            }

            cancelAct4VRemoteRush(player, runtime);
         }
      }
   }

   private static void tickAct4VHitSequence(ServerPlayer owner, TuskRuntime.State runtime) {
      int age = runtime.act4VHitSequenceTicks;
      LivingEntity victim = findLivingByUuid(owner.serverLevel(), runtime.act4VRemoteRushTarget);
      TuskStandEntity stand = StandManager.findOwnedStand(owner) instanceof TuskStandEntity tusk ? tusk : null;
      protectAct4VSequenceEntities(owner, runtime, stand);
      if (owner != null) {
         Optional var13 = JComponentPlatformUtils.getTimeStopData(owner);
         if (var13.isPresent()) {
            ((CommonTimeStopComponent)var13.get()).setTicks(0);
         }
      }

      if (victim != null) {
         Optional var14 = JComponentPlatformUtils.getTimeStopData(victim);
         if (var14.isPresent()) {
            ((CommonTimeStopComponent)var14.get()).setTicks(0);
         }
      }

      if (stand != null) {
         Optional var15 = JComponentPlatformUtils.getTimeStopData(stand);
         if (var15.isPresent()) {
            ((CommonTimeStopComponent)var15.get()).setTicks(0);
         }
      }

      if (owner.isAlive() && victim != null && victim.isAlive() && (age >= ACT4_V_HIT_END_TICK || stand != null && stand.isRemoteRushPositioned())) {
         if (age >= ACT4_V_HIT_EXECUTION_END_TICK) {
            forceKillAct4VVictim(owner, victim);
            cancelAct4VRemoteRush(owner, runtime);
         } else {
            if (age >= ACT4_V_HIT_END_TICK && !runtime.act4VHitCinematicFinished) {
               finishAct4VHitCinematicOwnerPhase(owner, runtime, stand);
            }

            if (victim.getHealth() < 4.0F) {
               victim.setHealth(Math.min(victim.getMaxHealth(), 4.0F));
            }

            victim.deathTime = 0;
            if (victim.getPose() != Pose.STANDING) {
               victim.setPose(Pose.STANDING);
            }

            lockOwnerDuringSequence(owner, runtime.act4VHitOwnerLockPosition, runtime.act4VHitStandSurfacePosition, runtime.act4VHitVictimLockPosition, age);
            lockAct4VHitVictim(victim, runtime, age);
            if (age == ACT4_V_HIT_ENEMY_SHATTER_TICK
               && (victim instanceof com.jojo.mod.mob.DioBossEntity || TuskTimeStopNailBarrageSupport.isAnyTimeStopActive(owner.serverLevel()))) {
               owner.serverLevel().playSound(
                  null, victim.getX(), victim.getEyeY(), victim.getZ(), net.minecraft.sounds.SoundEvents.GLASS_BREAK, net.minecraft.sounds.SoundSource.PLAYERS, 1.4F, 0.72F
               );
               owner.serverLevel().playSound(
                  null, victim.getX(), victim.getEyeY(), victim.getZ(), net.minecraft.sounds.SoundEvents.AMETHYST_CLUSTER_BREAK, net.minecraft.sounds.SoundSource.PLAYERS, 1.3F, 0.85F
               );
               com.jojo.mod.mob.StandMobSupport.playSound(
                  owner.serverLevel(), victim, (net.minecraft.sounds.SoundEvent)com.jojo.mod.registry.ModSounds.THE_WORLD_TIME_RESUME.get(), 1.6F, 1.05F
               );
            }

            if (age == ACT4_V_HIT_ENEMY_SHATTER_TICK + 4
               && (victim instanceof com.jojo.mod.mob.DioBossEntity || TuskTimeStopNailBarrageSupport.isAnyTimeStopActive(owner.serverLevel()))) {
               owner.serverLevel().playSound(
                  null, victim.getX(), victim.getEyeY(), victim.getZ(), net.minecraft.sounds.SoundEvents.GLASS_BREAK, net.minecraft.sounds.SoundSource.PLAYERS, 1.5F, 1.18F
               );
               owner.serverLevel().playSound(
                  null, victim.getX(), victim.getEyeY(), victim.getZ(), net.minecraft.sounds.SoundEvents.AMETHYST_BLOCK_CHIME, net.minecraft.sounds.SoundSource.PLAYERS, 1.3F, 0.65F
               );
            }

            if (age == ACT4_V_HIT_PLAYER_INTRO_START_TICK - 3
               && (victim instanceof com.jojo.mod.mob.DioBossEntity || TuskTimeStopNailBarrageSupport.isAnyTimeStopActive(owner.serverLevel()))) {
               owner.serverLevel().playSound(
                  null, victim.getX(), victim.getEyeY(), victim.getZ(), net.minecraft.sounds.SoundEvents.GLASS_BREAK, net.minecraft.sounds.SoundSource.PLAYERS, 1.6F, 0.55F
               );
               owner.serverLevel().playSound(
                  null, victim.getX(), victim.getEyeY(), victim.getZ(), net.minecraft.sounds.SoundEvents.AMETHYST_CLUSTER_BREAK, net.minecraft.sounds.SoundSource.PLAYERS, 1.4F, 1.15F
               );
            }

            if (age == ACT4_V_HIT_PLAYER_INTRO_START_TICK) {
               TuskSoundManager.startAct4VAim(owner);
               if (victim instanceof com.jojo.mod.mob.DioBossEntity dio) {
                  for (com.jojo.mod.stand.entity.TheWorldStandEntity dioStand : owner.serverLevel().getEntitiesOfClass(
                     com.jojo.mod.stand.entity.TheWorldStandEntity.class,
                     dio.getBoundingBox().inflate(32.0),
                     s -> dio.getUUID().equals(s.getOwnerUuid().orElse(null))
                  )) {
                     dioStand.setActionState(StandActionState.IDLE);
                  }
               }
            }

            if (age == ACT4_V_HIT_INTRO_FIRE_TICK) {
               TuskSoundManager.stopAct4VAim(owner);
               TuskSoundManager.playNailShot(owner, 5);
            }

            if (age == ACT4_V_HIT_INTRO_NAIL_IMPACT_TICK) {
               TuskSoundManager.playNailHit(owner, runtime.act4VHitStandSurfacePosition);
               TuskSoundManager.playWormholeOpen(owner, runtime.act4VHitStandSurfacePosition);
            }

            if (stand != null && age == ACT4_V_HIT_EMERGENCE_START_TICK) {
               stand.setVisuallyHidden(false);
               stand.setActionState(StandActionState.TUSK_ACT4_V_BARRAGE);
               TuskSoundManager.playAct4VHit(owner, victim);
            }

            if (stand != null && age < ACT4_V_HIT_END_TICK) {
               int seqAge = Math.max(0, age - ACT4_V_HIT_EMERGENCE_START_TICK);
               float emergence = computeStandEmergenceProgress(seqAge);
               Vec3 surface = runtime.act4VHitStandSurfacePosition;
               Vec3 toVictim = victim.position().subtract(surface);
               Vec3 forward = new Vec3(toVictim.x, 0.0, toVictim.z);
               forward = forward.lengthSqr() > 1.0E-6 ? forward.normalize() : horizontalLook(owner);
               double stepForward = computeStandStepForwardOffset(age);
               double stepArcY = computeStandStepVerticalArc(age);
               Vec3 steppedSurface = surface.add(forward.scale(stepForward));
               double standY = surface.y - ACT4_V_HIT_STAND_BURIED_DEPTH * (1.0 - (double)emergence) + stepArcY;
               runtime.act4VRemoteRushPosition = new Vec3(steppedSurface.x, standY, steppedSurface.z);
               stand.setPos(steppedSurface.x, standY, steppedSurface.z);
               stand.setDeltaMovement(Vec3.ZERO);
               faceRemoteRushTarget(stand, victim);
            }

            if (age == ACT4_V_HIT_BARRAGE_START_TICK) {
               ModNetwork.sendPlayerAnimationToTracking(owner, "tusk_act_4_last");
            }

            if (age >= ACT4_V_HIT_BARRAGE_START_TICK && age < ACT4_V_HIT_END_TICK) {
               float damage = Math.max(0.0F, ACT4_V_HIT_DAMAGE_PER_TICK);
               if (victim.getHealth() < 4.0F) {
                  victim.setHealth(Math.min(victim.getMaxHealth(), 4.0F));
               }

               victim.deathTime = 0;
               if (victim.getPose() != Pose.STANDING) {
                  victim.setPose(Pose.STANDING);
               }

               float minimumHealth = Math.max(0.01F, ACT4_V_HIT_NONLETHAL_MIN_HEALTH);
               if (damage > 0.0F && victim.getHealth() > minimumHealth + damage) {
                  victim.invulnerableTime = 0;
                  victim.hurtTime = 0;
                  victim.hurt(owner.damageSources().playerAttack(owner), damage);
               } else if (victim.getHealth() < minimumHealth) {
                  victim.setHealth(Math.min(victim.getMaxHealth(), minimumHealth));
               }

               victim.invulnerableTime = 0;
               victim.hurtTime = 0;
               if (victim.getHealth() < 4.0F) {
                  victim.setHealth(Math.min(victim.getMaxHealth(), 4.0F));
               }

               victim.deathTime = 0;
               if (victim.getPose() != Pose.STANDING) {
                  victim.setPose(Pose.STANDING);
               }

               lockAct4VHitVictim(victim, runtime, age);
            }

            runtime.act4VHitSequenceTicks++;
            TuskTimeStopNailBarrageSupport.onSequenceTick(owner, stand, victim, age);
         }
      } else {
         cancelAct4VRemoteRush(owner, runtime);
      }
   }

   private static void finishAct4VHitCinematicOwnerPhase(ServerPlayer owner, TuskRuntime.State runtime, TuskStandEntity stand) {
      runtime.act4VHitCinematicFinished = true;
      TuskSoundManager.stopAct4VAim(owner);
      ServerPlayerMovementLock.release(owner);
      ModNetwork.sendPlayerAnimationToTracking(owner, "tusk_act_4_sequence_stop");
      if (stand != null) {
         stand.setAct4VReadyPositioned(false);
         stand.setRemoteRushPositioned(false);
         stand.setVisuallyHidden(false);
         if (stand.getActionState() == StandActionState.TUSK_ACT4_V_BARRAGE) {
            stand.setActionState(StandActionState.IDLE);
         }

         if (stand.getAct() == 4) {
            stand.restartSummonPresentation();
         }
      }
   }

   private static void forceKillAct4VVictim(ServerPlayer owner, LivingEntity victim) {
      releaseVictimForFinalKill(victim);
      TuskTimeStopNailBarrageSupport.destroyAllActiveTimeStops(owner);
      DamageSource source = SpinDamageSources.completeGoldenRotation(owner.level(), owner);
      victim.setInvulnerable(false);
      victim.invulnerableTime = 0;
      victim.hurtTime = 0;
      victim.hurt(source, 3.4028235E38F);
      if (victim.isAlive()) {
         source = owner.damageSources().genericKill();
         victim.hurt(source, 3.4028235E38F);
      }

      if (victim.isAlive()) {
         victim.setHealth(0.0F);
         victim.die(source);
      }
   }

   public static void reassertAct4VVictimAfterEntityTick(Entity entity) {
      if (entity instanceof LivingEntity victim && victim.level() instanceof ServerLevel serverLevel) {
         UUID ownerId = ACT4_V_SEQUENCE_VICTIMS.get(victim.getUUID());
         if (ownerId == null) {
            return;
         }

         ServerPlayer owner = serverLevel.getServer().getPlayerList().getPlayer(ownerId);
         if (owner != null && owner.level() == serverLevel) {
            TuskRuntime.State runtime = TuskRuntime.state(owner);
            if (runtime.act4VHitSequenceActive && runtime.act4VRemoteRushTarget != null && runtime.act4VRemoteRushTarget.equals(victim.getUUID())) {
               int age = Math.max(0, runtime.act4VHitSequenceTicks - 1);
               lockAct4VHitVictim(victim, runtime, age);
               return;
            }

            return;
         }

         return;
      }
   }

   private static Vec3 resolveSequenceOwnerPosition(ServerLevel level, ServerPlayer owner, Vec3 victimPos, Vec3 toVictim) {
      Vec3 ownerPos = owner.position();
      Vec3 horizFromVictim = ownerPos.subtract(victimPos).multiply(1.0, 0.0, 1.0);
      double horizDist = horizFromVictim.length();
      Vec3 retreatDir = horizDist > 1.0E-4 ? horizFromVictim.scale(1.0 / horizDist) : toVictim.scale(-1.0);
      double targetMinDist = Math.max(4.5, ACT4_V_HIT_MIN_OWNER_DISTANCE);
      if (horizDist >= targetMinDist - 0.15) {
         BlockHitResult ground = level.clip(new ClipContext(ownerPos.add(0.0, 2.5, 0.0), ownerPos.add(0.0, -5.0, 0.0), Block.COLLIDER, Fluid.NONE, owner));
         double snappedY = ground.getType() == Type.BLOCK ? ground.getLocation().y : ownerPos.y;
         if (Math.abs(snappedY - ownerPos.y) <= 2.6) {
            Vec3 grounded = new Vec3(ownerPos.x, snappedY, ownerPos.z);
            if (level.noCollision(owner, owner.getDimensions(owner.getPose()).makeBoundingBox(grounded))) {
               return grounded;
            }
         }

         return ownerPos;
      }

      double[] distances = new double[]{targetMinDist, 5.8, 5.0};
      for (double dist : distances) {
         Vec3 base = victimPos.add(retreatDir.scale(dist));
         BlockHitResult ground = level.clip(new ClipContext(base.add(0.0, 3.0, 0.0), base.add(0.0, -6.0, 0.0), Block.COLLIDER, Fluid.NONE, owner));
         double groundY = ground.getType() == Type.BLOCK ? ground.getLocation().y : ownerPos.y;
         if (Math.abs(groundY - victimPos.y) > 3.2) {
            groundY = ownerPos.y;
         }

         Vec3 candidate = new Vec3(base.x, groundY, base.z);
         if (level.noCollision(owner, owner.getDimensions(owner.getPose()).makeBoundingBox(candidate))) {
            return candidate;
         }
      }

      return ownerPos;
   }

   private static void lockOwnerDuringSequence(ServerPlayer owner, Vec3 ownerLockPos, Vec3 holePos, Vec3 victimPos, int age) {
      if (owner == null || ownerLockPos == null || age >= ACT4_V_HIT_END_TICK) {
         return;
      }

      Vec3 lock = isFinite(ownerLockPos) ? ownerLockPos : owner.position();
      Vec3 forward = victimPos.subtract(holePos).multiply(1.0, 0.0, 1.0);
      forward = forward.lengthSqr() > 1.0E-6 ? forward.normalize() : horizontalLook(owner);
      Vec3 aimTarget = holePos.add(forward.scale(0.54)).add(0.0, 1.15, 0.0);
      double eyeOffset = age < ACT4_V_HIT_BARRAGE_START_TICK ? 0.88 : (double)owner.getEyeHeight();
      Vec3 eye = lock.add(0.0, eyeOffset, 0.0);
      Vec3 toAim = aimTarget.subtract(eye);
      double horiz = Math.hypot(toAim.x, toAim.z);
      float yaw = horiz > 1.0E-4 ? (float)(Mth.atan2(-toAim.x, toAim.z) * 57.2957763671875) : owner.getYRot();
      float pitch = age < ACT4_V_HIT_BARRAGE_START_TICK && horiz > 1.0E-4
         ? (float)(Mth.atan2(-toAim.y, horiz) * 57.2957763671875)
         : 0.0F;
      ServerPlayerMovementLock.apply(owner, lock.x, lock.y, lock.z);
      owner.connection.resetPosition();
      setLivingRotation(owner, yaw, pitch);
   }

   private static void lockAct4VHitVictim(LivingEntity victim, TuskRuntime.State runtime, int age) {
      runtime.act4VHitVictimPitch = 0.0F;
      victim.deathTime = 0;
      if (victim.getPose() != Pose.STANDING) {
         victim.setPose(Pose.STANDING);
      }

      Vec3 lock = runtime.act4VHitVictimLockPosition;
      float yaw = runtime.act4VHitVictimYaw;
      float pitch = runtime.act4VHitVictimPitch;
      if (age >= ACT4_V_HIT_NANI_START_TICK && age < ACT4_V_HIT_VFX_START_TICK) {
         float shockTicks = (float)(age - ACT4_V_HIT_NANI_START_TICK);
         yaw += Mth.sin(shockTicks * 2.4F) * 1.6F;
         pitch = -4.0F * smoothStep(Mth.clamp(shockTicks / 5.0F, 0.0F, 1.0F));
      } else if (age >= ACT4_V_HIT_VFX_START_TICK && age < ACT4_V_HIT_END_TICK) {
         float t = (float)(age - ACT4_V_HIT_VFX_START_TICK);
         yaw += Mth.sin(t * 1.31F) * 8.0F + Mth.sin(t * 0.47F) * 4.0F;
         pitch += Mth.sin(t * 1.73F + 0.8F) * 6.5F;
      } else if (age >= ACT4_V_HIT_END_TICK && !(victim instanceof ServerPlayer)) {
         float duration = Math.max(1.0F, (float)ACT4_V_HIT_EXECUTION_TICKS);
         float progress = Mth.clamp((float)(age - ACT4_V_HIT_END_TICK) / duration, 0.0F, 1.0F);
         yaw += 360.0F * Math.max(1.0F, ACT4_V_HIT_EXECUTION_ROTATIONS) * progress * progress;
      }

      victim.setDeltaMovement(Vec3.ZERO);
      victim.fallDistance = 0.0F;
      victim.hasImpulse = true;
      victim.hurtMarked = true;
      if (victim instanceof ServerPlayer serverVictim) {
         ServerPlayerMovementLock.apply(serverVictim, lock.x, lock.y, lock.z);
         serverVictim.connection.teleport(lock.x, lock.y, lock.z, yaw, pitch);
      } else {
         victim.setPos(lock.x, lock.y, lock.z);
      }

      setLivingRotation(victim, yaw, pitch);
   }

   private static void setLivingRotation(LivingEntity entity, float yaw, float pitch) {
      entity.setYRot(yaw);
      entity.yRotO = yaw;
      entity.setXRot(pitch);
      entity.xRotO = pitch;
      entity.yBodyRot = yaw;
      entity.yBodyRotO = yaw;
      entity.setYHeadRot(yaw);
      entity.yHeadRotO = yaw;
   }

   private static TuskCombatHandler.GroundHolePlacement findAct4VGroundHolePlacement(ServerPlayer var0, LivingEntity var1) {
      double var2 = var0.getX() - var1.getX();
      double var4 = var0.getZ() - var1.getZ();
      double var6 = Math.max(0.001, Math.hypot(var2, var4));
      double var8 = var2 / var6;
      double var10 = var4 / var6;
      float var12 = (float)(Mth.atan2(-var8, var10) * 57.2957763671875);
      var1.setYRot(var12);
      var1.yRotO = var12;
      var1.yBodyRot = var12;
      var1.yBodyRotO = var12;
      var1.yHeadRot = var12;
      var1.yHeadRotO = var12;
      Vec3 var13 = new Vec3(var8, 0.0, var10);
      Vec3 var14 = var1.position().add(var13.scale(ACT4_V_HIT_HOLE_FORWARD));
      double var15 = var1.getBoundingBox().minY;
      BlockHitResult var17 = var0.level()
         .clip(new ClipContext(var14.add(0.0, 3.5, 0.0), var14.add(0.0, -8.0, 0.0), Block.COLLIDER, Fluid.NONE, var1));
      double var18 = var17.getLocation().y;
      double var20 = Math.max(var15, Math.min(var15 + 2.2, var18));
      var1.setPos(var1.getX(), var20, var1.getZ());
      Vec3 var22 = new Vec3(var14.x, var20, var14.z);
      BlockPos var23 = var17.getBlockPos();
      int var24 = Math.max(1, var0.level().getBlockState(var23).getMapColor(var0.level(), var23).col & 16777215);
      return new TuskCombatHandler.GroundHolePlacement(var22, var24);
   }

   private static float smoothStep(float value) {
      float t = Mth.clamp(value, 0.0F, 1.0F);
      return t * t * (3.0F - 2.0F * t);
   }

   private static boolean isAct4VRemoteRushShotActive(ServerPlayer player, TuskRuntime.State runtime) {
      if (runtime.act4VRemoteRushShotEntity == null) {
         return false;
      } else {
         Entity entity = player.serverLevel().getEntity(runtime.act4VRemoteRushShotEntity);
         boolean active = entity != null
            && !entity.isRemoved()
            && (
               entity instanceof TuskNailProjectile projectile && projectile.getMode() == 5 && projectile.getOwner() == player
                  || entity instanceof TuskRotationHoleEntity hole && hole.isOwnedBy(player) && hole.isAct4VRushMarker()
            );
         if (!active) {
            runtime.act4VRemoteRushShotEntity = null;
         }

         return active;
      }
   }

   private static void cancelAct4VRemoteRush(ServerPlayer player, TuskRuntime.State runtime) {
      boolean wasHitSequence = runtime.act4VHitSequenceActive;
      boolean returnPresentationAlreadyStarted = runtime.act4VHitCinematicFinished;
      UUID victimUuid = runtime.act4VRemoteRushTarget;
      LivingEntity victim = findLivingByUuid(player.serverLevel(), victimUuid);
      Entity cinematicHole = runtime.act4VHitSequenceHole == null ? null : player.serverLevel().getEntity(runtime.act4VHitSequenceHole);
      boolean wasInvolved = runtime.act4VRemoteRushArmed
         || runtime.act4VRemoteRushProjectile != null
         || runtime.act4VRemoteRushHole != null
         || runtime.act4VRemoteRushShotEntity != null
         || runtime.act4VRemoteRushTarget != null
         || runtime.act4VRushTicks > 0
         || wasHitSequence;
      if (wasInvolved) {
         if (wasHitSequence) {
            TuskSoundManager.stopAct4VAim(player);
            TuskSoundManager.stopAct4VHit(player);
            ServerPlayerMovementLock.release(player);
            player.setNoGravity(runtime.act4VHitOwnerHadNoGravity);
            if (cinematicHole != null) {
               cinematicHole.discard();
            }

            if (victimUuid != null) {
               ACT4_V_SEQUENCE_VICTIMS.remove(victimUuid, player.getUUID());
            }

            if (victim != null) {
               victim.setNoGravity(runtime.act4VHitVictimHadNoGravity);
               if (victim instanceof Mob mob) {
                  mob.setNoAi(runtime.act4VHitVictimHadNoAi);
               }

               setLivingRotation(victim, runtime.act4VHitVictimYaw, runtime.act4VHitVictimPitch);
               victim.setDeltaMovement(Vec3.ZERO);
               if (victim instanceof ServerPlayer serverVictim) {
                  ServerPlayerMovementLock.release(serverVictim);
                  Vec3 lock = runtime.act4VHitVictimLockPosition;
                  serverVictim.connection.teleport(lock.x, lock.y, lock.z, runtime.act4VHitVictimYaw, runtime.act4VHitVictimPitch);
               }
            }

            ModNetwork.sendTuskAct4VHitSequenceToTracking(player, null, null, null, 0);
            ModNetwork.sendPlayerAnimationToTracking(player, "tusk_act_4_sequence_stop");
         }

         runtime.act4VRemoteRushArmed = false;
         runtime.act4VRemoteRushAwaitTicks = 0;
         runtime.act4VRemoteRushProjectile = null;
         runtime.act4VRemoteRushHole = null;
         runtime.act4VRemoteRushShotEntity = null;
         runtime.act4VRemoteRushTarget = null;
         runtime.act4VRemoteRushPosition = Vec3.ZERO;
         runtime.act4VRushTicks = 0;
         runtime.act4VHitSequenceActive = false;
         runtime.act4VHitSequenceTicks = 0;
         runtime.act4VHitCinematicFinished = false;
         runtime.act4VHitSequenceHole = null;
         runtime.act4VHitStandSurfacePosition = Vec3.ZERO;
         runtime.act4VHitOwnerLockPosition = Vec3.ZERO;
         runtime.act4VHitOwnerHadNoGravity = false;
         runtime.act4VHitVictimLockPosition = Vec3.ZERO;
         if (StandManager.findOwnedStand(player) instanceof TuskStandEntity stand) {
            stand.setAct4VReadyPositioned(false);
            stand.setRemoteRushPositioned(false);
            stand.setVisuallyHidden(false);
            if (stand.getActionState() == StandActionState.PUNCH_RUSH
               || stand.getActionState() == StandActionState.BARRAGE
               || stand.getActionState() == StandActionState.TUSK_ACT4_V_BARRAGE) {
               stand.setActionState(StandActionState.IDLE);
            }

            if (!returnPresentationAlreadyStarted && stand.getAct() == 4) {
               stand.restartSummonPresentation();
            }
         }
      }
   }

   private static void beginAct4Barrage(ServerPlayer player, TuskRuntime.State runtime) {
      if (!runtime.act4BarrageActive
         && !runtime.act4RemoteRushArmed
         && !runtime.act4VRemoteRushArmed
         && runtime.remoteRushTarget == null
         && runtime.act4VRemoteRushTarget == null
         && !runtime.act4VActive
         && runtime.act4BarrageCooldownTicks <= 0) {
         runtime.act4BarrageActive = true;
         runtime.act4BarrageTicks = 0;
         runtime.act4BarrageLockX = player.getX();
         runtime.act4BarrageLockY = player.getY();
         runtime.act4BarrageLockZ = player.getZ();
         StandManager.setOwnedStandState(player, StandActionState.PUNCH_RUSH);
         if (StandManager.findOwnedStand(player) instanceof TuskStandEntity stand) {
            TuskSoundManager.startBarrage(player, stand);
         }

         ServerPlayerMovementLock.apply(player, runtime.act4BarrageLockX, runtime.act4BarrageLockY, runtime.act4BarrageLockZ);
      }
   }

   private static void tickAct4Barrage(ServerPlayer player, TuskRuntime.State runtime, int act, boolean combatMode) {
      if (runtime.act4BarrageActive) {
         if (act == 4 && combatMode && runtime.held[3] && runtime.remoteRushTarget == null && player.isAlive()) {
            ServerPlayerMovementLock.apply(player, runtime.act4BarrageLockX, runtime.act4BarrageLockY, runtime.act4BarrageLockZ);
            runtime.act4BarrageTicks++;
            TheWorldCombatHandler.blockIncomingProjectiles(player);
            if (runtime.act4BarrageTicks % 1 == 0) {
               TheWorldCombatHandler.executeRushHit(player, false, 1.1F);
            }

            StandBarrageMiningSystem.tick(player, StandBarrageMiningSystem.BarrageShape.PUNCH);
            if (runtime.act4BarrageTicks >= 100) {
               stopAct4Barrage(player, runtime, true);
            }
         } else {
            stopAct4Barrage(player, runtime, false);
         }
      }
   }

   private static void stopAct4Barrage(ServerPlayer player, TuskRuntime.State runtime, boolean startCooldown) {
      boolean wasActive = runtime.act4BarrageActive;
      runtime.act4BarrageActive = false;
      runtime.act4BarrageTicks = 0;
      StandBarrageMiningSystem.pause(player);
      if (wasActive) {
         ServerPlayerMovementLock.release(player);
         if (startCooldown) {
            runtime.act4BarrageCooldownTicks = Math.max(runtime.act4BarrageCooldownTicks, 90);
         }

         AbstractStandEntity stand = StandManager.findOwnedStand(player);
         if (stand instanceof TuskStandEntity tuskStand) {
            TuskSoundManager.stopBarrage(player, tuskStand);
            if (stand.getActionState() == StandActionState.PUNCH_RUSH) {
               stand.setActionState(StandActionState.IDLE);
            }
         }
      }
   }

   private static boolean isUsableTusk(ServerPlayer player) {
      if (player != null && StandManager.getStandType(player).orElse(null) == StandType.TUSK) {
         AbstractStandEntity stand = StandManager.findOwnedStand(player);
         return stand instanceof TuskStandEntity && stand.isAlive() && !stand.isRemoved();
      } else {
         return false;
      }
   }

   public static boolean isAct4BarrageActive(ServerPlayer player) {
      if (player != null && StandManager.getStandType(player).orElse(null) == StandType.TUSK) {
         TuskRuntime.State runtime = TuskRuntime.state(player);
         return runtime.act4BarrageActive && TuskData.getCurrentAct(player) == 4 && isUsableTusk(player);
      } else {
         return false;
      }
   }

   private static void updateAimRay(ServerPlayer player, TuskRuntime.State runtime, Vec3 requestedStart, Vec3 requestedDirection) {
      Vec3 eye = player.getEyePosition();
      if (isFinite(requestedStart) && requestedStart.distanceToSqr(eye) <= 36.0) {
         runtime.aimStart = requestedStart;
      } else {
         runtime.aimStart = eye;
      }

      if (isFinite(requestedDirection) && requestedDirection.lengthSqr() > 1.0E-6) {
         runtime.aimDirection = requestedDirection.normalize();
      } else {
         runtime.aimDirection = player.getViewVector(1.0F).normalize();
      }
   }

   private static TuskCombatHandler.CrosshairLaunch resolveCrosshairLaunch(ServerPlayer player, TuskRuntime.State runtime, Vec3 spawn, double range) {
      Vec3 start = runtime.aimStart;
      if (!isFinite(start) || start.distanceToSqr(player.getEyePosition()) > 36.0) {
         start = player.getEyePosition();
      }

      Vec3 direction = runtime.aimDirection;
      if (!isFinite(direction) || direction.lengthSqr() < 1.0E-6) {
         direction = player.getViewVector(1.0F);
      }

      direction = direction.normalize();
      Vec3 end = start.add(direction.scale(range));
      BlockHitResult blockHit = player.level().clip(new ClipContext(start, end, Block.COLLIDER, Fluid.NONE, player));
      Vec3 target = blockHit.getType() == Type.MISS ? end : blockHit.getLocation();
      double blockDistanceSqr = start.distanceToSqr(target);
      EntityHitResult entityHit = ProjectileUtil.getEntityHitResult(
         player, start, end, new AABB(start, end).inflate(1.0), entity -> isValidCrosshairTarget(player, entity), blockDistanceSqr
      );
      if (entityHit != null && start.distanceToSqr(entityHit.getLocation()) < blockDistanceSqr) {
         target = entityHit.getLocation();
      }

      Vec3 centered = target.subtract(spawn);
      if (!(centered.lengthSqr() < 0.0625) && !(centered.dot(direction) <= 0.05)) {
         return new TuskCombatHandler.CrosshairLaunch(target, centered.normalize());
      } else {
         Vec3 fallbackTarget = spawn.add(direction.scale(range));
         return new TuskCombatHandler.CrosshairLaunch(fallbackTarget, direction);
      }
   }

   private static boolean isValidCrosshairTarget(ServerPlayer player, Entity entity) {
      if (entity == player || entity == player.getVehicle() || entity.isPassengerOfSameVehicle(player) || !entity.isAlive() || !entity.isPickable()) {
         return false;
      } else {
         return entity instanceof AbstractStandEntity stand ? stand.getOwnerUuid().map(uuid -> !uuid.equals(player.getUUID())).orElse(true) : true;
      }
   }

   private static Vec3 horizontalAim(TuskRuntime.State runtime, ServerPlayer player) {
      Vec3 source = runtime.aimDirection.lengthSqr() > 1.0E-6 ? runtime.aimDirection : player.getViewVector(1.0F);
      Vec3 horizontal = new Vec3(source.x, 0.0, source.z);
      return horizontal.lengthSqr() < 1.0E-6 ? horizontalLook(player) : horizontal.normalize();
   }

   private static boolean isFinite(Vec3 value) {
      return value != null && Double.isFinite(value.x) && Double.isFinite(value.y) && Double.isFinite(value.z);
   }

   private static Vec3 horizontalLook(ServerPlayer player) {
      Vec3 look = player.getViewVector(1.0F);
      Vec3 horizontal = new Vec3(look.x, 0.0, look.z);
      if (horizontal.lengthSqr() < 1.0E-6) {
         float radians = player.getYRot() * 0.017453292F;
         horizontal = new Vec3((double)(-Mth.sin(radians)), 0.0, (double)Mth.cos(radians));
      }

      return horizontal.normalize();
   }

   private static Vec3 findSafeExit(ServerPlayer player, Vec3 desired) {
      Vec3 original = player.position();
      Vec3 delta = desired.subtract(original);

      for (int step = 10; step >= 0; step--) {
         Vec3 candidate = original.add(delta.scale((double)step / 10.0));
         AABB moved = player.getBoundingBox().move(candidate.subtract(original));
         if (player.level().noCollision(player, moved)) {
            return candidate;
         }
      }

      return original;
   }

   private static LivingEntity findLivingByUuid(ServerLevel level, UUID uuid) {
      if (uuid == null) {
         return null;
      } else {
         return level.getEntity(uuid) instanceof LivingEntity living ? living : null;
      }
   }

   static {
      float var10000 = 0.5F;
   }

   private static TuskData.FiringArm resolveAct3HandFiringArm(ServerPlayer var0, boolean var1) {
      TuskData.FiringArm var2 = var1 ? TuskData.FiringArm.RIGHT : TuskData.FiringArm.LEFT;
      if (TuskData.getNailsForArm(var0, var2) > 0) {
         return var2;
      } else {
         TuskData.FiringArm var3 = var1 ? TuskData.FiringArm.LEFT : TuskData.FiringArm.RIGHT;
         return TuskData.getNailsForArm(var0, var3) > 0 ? var3 : var2;
      }
   }

   private static void protectAct4VSequenceEntities(ServerPlayer var0, TuskRuntime.State var1, TuskStandEntity var2) {
      if (var0 != null && var1 != null && var1.act4VHitSequenceActive) {
         if (!var0.isRemoved()) {
            if (var0.getHealth() <= 0.0F || var0.deathTime > 0) {
               var0.setHealth(Math.max(1.0F, var0.getHealth()));
               var0.deathTime = 0;
            }

            var0.hurtTime = 0;
            if (var0.invulnerableTime < 2) {
               var0.invulnerableTime = 2;
            }
         }

         if (var2 != null && !var2.isRemoved()) {
            if (var2.getHealth() <= 0.0F || var2.deathTime > 0) {
               var2.setHealth(Math.max(1.0F, var2.getMaxHealth()));
               var2.deathTime = 0;
            }

            var2.hurtTime = 0;
         }
      }
   }

   private static float computeStandEmergenceProgress(int var0) {
      if (var0 <= 0) {
         return 0.0F;
      } else if (var0 < 16) {
         float var4 = (float)var0 / 16.0F;
         float var5 = var4 * var4 * (3.0F - 2.0F * var4);
         return 0.46F * var5;
      } else if (var0 < 20) {
         float var3 = (float)(var0 - 16) / 4.0F;
         return 0.46F - 0.045F * (float)Math.sin(Math.PI * (double)var3);
      } else if (var0 < 30) {
         float var1 = (float)(var0 - 20) / 10.0F;
         float var2 = 1.0F - (float)Math.pow((double)(1.0F - var1), 2.5);
         return 0.46F + 0.54F * var2;
      } else {
         return 1.0F;
      }
   }

   private static double computeStandStepForwardOffset(int age) {
      int start = ACT4_V_HIT_STEP_IN_START_TICK;
      int plant = Math.max(start + 1, ACT4_V_HIT_STEP_IN_PLANT_TICK);
      if (age <= start) {
         return 0.0;
      } else if (age >= plant) {
         return ACT4_V_HIT_STEP_FORWARD_DISTANCE;
      } else {
         float progress = smoothStep((float)(age - start) / (float)(plant - start));
         return ACT4_V_HIT_STEP_FORWARD_DISTANCE * (double)progress;
      }
   }

   private static double computeStandStepVerticalArc(int age) {
      int start = ACT4_V_HIT_STEP_IN_START_TICK;
      int plant = Math.max(start + 1, ACT4_V_HIT_STEP_IN_PLANT_TICK);
      if (age <= start || age >= plant) {
         return 0.0;
      } else {
         float progress = Mth.clamp((float)(age - start) / (float)(plant - start), 0.0F, 1.0F);
         return 0.075 * (double)Mth.sin((float)Math.PI * progress);
      }
   }

   private static void releaseVictimForFinalKill(LivingEntity var0) {
      if (var0 != null) {
         ACT4_V_SEQUENCE_VICTIMS.remove(var0.getUUID());
      }
   }

   public static boolean isAct4VSequenceOwnerDamage(LivingEntity var0, DamageSource var1) {
      if (var0 != null && var1 != null) {
         UUID var2 = ACT4_V_SEQUENCE_VICTIMS.get(var0.getUUID());
         return var2 == null ? false : isFromSequenceOwner(var1.getEntity(), var2) || isFromSequenceOwner(var1.getDirectEntity(), var2);
      } else {
         return false;
      }
   }

   private static boolean isFromSequenceOwner(Entity var0, UUID var1) {
      if (var0 == null) {
         return false;
      } else if (var1.equals(var0.getUUID())) {
         return true;
      } else if (!(var0 instanceof AbstractStandEntity var2)) {
         return false;
      } else {
         Player var3 = var2.getOwnerPlayer();
         return var3 != null && var1.equals(var3.getUUID());
      }
   }

   private static void handleLeftClickNail(ServerPlayer var0, Vec3 var1, Vec3 var2) {
      if (var0 != null && CombatModeData.isCombatMode(var0)) {
         int var3 = TuskData.getCurrentAct(var0);
         if (var3 >= 1 && var3 <= 3) {
            TuskRuntime.State var4 = TuskRuntime.state(var0);
            if (getSkillLockState(var0, var4) == 0) {
               if (TuskData.getTotalNails(var0) >= 1) {
                  long var5 = var0.serverLevel().getGameTime();
                  if (TuskLeftClickCooldowns.tryAcquire(var0.getUUID(), var5, 5L)) {
                     updateAimRay(var0, var4, var1, var2);
                     if (firePrimaryNail(var0, var3)) {
                        TuskManager.sendSync(var0);
                     }
                  }
               }
            }
         }
      }
   }

   private static record Act1ObstacleContact(boolean blocked, double heightAboveFeet) {
      private static final TuskCombatHandler.Act1ObstacleContact NONE = new TuskCombatHandler.Act1ObstacleContact(false, 0.0);
   }

   private static record Act3HandAttachment(Vec3 position, Vec3 normal) {
   }

   private static record Act3HeadAttachment(Vec3 position, Vec3 normal) {
   }

   private static record CrosshairLaunch(Vec3 target, Vec3 direction) {
   }

   private static record GroundHolePlacement(Vec3 surfacePosition, int surfaceColor) {
   }

   private static record WormholeSurface(Vec3 position, Vec3 normal, int color) {
   }
}
