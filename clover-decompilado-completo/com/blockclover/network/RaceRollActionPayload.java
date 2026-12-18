package com.blockclover.network;

import com.blockclover.BlockClover;
import com.blockclover.stats.CloverRaceRoll;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record RaceRollActionPayload(byte action) implements CustomPacketPayload {
   public static final Type<RaceRollActionPayload> TYPE = new Type(BlockClover.id("race_roll_action"));
   public static final StreamCodec<ByteBuf, RaceRollActionPayload> STREAM_CODEC = StreamCodec.composite(
      ByteBufCodecs.BYTE, RaceRollActionPayload::action, RaceRollActionPayload::new
   );

   public Type<RaceRollActionPayload> type() {
      return TYPE;
   }

   public static void handle(RaceRollActionPayload payload, IPayloadContext context) {
      if (context.player() instanceof ServerPlayer player) {
         CloverRaceRoll.act(player, payload.action());
      }
   }
}
