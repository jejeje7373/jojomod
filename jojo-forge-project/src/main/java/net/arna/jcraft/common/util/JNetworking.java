package net.arna.jcraft.common.util;

import lombok.NonNull;
import net.minecraft.network.protocol.Packet;
import net.minecraft.server.level.ServerPlayer;

public interface JNetworking {
   static void sendToPlayers(@NonNull Iterable<ServerPlayer> to, @NonNull Packet<?> packet) {
      if (to == null) {
         throw new NullPointerException("to is marked non-null but is null");
      } else if (packet == null) {
         throw new NullPointerException("packet is marked non-null but is null");
      } else {
         for (ServerPlayer recv : to) {
            recv.connection.send(packet);
         }
      }
   }
}
