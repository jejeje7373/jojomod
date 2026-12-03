package com.jojo.mod.network;

import com.jojo.mod.client.network.SpinClientPacketHandlers;
import java.util.UUID;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent.Context;

public record S2CSpinPlayerPresentationPacket(UUID playerUuid, boolean spinUser, int spinGauge, int spinVisualGauge, boolean tuskOwned, boolean activeRightArm) {
   public static void encode(S2CSpinPlayerPresentationPacket packet, FriendlyByteBuf buffer) {
      buffer.writeUUID(packet.playerUuid);
      buffer.writeBoolean(packet.spinUser);
      buffer.writeVarInt(Math.max(0, packet.spinGauge));
      buffer.writeVarInt(Math.max(0, packet.spinVisualGauge));
      buffer.writeBoolean(packet.tuskOwned);
      buffer.writeBoolean(packet.activeRightArm);
   }

   public static S2CSpinPlayerPresentationPacket decode(FriendlyByteBuf buffer) {
      return new S2CSpinPlayerPresentationPacket(
         buffer.readUUID(), buffer.readBoolean(), Math.max(0, buffer.readVarInt()), Math.max(0, buffer.readVarInt()), buffer.readBoolean(), buffer.readBoolean()
      );
   }

   public static void handle(S2CSpinPlayerPresentationPacket packet, Supplier<Context> contextSupplier) {
      Context context = contextSupplier.get();
      context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> SpinClientPacketHandlers.handlePlayerPresentation(packet)));
      context.setPacketHandled(true);
   }
}
