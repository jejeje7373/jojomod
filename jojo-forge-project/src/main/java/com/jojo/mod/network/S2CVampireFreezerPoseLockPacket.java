package com.jojo.mod.network;

import com.jojo.mod.client.network.VampireClientPacketHandlers;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent.Context;

public record S2CVampireFreezerPoseLockPacket(
   int entityId, int durationTicks, float directYaw, float startYaw, float endYaw, float pitch, int directHoldTicks, int sweepTicks
) {
   public static void encode(S2CVampireFreezerPoseLockPacket packet, FriendlyByteBuf buffer) {
      buffer.writeVarInt(packet.entityId());
      buffer.writeVarInt(packet.durationTicks());
      buffer.writeFloat(packet.directYaw());
      buffer.writeFloat(packet.startYaw());
      buffer.writeFloat(packet.endYaw());
      buffer.writeFloat(packet.pitch());
      buffer.writeVarInt(packet.directHoldTicks());
      buffer.writeVarInt(packet.sweepTicks());
   }

   public static S2CVampireFreezerPoseLockPacket decode(FriendlyByteBuf buffer) {
      return new S2CVampireFreezerPoseLockPacket(
         buffer.readVarInt(),
         buffer.readVarInt(),
         buffer.readFloat(),
         buffer.readFloat(),
         buffer.readFloat(),
         buffer.readFloat(),
         buffer.readVarInt(),
         buffer.readVarInt()
      );
   }

   public static void handle(S2CVampireFreezerPoseLockPacket packet, Supplier<Context> contextSupplier) {
      Context context = contextSupplier.get();
      context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> VampireClientPacketHandlers.handleVampireFreezerPoseLock(packet)));
      context.setPacketHandled(true);
   }
}
