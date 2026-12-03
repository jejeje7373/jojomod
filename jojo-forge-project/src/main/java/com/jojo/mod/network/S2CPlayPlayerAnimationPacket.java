package com.jojo.mod.network;

import com.jojo.mod.client.network.VampireClientPacketHandlers;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent.Context;

public final class S2CPlayPlayerAnimationPacket {
   private final int entityId;
   private final String animationName;

   public S2CPlayPlayerAnimationPacket(int entityId, String animationName) {
      this.entityId = entityId;
      this.animationName = animationName == null ? "" : animationName;
   }

   public int entityId() {
      return this.entityId;
   }

   public String animationName() {
      return this.animationName;
   }

   public static void encode(S2CPlayPlayerAnimationPacket packet, FriendlyByteBuf buffer) {
      buffer.writeInt(packet.entityId);
      buffer.writeUtf(packet.animationName, 128);
   }

   public static S2CPlayPlayerAnimationPacket decode(FriendlyByteBuf buffer) {
      return new S2CPlayPlayerAnimationPacket(buffer.readInt(), buffer.readUtf(128));
   }

   public static void handle(S2CPlayPlayerAnimationPacket packet, Supplier<Context> contextSupplier) {
      Context context = contextSupplier.get();
      context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> VampireClientPacketHandlers.handlePlayPlayerAnimation(packet)));
      context.setPacketHandled(true);
   }
}
