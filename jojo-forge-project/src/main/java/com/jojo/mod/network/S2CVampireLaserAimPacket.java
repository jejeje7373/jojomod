package com.jojo.mod.network;

import com.jojo.mod.client.network.VampireClientPacketHandlers;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent.Context;

public record S2CVampireLaserAimPacket(int casterId, float x, float y, float z, float bodyYaw) {
   public static void encode(S2CVampireLaserAimPacket packet, FriendlyByteBuf buffer) {
      buffer.writeVarInt(packet.casterId());
      buffer.writeFloat(packet.x());
      buffer.writeFloat(packet.y());
      buffer.writeFloat(packet.z());
      buffer.writeFloat(packet.bodyYaw());
   }

   public static S2CVampireLaserAimPacket decode(FriendlyByteBuf buffer) {
      return new S2CVampireLaserAimPacket(buffer.readVarInt(), buffer.readFloat(), buffer.readFloat(), buffer.readFloat(), buffer.readFloat());
   }

   public static void handle(S2CVampireLaserAimPacket packet, Supplier<Context> contextSupplier) {
      Context context = contextSupplier.get();
      context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> VampireClientPacketHandlers.handleVampireLaserAim(packet)));
      context.setPacketHandled(true);
   }
}
