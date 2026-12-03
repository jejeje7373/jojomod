package com.jojo.mod.client.event;

import com.jojo.mod.client.stand.TuskClientData;
import com.jojo.mod.client.vampire.VampireClientData;
import net.minecraft.client.Minecraft;
import net.minecraftforge.client.event.InputEvent.InteractionKeyMappingTriggered;

public final class TuskClientLeftClickSupport {
   private static final long LEFT_CLICK_COOLDOWN_TICKS = 5L;
   private static long lastShotGameTime = -9223372036854775808L;

   private TuskClientLeftClickSupport() {
   }

   public static boolean isTuskLeftClickNailMode() {
      Minecraft var0 = Minecraft.getInstance();
      if (var0.player == null || var0.level == null || var0.screen != null) {
         return false;
      } else if (!VampireClientData.isCombatMode()) {
         return false;
      } else if (!TuskClientData.isOwned()) {
         return false;
      } else {
         int var1 = TuskClientData.getCurrentAct();
         return var1 >= 1 && var1 <= 3;
      }
   }

   public static boolean handleAttackInput(InteractionKeyMappingTriggered var0) {
      if (!isTuskLeftClickNailMode()) {
         return false;
      } else {
         var0.setCanceled(true);
         var0.setSwingHand(false);
         if (!TuskClientData.isSkillInputLocked() && TuskClientData.getTotalNails() >= 1) {
            Minecraft var1 = Minecraft.getInstance();
            if (var1.level == null) {
               return true;
            } else {
               long var2 = var1.level.getGameTime();
               if (lastShotGameTime != -9223372036854775808L && var2 - lastShotGameTime < 5L) {
                  return true;
               } else {
                  lastShotGameTime = var2;
                  ClientInputHandler.sendTuskSkillWithAim(0, (byte)2);
                  return true;
               }
            }
         } else {
            return true;
         }
      }
   }
}
