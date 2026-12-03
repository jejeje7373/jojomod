package com.jojo.mod.client.stand;

import com.jojo.mod.stand.theworld.TheWorldTimeStopOwnerRelation;
import com.jojo.mod.stand.tusk.TuskCombatHandler;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.phys.Vec3;

public final class TuskAct4VTimeStopClientData {
   private static boolean active;
   private static UUID ownerUuid;
   private static UUID horseUuid;
   private static UUID releasedHorseUuid;
   private static int releasedHorseMotionTicks;
   private static int activeTicks;
   private static boolean localOwnerMotionInitialized;
   private static Vec3 localOwnerMotionStart = Vec3.ZERO;
   private static Vec3 localOwnerMotionTarget = Vec3.ZERO;
   private static int localReleasePositionLockTicks;
   private static Vec3 localReleaseLockPosition = Vec3.ZERO;

   private TuskAct4VTimeStopClientData() {
   }

   public static void set(boolean value, UUID owner, UUID horse) {
      if (value && owner != null) {
         boolean continuingSameStop = active && ownerUuid != null && ownerUuid.equals(owner);
         active = true;
         ownerUuid = owner;
         horseUuid = horse;
         releasedHorseUuid = null;
         releasedHorseMotionTicks = 0;
         localReleasePositionLockTicks = 0;
         localReleaseLockPosition = Vec3.ZERO;
         if (!continuingSameStop) {
            activeTicks = 0;
            localOwnerMotionInitialized = false;
            localOwnerMotionStart = Vec3.ZERO;
            localOwnerMotionTarget = Vec3.ZERO;
         }
      } else {
         beginLocalReleasePositionLock();
         active = false;
         ownerUuid = null;
         activeTicks = 0;
         localOwnerMotionInitialized = false;
         localOwnerMotionStart = Vec3.ZERO;
         localOwnerMotionTarget = Vec3.ZERO;
         releasedHorseUuid = horse != null ? horse : horseUuid;
         releasedHorseMotionTicks = releasedHorseUuid == null ? 0 : 5;
         horseUuid = null;
      }
   }

   public static void reset() {
      LocalPlayer player = Minecraft.getInstance().player;
      if (player != null && (localOwnerMotionInitialized || localReleasePositionLockTicks > 0)) {
         player.setNoGravity(false);
      }

      active = false;
      ownerUuid = null;
      horseUuid = null;
      releasedHorseUuid = null;
      releasedHorseMotionTicks = 0;
      activeTicks = 0;
      localOwnerMotionInitialized = false;
      localOwnerMotionStart = Vec3.ZERO;
      localOwnerMotionTarget = Vec3.ZERO;
      localReleasePositionLockTicks = 0;
      localReleaseLockPosition = Vec3.ZERO;
   }

   public static void clientTick() {
      if (active) {
         activeTicks++;
         tickLocalOwnerMotion();
      } else {
         tickLocalReleasePositionLock();
      }

      if (releasedHorseMotionTicks > 0) {
         releasedHorseMotionTicks--;
         if (releasedHorseMotionTicks == 0) {
            releasedHorseUuid = null;
         }
      }
   }

   private static void tickLocalOwnerMotion() {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer player = minecraft.player;
      if (minecraft.level != null && player != null && ownerUuid != null && ownerUuid.equals(player.getUUID())) {
         if (!localOwnerMotionInitialized) {
            Entity horseEntity = null;
            if (horseUuid != null) {
               for (Entity candidate : minecraft.level.entitiesForRendering()) {
                  if (horseUuid.equals(candidate.getUUID())) {
                     horseEntity = candidate;
                     break;
                  }
               }
            }

            if (!(horseEntity instanceof Horse horse)) {
               return;
            }

            if (player.isPassenger()) {
               player.removeVehicle();
            }

            localOwnerMotionStart = player.position();
            float yawRadians = horse.getYRot() * 0.017453292F;
            Vec3 forward = new Vec3((double)(-Mth.sin(yawRadians)), 0.0, (double)Mth.cos(yawRadians));
            Vec3 right = new Vec3(forward.z, 0.0, -forward.x);
            localOwnerMotionTarget = new Vec3(horse.getX(), localOwnerMotionStart.y, horse.getZ())
               .add(forward.scale(TuskCombatHandler.ACT4_V_PLAYER_FORWARD_FROM_HORSE))
               .add(right.scale(TuskCombatHandler.ACT4_V_PLAYER_RIGHT_FROM_HORSE))
               .add(0.0, TuskCombatHandler.ACT4_V_PLAYER_UP_FROM_RIDER, 0.0);
            localOwnerMotionInitialized = true;
         }

         int dashTicks = Math.max(1, TuskCombatHandler.ACT4_V_DASH_TICKS);
         Vec3 desired;
         if (activeTicks <= dashTicks) {
            double progress = Mth.clamp((double)activeTicks / (double)dashTicks, 0.0, 1.0);
            desired = localOwnerMotionStart.lerp(localOwnerMotionTarget, progress);
         } else {
            int descentTicks = activeTicks - dashTicks;
            desired = localOwnerMotionTarget.add(safeAct4VDescentVector().scale((double)descentTicks));
         }

         player.setNoGravity(true);
         Vec3 motion = desired.subtract(player.position());
         player.move(MoverType.SELF, motion);
         player.setDeltaMovement(Vec3.ZERO);
         player.fallDistance = 0.0F;
      }
   }

