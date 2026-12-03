package com.jojo.mod.network;

import com.jojo.mod.sequence.StandArrowServerSequence;
import com.jojo.mod.sequence.StoneMaskServerSequence;
import com.jojo.mod.stand.StandManager;
import com.jojo.mod.stand.tusk.TuskCombatHandler;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent.Context;

public final class C2SStandBarragePacket {
   private final boolean active;

   public C2SStandBarragePacket(boolean active) {
      this.active = active;
   }

   public static void encode(C2SStandBarragePacket packet, FriendlyByteBuf buffer) {
      buffer.writeBoolean(packet.active);
   }

   public static C2SStandBarragePacket decode(FriendlyByteBuf buffer) {
      return new C2SStandBarragePacket(buffer.readBoolean());
   }

   public static void handle(C2SStandBarragePacket packet, Supplier<Context> contextSupplier) {
      Context context = contextSupplier.get();
      context.enqueueWork(() -> {
         ServerPlayer player = context.getSender();
         if (player != null && !StoneMaskServerSequence.isActive(player) && !StandArrowServerSequence.isActive(player)) {
            if (TuskCombatHandler.isSkillInputLocked(player)) {
               if (!packet.active) {
                  StandManager.setBarrage(player, false);
               }
            } else {
               StandManager.setBarrage(player, packet.active);
            }
         }
      });
      context.setPacketHandled(true);
   }
}
