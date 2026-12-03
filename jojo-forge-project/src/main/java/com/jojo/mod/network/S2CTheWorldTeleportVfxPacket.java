package com.jojo.mod.network;

import com.jojo.mod.client.effect.TheWorldTeleportVfx;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent.Context;

public record S2CTheWorldTeleportVfxPacket() {
   public static void encode(S2CTheWorldTeleportVfxPacket packet, FriendlyByteBuf buffer) {
   }

   public static S2CTheWorldTeleportVfxPacket decode(FriendlyByteBuf buffer) {
      return new S2CTheWorldTeleportVfxPacket();
   }

   public static void handle(S2CTheWorldTeleportVfxPacket packet, Supplier<Context> contextSupplier) {
      Context context = contextSupplier.get();
      context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> TheWorldTeleportVfx.start()));
      context.setPacketHandled(true);
   }
}