   private static void beginLocalReleasePositionLock() {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer player = minecraft.player;
      if (player != null && ownerUuid != null && ownerUuid.equals(player.getUUID())) {
         localReleaseLockPosition = player.position();
         localReleasePositionLockTicks = Math.max(1, TuskCombatHandler.ACT4_V_RELEASE_POSITION_LOCK_TICKS);
         player.setNoGravity(true);
         player.setDeltaMovement(Vec3.ZERO);
         player.fallDistance = 0.0F;
      } else {
         localReleasePositionLockTicks = 0;
         localReleaseLockPosition = Vec3.ZERO;
      }
   }

   private static void tickLocalReleasePositionLock() {
      if (localReleasePositionLockTicks > 0) {
         LocalPlayer player = Minecraft.getInstance().player;
         if (player == null) {
            localReleasePositionLockTicks = 0;
            localReleaseLockPosition = Vec3.ZERO;
         } else {
            player.setNoGravity(true);
            player.setPos(localReleaseLockPosition.x, localReleaseLockPosition.y, localReleaseLockPosition.z);
            player.setDeltaMovement(Vec3.ZERO);
            player.fallDistance = 0.0F;
            localReleasePositionLockTicks--;
            if (localReleasePositionLockTicks <= 0) {
               localReleaseLockPosition = Vec3.ZERO;
               player.setNoGravity(false);
               player.setDeltaMovement(0.0, Math.min(-0.001, TuskCombatHandler.ACT4_V_RELEASE_INITIAL_FALL_SPEED), 0.0);
               player.fallDistance = 0.0F;
            }
         }
      }
   }

   private static Vec3 safeAct4VDescentVector() {
      Vec3 configured = TuskCombatHandler.ACT4_V_DESCENT_VECTOR;
      return configured != null && Double.isFinite(configured.x) && Double.isFinite(configured.y) && Double.isFinite(configured.z)
         ? configured
         : new Vec3(0.0, -0.012, 0.0);
   }

   public static boolean isActive() {
      return active;
   }

   public static UUID getOwnerUuid() {
      return ownerUuid;
   }

   public static float getActiveAge(float partialTick) {
      return active ? (float)activeTicks + Mth.clamp(partialTick, 0.0F, 1.0F) : 0.0F;
   }

   public static boolean isLocalOwner() {
      Minecraft minecraft = Minecraft.getInstance();
      return active && ownerUuid != null && minecraft.player != null && ownerUuid.equals(minecraft.player.getUUID());
   }

   public static boolean isOwner(UUID uuid) {
      return active && ownerUuid != null && ownerUuid.equals(uuid);
   }

   public static boolean isLocalFrozen() {
      Minecraft minecraft = Minecraft.getInstance();
      return active && minecraft.player != null && shouldFreezeEntity(minecraft.player);
   }

   public static boolean shouldFreezeEntity(Entity entity) {
      if (active && ownerUuid != null && entity != null) {
         return horseUuid != null && horseUuid.equals(entity.getUUID()) ? true : !TheWorldTimeStopOwnerRelation.isOwnerOrStandOrVehicle(ownerUuid, entity);
      } else {
         return false;
      }
   }

   public static boolean shouldDiscardReleasedMotion(Entity entity) {
      return entity != null && releasedHorseMotionTicks > 0 && releasedHorseUuid != null && releasedHorseUuid.equals(entity.getUUID());
   }
}
