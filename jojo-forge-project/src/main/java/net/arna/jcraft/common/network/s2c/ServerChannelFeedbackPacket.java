package net.arna.jcraft.common.network.s2c;

import dev.architectury.networking.NetworkManager;
import lombok.NonNull;
import net.arna.jcraft.api.registry.JPacketRegistry;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;

public class ServerChannelFeedbackPacket {
   public static void send(@NonNull ServerPlayer serverPlayerEntity, @NonNull FriendlyByteBuf buf) {
      if (serverPlayerEntity == null) {
         throw new NullPointerException("serverPlayerEntity is marked non-null but is null");
      } else if (buf == null) {
         throw new NullPointerException("buf is marked non-null but is null");
      } else {
         NetworkManager.sendToPlayer(serverPlayerEntity, JPacketRegistry.S2C_SERVER_CHANNEL_FEEDBACK, buf);
      }
   }

   public static void send(@NonNull Iterable<ServerPlayer> serverPlayers, @NonNull FriendlyByteBuf buf) {
      if (serverPlayers == null) {
         throw new NullPointerException("serverPlayers is marked non-null but is null");
      } else if (buf == null) {
         throw new NullPointerException("buf is marked non-null but is null");
      } else {
         NetworkManager.sendToPlayers(serverPlayers, JPacketRegistry.S2C_SERVER_CHANNEL_FEEDBACK, buf);
      }
   }
}
