package com.blockclover.skill;

import com.blockclover.BlockClover;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;

public record SkillSyncPayload(
   boolean enabled,
   int revision,
   String equippedBook,
   int level,
   int bankedPoints,
   boolean inCombat,
   List<String> milestones,
   Map<String, List<String>> books,
   Map<String, List<String>> openPages,
   List<String> newlyAdded,
   String refusal,
   List<String> retiredRefunds
) implements CustomPacketPayload {
   public static final int MAX_ID = 64;
   public static final int MAX_REFUSAL = 128;
   public static final int MAX_MILESTONES = 16;
   public static final int MAX_BOOKS = 32;
   public static final int MAX_NODES = 64;
   public static final int MAX_PAGES = 32;
   public static final Type<SkillSyncPayload> TYPE = new Type(BlockClover.id("skill_sync"));
   public static final StreamCodec<FriendlyByteBuf, SkillSyncPayload> STREAM_CODEC = CustomPacketPayload.codec(SkillSyncPayload::write, SkillSyncPayload::read);

   public SkillSyncPayload(
      boolean enabled,
      int revision,
      String equippedBook,
      int level,
      int bankedPoints,
      boolean inCombat,
      List<String> milestones,
      Map<String, List<String>> books,
      Map<String, List<String>> openPages,
      List<String> newlyAdded,
      String refusal
   ) {
      this(enabled, revision, equippedBook, level, bankedPoints, inCombat, milestones, books, openPages, newlyAdded, refusal, List.of());
   }

   public SkillSyncPayload(
      boolean enabled,
      int revision,
      String equippedBook,
      int level,
      int bankedPoints,
      boolean inCombat,
      List<String> milestones,
      Map<String, List<String>> books,
      Map<String, List<String>> openPages,
      List<String> newlyAdded,
      String refusal,
      List<String> retiredRefunds
   ) {
      revision = Math.max(0, revision);
      equippedBook = clamp(equippedBook, 64);
      level = Math.max(0, level);
      bankedPoints = Math.max(0, bankedPoints);
      milestones = copyStrings(milestones, 16, 64);
      books = copyMap(books, 32, 64);
      openPages = copyMap(openPages, 32, 32);
      newlyAdded = copyStrings(newlyAdded, 64, 64);
      refusal = clamp(refusal, 128);
      retiredRefunds = copyStrings(retiredRefunds, 64, 64);
      this.enabled = enabled;
      this.revision = revision;
      this.equippedBook = equippedBook;
      this.level = level;
      this.bankedPoints = bankedPoints;
      this.inCombat = inCombat;
      this.milestones = milestones;
      this.books = books;
      this.openPages = openPages;
      this.newlyAdded = newlyAdded;
      this.refusal = refusal;
      this.retiredRefunds = retiredRefunds;
   }

   private static String clamp(String s, int max) {
      if (s == null) {
         return "";
      } else {
         return s.length() > max ? s.substring(0, max) : s;
      }
   }

   private static List<String> copyStrings(List<String> src, int maxCount, int maxLen) {
      if (src != null && !src.isEmpty()) {
         int n = Math.min(src.size(), maxCount);
         List<String> out = new ArrayList<>(n);

         for (int i = 0; i < n; i++) {
            out.add(clamp(src.get(i), maxLen));
         }

         return List.copyOf(out);
      } else {
         return List.of();
      }
   }

   private static Map<String, List<String>> copyMap(Map<String, List<String>> src, int maxEntries, int maxItems) {
      if (src != null && !src.isEmpty()) {
         Map<String, List<String>> out = new LinkedHashMap<>();

         for (Entry<String, List<String>> e : src.entrySet()) {
            if (out.size() >= maxEntries) {
               break;
            }

            String k = clamp(e.getKey(), 64);
            if (!k.isEmpty()) {
               out.put(k, copyStrings(e.getValue(), maxItems, 64));
            }
         }

         return Collections.unmodifiableMap(out);
      } else {
         return Map.of();
      }
   }

   private void write(FriendlyByteBuf buf) {
      buf.writeBoolean(this.enabled);
      buf.writeVarInt(this.revision);
      buf.writeUtf(this.equippedBook, 64);
      buf.writeVarInt(this.level);
      buf.writeVarInt(this.bankedPoints);
      buf.writeBoolean(this.inCombat);
      writeList(buf, this.milestones, 64);
      writeMap(buf, this.books);
      writeMap(buf, this.openPages);
      writeList(buf, this.newlyAdded, 64);
      buf.writeUtf(this.refusal, 128);
      writeList(buf, this.retiredRefunds, 64);
   }

   private static SkillSyncPayload read(FriendlyByteBuf buf) {
      boolean enabled = buf.readBoolean();
      int revision = buf.readVarInt();
      String equipped = buf.readUtf(64);
      int level = buf.readVarInt();
      int banked = buf.readVarInt();
      boolean inCombat = buf.readBoolean();
      List<String> milestones = readList(buf, 16, 64);
      Map<String, List<String>> books = readMap(buf, 32, 64);
      Map<String, List<String>> openPages = readMap(buf, 32, 32);
      List<String> newlyAdded = readList(buf, 64, 64);
      String refusal = buf.readUtf(128);
      List<String> retiredRefunds = readList(buf, 64, 64);
      return new SkillSyncPayload(enabled, revision, equipped, level, banked, inCombat, milestones, books, openPages, newlyAdded, refusal, retiredRefunds);
   }

   private static void writeList(FriendlyByteBuf buf, List<String> list, int maxLen) {
      buf.writeVarInt(list.size());

      for (String item : list) {
         buf.writeUtf(item, maxLen);
      }
   }

   private static List<String> readList(FriendlyByteBuf buf, int maxCount, int maxLen) {
      int count = buf.readVarInt();
      if (count >= 0 && count <= maxCount) {
         List<String> out = new ArrayList<>(count);

         for (int i = 0; i < count; i++) {
            out.add(buf.readUtf(maxLen));
         }

         return List.copyOf(out);
      } else {
         throw new IllegalArgumentException("Invalid skill list size: " + count);
      }
   }

   private static void writeMap(FriendlyByteBuf buf, Map<String, List<String>> map) {
      buf.writeVarInt(map.size());

      for (Entry<String, List<String>> e : map.entrySet()) {
         buf.writeUtf(e.getKey(), 64);
         writeList(buf, e.getValue(), 64);
      }
   }

   private static Map<String, List<String>> readMap(FriendlyByteBuf buf, int maxEntries, int maxItems) {
      int count = buf.readVarInt();
      if (count >= 0 && count <= maxEntries) {
         Map<String, List<String>> out = new LinkedHashMap<>(count);

         for (int i = 0; i < count; i++) {
            String key = buf.readUtf(64);
            List<String> items = readList(buf, maxItems, 64);
            out.put(key, items);
         }

         return Collections.unmodifiableMap(out);
      } else {
         throw new IllegalArgumentException("Invalid skill map size: " + count);
      }
   }

   public Type<SkillSyncPayload> type() {
      return TYPE;
   }
}
