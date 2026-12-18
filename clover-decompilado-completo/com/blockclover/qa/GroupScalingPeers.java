package com.blockclover.qa;

import com.blockclover.BlockClover;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.stats.CloverStats;
import com.mojang.authlib.GameProfile;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.channels.ServerSocketChannel;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerConfigurationPacketListenerImpl;
import net.minecraft.server.players.NameAndId;
import net.minecraft.util.ProblemReporter.ScopedCollector;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.storage.TagValueInput;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.network.ConfigSync;
import net.neoforged.neoforge.network.connection.ConnectionType;

final class GroupScalingPeers implements AutoCloseable {
   private final List<ServerPlayer> players = new ArrayList<>();
   private final List<LoadClientConnection> links = new ArrayList<>();

   private GroupScalingPeers() {
   }

   static GroupScalingPeers open(ServerLevel level, int count) {
      return open(level, count, 0);
   }

   static GroupScalingPeers open(ServerLevel level, int count, int firstIndex) {
      return open(level, count, firstIndex, false);
   }

   static GroupScalingPeers reopen(ServerLevel level, int firstIndex) {
      return open(level, 1, firstIndex, true);
   }

   private static GroupScalingPeers open(ServerLevel level, int count, int firstIndex, boolean restore) {
      GroupScalingPeers peers = new GroupScalingPeers();
      MinecraftServer server = level.getServer();
      ClientInformation info = ClientInformation.createDefault();

      try {
         GroupScalingPeers var22;
         try (ServerSocketChannel listener = LoadClientConnection.listen()) {
            for (int i = 0; i < count; i++) {
               int number = firstIndex + i + 1;
               GameProfile profile = new GameProfile(new UUID(4849338130719986003L, number), "CloverScale" + number);
               ServerPlayer player = new ServerPlayer(server, level, profile, info);
               if (restore) {
                  CompoundTag tag = (CompoundTag)server.getPlayerList().loadPlayerData(new NameAndId(profile)).orElseThrow();
                  ScopedCollector reporter = new ScopedCollector(player.problemPath(), BlockClover.LOGGER);

                  try {
                     player.load(TagValueInput.create(reporter, server.registryAccess(), tag));
                  } catch (Throwable var18) {
                     try {
                        reporter.close();
                     } catch (Throwable var17) {
                        var18.addSuppressed(var17);
                     }

                     throw var18;
                  }

                  reporter.close();
               }

               EventHooks.firePlayerLoadingEvent(player, server.getPlayerList(), player.getStringUUID());
               player.setData(CloverAttachments.HAGE_PLACED, true);
               LoadClientConnection link = LoadClientConnection.open(server, listener);
               peers.links.add(link);
               CommonListenerCookie cookie = new CommonListenerCookie(profile, 0, info, false, ConnectionType.NEOFORGE);
               ConfigSync.syncAllConfigs(new ServerConfigurationPacketListenerImpl(server, link, cookie));
               server.getPlayerList().placeNewPlayer(link, player, cookie);
               peers.players.add(player);
               player.connection.markClientLoaded();
               CloverStats.setRace(player, "human", "commoner");
               player.setGameMode(GameType.SPECTATOR);
            }

            var22 = peers;
         }

         return var22;
      } catch (IOException var20) {
         peers.close();
         throw new UncheckedIOException(var20);
      } catch (RuntimeException var21) {
         peers.close();
         throw var21;
      }
   }

   List<ServerPlayer> players() {
      this.refresh();
      return List.copyOf(this.players);
   }

   long receivedBytes() {
      return this.links.stream().mapToLong(LoadClientConnection::receivedBytes).sum();
   }

   private void refresh() {
      for (int i = 0; i < this.players.size(); i++) {
         ServerPlayer previous = this.players.get(i);
         ServerPlayer online = previous.level().getServer().getPlayerList().getPlayer(previous.getUUID());
         if (online != null && previous != online) {
            this.players.set(i, online);
         }
      }
   }

   void tick() {
      this.refresh();

      for (int i = 0; i < this.players.size(); i++) {
         this.links.get(i).advance(this.players.get(i));
      }
   }

   @Override
   public void close() {
      this.refresh();

      for (ServerPlayer player : this.players) {
         player.level().getServer().getPlayerList().remove(player);
      }

      for (LoadClientConnection link : this.links) {
         link.closePair();
      }

      this.players.clear();
      this.links.clear();
   }
}
