package com.jojo.mod.network;

import com.jojo.mod.client.network.TuskClientPacketHandlers;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent.Context;

public record S2CTuskAct4VHitSequencePacket(
   int ownerId,
   int victimId,
   int standId,
   int holeId,
   int durationTicks,
   long startGameTime,
   double victimLockX,
   double victimLockY,
   double victimLockZ,
   float victimLockYaw,
   float victimLockPitch
) {
   public static void encode(S2CTuskAct4VHitSequencePacket packet, FriendlyByteBuf buffer) {
      buffer.writeVarInt(packet.ownerId());
      buffer.writeInt(packet.victimId());
      buffer.writeInt(packet.standId());
      buffer.writeInt(packet.holeId());
      buffer.writeVarInt(packet.durationTicks());
      buffer.writeLong(packet.startGameTime());
      buffer.writeDouble(packet.victimLockX());
      buffer.writeDouble(packet.victimLockY());
      buffer.writeDouble(packet.victimLockZ());
      buffer.writeFloat(packet.victimLockYaw());
      buffer.writeFloat(packet.victimLockPitch());
   }

   public static S2CTuskAct4VHitSequencePacket decode(FriendlyByteBuf buffer) {
      return new S2CTuskAct4VHitSequencePacket(
         buffer.readVarInt(),
         buffer.readInt(),
         buffer.readInt(),
         buffer.readInt(),
         buffer.readVarInt(),
         buffer.readLong(),
         buffer.readDouble(),
         buffer.readDouble(),
         buffer.readDouble(),
         buffer.readFloat(),
         buffer.readFloat()
      );
   }

   public static void handle(S2CTuskAct4VHitSequencePacket packet, Supplier<Context> contextSupplier) {
      Context context = contextSupplier.get();
      context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> TuskClientPacketHandlers.handleAct4VHitSequence(packet)));
      context.setPacketHandled(true);
   }
}
