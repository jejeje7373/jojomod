package com.jojo.mod.spin;

import com.jojo.mod.network.ModNetwork;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;

public final class SpinRuntime {
   private static final Map<UUID, SpinRuntime.State> STATES = new HashMap<>();

   private SpinRuntime() {
   }

   public static SpinRuntime.State state(ServerPlayer player) {
      return STATES.computeIfAbsent(player.getUUID(), ignored -> new SpinRuntime.State());
   }

   public static void clear(ServerPlayer player) {
      if (player != null) {
         STATES.remove(player.getUUID());
      }
   }

   public static void tick(ServerPlayer player) {
      SpinRuntime.State state = state(player);
      if (state.charging) {
         state.chargeTicks = Math.min(200, state.chargeTicks + 1);
      }

      if (state.preparedLifetime > 0) {
         state.preparedLifetime--;
         if (state.preparedLifetime == 0) {
            state.preparedChargeTicks = 0;
         }
      }

      if (state.throwAnimationTicks > 0 && --state.throwAnimationTicks == 0 && !state.charging) {
         ModNetwork.sendPlayerAnimationToTracking(player, "__jojo_stop_player_animation__");
      }
   }

   public static final class State {
      private boolean charging;
      private int chargeTicks;
      private int preparedChargeTicks;
      private int preparedLifetime;
      private boolean precisionMode;
      private UUID activeBallUuid;
      private boolean goldenRectangleCharging;
      private boolean spinChargeMounted;
      private boolean goldenRectangleReady;
      private int spinVisualGauge;
      private int spinGaugeSubunits;
      private int spinDecayDelayTicks = -1;
      private float horseSteeringYaw = 0.0F / 0.0F;
      private double smoothedHorseSpeed;
      private UUID controlledHorseUuid;
      private boolean horseWasOnGround = true;
      private double lastHorseVerticalSpeed;
      private int horseStableGroundTicks;
      private int horseCollisionLockTicks;
      private int completeGoldenRotationTicks;
      private int throwAnimationTicks;

      public boolean isCharging() {
         return this.charging;
      }

      public int getChargeTicks() {
         return this.chargeTicks;
      }

      public void beginCharge() {
         this.charging = true;
         this.chargeTicks = 0;
         this.throwAnimationTicks = 0;
      }

      public int releaseCharge() {
         int released = this.chargeTicks;
         this.charging = false;
         this.chargeTicks = 0;
         this.preparedChargeTicks = released;
         this.preparedLifetime = 100;
         return released;
      }

      public void cancelCharge() {
         this.charging = false;
         this.chargeTicks = 0;
      }

      public int consumePreparedCharge() {
         int value = this.preparedChargeTicks;
         this.preparedChargeTicks = 0;
         this.preparedLifetime = 0;
         return value;
      }

      public UUID getActiveBallUuid() {
         return this.activeBallUuid;
      }

      public void setActiveBallUuid(UUID activeBallUuid) {
         this.activeBallUuid = activeBallUuid;
      }

      public void beginThrowAnimation() {
         this.throwAnimationTicks = 10;
      }

      public boolean isGoldenRectangleCharging() {
         return this.goldenRectangleCharging;
      }

      public void setGoldenRectangleCharging(boolean value) {
         this.goldenRectangleCharging = value;
      }

      public boolean isSpinChargeMounted() {
         return this.spinChargeMounted;
      }

      public void setSpinChargeMounted(boolean value) {
         this.spinChargeMounted = value;
      }

      public boolean isGoldenRectangleReady() {
         return this.goldenRectangleReady;
      }

      public void setGoldenRectangleReady(boolean value) {
         this.goldenRectangleReady = value;
      }

      public int getSpinVisualGauge() {
         return this.spinVisualGauge;
      }

      public void rememberSpinVisualGauge(int gauge) {
         this.spinVisualGauge = Math.max(this.spinVisualGauge, Math.max(0, Math.min(1000, gauge)));
      }

      public void clearSpinVisualGauge() {
         this.spinVisualGauge = 0;
      }

      public int addSpinGaugeSubunits(int amount) {
         if (amount <= 0) {
            return 0;
         } else {
            this.spinGaugeSubunits += amount;
            int wholePoints = this.spinGaugeSubunits / 6;
            this.spinGaugeSubunits %= 6;
            return wholePoints;
         }
      }

      public int getSpinGaugeSubunits() {
         return this.spinGaugeSubunits;
      }

      public void clearSpinGaugeSubunits() {
         this.spinGaugeSubunits = 0;
      }

