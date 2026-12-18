package com.blockclover.stats;

import java.util.LinkedHashSet;
import java.util.Set;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.gamerules.GameRules;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent.Post;

public final class CloverHealthRecovery {
   private static final Set<ServerPlayer> DUE = new LinkedHashSet<>();

   private CloverHealthRecovery() {
   }

   static void register() {
      NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, CloverHealthRecovery::finishTick);
      NeoForge.EVENT_BUS.addListener(event -> DUE.clear());
   }

   public static boolean governs(ServerPlayer player) {
      return player.gameMode.getGameModeForPlayer().isSurvival();
   }

   static void sample(ServerPlayer player, long now) {
      PlayerActivity activity = XpAwards.activity(player);
      float max = player.getMaxHealth();
      float fraction = max > 0.0F ? player.getHealth() / max : 1.0F;
      if (activity.lastHealthFraction >= 0.0F && fraction < activity.lastHealthFraction - 1.0E-4F) {
         activity.lastHurtTick = now;
      }

      activity.lastHealthFraction = fraction;
      if (player.isHurt() && governs(player)) {
         long quietNpc = HealthCombatActivity.quietNpc(player, now);
         long quietPlayer = HealthCombatActivity.quietPlayer(player, now);
         long hurtQuiet = HealthCombatActivity.hurtQuiet(player, now);
         if (HealthRecoveryRules.due(CloverStats.table().healthRecovery(), quietNpc, quietPlayer, hurtQuiet)) {
            DUE.add(player);
         }
      }
   }

   private static void finishTick(Post event) {
      if (!DUE.isEmpty()) {
         StatsTable.HealthRecovery rule = CloverStats.table().healthRecovery();

         for (ServerPlayer player : DUE) {
            if (!player.isRemoved()
               && player.isAlive()
               && governs(player)
               && player.getFoodData().getFoodLevel() > 0
               && (Boolean)player.level().getGameRules().get(GameRules.NATURAL_HEALTH_REGENERATION)) {
               long now = player.level().getGameTime();
               long quietNpc = HealthCombatActivity.quietNpc(player, now);
               long quietPlayer = HealthCombatActivity.quietPlayer(player, now);
               long hurtQuiet = HealthCombatActivity.hurtQuiet(player, now);
               float max = player.getMaxHealth();
               float amount = HealthRecoveryRules.pulse(rule, quietNpc, quietPlayer, hurtQuiet, player.getHealth(), max, player.getFoodData().getFoodLevel());
               if (amount > 0.0F) {
                  player.heal(amount);
                  float cost = HealthRecoveryRules.exhaustion(rule, amount, max);
                  if (cost > 0.0F) {
                     player.causeFoodExhaustion(cost);
                  }

                  XpAwards.activity(player).lastHealthFraction = max > 0.0F ? player.getHealth() / max : 1.0F;
               }
            }
         }

         DUE.clear();
      }
   }
}
