package com.blockclover.network;

import com.blockclover.BlockClover;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;
import net.minecraft.world.phys.Vec3;

public record CloverSekkeEventPayload(
   int casterId, String move, long start, String event, int targetId, int index, Vec3 pos, Vec3 direction, long tick, List<Vec3> path
) implements CustomPacketPayload {
   public static final Type<CloverSekkeEventPayload> TYPE = new Type(BlockClover.id("sekke_event"));
   public static final StreamCodec<FriendlyByteBuf, CloverSekkeEventPayload> CODEC = CustomPacketPayload.codec((p, b) -> {
      b.writeVarInt(p.casterId);
      b.writeUtf(p.move, 80);
      b.writeVarLong(p.start);
      b.writeUtf(p.event, 24);
      b.writeVarInt(p.targetId);
      b.writeVarInt(p.index);
      writeVec(b, p.pos);
      writeVec(b, p.direction);
      b.writeVarLong(p.tick);
      b.writeVarInt(p.path.size());

      for (Vec3 point : p.path) {
         writeVec(b, point);
      }
   }, b -> {
      int owner = b.readVarInt();
      String move = b.readUtf(80);
      long start = b.readVarLong();
      String action = b.readUtf(24);
      int target = b.readVarInt();
      int index = b.readVarInt();
      Vec3 pos = readVec(b);
      Vec3 dir = readVec(b);
      long tick = b.readVarLong();
      int size = b.readVarInt();
      if (size >= 0 && size <= 64) {
         List<Vec3> points = new ArrayList<>(size);

         for (int i = 0; i < size; i++) {
            points.add(readVec(b));
         }

         return new CloverSekkeEventPayload(owner, move, start, action, target, index, pos, dir, tick, List.copyOf(points));
      } else {
         throw new IllegalArgumentException("Invalid cannon path length");
      }
   });

   private static Vec3 readVec(FriendlyByteBuf b) {
      return new Vec3(b.readDouble(), b.readDouble(), b.readDouble());
   }

   private static void writeVec(FriendlyByteBuf b, Vec3 v) {
      b.writeDouble(v.x);
      b.writeDouble(v.y);
      b.writeDouble(v.z);
   }

   public Type<CloverSekkeEventPayload> type() {
      return TYPE;
   }
}
