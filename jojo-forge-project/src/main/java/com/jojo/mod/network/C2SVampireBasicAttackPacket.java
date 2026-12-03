package com.jojo.mod.network;

import com.jojo.mod.stand.StandManager;
import com.jojo.mod.vampire.VampireCombatHandler;
import com.jojo.mod.vampire.VampireStunHandler;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent.Context;

public final class C2SVampireBasicAttackPacket {
   public static void encode(C2SVampireBasicAttackPacket packet, FriendlyByteBuf buffer) {
   }

   public static C2SVampireBasicAttackPacket decode(FriendlyByteBuf buffer) {
      return new C2SVampireBasicAttackPacket();
   }

   public static void handle(C2SVampireBasicAttackPacket packet, Supplier<Context> contextSupplier) {
      Context context = contextSupplier.get();
      context.enqueueWork(() -> {
         ServerPlayer player = context.getSender();
         if (player != null && !VampireStunHandler.isStunned(player) && !StandManager.hasOwnedStand(player)) {
            VampireCombatHandler.tryBasicPunch(player);
         }
      });
      context.setPacketHandled(true);
   }
}
