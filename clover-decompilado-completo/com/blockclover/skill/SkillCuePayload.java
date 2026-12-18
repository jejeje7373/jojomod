package com.blockclover.skill;

import com.blockclover.BlockClover;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Map.Entry;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;
import net.minecraft.world.phys.Vec3;

public record SkillCuePayload(int casterId, boolean remove, SkillCueState cue) implements CustomPacketPayload {
   public static final int MAX_KIND = 64;
   public static final int MAX_DATA_ENTRIES = 16;
   public static final int MAX_DATA_KEY = 32;
   public static final int MAX_DATA_VALUE = 64;
   public static final int MAX_TICKS = 12000;
   public static final Type<SkillCuePayload> TYPE = new Type(BlockClover.id("skill_cue"));
   public static final StreamCodec<FriendlyByteBuf, SkillCuePayload> STREAM_CODEC = CustomPacketPayload.codec(SkillCuePayload::write, SkillCuePayload::read);
   private static final Set<String> REPORTED = ConcurrentHashMap.newKeySet();
   private static final List<String> OVERFLOWS = new CopyOnWriteArrayList<>();

   public SkillCuePayload(int casterId, boolean remove, SkillCueState cue) {
      String kind = clamp(cue.kind(), 64);
      int ticks = Math.max(0, Math.min(cue.ticks(), 12000));
      Vec3 pos = finite(cue.pos()) ? cue.pos() : Vec3.ZERO;
      float yaw = Float.isFinite(cue.yaw()) ? cue.yaw() : 0.0F;
      String overflow = overflow(cue.kind(), cue.data());
      if (overflow != null && REPORTED.add(cue.kind())) {
         OVERFLOWS.add(overflow);
         BlockClover.LOGGER.error(overflow);
      }

      Map<String, String> bounded = new LinkedHashMap<>();

      for (Entry<String, String> e : cue.data().entrySet()) {
         if (bounded.size() >= 16) {
            break;
         }

         String k = clamp(e.getKey(), 32);
         if (!k.isEmpty()) {
            bounded.put(k, clamp(e.getValue(), 64));
         }
      }

      cue = new SkillCueState(cue.id(), kind, Math.max(0L, cue.from()), ticks, pos, yaw, cue.own(), Collections.unmodifiableMap(bounded));
      this.casterId = casterId;
      this.remove = remove;
      this.cue = cue;
   }

   public static List<String> reportedOverflows() {
      return List.copyOf(OVERFLOWS);
   }

   public static String overflow(String kind, Map<String, String> data) {
      StringBuilder out = new StringBuilder();
      if (kind != null && kind.length() > 64) {
         out.append(" kind ").append(kind.length()).append(">").append(64);
      }

      if (data != null) {
         if (data.size() > 16) {
            out.append(" ").append(data.size()).append(" data rows>").append(16);
         }

         for (Entry<String, String> e : data.entrySet()) {
            String k = e.getKey() == null ? "" : e.getKey();
            String v = e.getValue() == null ? "" : e.getValue();
            if (k.length() > 32) {
               out.append(" key '").append(k).append("' ").append(k.length()).append(">").append(32);
            }

            if (v.length() > 64) {
               out.append(" value '").append(k).append("' ").append(v.length()).append(">").append(64);
            }
         }
      }

      return out.isEmpty() ? null : "Skill cue '" + kind + "' exceeds the network limits and would lose data:" + out;
   }

   private static boolean finite(Vec3 v) {
      return v != null && Double.isFinite(v.x) && Double.isFinite(v.y) && Double.isFinite(v.z);
   }

   private static String clamp(String s, int max) {
      if (s == null) {
         return "";
      } else {
         return s.length() > max ? s.substring(0, max) : s;
      }
   }

   private void write(FriendlyByteBuf buf) {
      buf.writeVarInt(this.casterId);
      buf.writeBoolean(this.remove);
      buf.writeVarInt(this.cue.id());
      buf.writeUtf(this.cue.kind(), 64);
      buf.writeVarLong(this.cue.from());
      buf.writeVarInt(this.cue.ticks());
      buf.writeDouble(this.cue.pos().x);
      buf.writeDouble(this.cue.pos().y);
      buf.writeDouble(this.cue.pos().z);
      buf.writeFloat(this.cue.yaw());
      buf.writeBoolean(this.cue.own());
      buf.writeVarInt(this.cue.data().size());

      for (Entry<String, String> e : this.cue.data().entrySet()) {
         buf.writeUtf(e.getKey(), 32);
         buf.writeUtf(e.getValue(), 64);
      }
   }

   private static SkillCuePayload read(FriendlyByteBuf buf) {
      int casterId = buf.readVarInt();
      boolean remove = buf.readBoolean();
      int subjectId = buf.readVarInt();
      String kind = buf.readUtf(64);
      long from = buf.readVarLong();
      int ticks = buf.readVarInt();
      Vec3 pos = new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble());
      float yaw = buf.readFloat();
      boolean own = buf.readBoolean();
      int dataCount = buf.readVarInt();
      if (dataCount >= 0 && dataCount <= 16) {
         Map<String, String> data = new LinkedHashMap<>(dataCount);

         for (int i = 0; i < dataCount; i++) {
            data.put(buf.readUtf(32), buf.readUtf(64));
         }

         return new SkillCuePayload(casterId, remove, new SkillCueState(subjectId, kind, from, ticks, pos, yaw, own, data));
      } else {
         throw new IllegalArgumentException("Invalid skill cue data count: " + dataCount);
      }
   }

   public Type<SkillCuePayload> type() {
      return TYPE;
   }
}
