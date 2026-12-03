package com.jojo.mod.network;

import com.jojo.mod.client.stand.TheWorldClientData;
import java.util.UUID;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent.Context;

public final class S2CTimeStopAuthorityPacket {
   private final boolean active;
   private final UUID ownerUuid;
   private final int ownerEntityId;
   private final int ownerStandEntityId;

   public S2CTimeStopAuthorityPacket(boolean active, UUID ownerUuid, int ownerEntityId, int ownerStandEntityId) {
      this.active = active;
      this.ownerUuid = ownerUuid;
      this.ownerEntityId = ownerEntityId;
      this.ownerStandEntityId = ownerStandEntityId;
   }

   public static void encode(S2CTimeStopAuthorityPacket packet, FriendlyByteBuf buffer) {
      buffer.writeBoolean(packet.active);
      buffer.writeBoolean(packet.ownerUuid != null);
      if (packet.ownerUuid != null) {
         buffer.writeUUID(packet.ownerUuid);
      }

      buffer.writeInt(packet.ownerEntityId);
      buffer.writeInt(packet.ownerStandEntityId);
   }

   public static S2CTimeStopAuthorityPacket decode(FriendlyByteBuf buffer) {
      boolean active = buffer.readBoolean();
      UUID ownerUuid = buffer.readBoolean() ? buffer.readUUID() : null;
      int ownerEntityId = buffer.readInt();
      int ownerStandEntityId = buffer.readInt();
      return new S2CTimeStopAuthorityPacket(active, ownerUuid, ownerEntityId, ownerStandEntityId);
   }

   public static void handle(S2CTimeStopAuthorityPacket packet, Supplier<Context> contextSupplier) {
      Context context = contextSupplier.get();
      context.enqueueWork(
         () -> DistExecutor.unsafeRunWhenOn(
               Dist.CLIENT,
               () -> () -> TheWorldClientData.applyTimeStopAuthority(packet.active, packet.ownerUuid, packet.ownerEntityId, packet.ownerStandEntityId)
            )
      );
      context.setPacketHandled(true);
   }
}
