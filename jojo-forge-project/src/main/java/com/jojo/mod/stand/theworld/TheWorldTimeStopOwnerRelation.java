package com.jojo.mod.stand.theworld;

import com.jojo.mod.entity.RoadRollerEntity;
import com.jojo.mod.entity.projectile.ThrownKnifeEntity;
import com.jojo.mod.stand.entity.AbstractStandEntity;
import java.util.UUID;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

public final class TheWorldTimeStopOwnerRelation {
   private TheWorldTimeStopOwnerRelation() {
   }

   public static boolean isOwnerActorOrVehicle(UUID ownerUuid, Entity entity) {
      if (ownerUuid != null && entity != null) {
         if (isOwnerOrStandOrVehicle(ownerUuid, entity)) {
            return true;
         } else {
            if (entity instanceof RoadRollerEntity roadRoller && roadRoller.isOwnedBy(ownerUuid)) {
               return true;
            }

            if (isOwnedKnife(ownerUuid, entity)) {
               return true;
            } else {
               for (Entity passenger : entity.getIndirectPassengers()) {
                  if (isOwnedKnife(ownerUuid, passenger)) {
                     return true;
                  }
               }

               return false;
            }
         }
      } else {
         return false;
      }
   }

   public static boolean isOwnerOrStandOrVehicle(UUID ownerUuid, Entity entity) {
      if (ownerUuid != null && entity != null) {
         if (isDirectOwnerOrStand(ownerUuid, entity)) {
            return true;
         } else {
            for (Entity passenger : entity.getIndirectPassengers()) {
               if (isDirectOwnerOrStand(ownerUuid, passenger)) {
                  return true;
               }
            }

            return false;
         }
      } else {
         return false;
      }
   }

   public static boolean isDirectOwnerActor(UUID ownerUuid, Entity entity) {
      if (ownerUuid == null || entity == null) {
         return false;
      } else if (isDirectOwnerOrStand(ownerUuid, entity)) {
         return true;
      } else {
         if (entity instanceof RoadRollerEntity roadRoller && roadRoller.isOwnedBy(ownerUuid)) {
            return true;
         }

         return isOwnedKnife(ownerUuid, entity);
      }
   }

   private static boolean isDirectOwnerOrStand(UUID ownerUuid, Entity entity) {
      if (ownerUuid.equals(entity.getUUID())) {
         return true;
      } else if (entity instanceof AbstractStandEntity stand) {
         if (stand.getOwnerUuid().map(ownerUuid::equals).orElse(false)) {
            return true;
         } else {
            Player resolvedOwner = stand.getOwnerPlayer();
            return resolvedOwner != null && ownerUuid.equals(resolvedOwner.getUUID());
         }
      } else {
         return false;
      }
   }

   private static boolean isOwnedKnife(UUID ownerUuid, Entity entity) {
      if (!(entity instanceof ThrownKnifeEntity knife)) {
         return false;
      } else {
         Entity projectileOwner = knife.getOwner();
         return projectileOwner != null && ownerUuid.equals(projectileOwner.getUUID());
      }
   }
}
