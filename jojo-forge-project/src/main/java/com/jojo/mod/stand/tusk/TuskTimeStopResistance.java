package com.jojo.mod.stand.tusk;

import com.jojo.mod.client.effect.TuskAct4VHitClientState;
import com.jojo.mod.client.effect.TuskTimeStopHitClientSupport;
import com.jojo.mod.entity.TuskRotationHoleEntity;
import com.jojo.mod.entity.projectile.TuskNailProjectile;
import com.jojo.mod.spin.SpinHorseController;
import com.jojo.mod.stand.StandManager;
import com.jojo.mod.stand.StandType;
import com.jojo.mod.stand.entity.TuskStandEntity;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

public final class TuskTimeStopResistance {
   public static final float MOVEMENT_SCALE = 0.18F;

   private TuskTimeStopResistance() {
   }

   private static boolean isResistantServer(Entity entity) {
      if (entity != null && !entity.level().isClientSide()) {
         if (entity instanceof ServerPlayer player && isGoldenAct4User(player)) {
            return true;
         }

         if (entity instanceof TuskStandEntity stand && stand.getOwnerPlayer() instanceof ServerPlayer owner && isGoldenAct4User(owner)) {
            return true;
         }

         for (Entity passenger : entity.getIndirectPassengers()) {
            if (passenger instanceof ServerPlayer player && isGoldenAct4User(player)) {
               return true;
            }

            if (passenger instanceof TuskStandEntity stand && stand.getOwnerPlayer() instanceof ServerPlayer owner && isGoldenAct4User(owner)) {
               return true;
            }
         }

         return TuskTimeStopNailBarrageSupport.isAct4TimeStopResistantEntity(entity);
      } else {
         return false;
      }
   }

   public static boolean isGoldenAct4User(ServerPlayer player) {
      return player != null
         && StandManager.getStandType(player).orElse(null) == StandType.TUSK
         && TuskData.getCurrentAct(player) == 4
         && SpinHorseController.isCompleteGoldenRotationActive(player);
   }

   public static boolean isResistant(Entity var0) {
      if (var0 == null) {
         return false;
      } else if (var0 instanceof TuskStandEntity && ((TuskStandEntity)var0).getAct() >= 4) {
         return true;
      } else if (!var0.level().isClientSide()) {
         return isResistantServer(var0);
      } else if (TuskTimeStopHitClientSupport.shouldExemptClientEntity(var0)) {
         return true;
      } else {
         return var0 instanceof Player && TuskData.getCurrentAct((Player)var0) >= 4
            ? true
            : TuskAct4VHitClientState.isLocalSequenceActorLocked() && (var0 instanceof TuskRotationHoleEntity || var0 instanceof TuskNailProjectile);
      }
   }
}
