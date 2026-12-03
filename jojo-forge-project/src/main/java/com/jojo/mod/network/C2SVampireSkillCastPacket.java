package com.jojo.mod.network;

import com.jojo.mod.stand.StandManager;
import com.jojo.mod.vampire.skill.VampireSkillRuntime;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent.Context;

public final class C2SVampireSkillCastPacket {
   private final int slot;

   public C2SVampireSkillCastPacket(int slot) {
      this.slot = slot;
   }

   public int slot() {
      return this.slot;
   }

   public static void encode(C2SVampireSkillCastPacket packet, FriendlyByteBuf buffer) {
      buffer.writeByte(packet.slot);
   }

   public static C2SVampireSkillCastPacket decode(FriendlyByteBuf buffer) {
      return new C2SVampireSkillCastPacket(buffer.readByte());
   }

   public static void handle(C2SVampireSkillCastPacket packet, Supplier<Context> contextSupplier) {
      Context context = contextSupplier.get();
      context.enqueueWork(() -> {
         ServerPlayer player = context.getSender();
         if (player != null && !StandManager.hasOwnedStand(player)) {
            VampireSkillRuntime.tryUseSkill(player, packet.slot);
         }
      });
      context.setPacketHandled(true);
   }
}
