package com.jojo.mod.network;

import com.jojo.mod.client.network.VampireClientPacketHandlers;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent.Context;

public record S2CVampireBloodsuckingEffectPacket(int casterId, int targetId, int durationTicks) {
   public static void encode(S2CVampireBloodsuckingEffectPacket packet, FriendlyByteBuf buffer) {
      buffer.writeVarInt(packet.casterId());
      buffer.writeInt(packet.targetId());
      buffer.writeVarInt(packet.durationTicks());
   }

   public static S2CVampireBloodsuckingEffectPacket decode(FriendlyByteBuf buffer) {
      return new S2CVampireBloodsuckingEffectPacket(buffer.readVarInt(), buffer.readInt(), buffer.readVarInt());
   }

   public static void handle(S2CVampireBloodsuckingEffectPacket packet, Supplier<Context> contextSupplier) {
      Context context = contextSupplier.get();
      context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> VampireClientPacketHandlers.handleVampireBloodsuckingEffect(packet)));
      context.setPacketHandled(true);
   }
}
