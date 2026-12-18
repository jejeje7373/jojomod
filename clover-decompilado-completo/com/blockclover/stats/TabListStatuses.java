package com.blockclover.stats;

import com.blockclover.network.TabListStatusPayloads;
import com.blockclover.squad.PlayerSquad;
import com.blockclover.squad.Squads;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent;
import net.neoforged.neoforge.network.PacketDistributor;

public final class TabListStatuses {
   private static final Map<UUID, TabListStatusPayloads.Entry> LAST_SENT = new HashMap<>();

   private TabListStatuses() {
   }

   public static void register() {
      NeoForge.EVENT_BUS.addListener(e -> LAST_SENT.clear());
      NeoForge.EVENT_BUS.addListener(TabListStatuses::onLoggedIn);
      NeoForge.EVENT_BUS.addListener(TabListStatuses::onLoggedOut);
   }

   public static TabListStatusPayloads.Entry entryOf(ServerPlayer player) {
      String status = StatusLabelRules.status(CloverStats.table(), CloverStats.stats(player));
      String rawSquad = Squads.squad(player);
      String squad = PlayerSquad.valid(rawSquad) ? rawSquad : "";
      return new TabListStatusPayloads.Entry(status, squad);
   }

   private static void onLoggedIn(PlayerLoggedInEvent event) {
      if (event.getEntity() instanceof ServerPlayer player) {
         sendSnapshotAndBroadcast(player);
      }
   }

   private static void onLoggedOut(PlayerLoggedOutEvent event) {
      if (event.getEntity() instanceof ServerPlayer player) {
         UUID id = player.getUUID();
         LAST_SENT.remove(id);
         MinecraftServer server = player.level().getServer();
         if (server != null) {
            TabListStatusPayloads.Remove remove = new TabListStatusPayloads.Remove(id);

            for (ServerPlayer other : server.getPlayerList().getPlayers()) {
               if (!other.getUUID().equals(id)) {
                  PacketDistributor.sendToPlayer(other, remove, new CustomPacketPayload[0]);
               }
            }
         }
      }
   }

   public static void sendSnapshotAndBroadcast(ServerPlayer joining) {
      MinecraftServer server = joining.level().getServer();
      if (server != null) {
         TabListStatusPayloads.Entry myEntry = entryOf(joining);
         LAST_SENT.put(joining.getUUID(), myEntry);
         Map<UUID, TabListStatusPayloads.Entry> snapshot = new LinkedHashMap<>();
         boolean sentSnapshot = false;
         TabListStatusPayloads.Update update = new TabListStatusPayloads.Update(joining.getUUID(), myEntry);

         for (ServerPlayer other : server.getPlayerList().getPlayers()) {
            TabListStatusPayloads.Entry entry = LAST_SENT.computeIfAbsent(other.getUUID(), u -> entryOf(other));
            if (sentSnapshot) {
               PacketDistributor.sendToPlayer(joining, new TabListStatusPayloads.Update(other.getUUID(), entry), new CustomPacketPayload[0]);
            } else {
               snapshot.put(other.getUUID(), entry);
               if (snapshot.size() == 4096) {
                  PacketDistributor.sendToPlayer(joining, new TabListStatusPayloads.Snapshot(snapshot), new CustomPacketPayload[0]);
                  sentSnapshot = true;
               }
            }

            if (!other.getUUID().equals(joining.getUUID())) {
               PacketDistributor.sendToPlayer(other, update, new CustomPacketPayload[0]);
            }
         }

         if (!sentSnapshot) {
            PacketDistributor.sendToPlayer(joining, new TabListStatusPayloads.Snapshot(snapshot), new CustomPacketPayload[0]);
         }
      }
   }

   public static void syncIfChanged(ServerPlayer player) {
      MinecraftServer server = player.level().getServer();
      if (server != null) {
         TabListStatusPayloads.Entry next = entryOf(player);
         TabListStatusPayloads.Entry prev = LAST_SENT.put(player.getUUID(), next);
         if (!next.equals(prev)) {
            PacketDistributor.sendToAllPlayers(new TabListStatusPayloads.Update(player.getUUID(), next), new CustomPacketPayload[0]);
         }
      }
   }
}
