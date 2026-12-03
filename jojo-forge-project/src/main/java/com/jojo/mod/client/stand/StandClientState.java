package com.jojo.mod.client.stand;

import com.jojo.mod.stand.StandActionState;
import com.jojo.mod.stand.entity.AbstractStandEntity;
import com.jojo.mod.stand.entity.TuskStandEntity;
import java.util.Iterator;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;

public final class StandClientState {
   private static boolean localStandOwned;

   private StandClientState() {
   }

   public static AbstractStandEntity getLocalStand() {
      Minecraft minecraft = Minecraft.getInstance();
      Player player = minecraft.player;
      ClientLevel level = minecraft.level;
      if (player != null && level != null) {
         AABB box = player.getBoundingBox().inflate(128.0);
         Iterator var4 = level.getEntitiesOfClass(
               AbstractStandEntity.class, box, entity -> entity.isAlive() && entity.getOwnerUuid().map(player.getUUID()::equals).orElse(false)
            )
            .iterator();
         return var4.hasNext() ? (AbstractStandEntity)var4.next() : null;
      } else {
         return null;
      }
   }

   public static boolean hasLocalStand() {
      return getLocalStand() != null;
   }

   public static boolean isLocalStandDeployed() {
      AbstractStandEntity stand = getLocalStand();
      if (stand != null && stand.getActionState() != StandActionState.DESUMMONING) {
         boolean var10000;
         label24: {
            if (stand instanceof TuskStandEntity tusk && tusk.getAct() == 4) {
               var10000 = true;
               break label24;
            }

            var10000 = false;
         }

         boolean act4RemoteRushPresentation = var10000;
         return !stand.isVisuallyHidden() || act4RemoteRushPresentation;
      } else {
         return false;
      }
   }

   public static boolean isLocalStandOwned() {
      return localStandOwned || hasLocalStand();
   }

   public static void setLocalStandOwned(boolean owned) {
      localStandOwned = owned;
   }

   public static void resetOwnership() {
      localStandOwned = false;
   }
}
