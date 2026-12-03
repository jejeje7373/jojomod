package com.jojo.mod.network;

import com.jojo.mod.client.network.VampireClientPacketHandlers;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent.Context;

public record S2CVampireWeakUltimatePacket(int casterId, int targetId, int durationTicks, long randomSeed, long startGameTime) {
   public static void encode(S2CVampireWeakUltimatePacket packet, FriendlyByteBuf buffer) {
      buffer.writeVarInt(packet.casterId());
      buffer.writeInt(packet.targetId());
      buffer.writeVarInt(packet.durationTicks());
      buffer.writeLong(packet.randomSeed());
      buffer.writeLong(packet.startGameTime());
   }

   public static S2CVampireWeakUltimatePacket decode(FriendlyByteBuf buffer) {
      return new S2CVampireWeakUltimatePacket(buffer.readVarInt(), buffer.readInt(), buffer.readVarInt(), buffer.readLong(), buffer.readLong());
   }

   public static void handle(S2CVampireWeakUltimatePacket packet, Supplier<Context> contextSupplier) {
      Context context = contextSupplier.get();
      context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> VampireClientPacketHandlers.handleVampireWeakUltimate(packet)));
      context.setPacketHandled(true);
   }
}
