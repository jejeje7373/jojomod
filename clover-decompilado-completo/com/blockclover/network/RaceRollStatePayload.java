package com.blockclover.network;

import com.blockclover.BlockClover;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;

public record RaceRollStatePayload(byte stage, String race, String cls) implements CustomPacketPayload {
   public static final int MAX_ID_CHARS = 32;
   public static final Type<RaceRollStatePayload> TYPE = new Type(BlockClover.id("race_roll_state"));
   public static final StreamCodec<ByteBuf, RaceRollStatePayload> STREAM_CODEC = StreamCodec.composite(
      ByteBufCodecs.BYTE,
      RaceRollStatePayload::stage,
      ByteBufCodecs.stringUtf8(32),
      RaceRollStatePayload::race,
      ByteBufCodecs.stringUtf8(32),
      RaceRollStatePayload::cls,
      RaceRollStatePayload::new
   );

   public RaceRollStatePayload(byte stage, String race, String cls) {
      stage = (byte)Math.max(-1, Math.min(3, stage));
      race = cut(race);
      cls = cut(cls);
      this.stage = stage;
      this.race = race;
      this.cls = cls;
   }

   private static String cut(String id) {
      return id == null ? "" : (id.length() > 32 ? id.substring(0, 32) : id);
   }

   public Type<RaceRollStatePayload> type() {
      return TYPE;
   }
}
