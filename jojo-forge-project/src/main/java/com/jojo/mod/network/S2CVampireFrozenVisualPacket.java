package com.jojo.mod.network;

import com.jojo.mod.client.network.VampireClientPacketHandlers;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent.Context;

public record S2CVampireFrozenVisualPacket(int entityId, int durationTicks, boolean shatter, double x, double y, double z, float width, float height) {
   public static void encode(S2CVampireFrozenVisualPacket packet, FriendlyByteBuf buffer) {
      buffer.writeVarInt(packet.entityId());
      buffer.writeVarInt(packet.durationTicks());
      buffer.writeBoolean(packet.shatter());
      buffer.writeDouble(packet.x());
      buffer.writeDouble(packet.y());
      buffer.writeDouble(packet.z());
      buffer.writeFloat(packet.width());
      buffer.writeFloat(packet.height());
   }

   public static S2CVampireFrozenVisualPacket decode(FriendlyByteBuf buffer) {
      return new S2CVampireFrozenVisualPacket(
         buffer.readVarInt(),
         buffer.readVarInt(),
         buffer.readBoolean(),
         buffer.readDouble(),
         buffer.readDouble(),
         buffer.readDouble(),
         buffer.readFloat(),
         buffer.readFloat()
      );
   }

   public static void handle(S2CVampireFrozenVisualPacket packet, Supplier<Context> contextSupplier) {
      Context context = contextSupplier.get();
      context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> VampireClientPacketHandlers.handleVampireFrozenVisual(packet)));
      context.setPacketHandled(true);
   }
}
