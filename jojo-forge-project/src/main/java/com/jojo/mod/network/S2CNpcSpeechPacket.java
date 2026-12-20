package com.jojo.mod.network;

import com.jojo.mod.client.npc.ClientNpcSpeechState;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent.Context;

public record S2CNpcSpeechPacket(
   int entityId,
   String speakerLabel,
   String text,
   int durationTicks
) {
   public static void encode(S2CNpcSpeechPacket packet, FriendlyByteBuf buffer) {
      buffer.writeInt(packet.entityId());
      buffer.writeUtf(packet.speakerLabel() == null ? "" : packet.speakerLabel(), 64);
      buffer.writeUtf(packet.text() == null ? "" : packet.text(), 256);
      buffer.writeVarInt(Math.max(10, packet.durationTicks()));
   }

   public static S2CNpcSpeechPacket decode(FriendlyByteBuf buffer) {
      return new S2CNpcSpeechPacket(
         buffer.readInt(),
         buffer.readUtf(64),
         buffer.readUtf(256),
         buffer.readVarInt()
      );
   }

   public static void handle(S2CNpcSpeechPacket packet, Supplier<Context> contextSupplier) {
      Context context = contextSupplier.get();
      context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientNpcSpeechState.handlePacket(packet)));
      context.setPacketHandled(true);
   }
}
