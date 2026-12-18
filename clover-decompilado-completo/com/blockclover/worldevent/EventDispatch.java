package com.blockclover.worldevent;

import com.blockclover.BlockClover;
import io.netty.handler.codec.DecoderException;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;

public record EventDispatch(
   String kind,
   String phase,
   String site,
   BlockPos center,
   long endTick,
   int progress,
   int goal,
   int deaths,
   int limit,
   int wave,
   int waves,
   int breach,
   String member,
   List<BlockPos> groups
) implements CustomPacketPayload {
   public static final int MAX_GROUPS = 24;
   public static final Type<EventDispatch> TYPE = new Type(BlockClover.id("field_dispatch"));
   public static final EventDispatch CLEAR = new EventDispatch("", "", "", BlockPos.ZERO, 0L, 0, 0, 0, 0, 0, 0, 0, "");
   public static final StreamCodec<FriendlyByteBuf, EventDispatch> CODEC = CustomPacketPayload.codec(
      (p, b) -> {
         b.writeUtf(p.kind, 32);
         b.writeUtf(p.phase, 32);
         b.writeUtf(p.site, 32);
         b.writeBlockPos(p.center);
         b.writeVarLong(p.endTick);
         b.writeVarInt(p.progress);
         b.writeVarInt(p.goal);
         b.writeVarInt(p.deaths);
         b.writeVarInt(p.limit);
         b.writeVarInt(p.wave);
         b.writeVarInt(p.waves);
         b.writeVarInt(p.breach);
         b.writeUtf(p.member, 16);
         b.writeVarInt(p.groups.size());

         for (BlockPos group : p.groups) {
            b.writeBlockPos(group);
         }
      },
      b -> new EventDispatch(
         b.readUtf(32),
         b.readUtf(32),
         b.readUtf(32),
         b.readBlockPos(),
         b.readVarLong(),
         b.readVarInt(),
         b.readVarInt(),
         b.readVarInt(),
         b.readVarInt(),
         b.readVarInt(),
         b.readVarInt(),
         b.readVarInt(),
         b.readUtf(16),
         readGroups(b)
      )
   );

   public EventDispatch(
      String kind,
      String phase,
      String site,
      BlockPos center,
      long endTick,
      int progress,
      int goal,
      int deaths,
      int limit,
      int wave,
      int waves,
      int breach,
      String member,
      List<BlockPos> groups
   ) {
      if (groups.size() > 24) {
         throw new IllegalArgumentException("Too many event groups");
      } else {
         groups = List.copyOf(groups);
         this.kind = kind;
         this.phase = phase;
         this.site = site;
         this.center = center;
         this.endTick = endTick;
         this.progress = progress;
         this.goal = goal;
         this.deaths = deaths;
         this.limit = limit;
         this.wave = wave;
         this.waves = waves;
         this.breach = breach;
         this.member = member;
         this.groups = groups;
      }
   }

   public EventDispatch(
      String kind,
      String phase,
      String site,
      BlockPos center,
      long endTick,
      int progress,
      int goal,
      int deaths,
      int limit,
      int wave,
      int waves,
      int breach,
      String member
   ) {
      this(kind, phase, site, center, endTick, progress, goal, deaths, limit, wave, waves, breach, member, kind.isEmpty() ? List.of() : List.of(center));
   }

   private static List<BlockPos> readGroups(FriendlyByteBuf b) {
      int count = b.readVarInt();
      if (count >= 0 && count <= 24) {
         ArrayList<BlockPos> groups = new ArrayList<>(count);

         for (int i = 0; i < count; i++) {
            groups.add(b.readBlockPos());
         }

         return groups;
      } else {
         throw new DecoderException("Invalid event group count " + count);
      }
   }

   public Type<EventDispatch> type() {
      return TYPE;
   }
}
