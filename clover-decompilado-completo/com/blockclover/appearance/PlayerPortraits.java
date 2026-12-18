package com.blockclover.appearance;

import com.blockclover.network.PlayerPortraitPayloads;
import com.blockclover.party.PartyService;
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

public final class PlayerPortraits {
   private static final Map<UUID, PlayerPortraitKey> LAST_SENT = new HashMap<>();

   private PlayerPortraits() {
   }

   public static void register() {
      NeoForge.EVENT_BUS.addListener(e -> LAST_SENT.clear());
      NeoForge.EVENT_BUS.addListener(PlayerPortraits::onLoggedIn);
      NeoForge.EVENT_BUS.addListener(PlayerPortraits::onLoggedOut);
   }

   private static void onLoggedIn(PlayerLoggedInEvent event) {
      if (event.getEntity() instanceof ServerPlayer player) {
         sendSnapshotAndBroadcast(player);
      }
   }

   private static void onLoggedOut(PlayerLoggedOutEvent event) {
      if (event.getEntity() instanceof ServerPlayer player) {
         LAST_SENT.remove(player.getUUID());
      }
   }

   public static void sendSnapshotAndBroadcast(ServerPlayer joining) {
      MinecraftServer server = joining.level().getServer();
      if (server != null) {
         PlayerPortraitKey myKey = PlayerPortraitKey.of(joining);
         LAST_SENT.put(joining.getUUID(), myKey);
         Map<UUID, PlayerPortraitKey> all = new LinkedHashMap<>();
         PlayerPortraitPayloads.Update update = new PlayerPortraitPayloads.Update(joining.getUUID(), myKey);

         for (ServerPlayer other : server.getPlayerList().getPlayers()) {
            if (all.size() >= 4096) {
               break;
            }

            PlayerPortraitKey key = LAST_SENT.computeIfAbsent(other.getUUID(), u -> PlayerPortraitKey.of(other));
            all.put(other.getUUID(), key);
            if (!other.getUUID().equals(joining.getUUID())) {
               PacketDistributor.sendToPlayer(other, update, new CustomPacketPayload[0]);
            }
         }

         PacketDistributor.sendToPlayer(joining, new PlayerPortraitPayloads.Snapshot(all), new CustomPacketPayload[0]);
      }
   }

   public static void syncIfChanged(ServerPlayer player) {
      MinecraftServer server = player.level().getServer();
      if (server != null) {
         PlayerPortraitKey next = PlayerPortraitKey.of(player);
         PartyService.rememberPortrait(player.getUUID(), next);
         PlayerPortraitKey prev = LAST_SENT.put(player.getUUID(), next);
         if (!next.equals(prev)) {
            PacketDistributor.sendToAllPlayers(new PlayerPortraitPayloads.Update(player.getUUID(), next), new CustomPacketPayload[0]);
         }
      }
   }
}
