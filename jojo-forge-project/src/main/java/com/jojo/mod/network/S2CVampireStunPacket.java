package com.jojo.mod.network;

import com.jojo.mod.client.network.VampireClientPacketHandlers;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent.Context;

public record S2CVampireStunPacket(int stunTicks) {
   public static void encode(S2CVampireStunPacket packet, FriendlyByteBuf buffer) {
      buffer.writeVarInt(packet.stunTicks());
   }

   public static S2CVampireStunPacket decode(FriendlyByteBuf buffer) {
      return new S2CVampireStunPacket(buffer.readVarInt());
   }

   public static void handle(S2CVampireStunPacket packet, Supplier<Context> contextSupplier) {
      Context context = contextSupplier.get();
      context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> VampireClientPacketHandlers.handleVampireStun(packet)));
      context.setPacketHandled(true);
   }
}
