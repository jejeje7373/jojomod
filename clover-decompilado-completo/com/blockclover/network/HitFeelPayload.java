package com.blockclover.network;

import com.blockclover.BlockClover;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;

public record HitFeelPayload(int attacker, int victim, String move, int contact, int tier, float px, float py, float pz, float dx, float dy, float dz, int flags)
   implements CustomPacketPayload {
   public static final int LAST = 255;
   public static final int MAX_MOVE = 64;
   private static final float FAR = 3.0E7F;
   public static final Type<HitFeelPayload> TYPE = new Type(BlockClover.id("hit_feel"));
   public static final StreamCodec<FriendlyByteBuf, HitFeelPayload> STREAM_CODEC = CustomPacketPayload.codec(
      (p, b) -> {
         b.writeVarInt(p.attacker);
         b.writeVarInt(p.victim);
         b.writeUtf(p.move, 64);
         b.writeByte(p.contact);
         b.writeByte(p.tier);
         b.writeFloat(p.px);
         b.writeFloat(p.py);
         b.writeFloat(p.pz);
         b.writeFloat(p.dx);
         b.writeFloat(p.dy);
         b.writeFloat(p.dz);
         b.writeByte(p.flags);
      },
      b -> new HitFeelPayload(
         b.readVarInt(),
         b.readVarInt(),
         b.readUtf(64),
         b.readUnsignedByte(),
         b.readUnsignedByte(),
         b.readFloat(),
         b.readFloat(),
         b.readFloat(),
         b.readFloat(),
         b.readFloat(),
         b.readFloat(),
         b.readUnsignedByte()
      )
   );

   public HitFeelPayload(int attacker, int victim, String move, int contact, int tier, float px, float py, float pz, float dx, float dy, float dz, int flags) {
      move = move == null ? "" : (move.length() > 64 ? move.substring(0, 64) : move);
      contact = Math.clamp((long)contact, 0, 255);
      tier = Math.clamp((long)tier, 0, 3);
      px = coord(px);
      py = coord(py);
      pz = coord(pz);
      float len = (float)Math.sqrt((double)dx * dx + (double)dy * dy + (double)dz * dz);
      if (Float.isFinite(len) && !(len < 1.0E-6F)) {
         dx /= len;
         dy /= len;
         dz /= len;
      } else {
         dx = 0.0F;
         dy = 0.0F;
         dz = 1.0F;
      }

      flags &= 15;
      this.attacker = attacker;
      this.victim = victim;
      this.move = move;
      this.contact = contact;
      this.tier = tier;
      this.px = px;
      this.py = py;
      this.pz = pz;
      this.dx = dx;
      this.dy = dy;
      this.dz = dz;
      this.flags = flags;
   }

   private static float coord(float v) {
      return Float.isFinite(v) ? Math.clamp(v, -3.0E7F, 3.0E7F) : 0.0F;
   }

   public Type<HitFeelPayload> type() {
      return TYPE;
   }
}
