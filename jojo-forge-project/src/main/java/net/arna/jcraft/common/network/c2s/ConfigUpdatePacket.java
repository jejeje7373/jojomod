package net.arna.jcraft.common.network.c2s;

import dev.architectury.networking.NetworkManager;
import dev.architectury.networking.NetworkManager.PacketContext;
import io.netty.buffer.Unpooled;
import java.util.Collection;
import java.util.HashSet;
import java.util.Set;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.registry.JPacketRegistry;
import net.arna.jcraft.api.serverconfig.ConfigOption;
import net.arna.jcraft.common.config.JServerConfig;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

public class ConfigUpdatePacket {
   public static final ResourceLocation ID = JCraft.id("config_update");

   public static void handle(FriendlyByteBuf buf, PacketContext context) {
      ServerPlayer player = (ServerPlayer)context.getPlayer();
      MinecraftServer server = context.getPlayer().getServer();
      if (server != null) {
         if (!player.hasPermissions(2) && !server.isSingleplayer()) {
            JCraft.LOGGER.warn("Player {} sent a config update packet while not having permission to do so.", player.getGameProfile().getName());
            player.connection.disconnect(Component.literal("You do not have permission to update the JCraft server config."));
            buf.readerIndex(buf.readableBytes());
         } else {
            Set<ConfigOption> changedOptions = JServerConfig.readOptions(buf);
            JServerConfig.save(server);
            FriendlyByteBuf clientChangesBuf = writeClientChanges(changedOptions);
            Set<ServerPlayer> receivers = new HashSet<>(server.getPlayerList().getPlayers());
            receivers.remove(player);
            NetworkManager.sendToPlayers(receivers, JPacketRegistry.S2C_SERVER_CONFIG, clientChangesBuf);
         }
      }
   }

   private static FriendlyByteBuf writeClientChanges(Collection<ConfigOption> options) {
      FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
      buf.writeBoolean(false);
      buf.writeBoolean(false);
      JServerConfig.writeOptions(buf, options);
      return buf;
   }

   public static void sendOptionsToClient(ServerPlayer player, Collection<ConfigOption> options) {
      NetworkManager.sendToPlayer(player, JPacketRegistry.S2C_SERVER_CONFIG, writeClientChanges(options));
   }
}