      public void cancelSpinDecay() {
         this.spinDecayDelayTicks = -1;
      }

      public void scheduleSpinDecay(int delayTicks) {
         this.spinDecayDelayTicks = Math.max(0, delayTicks);
      }

      public boolean hasSpinDecayScheduled() {
         return this.spinDecayDelayTicks >= 0;
      }

      public int getSpinDecayDelayTicks() {
         return this.spinDecayDelayTicks;
      }

      public boolean tickSpinDecayDelay() {
         if (this.spinDecayDelayTicks <= 0) {
            return false;
         } else {
            this.spinDecayDelayTicks--;
            return true;
         }
      }

      public void clearSpinDecay() {
         this.spinDecayDelayTicks = -1;
      }

      public float getHorseSteeringYaw(float fallback) {
         if (!Float.isFinite(this.horseSteeringYaw)) {
            this.horseSteeringYaw = fallback;
         }

         return this.horseSteeringYaw;
      }

      public void setHorseSteeringYaw(float value) {
         this.horseSteeringYaw = value;
      }

      public double getSmoothedHorseSpeed() {
         return this.smoothedHorseSpeed;
      }

      public void setSmoothedHorseSpeed(double value) {
         this.smoothedHorseSpeed = value;
      }

      public boolean beginHorseControl(UUID horseUuid, float fallbackYaw, boolean onGround) {
         if (horseUuid == null) {
            return false;
         } else if (!horseUuid.equals(this.controlledHorseUuid)) {
            this.controlledHorseUuid = horseUuid;
            this.horseSteeringYaw = fallbackYaw;
            this.smoothedHorseSpeed = 0.0;
            this.horseWasOnGround = onGround;
            this.lastHorseVerticalSpeed = 0.0;
            this.horseStableGroundTicks = 0;
            this.horseCollisionLockTicks = 0;
            return true;
         } else {
            return false;
         }
      }

      public void endHorseControl() {
         this.controlledHorseUuid = null;
         this.horseSteeringYaw = 0.0F / 0.0F;
         this.smoothedHorseSpeed = 0.0;
         this.horseWasOnGround = true;
         this.lastHorseVerticalSpeed = 0.0;
         this.horseStableGroundTicks = 0;
         this.horseCollisionLockTicks = 0;
      }

      public boolean wasHorseOnGround() {
         return this.horseWasOnGround;
      }

      public void setHorseWasOnGround(boolean value) {
         this.horseWasOnGround = value;
      }

      public double getLastHorseVerticalSpeed() {
         return this.lastHorseVerticalSpeed;
      }

      public void setLastHorseVerticalSpeed(double value) {
         this.lastHorseVerticalSpeed = value;
      }

      public int getHorseStableGroundTicks() {
         return this.horseStableGroundTicks;
      }

      public void setHorseStableGroundTicks(int value) {
         this.horseStableGroundTicks = Math.max(0, value);
      }

      public void incrementHorseStableGroundTicks() {
         this.horseStableGroundTicks = Math.min(20, this.horseStableGroundTicks + 1);
      }

      public int getHorseCollisionLockTicks() {
         return this.horseCollisionLockTicks;
      }

      public void setHorseCollisionLockTicks(int value) {
         this.horseCollisionLockTicks = Math.max(0, value);
      }

      public void decrementHorseCollisionLock() {
         if (this.horseCollisionLockTicks > 0) {
            this.horseCollisionLockTicks--;
         }
      }

      public void activateCompleteGoldenRotation() {
         this.completeGoldenRotationTicks = 100;
      }

      public boolean tickCompleteGoldenRotation() {
         if (this.completeGoldenRotationTicks <= 0) {
            return false;
         } else {
            this.completeGoldenRotationTicks--;
            return this.completeGoldenRotationTicks == 0;
         }
      }

      public boolean isCompleteGoldenRotationActive() {
         return this.completeGoldenRotationTicks > 0;
      }

      public int getCompleteGoldenRotationTicks() {
         return this.completeGoldenRotationTicks;
      }

      public void endCompleteGoldenRotation() {
         this.completeGoldenRotationTicks = 0;
      }

      public void clearCompleteGoldenRotation() {
         this.completeGoldenRotationTicks = 0;
      }

      public boolean isPrecisionMode() {
         boolean var1 = this.precisionMode;
         this.precisionMode = false;
         return var1;
      }

      public void setPrecisionMode(boolean var1) {
         if (var1) {
            this.precisionMode = !this.precisionMode;
         }
      }
   }
}
