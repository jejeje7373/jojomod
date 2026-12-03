package com.jojo.mod.network;

import com.jojo.mod.client.network.VampireClientPacketHandlers;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent.Context;

public record S2CStandArrowAwakeningVfxPacket(int casterId, double x, double y, double z, float yaw, int durationTicks) {
   public static void encode(S2CStandArrowAwakeningVfxPacket packet, FriendlyByteBuf buffer) {
      buffer.writeVarInt(packet.casterId());
      buffer.writeDouble(packet.x());
      buffer.writeDouble(packet.y());
      buffer.writeDouble(packet.z());
      buffer.writeFloat(packet.yaw());
      buffer.writeVarInt(packet.durationTicks());
   }

   public static S2CStandArrowAwakeningVfxPacket decode(FriendlyByteBuf buffer) {
      return new S2CStandArrowAwakeningVfxPacket(
         buffer.readVarInt(), buffer.readDouble(), buffer.readDouble(), buffer.readDouble(), buffer.readFloat(), buffer.readVarInt()
      );
   }

   public static void handle(S2CStandArrowAwakeningVfxPacket packet, Supplier<Context> contextSupplier) {
      Context context = contextSupplier.get();
      context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> VampireClientPacketHandlers.handleStandArrowAwakeningVfx(packet)));
      context.setPacketHandled(true);
   }
}
