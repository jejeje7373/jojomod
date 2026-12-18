package com.blockclover.skill;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;

public record SkillSave(int schema, int revision, Map<String, List<String>> books, Map<String, Long> cooldownUntil, int bankedPoints) {
   public static final int CURRENT_SCHEMA = 1;
   public static final long MAX_COOLDOWN_TICKS = 12000L;
   public static final int MAX_BANKED_POINTS = 1000;
   public static final SkillSave EMPTY = new SkillSave(1, 0, Map.of(), Map.of(), 0);
   public static final MapCodec<SkillSave> CODEC = RecordCodecBuilder.mapCodec(
      instance -> instance.group(
            Codec.INT.lenientOptionalFieldOf("schema", 1).forGetter(SkillSave::schema),
            Codec.INT.lenientOptionalFieldOf("revision", 0).forGetter(SkillSave::revision),
            Codec.unboundedMap(Codec.STRING, Codec.STRING.listOf()).lenientOptionalFieldOf("books", Map.of()).forGetter(SkillSave::books),
            Codec.unboundedMap(Codec.STRING, Codec.LONG).lenientOptionalFieldOf("cooldowns", Map.of()).forGetter(SkillSave::cooldownUntil),
            Codec.INT.lenientOptionalFieldOf("banked_points", 0).forGetter(SkillSave::bankedPoints)
         )
         .apply(instance, SkillSave::new)
   );

   public SkillSave(int schema, int revision, Map<String, List<String>> books, Map<String, Long> cooldownUntil, int bankedPoints) {
      schema = schema <= 0 ? 1 : schema;
      revision = Math.max(0, revision);
      bankedPoints = Math.clamp((long)bankedPoints, 0, 1000);
      if (books != null && !books.isEmpty()) {
         Map<String, List<String>> copy = new LinkedHashMap<>();

         for (Entry<String, List<String>> e : books.entrySet()) {
            if (e.getKey() != null && !e.getKey().isEmpty() && e.getValue() != null) {
               copy.put(e.getKey(), List.copyOf(e.getValue()));
            }
         }

         books = Collections.unmodifiableMap(copy);
      } else {
         books = Map.of();
      }

      if (cooldownUntil != null && !cooldownUntil.isEmpty()) {
         Map<String, Long> copy = new LinkedHashMap<>();

         for (Entry<String, Long> ex : cooldownUntil.entrySet()) {
            if (ex.getKey() != null && !ex.getKey().isEmpty() && ex.getValue() != null) {
               copy.put(ex.getKey(), ex.getValue());
            }
         }

         cooldownUntil = Collections.unmodifiableMap(copy);
      } else {
         cooldownUntil = Map.of();
      }

      this.schema = schema;
      this.revision = revision;
      this.books = books;
      this.cooldownUntil = cooldownUntil;
      this.bankedPoints = bankedPoints;
   }

   public boolean isEmpty() {
      return this.revision == 0 && this.books.isEmpty() && this.cooldownUntil.isEmpty() && this.bankedPoints == 0;
   }

   public List<String> nodesOf(String book) {
      return this.books.getOrDefault(book, List.of());
   }

   public int cooldownLeft(String family, long worldTick) {
      Long until = this.cooldownUntil.get(family);
      if (until == null) {
         return 0;
      } else {
         long diff = until - worldTick;
         return diff <= 0L ? 0 : (int)Math.min(diff, 12000L);
      }
   }

   public SkillSave withBook(String book, List<String> nodes) {
      Map<String, List<String>> next = new LinkedHashMap<>(this.books);
      if (nodes != null && !nodes.isEmpty()) {
         next.put(book, List.copyOf(nodes));
      } else {
         next.remove(book);
      }

      return new SkillSave(1, this.revision + 1, next, this.cooldownUntil, this.bankedPoints);
   }

   public SkillSave withCleanedBook(String book, List<String> nodes) {
      if (this.nodesOf(book).equals(nodes == null ? List.of() : nodes)) {
         return this;
      } else {
         Map<String, List<String>> next = new LinkedHashMap<>(this.books);
         if (nodes != null && !nodes.isEmpty()) {
            next.put(book, List.copyOf(nodes));
         } else {
            next.remove(book);
         }

         return new SkillSave(1, this.revision, next, this.cooldownUntil, this.bankedPoints);
      }
   }

   public SkillSave withCooldown(String family, long worldTick, int ticks) {
      if (family != null && !family.isEmpty() && ticks > 0) {
         long clamped = Math.min((long)ticks, 12000L);
         long target = worldTick + clamped;
         Map<String, Long> next = new LinkedHashMap<>();

         for (Entry<String, Long> e : this.cooldownUntil.entrySet()) {
            if (e.getValue() > worldTick) {
               next.put(e.getKey(), Math.min(e.getValue(), worldTick + 12000L));
            }
         }

         long prev = next.getOrDefault(family, 0L);
         next.put(family, Math.max(prev, target));
         return new SkillSave(1, this.revision, this.books, next, this.bankedPoints);
      } else {
         return this;
      }
   }

   public SkillSave reduceCooldown(String family, long worldTick, int refundTicks) {
      if (family != null && !family.isEmpty() && refundTicks > 0) {
         Long until = this.cooldownUntil.get(family);
         if (until != null && until > worldTick) {
            long nextUntil = until - refundTicks;
            Map<String, Long> next = new LinkedHashMap<>(this.cooldownUntil);
            if (nextUntil <= worldTick) {
               next.remove(family);
            } else {
               next.put(family, nextUntil);
            }

            return new SkillSave(1, this.revision, this.books, next, this.bankedPoints);
         } else {
            return this;
         }
      } else {
         return this;
      }
   }

   public SkillSave pruneCooldowns(long worldTick) {
      if (this.cooldownUntil.isEmpty()) {
         return this;
      } else {
         boolean changed = false;
         Map<String, Long> next = new LinkedHashMap<>();

         for (Entry<String, Long> e : this.cooldownUntil.entrySet()) {
            long until = e.getValue();
            if (until > worldTick) {
               long bounded = Math.min(until, worldTick + 12000L);
               if (bounded != until) {
                  changed = true;
               }

               next.put(e.getKey(), bounded);
            } else {
               changed = true;
            }
         }

         return changed ? new SkillSave(1, this.revision, this.books, next, this.bankedPoints) : this;
      }
   }

   public SkillSave withBankedPoints(int nextBanked) {
      int clamped = Math.max(0, nextBanked);
      return clamped == this.bankedPoints ? this : new SkillSave(1, this.revision + 1, this.books, this.cooldownUntil, clamped);
   }
}
