package com.blockclover.network;

import com.blockclover.BlockClover;
import com.blockclover.appearance.CloverAppearance;
import io.netty.buffer.ByteBuf;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;

public record AppearanceSyncPayload(UUID player, CloverAppearance appearance, String race, String squad, boolean showRobe) implements CustomPacketPayload {
   public static final int MAX_RACE_CHARS = 32;
   public static final Type<AppearanceSyncPayload> TYPE = new Type(BlockClover.id("appearance_sync"));
   public static final StreamCodec<ByteBuf, AppearanceSyncPayload> STREAM_CODEC = StreamCodec.composite(
      UUIDUtil.STREAM_CODEC,
      AppearanceSyncPayload::player,
      CloverAppearance.STREAM_CODEC,
      AppearanceSyncPayload::appearance,
      ByteBufCodecs.stringUtf8(32),
      AppearanceSyncPayload::race,
      ByteBufCodecs.stringUtf8(32),
      AppearanceSyncPayload::squad,
      ByteBufCodecs.BOOL,
      AppearanceSyncPayload::showRobe,
      AppearanceSyncPayload::new
   );

   public AppearanceSyncPayload(UUID player, CloverAppearance appearance) {
      this(player, appearance, "", "", true);
   }

   public Type<AppearanceSyncPayload> type() {
      return TYPE;
   }
}
