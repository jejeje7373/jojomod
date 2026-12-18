package com.blockclover.network;

import com.blockclover.BlockClover;
import com.blockclover.ceremony.CloverCeremony;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record CeremonyActionPayload(int action, long startTick) implements CustomPacketPayload {
   public static final int TALK = 0;
   public static final int TAKE_PLACE = 1;
   public static final int CANCEL = 2;
   public static final int REJOIN = 3;
   public static final Type<CeremonyActionPayload> TYPE = new Type(BlockClover.id("ceremony_action"));
   public static final StreamCodec<ByteBuf, CeremonyActionPayload> STREAM_CODEC = StreamCodec.composite(
      ByteBufCodecs.VAR_INT, CeremonyActionPayload::action, ByteBufCodecs.VAR_LONG, CeremonyActionPayload::startTick, CeremonyActionPayload::new
   );

   public Type<CeremonyActionPayload> type() {
      return TYPE;
   }

   public static void handle(CeremonyActionPayload request, IPayloadContext context) {
      if (context.player() instanceof ServerPlayer player) {
         CloverCeremony.action(player, request);
      }
   }
}
