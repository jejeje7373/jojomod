package com.blockclover.admin;

import com.blockclover.combat.FighterEvents;
import com.blockclover.combat.FighterKits;
import com.blockclover.economy.StoreGrant;
import com.blockclover.economy.WalletState;
import com.blockclover.encounter.FightGroups;
import com.blockclover.relic.RelicRuns;
import com.blockclover.rerolls.RerollRules;
import com.blockclover.rerolls.RerollState;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;

public final class AdminEvents {
   private static final AdminEventRules.Bosses BOSSES = new AdminEventRules.Bosses();

   private AdminEvents() {
   }

   static void register() {
      FighterEvents.onEngaged((level, fighter, target, kit) -> {
         if (target instanceof ServerPlayer player && boss(fighter, kit)) {
            Set<UUID> here = new HashSet<>();
            here.add(player.getUUID());

            for (ServerPlayer member : FightGroups.participants(fighter)) {
               here.add(member.getUUID());
            }

            BOSSES.engage(fighter.getUUID(), kit, here, results(level.getServer()));
         }
      });
      FighterEvents.onDefeated((level, fighter, owner, killer, kit) -> {
         if (boss(fighter, kit)) {
            Set<UUID> atBlow = new HashSet<>();

            for (ServerPlayer member : FighterEvents.defeatParticipants(fighter)) {
               atBlow.add(member.getUUID());
            }

            boolean playerKill = killer != null && level.getServer().getPlayerList().getPlayer(killer) != null;
            if (playerKill) {
               atBlow.add(killer);
            }

            BOSSES.defeated(fighter.getUUID(), kit, atBlow, playerKill, results(level.getServer()));
         }
      });
      FighterEvents.onSparLost((player, fighter, kit) -> BOSSES.finish(fighter.getUUID(), Set.of(), results(player.level().getServer())));
      FighterEvents.onDisengaged((level, fighter, kit) -> BOSSES.disengage(fighter.getUUID()));
      NeoForge.EVENT_BUS.addListener(event -> {
         if (event.getEntity() instanceof Mob mob && mob.level() instanceof ServerLevel) {
            BOSSES.disengage(mob.getUUID());
         }
      });
      NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, event -> {
         if (event.getEntity() instanceof ServerPlayer p) {
            BOSSES.left(p.getUUID(), results(p.level().getServer()));
         }
      });
      NeoForge.EVENT_BUS.addListener(event -> {
         if (event.getEntity() instanceof ServerPlayer p) {
            BOSSES.left(p.getUUID(), results(p.level().getServer()));
         }
      });
      NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, event -> {
         if (BOSSES.pending()) {
            BOSSES.settle(results(event.getServer()));
         }
      });
      NeoForge.EVENT_BUS.addListener(event -> BOSSES.clear());
   }

   private static boolean boss(Mob fighter, String kit) {
      return fighter.entityTags().contains("blockclover_relic_boss") || FighterKits.isBossKit(kit);
   }

   private static AdminEventRules.Result results(MinecraftServer server) {
      return (member, key) -> AdminAnalytics.count(server, member, key, 1L);
   }

   public static void dungeons(MinecraftServer server, RelicRuns before, RelicRuns after, Set<UUID> winners) {
      AdminEventRules.dungeons(before, after, winners, results(server));
   }

   private static AdminEventRules.Counter counters(ServerPlayer player) {
      return (key, amount) -> AdminAnalytics.count(player, key, amount);
   }

   public static void wallet(ServerPlayer player, WalletState before, WalletState after) {
      AdminEventRules.wallet(before, after, counters(player));
   }

   public static void pack(ServerPlayer player, StoreGrant actual, boolean refund) {
      AdminEventRules.pack(actual, refund, counters(player));
   }

   public static void drop(ServerPlayer player, RerollRules.Kind kind) {
      AdminEventRules.drop(kind, counters(player));
   }

   public static void adminRolls(ServerPlayer player, RerollState before, RerollState after) {
      AdminEventRules.admin(before, after, counters(player));
   }
}
