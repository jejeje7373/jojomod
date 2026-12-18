package com.blockclover.combat;

import com.blockclover.BlockClover;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;
import org.jspecify.annotations.Nullable;

public record TellPayload(
   int caster,
   TellShape shape,
   long startTick,
   int ticks,
   @Nullable TellPayload.Authored authored,
   int holdTicks,
   long sampleTick,
   long lockTick,
   boolean locked,
   boolean airborne
) implements CustomPacketPayload {
   public static final int MAX_TICKS = 200;
   public static final Type<TellPayload> TYPE = new Type(BlockClover.id("tell"));
   public static final StreamCodec<FriendlyByteBuf, TellPayload> STREAM_CODEC = CustomPacketPayload.codec((p, buf) -> {
      buf.writeVarInt(p.caster);
      p.shape.write(buf);
      buf.writeVarLong(p.startTick);
      buf.writeVarInt(p.ticks);
      buf.writeVarInt(p.holdTicks);
      buf.writeNullable(p.authored, (b, cast) -> {
         b.writeUtf(cast.moveId(), 64);
         b.writeVarLong(cast.castStart());
      });
      buf.writeVarLong(p.sampleTick);
      buf.writeVarLong(p.lockTick);
      buf.writeByte((p.locked ? 1 : 0) | (p.airborne ? 2 : 0));
   }, buf -> {
      int caster = buf.readVarInt();
      TellShape shape = TellShape.read(buf);
      long start = buf.readVarLong();
      int ticks = buf.readVarInt();
      int hold = buf.readVarInt();
      TellPayload.Authored authored = (TellPayload.Authored)buf.readNullable(b -> new TellPayload.Authored(b.readUtf(64), b.readVarLong()));
      long sampleTick = buf.readVarLong();
      long lockTick = buf.readVarLong();
      int flags = buf.readByte();
      return new TellPayload(caster, shape, start, ticks, authored, hold, sampleTick, lockTick, (flags & 1) != 0, (flags & 2) != 0);
   });

   public TellPayload(int caster, TellShape shape, long startTick, int ticks) {
      this(caster, shape, startTick, ticks, null);
   }

   public TellPayload(int caster, TellShape shape, long startTick, int ticks, @Nullable TellPayload.Authored authored) {
      this(caster, shape, startTick, ticks, authored, 0);
   }

   public TellPayload(int caster, TellShape shape, long startTick, int ticks, @Nullable TellPayload.Authored authored, int holdTicks) {
      this(caster, shape, startTick, ticks, authored, holdTicks, startTick, 0L, false, false);
   }

   public TellPayload(
      int caster,
      TellShape shape,
      long startTick,
      int ticks,
      @Nullable TellPayload.Authored authored,
      int holdTicks,
      long sampleTick,
      long lockTick,
      boolean locked,
      boolean airborne
   ) {
      ticks = Math.max(0, Math.min(200, ticks));
      holdTicks = Math.clamp((long)holdTicks, 0, 200 - ticks);
      this.caster = caster;
      this.shape = shape;
      this.startTick = startTick;
      this.ticks = ticks;
      this.authored = authored;
      this.holdTicks = holdTicks;
      this.sampleTick = sampleTick;
      this.lockTick = lockTick;
      this.locked = locked;
      this.airborne = airborne;
   }

   public int duration() {
      return this.ticks + this.holdTicks;
   }

   public boolean moving() {
      return this.lockTick > 0L || this.sampleTick != this.startTick || this.locked;
   }

   public Type<TellPayload> type() {
      return TYPE;
   }

   public record Authored(String moveId, long castStart) {
   }
}
