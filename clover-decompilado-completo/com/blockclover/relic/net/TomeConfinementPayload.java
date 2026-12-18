package com.blockclover.relic.net;

import com.blockclover.BlockClover;
import io.netty.buffer.ByteBuf;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;

public record TomeConfinementPayload(
   int caster,
   long castStart,
   int riseTick,
   int riseEndTick,
   int holdEndTick,
   int fadeTicks,
   float centerX,
   float centerY,
   float centerZ,
   float maxHealth,
   boolean gone,
   byte eventKind,
   List<TomeConfinementPayload.Seg> segments
) implements CustomPacketPayload {
   public static final byte EVENT_SEAL = 0;
   public static final byte EVENT_RISE = 1;
   public static final byte EVENT_HIT = 2;
   public static final byte EVENT_BREAK = 3;
   public static final byte EVENT_FADE = 4;
   public static final byte EVENT_GONE = 5;
   public static final Type<TomeConfinementPayload> TYPE = new Type(BlockClover.id("tome_confinement"));
   public static final StreamCodec<ByteBuf, TomeConfinementPayload> STREAM_CODEC = StreamCodec.of(
      (buf, p) -> {
         FriendlyByteBuf b = new FriendlyByteBuf(buf);
         b.writeVarInt(p.caster);
         b.writeVarLong(p.castStart);
         b.writeVarInt(p.riseTick);
         b.writeVarInt(p.riseEndTick);
         b.writeVarInt(p.holdEndTick);
         b.writeVarInt(p.fadeTicks);
         b.writeFloat(p.centerX);
         b.writeFloat(p.centerY);
         b.writeFloat(p.centerZ);
         b.writeFloat(p.maxHealth);
         b.writeBoolean(p.gone);
         b.writeByte(p.eventKind);
         b.writeVarInt(p.segments.size());

         for (TomeConfinementPayload.Seg s : p.segments) {
            b.writeVarInt(s.seg);
            b.writeBoolean(s.gap);
            b.writeFloat(s.ax);
            b.writeFloat(s.ay);
            b.writeFloat(s.az);
            b.writeFloat(s.bx);
            b.writeFloat(s.by);
            b.writeFloat(s.bz);
            b.writeFloat(s.health);
            b.writeVarInt(s.hitTick + 1);
            b.writeFloat(s.hitLost);
            b.writeVarInt(s.brokenTick + 1);
         }
      },
      buf -> {
         FriendlyByteBuf b = new FriendlyByteBuf(buf);
         int caster = b.readVarInt();
         long castStart = b.readVarLong();
         int riseTick = b.readVarInt();
         int riseEndTick = b.readVarInt();
         int holdEndTick = b.readVarInt();
         int fadeTicks = b.readVarInt();
         float cx = b.readFloat();
         float cy = b.readFloat();
         float cz = b.readFloat();
         float maxHp = b.readFloat();
         boolean gone = b.readBoolean();
         byte ev = b.readByte();
         int count = Math.max(0, Math.min(10, b.readVarInt()));
         List<TomeConfinementPayload.Seg> segs = new ArrayList<>(count);

         for (int i = 0; i < count; i++) {
            segs.add(
               new TomeConfinementPayload.Seg(
                  b.readVarInt(),
                  b.readBoolean(),
                  b.readFloat(),
                  b.readFloat(),
                  b.readFloat(),
                  b.readFloat(),
                  b.readFloat(),
                  b.readFloat(),
                  b.readFloat(),
                  b.readVarInt() - 1,
                  b.readFloat(),
                  b.readVarInt() - 1
               )
            );
         }

         return new TomeConfinementPayload(caster, castStart, riseTick, riseEndTick, holdEndTick, fadeTicks, cx, cy, cz, maxHp, gone, ev, segs);
      }
   );

   public TomeConfinementPayload(
      int caster,
      long castStart,
      int riseTick,
      int riseEndTick,
      int holdEndTick,
      int fadeTicks,
      float centerX,
      float centerY,
      float centerZ,
      float maxHealth,
      boolean gone,
      byte eventKind,
      List<TomeConfinementPayload.Seg> segments
   ) {
      if (segments.size() > 10) {
         segments = List.copyOf(segments.subList(0, 10));
      } else {
         segments = List.copyOf(segments);
      }

      this.caster = caster;
      this.castStart = castStart;
      this.riseTick = riseTick;
      this.riseEndTick = riseEndTick;
      this.holdEndTick = holdEndTick;
      this.fadeTicks = fadeTicks;
      this.centerX = centerX;
      this.centerY = centerY;
      this.centerZ = centerZ;
      this.maxHealth = maxHealth;
      this.gone = gone;
      this.eventKind = eventKind;
      this.segments = segments;
   }

   public Type<TomeConfinementPayload> type() {
      return TYPE;
   }

   public record Seg(int seg, boolean gap, float ax, float ay, float az, float bx, float by, float bz, float health, int hitTick, float hitLost, int brokenTick) {
   }
}
