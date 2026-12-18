package com.blockclover.release;

import com.blockclover.BlockClover;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;

public record ReleaseSyncPayload(int stage, List<ReleaseRoadmap.Area> areas) implements CustomPacketPayload {
   public static final Type<ReleaseSyncPayload> TYPE = new Type(BlockClover.id("release_stage"));
   public static final StreamCodec<FriendlyByteBuf, ReleaseSyncPayload> CODEC = CustomPacketPayload.codec(ReleaseSyncPayload::write, ReleaseSyncPayload::read);

   public ReleaseSyncPayload(int stage, List<ReleaseRoadmap.Area> areas) {
      areas = List.copyOf(areas);
      if (stage >= 1 && !areas.isEmpty() && areas.size() <= 128) {
         this.stage = stage;
         this.areas = areas;
      } else {
         throw new IllegalArgumentException("Invalid release stage or area count");
      }
   }

   private void write(FriendlyByteBuf buf) {
      buf.writeVarInt(this.stage);
      buf.writeVarInt(this.areas.size());

      for (ReleaseRoadmap.Area area : this.areas) {
         buf.writeInt(area.west());
         buf.writeInt(area.north());
         buf.writeInt(area.east());
         buf.writeInt(area.south());
      }
   }

   private static ReleaseSyncPayload read(FriendlyByteBuf buf) {
      int stage = buf.readVarInt();
      int size = buf.readVarInt();
      if (size >= 1 && size <= 128) {
         ArrayList<ReleaseRoadmap.Area> areas = new ArrayList<>(size);

         for (int i = 0; i < size; i++) {
            areas.add(new ReleaseRoadmap.Area(buf.readInt(), buf.readInt(), buf.readInt(), buf.readInt()));
         }

         return new ReleaseSyncPayload(stage, areas);
      } else {
         throw new IllegalArgumentException("Invalid release area count");
      }
   }

   public Type<ReleaseSyncPayload> type() {
      return TYPE;
   }
}
