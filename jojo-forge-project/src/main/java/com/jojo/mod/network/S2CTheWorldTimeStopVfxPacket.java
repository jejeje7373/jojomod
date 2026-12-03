package com.jojo.mod.network;

import com.jojo.mod.client.effect.TheWorldTimeStopVfx;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent.Context;

public record S2CTheWorldTimeStopVfxPacket(
   int casterEntityId,
   int standEntityId,
   boolean longCast,
   int stoppedDurationTicks,
   double originX,
   double originY,
   double originZ,
   float casterYaw,
   long seed
) {
   public static void encode(S2CTheWorldTimeStopVfxPacket packet, FriendlyByteBuf buffer) {
      buffer.writeVarInt(packet.casterEntityId);
      buffer.writeVarInt(packet.standEntityId);
      buffer.writeBoolean(packet.longCast);
      buffer.writeVarInt(Math.max(1, packet.stoppedDurationTicks));
      buffer.writeDouble(packet.originX);
      buffer.writeDouble(packet.originY);
      buffer.writeDouble(packet.originZ);
      buffer.writeFloat(packet.casterYaw);
      buffer.writeLong(packet.seed);
   }

   public static S2CTheWorldTimeStopVfxPacket decode(FriendlyByteBuf buffer) {
      return new S2CTheWorldTimeStopVfxPacket(
         buffer.readVarInt(),
         buffer.readVarInt(),
         buffer.readBoolean(),
         Math.max(1, buffer.readVarInt()),
         buffer.readDouble(),
         buffer.readDouble(),
         buffer.readDouble(),
         buffer.readFloat(),
         buffer.readLong()
      );
   }

   public static void handle(S2CTheWorldTimeStopVfxPacket packet, Supplier<Context> contextSupplier) {
      Context context = contextSupplier.get();
      context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> TheWorldTimeStopVfx.start(packet)));
      context.setPacketHandled(true);
   }
}
