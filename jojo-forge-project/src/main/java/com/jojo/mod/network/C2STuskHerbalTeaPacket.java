package com.jojo.mod.network;

import com.jojo.mod.stand.tusk.TuskHerbalTeaSequence;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent.Context;

public final class C2STuskHerbalTeaPacket {
   public static void encode(C2STuskHerbalTeaPacket packet, FriendlyByteBuf buffer) {
   }

   public static C2STuskHerbalTeaPacket decode(FriendlyByteBuf buffer) {
      return new C2STuskHerbalTeaPacket();
   }

   public static void handle(C2STuskHerbalTeaPacket packet, Supplier<Context> contextSupplier) {
      Context context = contextSupplier.get();
      context.enqueueWork(() -> {
         ServerPlayer player = context.getSender();
         if (player != null) {
            TuskHerbalTeaSequence.tryStart(player);
         }
      });
      context.setPacketHandled(true);
   }
}
