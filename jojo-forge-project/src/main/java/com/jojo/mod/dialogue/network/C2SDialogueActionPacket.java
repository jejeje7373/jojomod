package com.jojo.mod.dialogue.network;

import com.jojo.mod.dialogue.DialogueSessionManager;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent.Context;

/**
 * Client -> Server packet notifying which dialogue option the player selected (or that the UI closed).
 */
public record C2SDialogueActionPacket(
   int entityId,
   String nodeId,
   String optionId
) {
   public static final String ACTION_CLOSE = "__close__";

   public static void encode(C2SDialogueActionPacket pkt, FriendlyByteBuf buf) {
      buf.writeInt(pkt.entityId());
      buf.writeUtf(pkt.nodeId() == null ? "" : pkt.nodeId(), 64);
      buf.writeUtf(pkt.optionId() == null ? "" : pkt.optionId(), 64);
   }

   public static C2SDialogueActionPacket decode(FriendlyByteBuf buf) {
      return new C2SDialogueActionPacket(buf.readInt(), buf.readUtf(64), buf.readUtf(64));
   }

   public static void handle(C2SDialogueActionPacket packet, Supplier<Context> contextSupplier) {
      Context ctx = contextSupplier.get();
      ctx.enqueueWork(() -> {
         ServerPlayer sender = ctx.getSender();
         if (sender != null) {
            DialogueSessionManager.handleClientAction(sender, packet.entityId(), packet.nodeId(), packet.optionId());
         }
      });
      ctx.setPacketHandled(true);
   }
}
