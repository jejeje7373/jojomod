package com.blockclover.relic.net;

import com.blockclover.BlockClover;
import io.netty.buffer.ByteBuf;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;

public record SteelBulwarkPayload(
   int caster, long castStart, double x, double y, double z, double headingX, double headingZ, List<Float> plateY, int health, int brokenAt, boolean gone
) implements CustomPacketPayload {
   public static final Type<SteelBulwarkPayload> TYPE = new Type(BlockClover.id("steel_bulwark"));
   public static final StreamCodec<ByteBuf, SteelBulwarkPayload> STREAM_CODEC = StreamCodec.of((buf, p) -> {
      FriendlyByteBuf b = new FriendlyByteBuf(buf);
      b.writeVarInt(p.caster);
      b.writeVarLong(p.castStart);
      b.writeDouble(p.x);
      b.writeDouble(p.y);
      b.writeDouble(p.z);
      b.writeDouble(p.headingX);
      b.writeDouble(p.headingZ);

      for (int i = 0; i < 9; i++) {
         b.writeFloat(p.plateY.get(i));
      }

      b.writeVarInt(p.health);
      b.writeVarInt(p.brokenAt + 1);
      b.writeBoolean(p.gone);
   }, buf -> {
      FriendlyByteBuf b = new FriendlyByteBuf(buf);
      int caster = b.readVarInt();
      long start = b.readVarLong();
      double x = b.readDouble();
      double y = b.readDouble();
      double z = b.readDouble();
      double hx = b.readDouble();
      double hz = b.readDouble();
      List<Float> plates = new ArrayList<>(9);

      for (int i = 0; i < 9; i++) {
         plates.add(b.readFloat());
      }

      return new SteelBulwarkPayload(caster, start, x, y, z, hx, hz, plates, b.readVarInt(), b.readVarInt() - 1, b.readBoolean());
   });

   public SteelBulwarkPayload(
      int caster, long castStart, double x, double y, double z, double headingX, double headingZ, List<Float> plateY, int health, int brokenAt, boolean gone
   ) {
      if (plateY.size() != 9) {
         throw new IllegalArgumentException("plateY needs 9 entries");
      } else {
         plateY = List.copyOf(plateY);
         this.caster = caster;
         this.castStart = castStart;
         this.x = x;
         this.y = y;
         this.z = z;
         this.headingX = headingX;
         this.headingZ = headingZ;
         this.plateY = plateY;
         this.health = health;
         this.brokenAt = brokenAt;
         this.gone = gone;
      }
   }

   public Type<SteelBulwarkPayload> type() {
      return TYPE;
   }
}
