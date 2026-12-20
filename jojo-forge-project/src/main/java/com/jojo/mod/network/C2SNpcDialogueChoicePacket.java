package com.jojo.mod.network;

import com.jojo.mod.quest.NpcDialogueServerHandler;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent.Context;

public record C2SNpcDialogueChoicePacket(
   int entityId,
   String optionId
) {
   public static void encode(C2SNpcDialogueChoicePacket packet, FriendlyByteBuf buffer) {
      buffer.writeInt(packet.entityId());
      buffer.writeUtf(packet.optionId() == null ? "" : packet.optionId(), 64);
   }

   public static C2SNpcDialogueChoicePacket decode(FriendlyByteBuf buffer) {
      return new C2SNpcDialogueChoicePacket(buffer.readInt(), buffer.readUtf(64));
   }

   public static void handle(C2SNpcDialogueChoicePacket packet, Supplier<Context> contextSupplier) {
      Context context = contextSupplier.get();
      context.enqueueWork(() -> {
         ServerPlayer sender = context.getSender();
         if (sender != null) {
            NpcDialogueServerHandler.handleChoice(sender, packet.entityId(), packet.optionId());
         }
      });
      context.setPacketHandled(true);
   }
}
