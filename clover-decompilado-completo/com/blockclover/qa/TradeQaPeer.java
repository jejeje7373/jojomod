package com.blockclover.qa;

import com.blockclover.registry.CloverAttachments;
import com.blockclover.stats.CloverStats;
import com.blockclover.stats.PlayerStats;
import com.mojang.authlib.GameProfile;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.channels.ServerSocketChannel;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerConfigurationPacketListenerImpl;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.network.ConfigSync;
import net.neoforged.neoforge.network.connection.ConnectionType;

public final class TradeQaPeer implements AutoCloseable {
   private static final List<TradeQaPeer> ACTIVE = new ArrayList<>();
   private static boolean listening;
   private ServerPlayer player;
   private final LoadClientConnection link;
   private boolean closed;

   private TradeQaPeer(ServerPlayer player, LoadClientConnection link) {
      this.player = player;
      this.link = link;
   }

   private static void ensureListening() {
      if (!listening) {
         listening = true;
         NeoForge.EVENT_BUS.addListener(e -> {
            for (TradeQaPeer peer : List.copyOf(ACTIVE)) {
               peer.tick();
            }
         });
         NeoForge.EVENT_BUS.addListener(e -> {
            for (TradeQaPeer peer : List.copyOf(ACTIVE)) {
               peer.close();
            }

            ACTIVE.clear();
         });
      }
   }

   public static TradeQaPeer spawn(ServerPlayer near, UUID id, String name, String statusClass, double dx) {
      ensureListening();
      ServerLevel level = near.level();
      MinecraftServer server = level.getServer();
      ClientInformation info = ClientInformation.createDefault();
      GameProfile profile = new GameProfile(id, name);

      try {
         TradeQaPeer var15;
         try (ServerSocketChannel listener = LoadClientConnection.listen()) {
            ServerPlayer player = new ServerPlayer(server, level, profile, info);
            EventHooks.firePlayerLoadingEvent(player, server.getPlayerList(), player.getStringUUID());
            player.setData(CloverAttachments.HAGE_PLACED, true);
            LoadClientConnection link = LoadClientConnection.open(server, listener);
            CommonListenerCookie cookie = new CommonListenerCookie(profile, 0, info, false, ConnectionType.NEOFORGE);
            ConfigSync.syncAllConfigs(new ServerConfigurationPacketListenerImpl(server, link, cookie));
            server.getPlayerList().placeNewPlayer(link, player, cookie);
            player.connection.markClientLoaded();
            CloverStats.set(player, PlayerStats.UNROLLED.withRoll("human", statusClass));
            player.setData(CloverAttachments.STAT_COMBAT_UNTIL, 0L);
            player.setGameMode(GameType.SURVIVAL);
            player.setInvulnerable(true);
            player.teleportTo(level, near.getX() + dx, near.getY(), near.getZ(), Set.of(), 0.0F, 0.0F, true);
            level.getChunkSource().chunkMap.move(player);
            TradeQaPeer peer = new TradeQaPeer(player, link);
            ACTIVE.add(peer);
            var15 = peer;
         }

         return var15;
      } catch (IOException var18) {
         throw new UncheckedIOException(var18);
      }
   }

   public ServerPlayer player() {
      ServerPlayer online = this.player.level().getServer().getPlayerList().getPlayer(this.player.getUUID());
      if (online != null) {
         this.player = online;
      }

      return this.player;
   }

   private void tick() {
      if (!this.closed) {
         ServerPlayer cur = this.player();
         if (this.link.isConnected()) {
            this.link.advance(cur);
         }
      }
   }

   @Override
   public void close() {
      if (!this.closed) {
         this.closed = true;
         ACTIVE.remove(this);
         ServerPlayer cur = this.player();
         MinecraftServer server = cur.level().getServer();
         if (server.getPlayerList().getPlayer(cur.getUUID()) != null) {
            server.getPlayerList().remove(cur);
         }

         this.link.closePair();
      }
   }
}
