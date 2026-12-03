package com.jojo.mod.network;

import com.jojo.mod.spin.SpinManager;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent.Context;

public final class C2SSpinBookPagePacket {
   private final int page;

   public C2SSpinBookPagePacket(int page) {
      this.page = page;
   }

   public static void encode(C2SSpinBookPagePacket packet, FriendlyByteBuf buffer) {
      buffer.writeByte(packet.page);
   }

   public static C2SSpinBookPagePacket decode(FriendlyByteBuf buffer) {
      return new C2SSpinBookPagePacket(buffer.readUnsignedByte());
   }

   public static void handle(C2SSpinBookPagePacket packet, Supplier<Context> contextSupplier) {
      Context context = contextSupplier.get();
      context.enqueueWork(() -> {
         ServerPlayer player = context.getSender();
         if (player != null) {
            SpinManager.onBookPageViewed(player, packet.page);
         }
      });
      context.setPacketHandled(true);
   }
}
