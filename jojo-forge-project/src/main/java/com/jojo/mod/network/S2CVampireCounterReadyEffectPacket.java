package com.jojo.mod.network;

import com.jojo.mod.client.network.VampireClientPacketHandlers;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent.Context;

public record S2CVampireCounterReadyEffectPacket(int entityId, int durationTicks) {
   public static void encode(S2CVampireCounterReadyEffectPacket packet, FriendlyByteBuf buffer) {
      buffer.writeVarInt(packet.entityId());
      buffer.writeVarInt(packet.durationTicks());
   }

   public static S2CVampireCounterReadyEffectPacket decode(FriendlyByteBuf buffer) {
      return new S2CVampireCounterReadyEffectPacket(buffer.readVarInt(), buffer.readVarInt());
   }

   public static void handle(S2CVampireCounterReadyEffectPacket packet, Supplier<Context> contextSupplier) {
      Context context = contextSupplier.get();
      context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> VampireClientPacketHandlers.handleVampireCounterReadyEffect(packet)));
      context.setPacketHandled(true);
   }
}
