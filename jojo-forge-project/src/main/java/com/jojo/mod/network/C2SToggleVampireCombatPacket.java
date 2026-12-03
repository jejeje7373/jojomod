package com.jojo.mod.network;

import com.jojo.mod.combat.CombatModeManager;
import com.jojo.mod.sequence.StandArrowServerSequence;
import com.jojo.mod.sequence.StoneMaskServerSequence;
import com.jojo.mod.stand.tusk.TuskAct4VTimeStopManager;
import com.jojo.mod.vampire.VampireStunHandler;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent.Context;

public final class C2SToggleVampireCombatPacket {
   public static void encode(C2SToggleVampireCombatPacket packet, FriendlyByteBuf buffer) {
   }

   public static C2SToggleVampireCombatPacket decode(FriendlyByteBuf buffer) {
      return new C2SToggleVampireCombatPacket();
   }

   public static void handle(C2SToggleVampireCombatPacket packet, Supplier<Context> contextSupplier) {
      Context context = contextSupplier.get();
      context.enqueueWork(
         () -> {
            ServerPlayer player = context.getSender();
            if (player != null
               && !StoneMaskServerSequence.isActive(player)
               && !StandArrowServerSequence.isActive(player)
               && !TuskAct4VTimeStopManager.isOwner(player)
               && !VampireStunHandler.isStunned(player)) {
               CombatModeManager.toggle(player);
            }
         }
      );
      context.setPacketHandled(true);
   }
}
