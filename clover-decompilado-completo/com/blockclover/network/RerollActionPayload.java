package com.blockclover.network;

import com.blockclover.BlockClover;
import com.blockclover.rerolls.CloverRerolls;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record RerollActionPayload(int action, int slot, String expect) implements CustomPacketPayload {
   public static final Type<RerollActionPayload> TYPE = new Type(BlockClover.id("reroll_action"));
   public static final StreamCodec<ByteBuf, RerollActionPayload> CODEC = StreamCodec.composite(
      ByteBufCodecs.VAR_INT,
      RerollActionPayload::action,
      ByteBufCodecs.VAR_INT,
      RerollActionPayload::slot,
      ByteBufCodecs.stringUtf8(64),
      RerollActionPayload::expect,
      RerollActionPayload::new
   );

   public RerollActionPayload(int action, int slot) {
      this(action, slot, "");
   }

   public Type<RerollActionPayload> type() {
      return TYPE;
   }

   public static void handle(RerollActionPayload request, IPayloadContext context) {
      if (context.player() instanceof ServerPlayer player) {
         CloverRerolls.act(player, request.action(), request.slot(), request.expect());
      }
   }
}
