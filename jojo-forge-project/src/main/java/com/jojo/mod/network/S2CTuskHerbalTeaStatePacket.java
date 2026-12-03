package com.jojo.mod.network;

import com.jojo.mod.client.effect.TuskHerbalTeaClientState;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent.Context;

public record S2CTuskHerbalTeaStatePacket(int playerId, boolean active, int durationTicks) {
   public static void encode(S2CTuskHerbalTeaStatePacket packet, FriendlyByteBuf buffer) {
      buffer.writeVarInt(packet.playerId);
      buffer.writeBoolean(packet.active);
      buffer.writeVarInt(Math.max(0, packet.durationTicks));
   }

   public static S2CTuskHerbalTeaStatePacket decode(FriendlyByteBuf buffer) {
      return new S2CTuskHerbalTeaStatePacket(buffer.readVarInt(), buffer.readBoolean(), Math.max(0, buffer.readVarInt()));
   }

   public static void handle(S2CTuskHerbalTeaStatePacket packet, Supplier<Context> contextSupplier) {
      Context context = contextSupplier.get();
      context.enqueueWork(
         () -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> TuskHerbalTeaClientState.update(packet.playerId, packet.active, packet.durationTicks))
      );
      context.setPacketHandled(true);
   }
}
