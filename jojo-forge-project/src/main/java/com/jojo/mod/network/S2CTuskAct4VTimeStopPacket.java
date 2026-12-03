package com.jojo.mod.network;

import com.jojo.mod.client.stand.TuskAct4VTimeStopClientData;
import java.util.UUID;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent.Context;

public record S2CTuskAct4VTimeStopPacket(boolean active, UUID ownerUuid, UUID horseUuid) {
   public static void encode(S2CTuskAct4VTimeStopPacket packet, FriendlyByteBuf buffer) {
      buffer.writeBoolean(packet.active);
      buffer.writeBoolean(packet.ownerUuid != null);
      if (packet.ownerUuid != null) {
         buffer.writeUUID(packet.ownerUuid);
      }

      buffer.writeBoolean(packet.horseUuid != null);
      if (packet.horseUuid != null) {
         buffer.writeUUID(packet.horseUuid);
      }
   }

   public static S2CTuskAct4VTimeStopPacket decode(FriendlyByteBuf buffer) {
      boolean active = buffer.readBoolean();
      UUID ownerUuid = buffer.readBoolean() ? buffer.readUUID() : null;
      UUID horseUuid = buffer.readBoolean() ? buffer.readUUID() : null;
      return new S2CTuskAct4VTimeStopPacket(active, ownerUuid, horseUuid);
   }

   public static void handle(S2CTuskAct4VTimeStopPacket packet, Supplier<Context> contextSupplier) {
      Context context = contextSupplier.get();
      context.enqueueWork(
         () -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> TuskAct4VTimeStopClientData.set(packet.active, packet.ownerUuid, packet.horseUuid))
      );
      context.setPacketHandled(true);
   }
}
