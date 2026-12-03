package com.jojo.mod.stand.tusk;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

public final class TuskRuntime {
   private static final Map<UUID, TuskRuntime.State> STATES = new HashMap<>();

   private TuskRuntime() {
   }

   public static TuskRuntime.State state(ServerPlayer player) {
      return STATES.computeIfAbsent(player.getUUID(), ignored -> new TuskRuntime.State());
   }

   public static void clear(ServerPlayer player) {
      if (player != null) {
         STATES.remove(player.getUUID());
      }
   }

   public static final class State {
      public boolean staleGravityRecoveryChecked;
      public final boolean[] held = new boolean[6];
      public long lastSummonSoundTick = -9223372036854775808L;
      public int lastSummonSoundAct;
      public boolean lastSummonSoundIncludedActCall;
      public int rightRegenTicks;
      public int leftRegenTicks;
      public boolean herbalTeaActive;
      public int herbalTeaTicks;
      public int herbalTeaStage;
      public int act1PrimaryCooldownTicks;
      public int act1VolleyCooldownTicks;
      public int act1GlideCooldownTicks;
      public long act1PrimaryCooldownEndTick;
      public long act1VolleyCooldownEndTick;
      public long act1GlideCooldownEndTick;
      public int act2PrimaryCooldownTicks;
      public int act2VolleyCooldownTicks;
      public long act2PrimaryCooldownEndTick;
      public long act2VolleyCooldownEndTick;
      public boolean act1PrimaryAiming;
      public boolean act1VolleyActive;
      public boolean act1VolleyUsed;
      public int act1VolleyIntervalTicks;
      public int act1VolleyPalmWarmupTicks;
      public boolean act1VolleyAnimationInitialized;
      public boolean act1VolleyAnimationRight;
      public boolean act2PrimaryAiming;
      public boolean act2VolleyActive;
      public boolean act2VolleyUsed;
      public int act2VolleyIntervalTicks;
      public int act2VolleyPalmWarmupTicks;
      public boolean act2VolleyAnimationInitialized;
      public boolean act2VolleyAnimationRight;
      public boolean act1GlideActive;
      public int act1GlideTicks;
      public boolean act1GlideClimbingWall;
      public int act1GlideUnsupportedTicks;
      public int act1GlideWallExitCarryTicks;
      public int act1GlideStepUpTicks;
      public Vec3 act1GlideWallDirection = Vec3.ZERO;
      public Vec3 act1GlideStepDirection = Vec3.ZERO;
      public int armAnimationRestoreTicks;
      public boolean act3PrimaryAiming;
      public boolean act3HandWormholeActive;
      public boolean act3HandWormholeReleasing;
      public boolean act3HandWormholeRight;
      public int act3HandWormholeShotsRemaining;
      public int act3HandWormholeShotIntervalTicks;
      public int act3HandWormholeReleaseTicks;
      public Vec3 act3HandWormholeSurfacePosition = Vec3.ZERO;
      public Vec3 act3HandWormholeSurfaceNormal = new Vec3(0.0, 1.0, 0.0);
      public UUID act3HandWormholeEntryHole;
      public UUID act3HandWormholeExitHole;
      public UUID act3HandWormholeTarget;
      public int wormholePhase;
      public int wormholePhaseTicks;
      public int wormholeDoingTicks;
      public int wormholeShotsRemaining;
      public int wormholeShotIntervalTicks;
      public boolean wormholeTimedOut;
      public boolean wormholeHeadShotRight;
      public boolean wormholeHeadHoleSpawned;
      public boolean wormholeVolleyAnimationInitialized;
      public boolean wormholeVolleyAnimationRight;
      public boolean wormholeEvolutionShiftHold;
      public boolean wormholeSavedInvisible;
      public boolean wormholeSavedNoPhysics;
      public boolean wormholeSavedNoGravity;
      public float wormholeForwardInput;
      public float wormholeLeftInput;
      public Vec3 wormholeSurfacePosition = Vec3.ZERO;
      public Vec3 wormholeSurfaceNormal = new Vec3(0.0, 1.0, 0.0);
      public Vec3 wormholeExitPosition = Vec3.ZERO;
      public int wormholeSurfaceColor = 7892834;
      public UUID wormholeHeadHole;
      public UUID wormholeTravelHole;
      public UUID wormholeTarget;
      public int rushTicks;
      public int syncTicker;
      public Vec3 aimStart = Vec3.ZERO;
      public Vec3 aimDirection = Vec3.ZERO;
      public Vec3 act1RightPalm = Vec3.ZERO;
      public Vec3 act1LeftPalm = Vec3.ZERO;
      public long act1PalmAnchorTick = -9223372036854775808L;
      public Vec3 act3RightArmMidpoint = Vec3.ZERO;
      public Vec3 act3RightArmMidpointNormal = Vec3.ZERO;
      public Vec3 act3LeftArmMidpoint = Vec3.ZERO;
      public Vec3 act3LeftArmMidpointNormal = Vec3.ZERO;
      public long act3ArmMidpointAnchorTick = -9223372036854775808L;
      public Vec3 act3RightHead = Vec3.ZERO;
      public Vec3 act3RightHeadNormal = Vec3.ZERO;
      public Vec3 act3LeftHead = Vec3.ZERO;
      public Vec3 act3LeftHeadNormal = Vec3.ZERO;
      public long act3HeadAnchorTick = -9223372036854775808L;
      public boolean act4RemoteRushArmed;
      public int act4RemoteRushAwaitTicks;
      public UUID act4RemoteRushProjectile;
      public UUID act4RemoteRushHole;
      public UUID act4RemoteRushShotEntity;
      public int act4RemoteRushCooldownTicks;
      public UUID remoteRushTarget;
      public Vec3 remoteRushPosition = Vec3.ZERO;
      public boolean act4BarrageActive;
      public int act4BarrageTicks;
      public int act4BarrageCooldownTicks;
      public double act4BarrageLockX;
      public double act4BarrageLockY;
      public double act4BarrageLockZ;
      public boolean act4VActive;
      public boolean act3ZAct4VBridge;
      public boolean act4VExplicitVInputSeen;
      public boolean act4VReleaseQueued;
      public int act4VTicks;
      public Vec3 act4VDashTarget = Vec3.ZERO;
      public int act4VDashTicksRemaining;
      public float act4VLockedYaw;
      public UUID act4VHorse;
      public int act4VReleasePositionLockTicks;
      public Vec3 act4VReleaseLockPosition = Vec3.ZERO;
      public boolean act4VRemoteRushArmed;
      public int act4VRemoteRushAwaitTicks;
      public UUID act4VRemoteRushProjectile;
      public UUID act4VRemoteRushHole;
      public UUID act4VRemoteRushShotEntity;
      public UUID act4VRemoteRushTarget;
      public Vec3 act4VRemoteRushPosition = Vec3.ZERO;
      public int act4VRushTicks;
      public boolean act4VHitSequenceActive;
      public int act4VHitSequenceTicks;
      public boolean act4VHitCinematicFinished;
      public UUID act4VHitSequenceHole;
      public Vec3 act4VHitStandSurfacePosition = Vec3.ZERO;
      public Vec3 act4VHitOwnerLockPosition = Vec3.ZERO;
      public boolean act4VHitOwnerHadNoGravity;
      public Vec3 act4VHitVictimLockPosition = Vec3.ZERO;
      public float act4VHitVictimYaw;
      public float act4VHitVictimPitch;
      public boolean act4VHitVictimHadNoGravity;
      public boolean act4VHitVictimHadNoAi;
      public int act4VFallDamageImmunityTicks;
   }
}
