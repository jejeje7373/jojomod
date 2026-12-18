package com.blockclover.relic.net;

import com.blockclover.BlockClover;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;

public record RelicRefusalPayload(String kind, String code, String langKey, long detail, String scope) implements CustomPacketPayload {
   public static final String KIND_CAST = "cast";
   public static final String KIND_EQUIP = "equip";
   public static final String KIND_PICK = "pick";
   public static final String KIND_DOOR = "door";
   public static final int MAX_KIND = 16;
   public static final int MAX_CODE = 32;
   public static final int MAX_KEY = 128;
   public static final int MAX_SCOPE = 64;
   public static final Type<RelicRefusalPayload> TYPE = new Type(BlockClover.id("relic_refusal"));
   public static final StreamCodec<ByteBuf, RelicRefusalPayload> STREAM_CODEC = StreamCodec.composite(
      ByteBufCodecs.stringUtf8(16),
      RelicRefusalPayload::kind,
      ByteBufCodecs.stringUtf8(32),
      RelicRefusalPayload::code,
      ByteBufCodecs.stringUtf8(128),
      RelicRefusalPayload::langKey,
      ByteBufCodecs.VAR_LONG,
      RelicRefusalPayload::detail,
      ByteBufCodecs.stringUtf8(64),
      RelicRefusalPayload::scope,
      RelicRefusalPayload::new
   );

   public RelicRefusalPayload(String kind, String code, String langKey, long detail, String scope) {
      kind = clamp(kind, 16);
      code = clamp(code, 32);
      langKey = clamp(langKey, 128);
      detail = Math.max(0L, detail);
      scope = clamp(scope, 64);
      this.kind = kind;
      this.code = code;
      this.langKey = langKey;
      this.detail = detail;
      this.scope = scope;
   }

   public static RelicRefusalPayload clearDoor(String placeId) {
      return new RelicRefusalPayload("door", "", "", 0L, placeId);
   }

   private static String clamp(String s, int max) {
      if (s == null) {
         return "";
      } else {
         return s.length() > max ? s.substring(0, max) : s;
      }
   }

   public Type<RelicRefusalPayload> type() {
      return TYPE;
   }
}
