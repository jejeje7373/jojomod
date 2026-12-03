package com.jojo.mod.stand.tusk;

import com.jojo.mod.network.ModNetwork;
import com.jojo.mod.registry.ModSounds;
import com.jojo.mod.stand.StandManager;
import com.jojo.mod.stand.StandType;
import com.jojo.mod.stand.entity.TuskStandEntity;
import java.util.Arrays;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;

public final class TuskHerbalTeaSequence {
   public static final int TOTAL_TICKS = 37;
   public static final int STAGE_ONE_TICK = 8;
   public static final int STAGE_TWO_TICK = 15;
   public static final int STAGE_THREE_TICK = 28;

   private TuskHerbalTeaSequence() {
   }

   public static boolean tryStart(ServerPlayer player) {
      if (!canStart(player)) {
         return false;
      } else {
         TuskRuntime.State runtime = TuskRuntime.state(player);
         runtime.herbalTeaActive = true;
         runtime.herbalTeaTicks = 0;
         runtime.herbalTeaStage = 0;
         runtime.rightRegenTicks = 0;
         runtime.leftRegenTicks = 0;
         Arrays.fill(runtime.held, false);
         player.serverLevel()
            .playSound(
               null, player.getX(), player.getY(), player.getZ(), (SoundEvent)ModSounds.TUSK_HERBAL_TEA.get(), SoundSource.PLAYERS, 1.0F, 1.0F
            );
         ModNetwork.sendTuskHerbalTeaStateToTracking(player, true, 37);
         TuskManager.sendSync(player);
         return true;
      }
   }

   public static void tick(ServerPlayer player) {
      if (player != null) {
         TuskRuntime.State runtime = TuskRuntime.state(player);
         if (runtime.herbalTeaActive) {
            if (player.isAlive() && StandManager.getStandType(player).orElse(null) == StandType.TUSK) {
               runtime.herbalTeaTicks++;
               if (runtime.herbalTeaStage == 0 && runtime.herbalTeaTicks >= 8) {
                  restoreStage(player, runtime, 3, 1);
               }

               if (runtime.herbalTeaStage == 1 && runtime.herbalTeaTicks >= 15) {
                  restoreStage(player, runtime, 3, 2);
               }

               if (runtime.herbalTeaStage == 2 && runtime.herbalTeaTicks >= 28) {
                  restoreStage(player, runtime, 4, 3);
               }

               if (runtime.herbalTeaTicks >= 37) {
                  stop(player, runtime);
               }
            } else {
               stop(player, runtime);
            }
         }
      }
   }

   public static boolean isActive(ServerPlayer player) {
      return player != null && TuskRuntime.state(player).herbalTeaActive;
   }

   public static void forceStop(ServerPlayer player) {
      if (player != null) {
         TuskRuntime.State runtime = TuskRuntime.state(player);
         if (runtime.herbalTeaActive) {
            stop(player, runtime);
         }
      }
   }

   private static boolean canStart(ServerPlayer player) {
      if (player != null
         && player.isAlive()
         && StandManager.getStandType(player).orElse(null) == StandType.TUSK
         && StandManager.findOwnedStand(player) instanceof TuskStandEntity
         && TuskData.getCurrentAct(player) > 0
         && TuskData.getTotalNails(player) < 10) {
         TuskRuntime.State runtime = TuskRuntime.state(player);
         if (!runtime.herbalTeaActive && !TuskCombatHandler.isSkillInputLocked(player)) {
            for (int slot = 1; slot < runtime.held.length; slot++) {
               if (runtime.held[slot]) {
                  return false;
               }
            }

            return !runtime.act1VolleyActive
               && !runtime.act2VolleyActive
               && !runtime.act1GlideActive
               && !runtime.act3PrimaryAiming
               && !runtime.act3HandWormholeActive
               && runtime.wormholePhase == 0
               && !runtime.act4BarrageActive;
         } else {
            return false;
         }
      } else {
         return false;
      }
   }

   private static void restoreStage(ServerPlayer player, TuskRuntime.State runtime, int amount, int stage) {
      TuskData.addNails(player, amount);
      runtime.herbalTeaStage = stage;
      runtime.rightRegenTicks = 0;
      runtime.leftRegenTicks = 0;
      TuskManager.sendSync(player);
   }

   private static void stop(ServerPlayer player, TuskRuntime.State runtime) {
      runtime.herbalTeaActive = false;
      runtime.herbalTeaTicks = 0;
      runtime.herbalTeaStage = 0;
      ModNetwork.sendTuskHerbalTeaStateToTracking(player, false, 0);
      TuskManager.sendSync(player);
   }
}
