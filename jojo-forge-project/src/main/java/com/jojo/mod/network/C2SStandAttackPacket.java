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

public final class C2SStandAttackPacket {
   public static void encode(C2SStandAttackPacket packet, FriendlyByteBuf buffer) {
   }

   public static C2SStandAttackPacket decode(FriendlyByteBuf buffer) {
      return new C2SStandAttackPacket();
   }

   public static void handle(C2SStandAttackPacket packet, Supplier<Context> contextSupplier) {
      Context context = contextSupplier.get();
      context.enqueueWork(
         () -> {
            ServerPlayer player = context.getSender();
            if (player != null
               && !StoneMaskServerSequence.isActive(player)
               && !StandArrowServerSequence.isActive(player)
               && !TuskAct4VTimeStopManager.isOwner(player)
               && !TuskCombatHandler.isSkillInputLocked(player)) {
               StandManager.requestBasicAttack(player);
            }
         }
      );
      context.setPacketHandled(true);
   }
}
