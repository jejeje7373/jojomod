package com.jojo.mod.client.stand;

import com.jojo.mod.client.effect.TuskTimeStopHitClientSupport;
import net.minecraft.world.entity.Entity;

public final class ClientTimeStopState {
   private ClientTimeStopState() {
   }

   public static boolean isActive() {
      return TheWorldClientData.isTimeStopActive() || TuskAct4VTimeStopClientData.isActive();
   }

   public static boolean isLocalFrozen() {
      return TheWorldClientData.isFrozenByTimeStop() || TuskAct4VTimeStopClientData.isLocalFrozen();
   }

   public static boolean shouldFreezeEntity(Entity entity) {
      return TuskTimeStopHitClientSupport.shouldExemptClientEntity(entity)
         ? false
         : TheWorldClientData.shouldFreezeEntity(entity) || TuskAct4VTimeStopClientData.shouldFreezeEntity(entity);
   }

   public static float getFrozenRenderPartialTick(Entity entity, float livePartialTick) {
      return TuskAct4VTimeStopClientData.shouldFreezeEntity(entity)
         ? TuskAct4VClientTimeStopFreeze.getFrozenRenderPartialTick(entity, livePartialTick)
         : TheWorldClientTimeStopFreeze.getFrozenRenderPartialTick(entity, livePartialTick);
   }

   public static float getFrozenWorldRenderPartialTick(float livePartialTick) {
      return TuskAct4VTimeStopClientData.isActive()
         ? TuskAct4VClientTimeStopFreeze.getFrozenWorldRenderPartialTick(livePartialTick)
         : TheWorldClientTimeStopFreeze.getFrozenWorldRenderPartialTick(livePartialTick);
   }

   public static float getFrozenLocalRenderPartialTick(float livePartialTick) {
      return TuskAct4VTimeStopClientData.isLocalFrozen()
         ? TuskAct4VClientTimeStopFreeze.getFrozenLocalRenderPartialTick(livePartialTick)
         : TheWorldClientTimeStopFreeze.getFrozenLocalRenderPartialTick(livePartialTick);
   }
}
