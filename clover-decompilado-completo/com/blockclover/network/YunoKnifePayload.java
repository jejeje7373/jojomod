package com.blockclover.network;

import com.blockclover.BlockClover;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;
import net.minecraft.world.phys.Vec3;

public record YunoKnifePayload(int casterId, long start, List<YunoKnifePayload.Knife> knives) implements CustomPacketPayload {
   public static final Type<YunoKnifePayload> TYPE = new Type(BlockClover.id("yuno_knives"));
   public static final StreamCodec<FriendlyByteBuf, YunoKnifePayload> CODEC = CustomPacketPayload.codec(
      (p, b) -> {
         b.writeVarInt(p.casterId);
         b.writeVarLong(p.start);
         b.writeVarInt(p.knives.size());

         for (YunoKnifePayload.Knife k : p.knives) {
            b.writeByte(k.index);
            write(b, k.origin);
            write(b, k.end);
            b.writeByte(k.contact);
            b.writeVarInt(k.impactAge);
            b.writeDouble(k.flightRange);
         }
      },
      b -> {
         int id = b.readVarInt();
         long start = b.readVarLong();
         int count = b.readVarInt();
         if (count >= 0 && count <= 60) {
            ArrayList<YunoKnifePayload.Knife> knives = new ArrayList<>(count);

            for (int i = 0; i < count; i++) {
               YunoKnifePayload.Knife knife = new YunoKnifePayload.Knife(
                  b.readUnsignedByte(), read(b), read(b), b.readUnsignedByte(), b.readVarInt(), b.readDouble()
               );
               if (knife.index >= 60
                  || knife.contact > 4
                  || !Double.isFinite(knife.flightRange)
                  || knife.flightRange < 0.0
                  || (knife.contact == 0 ? knife.impactAge != -1 : knife.impactAge < 0 || knife.impactAge > 90)) {
                  throw new IllegalArgumentException("Invalid wind knife");
               }

               knives.add(knife);
            }

            return new YunoKnifePayload(id, start, List.copyOf(knives));
         } else {
            throw new IllegalArgumentException("Invalid wind knife count");
         }
      }
   );

   private static Vec3 read(FriendlyByteBuf b) {
      return new Vec3(b.readDouble(), b.readDouble(), b.readDouble());
   }

   private static void write(FriendlyByteBuf b, Vec3 point) {
      b.writeDouble(point.x);
      b.writeDouble(point.y);
      b.writeDouble(point.z);
   }

   public Type<YunoKnifePayload> type() {
      return TYPE;
   }

   public record Knife(int index, Vec3 origin, Vec3 end, int contact, int impactAge, double flightRange) {
      public Knife(int index, Vec3 origin, Vec3 mark) {
         this(index, origin, mark, 0, -1, origin.distanceTo(mark));
      }

      public YunoKnifePayload.Knife stopped(Vec3 at, int surface, int age) {
         return new YunoKnifePayload.Knife(this.index, this.origin, at, surface, age, this.flightRange);
      }
   }
}
