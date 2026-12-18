package com.blockclover.network;

import com.blockclover.BlockClover;
import com.blockclover.magic.CloverModeService;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record ModeTogglePayload(boolean slot) implements CustomPacketPayload {
   public static final ModeTogglePayload INSTANCE = new ModeTogglePayload(false);
   public static final ModeTogglePayload SLOT = new ModeTogglePayload(true);
   public static final Type<ModeTogglePayload> TYPE = new Type(BlockClover.id("mode_toggle"));
   public static final StreamCodec<ByteBuf, ModeTogglePayload> STREAM_CODEC = ByteBufCodecs.BOOL.map(ModeTogglePayload::new, ModeTogglePayload::slot);

   public Type<ModeTogglePayload> type() {
      return TYPE;
   }

   public static void handle(ModeTogglePayload request, IPayloadContext context) {
      context.enqueueWork(() -> {
         if (context.player() instanceof ServerPlayer player) {
            CloverModeService.keyToggle(player, request.slot());
         }
      });
   }
}
