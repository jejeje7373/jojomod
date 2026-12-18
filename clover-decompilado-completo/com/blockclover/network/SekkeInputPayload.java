package com.blockclover.network;

import com.blockclover.BlockClover;
import com.blockclover.combat.CloverSekkeCombat;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record SekkeInputPayload(String action, long castStart) implements CustomPacketPayload {
   public static final Type<SekkeInputPayload> TYPE = new Type(BlockClover.id("sekke_input"));
   public static final StreamCodec<FriendlyByteBuf, SekkeInputPayload> CODEC = CustomPacketPayload.codec((p, b) -> {
      b.writeUtf(p.action, 8);
      b.writeVarLong(p.castStart);
   }, b -> new SekkeInputPayload(b.readUtf(8), b.readVarLong()));

   public static void handle(SekkeInputPayload p, IPayloadContext ctx) {
      ctx.enqueueWork(() -> {
         if (ctx.player() instanceof ServerPlayer player && player.isAlive() && !player.isSpectator()) {
            CloverSekkeCombat.input(player, p.castStart, p.action);
         }
      });
   }

   public Type<SekkeInputPayload> type() {
      return TYPE;
   }
}
