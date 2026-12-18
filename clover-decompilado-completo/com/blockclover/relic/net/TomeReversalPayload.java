package com.blockclover.relic.net;

import com.blockclover.BlockClover;
import io.netty.buffer.ByteBuf;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;

public record TomeReversalPayload(
   int caster,
   long castStart,
   int formTick,
   int openTick,
   int closeTick,
   float width,
   float distance,
   float height,
   int releasedAt,
   boolean emptyPulse,
   boolean gone,
   byte eventKind,
   float relX,
   float relY,
   float relZ,
   float relDirX,
   float relDirY,
   float relDirZ,
   List<TomeReversalPayload.Piece> pieces
) implements CustomPacketPayload {
   public static final byte EVENT_SYNC = 0;
   public static final byte EVENT_OPEN = 1;
   public static final byte EVENT_RELEASE = 2;
   public static final byte EVENT_EMPTY_PULSE = 3;
   public static final byte EVENT_GONE = 4;
   public static final Type<TomeReversalPayload> TYPE = new Type(BlockClover.id("tome_reversal"));
   public static final StreamCodec<ByteBuf, TomeReversalPayload> STREAM_CODEC = StreamCodec.of(
      (buf, p) -> {
         FriendlyByteBuf b = new FriendlyByteBuf(buf);
         b.writeVarInt(p.caster);
         b.writeVarLong(p.castStart);
         b.writeVarInt(p.formTick);
         b.writeVarInt(p.openTick);
         b.writeVarInt(p.closeTick);
         b.writeFloat(p.width);
         b.writeFloat(p.distance);
         b.writeFloat(p.height);
         b.writeVarInt(p.releasedAt + 1);
         b.writeBoolean(p.emptyPulse);
         b.writeBoolean(p.gone);
         b.writeByte(p.eventKind);
         b.writeFloat(p.relX);
         b.writeFloat(p.relY);
         b.writeFloat(p.relZ);
         b.writeFloat(p.relDirX);
         b.writeFloat(p.relDirY);
         b.writeFloat(p.relDirZ);
         b.writeVarInt(p.pieces.size());

         for (TomeReversalPayload.Piece pc : p.pieces) {
            b.writeVarInt(pc.slot);
            b.writeVarInt(pc.caughtAt);
            b.writeByte(pc.elementIdx);
            b.writeByte(pc.pieceKind);
            b.writeFloat(pc.caughtX);
            b.writeFloat(pc.caughtY);
            b.writeFloat(pc.caughtZ);
            b.writeFloat(pc.cameX);
            b.writeFloat(pc.cameY);
            b.writeFloat(pc.cameZ);
            b.writeFloat(pc.launchFromX);
            b.writeFloat(pc.launchFromY);
            b.writeFloat(pc.launchFromZ);
            b.writeFloat(pc.launchDirX);
            b.writeFloat(pc.launchDirY);
            b.writeFloat(pc.launchDirZ);
            b.writeFloat(pc.speed);
         }
      },
      buf -> {
         FriendlyByteBuf b = new FriendlyByteBuf(buf);
         int caster = b.readVarInt();
         long castStart = b.readVarLong();
         int formTick = b.readVarInt();
         int openTick = b.readVarInt();
         int closeTick = b.readVarInt();
         float width = b.readFloat();
         float distance = b.readFloat();
         float height = b.readFloat();
         int releasedAt = b.readVarInt() - 1;
         boolean emptyPulse = b.readBoolean();
         boolean gone = b.readBoolean();
         byte eventKind = b.readByte();
         float relX = b.readFloat();
         float relY = b.readFloat();
         float relZ = b.readFloat();
         float relDirX = b.readFloat();
         float relDirY = b.readFloat();
         float relDirZ = b.readFloat();
         int count = Math.max(0, Math.min(12, b.readVarInt()));
         List<TomeReversalPayload.Piece> pieces = new ArrayList<>(count);

         for (int i = 0; i < count; i++) {
            pieces.add(
               new TomeReversalPayload.Piece(
                  b.readVarInt(),
                  b.readVarInt(),
                  b.readByte(),
                  b.readByte(),
                  b.readFloat(),
                  b.readFloat(),
                  b.readFloat(),
                  b.readFloat(),
                  b.readFloat(),
                  b.readFloat(),
                  b.readFloat(),
                  b.readFloat(),
                  b.readFloat(),
                  b.readFloat(),
                  b.readFloat(),
                  b.readFloat(),
                  b.readFloat()
               )
            );
         }

         return new TomeReversalPayload(
            caster,
            castStart,
            formTick,
            openTick,
            closeTick,
            width,
            distance,
            height,
            releasedAt,
            emptyPulse,
            gone,
            eventKind,
            relX,
            relY,
            relZ,
            relDirX,
            relDirY,
            relDirZ,
            pieces
         );
      }
   );

   public TomeReversalPayload(
      int caster,
      long castStart,
      int formTick,
      int openTick,
      int closeTick,
      float width,
      float distance,
      float height,
      int releasedAt,
      boolean emptyPulse,
      boolean gone,
      byte eventKind,
      float relX,
      float relY,
      float relZ,
      float relDirX,
      float relDirY,
      float relDirZ,
      List<TomeReversalPayload.Piece> pieces
   ) {
      if (pieces.size() > 12) {
         pieces = List.copyOf(pieces.subList(0, 12));
      } else {
         pieces = List.copyOf(pieces);
      }

      this.caster = caster;
      this.castStart = castStart;
      this.formTick = formTick;
      this.openTick = openTick;
      this.closeTick = closeTick;
      this.width = width;
      this.distance = distance;
      this.height = height;
      this.releasedAt = releasedAt;
      this.emptyPulse = emptyPulse;
      this.gone = gone;
      this.eventKind = eventKind;
      this.relX = relX;
      this.relY = relY;
      this.relZ = relZ;
      this.relDirX = relDirX;
      this.relDirY = relDirY;
      this.relDirZ = relDirZ;
      this.pieces = pieces;
   }

   public Type<TomeReversalPayload> type() {
      return TYPE;
   }

   public record Piece(
      int slot,
      int caughtAt,
      byte elementIdx,
      byte pieceKind,
      float caughtX,
      float caughtY,
      float caughtZ,
      float cameX,
      float cameY,
      float cameZ,
      float launchFromX,
      float launchFromY,
      float launchFromZ,
      float launchDirX,
      float launchDirY,
      float launchDirZ,
      float speed
   ) {
   }
}
