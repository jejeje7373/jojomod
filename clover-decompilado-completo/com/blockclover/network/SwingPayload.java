package com.blockclover.network;

import com.blockclover.BlockClover;
import com.blockclover.magic.CloverComboService;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record SwingPayload() implements CustomPacketPayload {
   public static final SwingPayload INSTANCE = new SwingPayload();
   public static final Type<SwingPayload> TYPE = new Type(BlockClover.id("combo_swing"));
   public static final StreamCodec<ByteBuf, SwingPayload> STREAM_CODEC = StreamCodec.unit(INSTANCE);

   public Type<SwingPayload> type() {
      return TYPE;
   }

   public static void handle(SwingPayload request, IPayloadContext context) {
      context.enqueueWork(() -> {
         if (context.player() instanceof ServerPlayer player) {
            CloverComboService.swing(player);
         }
      });
   }
}
