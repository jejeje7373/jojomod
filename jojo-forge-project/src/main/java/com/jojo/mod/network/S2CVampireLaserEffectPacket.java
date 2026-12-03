package com.jojo.mod.network;

import com.jojo.mod.client.network.VampireClientPacketHandlers;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent.Context;

public record S2CVampireLaserEffectPacket(int casterId, int durationTicks) {
   public static void encode(S2CVampireLaserEffectPacket packet, FriendlyByteBuf buffer) {
      buffer.writeVarInt(packet.casterId());
      buffer.writeVarInt(packet.durationTicks());
   }

   public static S2CVampireLaserEffectPacket decode(FriendlyByteBuf buffer) {
      return new S2CVampireLaserEffectPacket(buffer.readVarInt(), buffer.readVarInt());
   }

   public static void handle(S2CVampireLaserEffectPacket packet, Supplier<Context> contextSupplier) {
      Context context = contextSupplier.get();
      context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> VampireClientPacketHandlers.handleVampireLaserEffect(packet)));
      context.setPacketHandled(true);
   }
}
