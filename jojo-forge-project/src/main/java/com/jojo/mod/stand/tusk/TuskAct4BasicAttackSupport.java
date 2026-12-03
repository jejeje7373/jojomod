package com.jojo.mod.stand.tusk;

import com.jojo.mod.registry.ModSounds;
import com.jojo.mod.stand.StandActionState;
import com.jojo.mod.stand.entity.AbstractStandEntity;
import com.jojo.mod.stand.entity.TuskStandEntity;
import com.jojo.mod.stand.theworld.TheWorldCombatHandler;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;

public final class TuskAct4BasicAttackSupport {
   private TuskAct4BasicAttackSupport() {
   }

   public static boolean shouldBlockBasicAttack(ServerPlayer var0, AbstractStandEntity var1) {
      if (!(var1 instanceof TuskStandEntity var2)) {
         return false;
      } else if (var0 == null || var2.getAct() != 4) {
         return true;
      } else if (!TuskCombatHandler.isAct4BarrageActive(var0) && !TuskCombatHandler.isAct4VInvulnerable(var0)) {
         StandActionState var3 = var2.getActionState();
         return var3 == StandActionState.PUNCH_RUSH
            || var3 == StandActionState.BARRAGE
            || var3 == StandActionState.TUSK_ACT4_V_READY
            || var3 == StandActionState.TUSK_ACT4_V_BARRAGE;
      } else {
         return true;
      }
   }

   public static void tickAct4BasicAttack(TuskStandEntity var0) {
      if (var0 != null && !var0.level().isClientSide() && var0.getAct() == 4) {
         StandActionState var1 = var0.getActionState();
         if (var1 != null && var1.isComboAttack()) {
            boolean var2 = var1 == StandActionState.ATTACK_2 || var1 == StandActionState.ATTACK_4;
            int var3 = var0.getActionTick();
            if (var3 == 0) {
               var0.playSound((SoundEvent)(!var2 ? ModSounds.TUSK_ACT_4_POKE : ModSounds.TUSK_ACT_4_LIGHT_FOLLOWUP).get(), 1.0F, 1.0F);
               return;
            }

            if ((!var2 ? 5 : 6) == var3 && var0.getOwnerPlayer() instanceof ServerPlayer) {
               TheWorldCombatHandler.hitNearestInFront(
                  (ServerPlayer)var0.getOwnerPlayer(), 3.15, 0.88, 0.82, !var2 ? 4.0F : 6.0F, !var2 ? 9 : 12, !var2 ? 0.15 : 1.2, false
               );
               return;
            }
         }
      }
   }

   public static boolean shouldPlayAct4PunchAnimation(StandActionState var0) {
      return var0 == StandActionState.PUNCH_RUSH || var0 == StandActionState.BARRAGE;
   }

   private static int comboStageFor(StandActionState var0) {
      if (var0 == StandActionState.ATTACK_2) {
         return 2;
      } else if (var0 == StandActionState.ATTACK_3) {
         return 3;
      } else if (var0 == StandActionState.ATTACK_4) {
         return 4;
      } else {
         return var0 == StandActionState.ATTACK_5 ? 5 : 1;
      }
   }
}
