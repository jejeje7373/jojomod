package com.blockclover.combat;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

public record FighterStance(
   boolean engaged, int act, long since, float way, String kit, String option, long optionSince, int windup, boolean active, long punishUntil
) {
   public static final int NONE = 0;
   public static final int GUARD = 1;
   public static final int PARRY = 2;
   public static final int HOP = 3;
   public static final int PUNISH = 4;
   public static final FighterStance IDLE = new FighterStance(false, 0, 0L, 0.0F);
   public static final StreamCodec<ByteBuf, FighterStance> CODEC = StreamCodec.of(
      (b, s) -> {
         b.writeBoolean(s.engaged).writeByte(s.act).writeLong(s.since).writeFloat(s.way);
         ByteBufCodecs.STRING_UTF8.encode(b, s.kit);
         ByteBufCodecs.STRING_UTF8.encode(b, s.option);
         b.writeLong(s.optionSince).writeInt(s.windup).writeBoolean(s.active);
         if (s.act == 4) {
            b.writeLong(s.punishUntil);
         }
      },
      b -> {
         boolean engaged = b.readBoolean();
         int act = b.readByte();
         return new FighterStance(
            engaged,
            act,
            b.readLong(),
            b.readFloat(),
            (String)ByteBufCodecs.STRING_UTF8.decode(b),
            (String)ByteBufCodecs.STRING_UTF8.decode(b),
            b.readLong(),
            b.readInt(),
            b.readBoolean(),
            act == 4 ? b.readLong() : 0L
         );
      }
   );

   public FighterStance(boolean engaged, int act, long since, float way, String kit, String option, long optionSince, int windup, boolean active) {
      this(engaged, act, since, way, kit, option, optionSince, windup, active, 0L);
   }

   public FighterStance(boolean engaged, int act, long since, float way) {
      this(engaged, act, since, way, "", "", 0L, 0, false);
   }

   public FighterStance option(String fighter, String next, long start, int windupTicks, boolean inActivePhase) {
      return new FighterStance(this.engaged, this.act, this.since, this.way, fighter, next, start, windupTicks, inActivePhase, this.punishUntil);
   }

   public FighterStance engaged(boolean on) {
      return on == this.engaged
         ? this
         : new FighterStance(on, this.act, this.since, this.way, this.kit, this.option, this.optionSince, this.windup, this.active, this.punishUntil);
   }

   public FighterStance act(int next, long tick, float direction) {
      return new FighterStance(this.engaged, next, tick, direction, this.kit, this.option, this.optionSince, this.windup, this.active);
   }

   public FighterStance punish(long now, long until) {
      if (until <= now) {
         return this.act == 4 ? this.act(0, now, 0.0F) : this;
      } else {
         return this.act == 4 && this.punishUntil == until
            ? this
            : new FighterStance(this.engaged, 4, now, 0.0F, this.kit, this.option, this.optionSince, this.windup, this.active, until);
      }
   }
}
