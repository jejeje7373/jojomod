package com.jojo.mod.network;

import com.jojo.mod.sequence.StandArrowServerSequence;
import com.jojo.mod.sequence.StoneMaskServerSequence;
import com.jojo.mod.stand.StandManager;
import com.jojo.mod.stand.tusk.TuskAct4VTimeStopManager;
import com.jojo.mod.stand.tusk.TuskCombatHandler;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent.Context;

public record C2SStandGuardPacket(boolean pressed) {
   public static void encode(C2SStandGuardPacket packet, FriendlyByteBuf buffer) {
      buffer.writeBoolean(packet.pressed);
   }

   public static C2SStandGuardPacket decode(FriendlyByteBuf buffer) {
      return new C2SStandGuardPacket(buffer.readBoolean());
   }

   public static void handle(C2SStandGuardPacket packet, Supplier<Context> contextSupplier) {
      Context context = contextSupplier.get();
      context.enqueueWork(() -> {
         ServerPlayer player = context.getSender();
         if (player != null) {
            if (!TuskAct4VTimeStopManager.isOwner(player) && !TuskCombatHandler.isSkillInputLocked(player)) {
               if (!StoneMaskServerSequence.isActive(player) && !StandArrowServerSequence.isActive(player)) {
                  StandManager.setBlocking(player, packet.pressed);
               } else {
                  if (!packet.pressed) {
                     StandManager.setBlocking(player, false);
                  }
               }
            } else {
               if (!packet.pressed) {
                  StandManager.setBlocking(player, false);
               }
            }
         }
      });
      context.setPacketHandled(true);
   }
}
