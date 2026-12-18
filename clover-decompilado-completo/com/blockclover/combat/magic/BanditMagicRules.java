package com.blockclover.combat.magic;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

public final class BanditMagicRules {
   private BanditMagicRules() {
   }

   public static boolean rolls(BanditMagicData data, String kit, String role) {
      return !data.elements().isEmpty() && !data.slots(kit, role).isEmpty();
   }

   public static long seed(UUID id) {
      return id.getMostSignificantBits() * 31L + id.getLeastSignificantBits();
   }

   public static BanditRoll roll(BanditMagicData data, long seed, String kit, String role) {
      return !rolls(data, kit, role) ? BanditRoll.NONE : spells(data, new BanditMagicRules.Bag(data, seed).next(role), mix(seed, 1), kit, role);
   }

   public static List<BanditRoll> group(BanditMagicData data, long seed, List<BanditMagicRules.Member> members) {
      BanditMagicRules.Bag bag = new BanditMagicRules.Bag(data, seed);
      List<BanditRoll> out = new ArrayList<>(members.size());

      for (int i = 0; i < members.size(); i++) {
         BanditMagicRules.Member m = members.get(i);
         out.add(bag.roll(mix(seed, i + 2), m.kit(), m.role()));
      }

      return List.copyOf(out);
   }

   public static BanditRoll spells(BanditMagicData data, String element, long seed, String kit, String role) {
      return spells(data, element, seed, kit, role, null);
   }

   private static BanditRoll spells(BanditMagicData data, String element, long seed, String kit, String role, @Nullable String groupedCover) {
      BanditMagicData.Element e = data.elements().get(element);
      List<Set<String>> slots = data.slots(kit, role);
      if (e != null && !slots.isEmpty()) {
         Random random = new Random(mix(seed, 0));
         List<String> picked = new ArrayList<>();
         boolean shot = false;

         for (Set<String> slot : slots) {
            boolean hadShot = shot;
            List<BanditMagicData.Spell> fit = e.withJob(slot)
               .stream()
               .filter(sx -> !picked.contains(sx.id()) && (!hadShot || !sx.job().equals("shot")))
               .toList();
            if (fit.isEmpty()) {
               fit = e.spells().stream().filter(sx -> !picked.contains(sx.id()) && (!hadShot || !sx.job().equals("shot"))).toList();
            }

            if (!fit.isEmpty()) {
               BanditMagicData.Spell s = fit.get(random.nextInt(fit.size()));
               picked.add(s.id());
               shot |= s.job().equals("shot");
            }
         }

         String cover = groupedCover;
         if (groupedCover == null) {
            cover = data.covers().isEmpty() ? "" : data.covers().get(random.nextInt(data.covers().size()));
         }

         return new BanditRoll(element, List.copyOf(picked), cover);
      } else {
         return BanditRoll.NONE;
      }
   }

   private static BanditMagicData.Element weighted(List<BanditMagicData.Element> from, Random random) {
      double total = from.stream().mapToDouble(ex -> Math.max(0.0, ex.weight())).sum();
      double r = random.nextDouble() * total;

      for (BanditMagicData.Element e : from) {
         r -= Math.max(0.0, e.weight());
         if (r < 0.0) {
            return e;
         }
      }

      return from.getLast();
   }

   private static long mix(long seed, int i) {
      long z = seed + i * -7046029254386353131L;
      z = (z ^ z >>> 30) * -4658895280553007687L;
      z = (z ^ z >>> 27) * -7723592293110705685L;
      return z ^ z >>> 31;
   }

   public static final class Bag {
      private final BanditMagicData data;
      private final Random random;
      private final List<String> bag = new ArrayList<>();
      private final Set<String> fronts = new HashSet<>();
      private final Set<String> casters = new HashSet<>();
      private final long coverSeed;
      private final List<String> covers = new ArrayList<>();
      private int coverIndex;

      public Bag(BanditMagicData data, long seed) {
         this.data = data;
         this.random = new Random(BanditMagicRules.mix(seed, 0));
         this.coverSeed = BanditMagicRules.mix(seed, -1);
      }

      public BanditRoll roll(long spellSeed, String kit, String role) {
         if (!BanditMagicRules.rolls(this.data, kit, role)) {
            return BanditRoll.NONE;
         } else {
            String cover = "";
            if (!this.data.covers().isEmpty()) {
               if (this.covers.isEmpty()) {
                  this.covers.addAll(this.data.covers());
                  Collections.shuffle(this.covers, new Random(this.coverSeed));
               }

               cover = this.covers.get(this.coverIndex);
               this.coverIndex = (this.coverIndex + 1) % this.covers.size();
            }

            return BanditMagicRules.spells(this.data, this.next(role), spellSeed, kit, role, cover);
         }
      }

      private void refill() {
         List<BanditMagicData.Element> left = new ArrayList<>(this.data.elements().values());

         while (!left.isEmpty()) {
            BanditMagicData.Element e = BanditMagicRules.weighted(left, this.random);
            this.bag.add(e.id());
            left.remove(e);
         }
      }

      public String next(String role) {
         Set<String> avoid = "caster".equals(role) ? this.fronts : ("front".equals(role) ? this.casters : Set.of());
         if (this.bag.isEmpty()) {
            this.refill();
         }

         int at = this.firstAllowed(avoid);
         if (at < 0 && this.data.elements().keySet().stream().anyMatch(id -> !avoid.contains(id))) {
            this.bag.clear();
            this.refill();
            at = this.firstAllowed(avoid);
         }

         if (at < 0) {
            at = 0;
         }

         String element = this.bag.remove(at);
         if ("caster".equals(role)) {
            this.casters.add(element);
         } else if ("front".equals(role)) {
            this.fronts.add(element);
         }

         return element;
      }

      private int firstAllowed(Set<String> avoid) {
         for (int i = 0; i < this.bag.size(); i++) {
            if (!avoid.contains(this.bag.get(i))) {
               return i;
            }
         }

         return -1;
      }
   }

   public record Member(String kit, String role) {
   }
}
