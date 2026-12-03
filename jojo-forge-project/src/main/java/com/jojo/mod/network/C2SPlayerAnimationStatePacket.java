package com.jojo.mod.network;

import com.jojo.mod.stand.tusk.TuskCombatHandler;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent.Context;

public record C2SPlayerAnimationStatePacket(String animationName) {
   public C2SPlayerAnimationStatePacket(String animationName) {
      animationName = animationName == null ? "" : animationName;
      this.animationName = animationName;
   }

   public static void encode(C2SPlayerAnimationStatePacket packet, FriendlyByteBuf buffer) {
      buffer.writeUtf(packet.animationName, 128);
   }

   public static C2SPlayerAnimationStatePacket decode(FriendlyByteBuf buffer) {
      return new C2SPlayerAnimationStatePacket(buffer.readUtf(128));
   }

   public static void handle(C2SPlayerAnimationStatePacket packet, Supplier<Context> contextSupplier) {
      Context context = contextSupplier.get();
      context.enqueueWork(() -> {
         ServerPlayer sender = context.getSender();
         if (sender != null && !TuskCombatHandler.isWormholeProtected(sender) && PlayerAnimationStateNames.isAllowed(packet.animationName)) {
            ModNetwork.sendPlayerAnimationToTracking(sender, packet.animationName);
         }
      });
      context.setPacketHandled(true);
   }
}
