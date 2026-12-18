package com.blockclover.combat;

import com.blockclover.BlockClover;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;

public record EnemyBarPayload(int entity, String kit, int level, int tier, float phaseAt, float floor, int flags, int ago, float before, float poise)
   implements CustomPacketPayload {
   public static final int STUNNED = 1;
   public static final int ARMOURED = 2;
   public static final int OVER = 4;
   public static final int PRESSING = 8;
   public static final int BOSS_HUD = 16;
   public static final int STANDARD = 0;
   public static final int ELITE = 1;
   public static final int BOSS = 2;
   public static final Type<EnemyBarPayload> TYPE = new Type(BlockClover.id("enemy_bar"));
   public static final StreamCodec<FriendlyByteBuf, EnemyBarPayload> STREAM_CODEC = CustomPacketPayload.codec(
      (p, buf) -> {
         buf.writeVarInt(p.entity);
         buf.writeUtf(p.kit, 64);
         buf.writeVarInt(p.level);
         buf.writeByte(p.tier);
         buf.writeFloat(p.phaseAt);
         buf.writeFloat(p.floor);
         buf.writeByte(p.flags);
         buf.writeVarInt(p.ago);
         buf.writeFloat(p.before);
         buf.writeFloat(p.poise);
      },
      buf -> new EnemyBarPayload(
         buf.readVarInt(),
         buf.readUtf(64),
         buf.readVarInt(),
         buf.readByte(),
         buf.readFloat(),
         buf.readFloat(),
         buf.readByte(),
         buf.readVarInt(),
         buf.readFloat(),
         buf.readFloat()
      )
   );

   public EnemyBarPayload(int entity, String kit, int level, int tier, float phaseAt, float floor, int flags, int ago, float before) {
      this(entity, kit, level, tier, phaseAt, floor, flags, ago, before, -1.0F);
   }

   public boolean is(int flag) {
      return (this.flags & flag) != 0;
   }

   static EnemyBarPayload closeBoss(int entity) {
      return new EnemyBarPayload(entity, "", 0, 2, 0.0F, 0.0F, 20, 0, 0.0F);
   }

   EnemyBarPayload told(int ticks, float healthBefore) {
      return new EnemyBarPayload(this.entity, this.kit, this.level, this.tier, this.phaseAt, this.floor, this.flags, ticks, healthBefore, this.poise);
   }

   public Type<EnemyBarPayload> type() {
      return TYPE;
   }
}
