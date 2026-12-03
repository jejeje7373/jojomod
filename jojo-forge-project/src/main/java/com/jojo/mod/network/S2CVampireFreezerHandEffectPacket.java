package com.jojo.mod.network;

import com.jojo.mod.client.network.VampireClientPacketHandlers;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent.Context;

public record S2CVampireFreezerHandEffectPacket(int casterId, int targetId, int durationTicks) {
   public static void encode(S2CVampireFreezerHandEffectPacket packet, FriendlyByteBuf buffer) {
      buffer.writeVarInt(packet.casterId());
      buffer.writeVarInt(packet.targetId());
      buffer.writeVarInt(packet.durationTicks());
   }

   public static S2CVampireFreezerHandEffectPacket decode(FriendlyByteBuf buffer) {
      return new S2CVampireFreezerHandEffectPacket(buffer.readVarInt(), buffer.readVarInt(), buffer.readVarInt());
   }

   public static void handle(S2CVampireFreezerHandEffectPacket packet, Supplier<Context> contextSupplier) {
      Context context = contextSupplier.get();
      context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> VampireClientPacketHandlers.handleVampireFreezerHandEffect(packet)));
      context.setPacketHandled(true);
   }
}
