package com.blockclover.relic.net;

import com.blockclover.BlockClover;
import io.netty.buffer.ByteBuf;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;

public record TomeBindingPayload(
   int caster,
   long castStart,
   int leaveTick,
   int slamTick,
   int finishedAt,
   float anchorX,
   float anchorY,
   float anchorZ,
   boolean gone,
   List<TomeBindingPayload.Chain> chains
) implements CustomPacketPayload {
   public static final int MAX_CHAINS = 5;
   public static final Type<TomeBindingPayload> TYPE = new Type(BlockClover.id("tome_binding"));
   public static final StreamCodec<ByteBuf, TomeBindingPayload> STREAM_CODEC = StreamCodec.of(
      (buf, p) -> {
         FriendlyByteBuf b = new FriendlyByteBuf(buf);
         b.writeVarInt(p.caster);
         b.writeVarLong(p.castStart);
         b.writeVarInt(p.leaveTick);
         b.writeVarInt(p.slamTick);
         b.writeVarInt(p.finishedAt + 1);
         b.writeFloat(p.anchorX);
         b.writeFloat(p.anchorY);
         b.writeFloat(p.anchorZ);
         b.writeBoolean(p.gone);
         b.writeVarInt(p.chains.size());

         for (TomeBindingPayload.Chain c : p.chains) {
            b.writeVarInt(c.index);
            b.writeVarInt(c.targetEntityId);
            b.writeByte(c.phase);
            b.writeBoolean(c.blocked);
            b.writeVarInt(c.launchTick);
            b.writeVarInt(c.arriveTick);
            b.writeVarInt(c.dragStartTick + 1);
            b.writeVarInt(c.dragEndTick + 1);
            b.writeVarInt(c.rootUntilTick + 1);
            b.writeVarInt(c.endedAtTick + 1);
            b.writeFloat(c.toX);
            b.writeFloat(c.toY);
            b.writeFloat(c.toZ);
            b.writeFloat(c.dragFromX);
            b.writeFloat(c.dragFromY);
            b.writeFloat(c.dragFromZ);
            b.writeFloat(c.dragToX);
            b.writeFloat(c.dragToY);
            b.writeFloat(c.dragToZ);
         }
      },
      buf -> {
         FriendlyByteBuf b = new FriendlyByteBuf(buf);
         int caster = b.readVarInt();
         long castStart = b.readVarLong();
         int leaveTick = b.readVarInt();
         int slamTick = b.readVarInt();
         int finishedAt = b.readVarInt() - 1;
         float ax = b.readFloat();
         float ay = b.readFloat();
         float az = b.readFloat();
         boolean gone = b.readBoolean();
         int count = Math.max(0, Math.min(5, b.readVarInt()));
         List<TomeBindingPayload.Chain> chains = new ArrayList<>(count);

         for (int i = 0; i < count; i++) {
            chains.add(
               new TomeBindingPayload.Chain(
                  b.readVarInt(),
                  b.readVarInt(),
                  b.readByte(),
                  b.readBoolean(),
                  b.readVarInt(),
                  b.readVarInt(),
                  b.readVarInt() - 1,
                  b.readVarInt() - 1,
                  b.readVarInt() - 1,
                  b.readVarInt() - 1,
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

         return new TomeBindingPayload(caster, castStart, leaveTick, slamTick, finishedAt, ax, ay, az, gone, chains);
      }
   );

   public TomeBindingPayload(
      int caster,
      long castStart,
      int leaveTick,
      int slamTick,
      int finishedAt,
      float anchorX,
      float anchorY,
      float anchorZ,
      boolean gone,
      List<TomeBindingPayload.Chain> chains
   ) {
      if (chains.size() > 5) {
         chains = List.copyOf(chains.subList(0, 5));
      } else {
         chains = List.copyOf(chains);
      }

      this.caster = caster;
      this.castStart = castStart;
      this.leaveTick = leaveTick;
      this.slamTick = slamTick;
      this.finishedAt = finishedAt;
      this.anchorX = anchorX;
      this.anchorY = anchorY;
      this.anchorZ = anchorZ;
      this.gone = gone;
      this.chains = chains;
   }

   public Type<TomeBindingPayload> type() {
      return TYPE;
   }

   public record Chain(
      int index,
      int targetEntityId,
      byte phase,
      boolean blocked,
      int launchTick,
      int arriveTick,
      int dragStartTick,
      int dragEndTick,
      int rootUntilTick,
      int endedAtTick,
      float toX,
      float toY,
      float toZ,
      float dragFromX,
      float dragFromY,
      float dragFromZ,
      float dragToX,
      float dragToY,
      float dragToZ
   ) {
   }
}
