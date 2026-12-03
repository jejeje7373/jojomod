package com.jojo.mod.network;

import com.jojo.mod.client.network.SpinClientPacketHandlers;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent.Context;

public final class S2CSpinCorpseBindingPacket {
   public static void encode(S2CSpinCorpseBindingPacket packet, FriendlyByteBuf buffer) {
   }

   public static S2CSpinCorpseBindingPacket decode(FriendlyByteBuf buffer) {
      return new S2CSpinCorpseBindingPacket();
   }

   public static void handle(S2CSpinCorpseBindingPacket packet, Supplier<Context> contextSupplier) {
      Context context = contextSupplier.get();
      context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> SpinClientPacketHandlers::handleCorpseBinding));
      context.setPacketHandled(true);
   }
}
