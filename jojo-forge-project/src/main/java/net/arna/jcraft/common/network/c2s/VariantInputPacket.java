package net.arna.jcraft.common.network.c2s;

import dev.architectury.networking.NetworkManager.PacketContext;
import io.netty.buffer.Unpooled;
import java.util.Map;
import java.util.WeakHashMap;
import lombok.NonNull;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;

public class VariantInputPacket {
   private static final Map<ServerPlayer, VariantInputPacket.State> VARIANT_STATES = new WeakHashMap<>();
   private static final VariantInputPacket.State DEFAULT = new VariantInputPacket.State(false, false);

   public static void handle(FriendlyByteBuf buf, PacketContext ctx) {
      ServerPlayer player = (ServerPlayer)ctx.getPlayer();
      byte b = buf.readByte();
      boolean aerial = (b & 1) == 1;
      boolean crouch = (b & 2) == 2;
      VariantInputPacket.State state = new VariantInputPacket.State(aerial, crouch);
      VARIANT_STATES.put(player, state);
   }

   public static FriendlyByteBuf write(boolean aerial, boolean crouch) {
      FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
      byte b = 0;
      if (aerial) {
         b = (byte)(b | 1);
      }

      if (crouch) {
         b = (byte)(b | 2);
      }

      buf.writeByte(b);
      return buf;
   }

   @NonNull
   public static VariantInputPacket.State getState(ServerPlayer player) {
      return VARIANT_STATES.getOrDefault(player, DEFAULT);
   }

   public static record State(boolean aerial, boolean crouch) {
   }
}
