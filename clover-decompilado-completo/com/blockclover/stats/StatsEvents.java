package com.blockclover.stats;

import com.blockclover.encounter.FightGroups;
import com.blockclover.loot.RoadTrinkets;
import com.blockclover.magic.CloverModeService;
import com.blockclover.scaling.PartyLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingKnockBackEvent;
import net.neoforged.neoforge.event.entity.player.PlayerWakeUpEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerRespawnEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent.Post;

public final class StatsEvents {
   private StatsEvents() {
   }

   public static void register() {
      CloverHealthRecovery.register();
      PartyLevel.register();
      NeoForge.EVENT_BUS.addListener(StatsEvents::onLogin);
      NeoForge.EVENT_BUS.addListener(event -> {
         if (event.getEntity() instanceof ServerPlayer p) {
            XpAwards.forgetWound(p);
         }
      });
      NeoForge.EVENT_BUS.addListener(StatsEvents::onRespawn);
      NeoForge.EVENT_BUS.addListener(event -> {
         if (event.getEntity() instanceof ServerPlayer player) {
            CloverStats.syncResetWindow(player);
         }
      });
      NeoForge.EVENT_BUS.addListener(StatsEvents::onPlayerTick);
      NeoForge.EVENT_BUS.addListener(StatsEvents::onWakeUp);
      NeoForge.EVENT_BUS.addListener(StatsEvents::onKnockBack);
      NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, HealthCombatActivity::incoming);
      NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, HealthCombatActivity::damaged);
      NeoForge.EVENT_BUS.addListener(XpAwards::onDamagePre);
      NeoForge.EVENT_BUS.addListener(XpAwards::onDamagePost);
      NeoForge.EVENT_BUS.addListener(XpAwards::onDeath);
      CloverRaceRoll.register();
      StatusLabels.register();
   }

   private static void onLogin(PlayerLoggedInEvent event) {
      if (event.getEntity() instanceof ServerPlayer player) {
         CloverRaceRoll.login(player);
         CloverStats.apply(player);
         CloverStats.syncResetWindow(player);
      }
   }

   private static void onRespawn(PlayerRespawnEvent event) {
      if (event.getEntity() instanceof ServerPlayer player) {
         CloverStats.apply(player);
         CloverStats.syncResetWindow(player);
         if (!event.isEndConquered()) {
            player.setHealth(player.getMaxHealth());
            CloverMana.fill(player);
         }
      }
   }

   private static void onPlayerTick(Post event) {
      if (event.getEntity() instanceof ServerPlayer player && player.isAlive()) {
         long now = player.level().getGameTime();
         PlayerActivity activity = XpAwards.activity(player);
         if (FightGroups.inPrivateArena(player) || CloverModeService.active(player.getUUID())) {
            CloverStats.recordCombat(player);
         }

         if (activity.resetWindowDirty && (now + player.getId()) % 20L == 0L) {
            CloverStats.syncResetWindow(player);
         }

         boolean composure = RoadTrinkets.of(player).wearing("mural_circlet") && RoadTrinkets.healthy(player);
         if (composure != activity.composureActive) {
            activity.composureActive = composure;
            CloverStats.apply(player);
         }

         XpAwards.sample(player, activity, now);
         CloverHealthRecovery.sample(player, now);
         CloverMana.tick(player, activity, now);
      }
   }

   private static void onWakeUp(PlayerWakeUpEvent event) {
      if (event.getEntity() instanceof ServerPlayer player && !event.wakeImmediately() && !event.updateLevel() && CloverStats.table().regen().sleepRefills()) {
         CloverMana.fill(player);
      }
   }

   private static void onKnockBack(LivingKnockBackEvent event) {
      if (event.getEntity() instanceof ServerPlayer player) {
         double resist = PartyLevel.knockbackResistance(player);
         event.setStrength((float)Math.max(0.0, event.getStrength() * (1.0 - resist)));
      }
   }
}
