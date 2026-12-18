package com.blockclover.network;

import com.blockclover.BlockClover;
import com.blockclover.encounter.SoftWallRules;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;
import net.minecraft.world.phys.Vec3;

public record SoftWallsPayload(List<SoftWallRules.Wall> walls) implements CustomPacketPayload {
   public static final int MAX = 32;
   public static final Type<SoftWallsPayload> TYPE = new Type(BlockClover.id("soft_walls"));
   public static final StreamCodec<FriendlyByteBuf, SoftWallsPayload> CODEC = CustomPacketPayload.codec((payload, buf) -> {
      int count = Math.min(payload.walls.size(), 32);
      buf.writeVarInt(count);

      for (int i = 0; i < count; i++) {
         SoftWallRules.Wall wall = payload.walls.get(i);
         Vec3.STREAM_CODEC.encode(buf, wall.feet());
         buf.writeFloat(wall.yaw());
         buf.writeFloat(wall.width());
         buf.writeFloat(wall.height());
         buf.writeByte((wall.mayIn() ? 1 : 0) | (wall.mayOut() ? 2 : 0) | (wall.visible() ? 4 : 0));
      }
   }, buf -> {
      int count = Math.min(buf.readVarInt(), 32);
      ArrayList<SoftWallRules.Wall> walls = new ArrayList<>(count);

      for (int i = 0; i < count; i++) {
         Vec3 feet = (Vec3)Vec3.STREAM_CODEC.decode(buf);
         float yaw = buf.readFloat();
         float width = buf.readFloat();
         float height = buf.readFloat();
         int flags = buf.readByte();
         walls.add(new SoftWallRules.Wall(feet, yaw, width, (flags & 1) != 0, (flags & 2) != 0, height, (flags & 4) != 0));
      }

      return new SoftWallsPayload(List.copyOf(walls));
   });

   public Type<SoftWallsPayload> type() {
      return TYPE;
   }
}
