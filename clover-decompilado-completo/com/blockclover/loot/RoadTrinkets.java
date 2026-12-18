package com.blockclover.loot;

import com.blockclover.BlockClover;
import com.blockclover.combat.clash.ClashTraits;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverMagnaKit;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.quest.QuestNoticesPayload;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.QuestState;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.scaling.PartyLevel;
import com.blockclover.stats.CloverStats;
import com.blockclover.stats.StatRules;
import com.blockclover.trade.TradeService;
import com.google.gson.Gson;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;
import java.util.Map.Entry;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jspecify.annotations.Nullable;

public final class RoadTrinkets {
   private static final RoadTrinkets.Catalogue CATALOG;
   public static final Map<String, RoadTrinkets.Piece> PIECES;
   public static final List<String> SLOTS = List.of("crown", "necklace", "bracelet", "ring");
   private static final Codec<LootRules.Counters> COUNTERS;

   public static Optional<RoadTrinkets.Source> questSource(String quest) {
      return CATALOG.sources.stream().filter(s -> ("journey/" + s.progression).equals(quest)).findFirst();
   }

   public static Optional<RoadTrinkets.Source> source(String id) {
      return CATALOG.sources.stream().filter(s -> s.id.equals(id)).findFirst();
   }

   private RoadTrinkets() {
   }

   public static RoadTrinkets.Collection of(Player p) {
      return (RoadTrinkets.Collection)p.getData(CloverAttachments.ROAD_TRINKETS);
   }

   private static String roadRarity(String piece) {
      LootRules.Base base = LootRules.findBase(LootRules.data(), piece);
      return base != null && base.rarity() != null ? base.rarity() : "uncommon";
   }

   public static String grant(ServerPlayer player, String sourceId) {
      RoadTrinkets.Collection was = of(player);
      if (!was.receipts.containsKey(sourceId) && List.of("washout", "west_portal", "temple").contains(sourceId)) {
         RoadTrinkets.Source source = CATALOG.sources.stream().filter(s -> s.id.equals(sourceId)).findFirst().orElseThrow();
         CloverGrimoires.Book book = CloverPlayerGrimoire.owned(player);
         boolean anti = book != null && book.id().equals("asta") || QuestService.flags(player).getOrDefault("grimoire.anti_magic", false);
         List<String> eligible = source.pool
            .stream()
            .filter(idx -> !was.receipts.containsValue(idx) && (!anti || !sourceId.equals("washout") || !idx.equals("braided_cord")))
            .toList();
         String id = eligible.isEmpty() ? "" : eligible.get(player.getRandom().nextInt(eligible.size()));
         LinkedHashMap<String, String> next = new LinkedHashMap<>(was.receipts);
         next.put(sourceId, id);
         RoadTrinkets.Collection granted = new RoadTrinkets.Collection(next, was.worn, was.pieces, was.pity, was.chests, was.cleared);
         player.setData(
            CloverAttachments.ROAD_TRINKETS,
            id.isEmpty() ? granted : granted.plus(new RoadTrinkets.Owned("road:" + sourceId, id, roadRarity(id), false, sourceId))
         );
         if (!id.isEmpty()) {
            PacketDistributor.sendToPlayer(
               player,
               new QuestNoticesPayload(List.of(new QuestState.Notice("trinket_received", id, null, null, null, sourceId, 0L, 0))),
               new CustomPacketPayload[0]
            );
         }

         return id;
      } else {
         return "";
      }
   }

   public static void notice(ServerPlayer p, String kind, String key) {
      PacketDistributor.sendToPlayer(
         p, new QuestNoticesPayload(List.of(new QuestState.Notice(kind, key, null, null, null, null, 0L, 0))), new CustomPacketPayload[0]
      );
   }

   public static void equip(ServerPlayer p, String slot, String id) {
      RoadTrinkets.Collection was = of(p);
      if (p.isAlive() && !p.isSpectator() && !TradeService.isCommitting(p.getUUID())) {
         RoadTrinkets.Collection next = was.equip(LootRules.data(), slot, id, wearer(p));
         if (next == null) {
            RoadTrinkets.Owned o = id.isEmpty() ? null : (was.piece(id) != null ? was.piece(id) : was.best(id));
            LootRules.Base base = o == null ? null : LootRules.findBase(LootRules.data(), o.base);
            if (base != null && !LootRules.canWear(LootRules.data(), base, wearer(p))) {
               notice(p, "blocked", LootRules.refusedKey(base));
            }
         } else if (CloverStats.fightingNow(p)) {
            notice(p, "blocked", "blockclover.gear.combat");
         } else {
            if (!next.worn.equals(was.worn)) {
               p.setData(CloverAttachments.ROAD_TRINKETS, next);
               CloverStats.apply(p);
               if (p.getHealth() > p.getMaxHealth()) {
                  p.setHealth(p.getMaxHealth());
               }
            }
         }
      }
   }

   public static LootRules.Wearer wearer(Player p) {
      String race = CloverStats.stats(p).race();
      CloverGrimoires.Book book = CloverPlayerGrimoire.owned(p);
      List<String> elements = new ArrayList<>();
      String element = book == null ? "" : LootRules.elementOfBook(LootRules.data(), book.id());
      if (!element.isEmpty()) {
         elements.add(element);
      }

      if (CloverStats.antiMagic(p) && !elements.contains("anti_magic")) {
         elements.add("anti_magic");
      }

      return new LootRules.Wearer(race == null ? "" : race, elements);
   }

   public static boolean healthy(Player p) {
      return p.getHealth() > p.getMaxHealth() * CATALOG.perks.get("composure").healthThreshold;
   }

   public static LootRules.Gear gear(RoadTrinkets.Collection gear, LootRules.Wearer wearer, boolean healthy) {
      return LootRules.gearRows(LootRules.data(), gear.wornPieces(), wearer, healthy, false);
   }

   private static LootRules.Geared geared(RoadTrinkets.Collection gear, LootRules.Wearer wearer, boolean healthy) {
      return LootRules.applyGear(new LootRules.Stats(1.0, 1.0, 1.0, 1.0, 1.0, 0.0, 1.0, 1.0, 1.0), gear(gear, wearer, healthy));
   }

   public static StatRules.Derived derive(Player p, StatRules.Derived d) {
      return derive(of(p), wearer(p), healthy(p), d);
   }

   public static double meleeHit(Player player, double damage) {
      RoadTrinkets.Collection gear = of(player);
      if (gear.worn.isEmpty()) {
         return damage;
      } else {
         double gain = gear(gear, wearer(player), healthy(player)).row("meleeDamage") / 100.0;
         if (gain == 0.0) {
            return damage;
         } else {
            double base = StatRules.derive(CloverStats.table(), CloverStats.stats(player)).meleeDamage();
            return damage * ((base + gain) / base);
         }
      }
   }

   public static StatRules.Derived derive(RoadTrinkets.Collection gear, LootRules.Wearer wearer, boolean healthy, StatRules.Derived d) {
      if (gear.worn.isEmpty()) {
         return d;
      } else {
         LootRules.Stats g = LootRules.applyGear(
               new LootRules.Stats(
                  d.health(), d.mana(), d.regenActive(), d.regenResting(), d.meleeDamage(), d.knockbackResist(), 1.0, d.cooldown(), d.manaCost()
               ),
               gear(gear, wearer, healthy)
            )
            .stats();
         return new StatRules.Derived(
            d.level(),
            d.stage(),
            d.race(),
            d.cls(),
            d.grimoire(),
            d.pointsAvailable(),
            d.total(),
            d.effBody(),
            d.effPower(),
            d.effControl(),
            g.health(),
            g.mana(),
            g.active(),
            g.resting(),
            d.regenMult(),
            d.spellDamage(),
            g.meleeDamage(),
            g.knockbackResist(),
            g.manaCost(),
            g.cooldown()
         );
      }
   }

   public static double restDelay(Player player, double normal) {
      return restDelay(of(player), normal);
   }

   public static double restDelay(RoadTrinkets.Collection gear, double normal) {
      return gear.wornPieces()
            .stream()
            .map(w -> LootRules.findBase(LootRules.data(), w.base()))
            .filter(Objects::nonNull)
            .anyMatch(b -> "quick_rest".equals(b.perk()))
         ? CATALOG.perks.get("quick_rest").seconds
         : normal;
   }

   public static double speedMultiplier(RoadTrinkets.Collection gear, LootRules.Wearer wearer, boolean healthy) {
      return gear.worn.isEmpty() ? 1.0 : 1.0 + gear(gear, wearer, healthy).row("movementSpeed") / 100.0;
   }

   public static void speed(ServerPlayer player) {
      AttributeInstance attribute = player.getAttribute(Attributes.MOVEMENT_SPEED);
      if (attribute != null) {
         Identifier key = BlockClover.id("trinket_speed");
         double speed = (speedMultiplier(of(player), wearer(player), healthy(player)) - 1.0) * PartyLevel.bonusStrength(player);
         if (speed == 0.0) {
            attribute.removeModifier(key);
         } else {
            attribute.addOrUpdateTransientModifier(new AttributeModifier(key, speed, Operation.ADD_MULTIPLIED_TOTAL));
         }
      }
   }

   public static String moveElement(@Nullable String move) {
      if (move != null && !move.isEmpty()) {
         ClashTraits.Piece spell = ClashTraits.get().pieces().get(move);
         if (spell != null && !"none".equals(spell.element())) {
            return spell.element();
         } else {
            CloverGrimoires.Book book = CloverGrimoires.bookOf(move);
            String element = book == null ? "" : LootRules.elementOfBook(LootRules.data(), book.id());
            return !element.isEmpty() ? element : (CloverMagnaKit.isMove(move) ? "fire" : "");
         }
      } else {
         return "";
      }
   }

   public static float spellHit(LivingEntity caster, String move, float damage) {
      return caster instanceof Player p && !move.isEmpty() && !of(p).worn.isEmpty() ? focusHit(caster, moveElement(move), damage) : damage;
   }

   public static float focusHit(@Nullable LivingEntity caster, String element, float damage) {
      return caster instanceof Player p && !element.isEmpty() && !of(p).worn.isEmpty()
         ? (float)(damage * elementMultiplier(of(p), wearer(p), element))
         : damage;
   }

   public static double elementMultiplier(RoadTrinkets.Collection gear, LootRules.Wearer wearer, String element) {
      return gear.worn.isEmpty() ? 1.0 : LootRules.spellHitMult(geared(gear, wearer, false), element);
   }

   public static double takenMultiplier(Player p, boolean melee, String element) {
      RoadTrinkets.Collection gear = of(p);
      return gear.worn.isEmpty()
         ? 1.0
         : LootRules.damageTakenMult(LootRules.data(), geared(gear, wearer(p), healthy(p)), melee, element.isEmpty() ? null : element);
   }

   static {
      try (InputStreamReader file = new InputStreamReader(
            Objects.requireNonNull(RoadTrinkets.class.getResourceAsStream("/blockclover/road_trinkets.json")), StandardCharsets.UTF_8
         )) {
         CATALOG = (RoadTrinkets.Catalogue)new Gson().fromJson(file, RoadTrinkets.Catalogue.class);
      } catch (IOException var5) {
         throw new UncheckedIOException(var5);
      }

      PIECES = CATALOG.items.stream().collect(Collectors.toUnmodifiableMap(RoadTrinkets.Piece::id, Function.identity()));
      COUNTERS = RecordCodecBuilder.create(
         i -> i.group(
               Codec.INT.optionalFieldOf("uncommon", 0).forGetter(LootRules.Counters::uncommon),
               Codec.INT.optionalFieldOf("rare", 0).forGetter(LootRules.Counters::rare)
            )
            .apply(i, LootRules.Counters::new)
      );
   }

   private record Catalogue(List<RoadTrinkets.Piece> items, List<RoadTrinkets.Source> sources, Map<String, RoadTrinkets.Perk> perks) {
   }

   public record Collection(
      Map<String, String> receipts,
      Map<String, String> worn,
      List<RoadTrinkets.Owned> pieces,
      LootRules.Counters pity,
      Map<String, RoadTrinkets.PendingChest> chests,
      List<String> cleared
   ) {
      public static final RoadTrinkets.Collection EMPTY = new RoadTrinkets.Collection(
         Map.of(), Map.of(), List.of(), LootRules.Counters.ZERO, Map.of(), List.of()
      );
      private static final Codec<Map<String, String>> MAP = Codec.unboundedMap(Codec.STRING, Codec.STRING);
      public static final MapCodec<RoadTrinkets.Collection> CODEC = RecordCodecBuilder.mapCodec(
         i -> i.group(
               MAP.fieldOf("receipts").forGetter(RoadTrinkets.Collection::receipts),
               MAP.fieldOf("worn").forGetter(RoadTrinkets.Collection::worn),
               RoadTrinkets.Owned.CODEC.listOf().optionalFieldOf("pieces").forGetter(c -> Optional.of(c.pieces)),
               RoadTrinkets.COUNTERS.optionalFieldOf("pity", LootRules.Counters.ZERO).forGetter(RoadTrinkets.Collection::pity),
               Codec.unboundedMap(Codec.STRING, RoadTrinkets.PendingChest.CODEC).optionalFieldOf("chests", Map.of()).forGetter(RoadTrinkets.Collection::chests),
               Codec.STRING.listOf().optionalFieldOf("cleared", List.of()).forGetter(RoadTrinkets.Collection::cleared)
            )
            .apply(i, RoadTrinkets.Collection::decode)
      );

      public Collection(
         Map<String, String> receipts,
         Map<String, String> worn,
         List<RoadTrinkets.Owned> pieces,
         LootRules.Counters pity,
         Map<String, RoadTrinkets.PendingChest> chests,
         List<String> cleared
      ) {
         receipts = Map.copyOf(receipts);
         worn = Map.copyOf(worn);
         pieces = List.copyOf(pieces);
         chests = Map.copyOf(chests);
         cleared = List.copyOf(cleared);
         this.receipts = receipts;
         this.worn = worn;
         this.pieces = pieces;
         this.pity = pity;
         this.chests = chests;
         this.cleared = cleared;
      }

      public Collection(Map<String, String> receipts, Map<String, String> legacyWorn) {
         this(receipts, legacyWorn(receipts, legacyWorn), legacyPieces(receipts), LootRules.Counters.ZERO, Map.of(), List.of());
      }

      private static RoadTrinkets.Collection decode(
         Map<String, String> receipts,
         Map<String, String> worn,
         Optional<List<RoadTrinkets.Owned>> pieces,
         LootRules.Counters pity,
         Map<String, RoadTrinkets.PendingChest> chests,
         List<String> cleared
      ) {
         if (pieces.isPresent()) {
            return new RoadTrinkets.Collection(receipts, worn, pieces.get(), pity, chests, cleared);
         } else {
            RoadTrinkets.Collection legacy = new RoadTrinkets.Collection(receipts, worn);
            return new RoadTrinkets.Collection(legacy.receipts, legacy.worn, legacy.pieces, pity, chests, cleared);
         }
      }

      private static List<RoadTrinkets.Owned> legacyPieces(Map<String, String> receipts) {
         List<RoadTrinkets.Owned> out = new ArrayList<>();
         new TreeMap<>(receipts).forEach((source, piece) -> {
            if (RoadTrinkets.PIECES.containsKey(piece)) {
               out.add(new RoadTrinkets.Owned("road:" + source, piece, RoadTrinkets.roadRarity(piece), false, source));
            }
         });
         return out;
      }

      private static Map<String, String> legacyWorn(Map<String, String> receipts, Map<String, String> worn) {
         Map<String, String> out = new HashMap<>();
         worn.forEach(
            (slot, piece) -> new TreeMap<>(receipts)
               .entrySet()
               .stream()
               .filter(e -> e.getValue().equals(piece) && RoadTrinkets.PIECES.containsKey(piece))
               .findFirst()
               .ifPresent(e -> out.put(slot, "road:" + e.getKey()))
         );
         return out;
      }

      @Nullable
      public RoadTrinkets.Owned piece(@Nullable String id) {
         for (RoadTrinkets.Owned o : this.pieces) {
            if (o.id.equals(id)) {
               return o;
            }
         }

         return null;
      }

      @Nullable
      public RoadTrinkets.Owned best(String base) {
         RoadTrinkets.Owned best = null;
         LootRules.Data d = LootRules.data();

         for (RoadTrinkets.Owned o : this.pieces) {
            if (o.base.equals(base) && (best == null || LootRules.rarityOrder(d, o.rarity) > LootRules.rarityOrder(d, best.rarity))) {
               best = o;
            }
         }

         return best;
      }

      @Nullable
      public String wornBase(String slot) {
         RoadTrinkets.Owned o = this.piece(this.worn.get(slot));
         return o == null ? null : o.base;
      }

      public boolean wearing(String base) {
         return RoadTrinkets.SLOTS.stream().anyMatch(slot -> base.equals(this.wornBase(slot)));
      }

      public List<LootRules.Worn> wornPieces() {
         List<LootRules.Worn> out = new ArrayList<>();

         for (String slot : RoadTrinkets.SLOTS) {
            RoadTrinkets.Owned o = this.piece(this.worn.get(slot));
            if (o != null) {
               out.add(new LootRules.Worn(o.base, o.rarity));
            }
         }

         return out;
      }

      private RoadTrinkets.Collection with(
         Map<String, String> worn,
         List<RoadTrinkets.Owned> pieces,
         LootRules.Counters pity,
         Map<String, RoadTrinkets.PendingChest> chests,
         List<String> cleared
      ) {
         return new RoadTrinkets.Collection(this.receipts, worn, pieces, pity, chests, cleared);
      }

      @Nullable
      public RoadTrinkets.Collection equip(LootRules.Data d, String slot, String idOrBase, LootRules.Wearer wearer) {
         if (!RoadTrinkets.SLOTS.contains(slot)) {
            return null;
         } else {
            Map<String, String> next = new HashMap<>(this.worn);
            if (idOrBase.isEmpty()) {
               next.remove(slot);
            } else {
               RoadTrinkets.Owned o = this.piece(idOrBase);
               if (o == null) {
                  o = this.best(idOrBase);
               }

               LootRules.Base base = o == null ? null : LootRules.findBase(d, o.base);
               if (base == null || !slot.equals(base.slot()) || !LootRules.canWear(d, base, wearer)) {
                  return null;
               }

               next.values().remove(o.id);
               next.put(slot, o.id);
            }

            return this.with(next, this.pieces, this.pity, this.chests, this.cleared);
         }
      }

      public RoadTrinkets.Collection award(LootRules.Data d, String quest, String token, long now) {
         LootRules.Quest q = LootRules.findQuest(d, quest);
         if (q != null && !this.cleared.contains(quest)) {
            Map<String, RoadTrinkets.PendingChest> next = new LinkedHashMap<>(this.chests);
            next.put(token, new RoadTrinkets.PendingChest(q.pool(), quest, now, q.keepsake() == null ? "" : q.keepsake()));
            List<String> done = new ArrayList<>(this.cleared);
            done.add(quest);
            return this.with(this.worn, this.pieces, this.pity, next, done);
         } else {
            return this;
         }
      }

      @Nullable
      public RoadTrinkets.Opened open(LootRules.Data d, String token, LootRules.Wearer wearer, LootRules.Rng rng, Supplier<String> ids) {
         RoadTrinkets.PendingChest chest = this.chests.get(token);
         if (chest != null && chest.eventLevel <= 0) {
            LootRules.Chest rolled = LootRules.rollChest(d, chest.pool, wearer, this.pity, rng);
            List<RoadTrinkets.Owned> got = new ArrayList<>();

            for (LootRules.Rolled r : rolled.pieces()) {
               got.add(new RoadTrinkets.Owned(ids.get(), r.base(), r.rarity(), false, chest.quest));
            }

            LootRules.Base keepsake = chest.keepsake.isEmpty() ? null : LootRules.findBase(d, chest.keepsake);
            if (keepsake != null) {
               got.add(new RoadTrinkets.Owned(ids.get(), keepsake.id(), Objects.requireNonNull(keepsake.rarity()), keepsake.isBound(), chest.quest));
            }

            return this.redeem(token, got, rolled.pity());
         } else {
            return null;
         }
      }

      public RoadTrinkets.Opened openDirect(LootRules.Data d, String pool, String source, LootRules.Wearer wearer, LootRules.Rng rng, Supplier<String> ids) {
         LootRules.Chest rolled = LootRules.rollChest(d, pool, wearer, this.pity, rng);
         List<RoadTrinkets.Owned> got = new ArrayList<>();

         for (LootRules.Rolled r : rolled.pieces()) {
            got.add(new RoadTrinkets.Owned(ids.get(), r.base(), r.rarity(), false, source));
         }

         List<RoadTrinkets.Owned> all = new ArrayList<>(this.pieces);
         all.addAll(got);
         return new RoadTrinkets.Opened(this.with(this.worn, all, rolled.pity(), this.chests, this.cleared), List.copyOf(got));
      }

      RoadTrinkets.Collection awardEvent(String token, String event, int level, long now) {
         Map<String, RoadTrinkets.PendingChest> next = new LinkedHashMap<>(this.chests);
         next.put(token, new RoadTrinkets.PendingChest("event", event, now, "", level));
         return this.with(this.worn, this.pieces, this.pity, next, this.cleared);
      }

      RoadTrinkets.Opened redeem(String token, List<RoadTrinkets.Owned> got, LootRules.Counters counters) {
         List<RoadTrinkets.Owned> all = new ArrayList<>(this.pieces);
         all.addAll(got);
         Map<String, RoadTrinkets.PendingChest> left = new LinkedHashMap<>(this.chests);
         left.remove(token);
         return new RoadTrinkets.Opened(this.with(this.worn, all, counters, left, this.cleared), List.copyOf(got));
      }

      @Nullable
      public String oldestChest() {
         return this.chests
            .entrySet()
            .stream()
            .min(Comparator.<Entry<String, RoadTrinkets.PendingChest>>comparingLong(e -> e.getValue().created).thenComparing(Entry::getKey))
            .map(Entry::getKey)
            .orElse(null);
      }

      public RoadTrinkets.Unwrap canUnwrap(LootRules.Data d, RoadTrinkets.Owned o) {
         LootRules.Base base = LootRules.findBase(d, o.base);
         if (base == null || LootRules.rarityOrder(d, o.rarity) < 0) {
            return RoadTrinkets.Unwrap.UNKNOWN;
         } else if (!o.bound && !base.isBound()) {
            return this.piece(o.id) != null ? RoadTrinkets.Unwrap.DUPLICATE : RoadTrinkets.Unwrap.OK;
         } else {
            return RoadTrinkets.Unwrap.BOUND;
         }
      }

      public RoadTrinkets.Collection plus(RoadTrinkets.Owned o) {
         List<RoadTrinkets.Owned> all = new ArrayList<>(this.pieces);
         all.add(o);
         return this.with(this.worn, all, this.pity, this.chests, this.cleared);
      }

      public RoadTrinkets.Collection without(String id) {
         RoadTrinkets.Owned gone = this.piece(id);
         if (gone == null) {
            return this;
         } else {
            List<RoadTrinkets.Owned> left = new ArrayList<>(this.pieces);
            left.remove(gone);
            Map<String, String> still = new HashMap<>(this.worn);
            still.values().remove(id);
            return this.with(still, left, this.pity, this.chests, this.cleared);
         }
      }
   }

   public record Opened(RoadTrinkets.Collection next, List<RoadTrinkets.Owned> pieces) {
   }

   public record Owned(String id, String base, String rarity, boolean bound, String source) {
      public static final Codec<RoadTrinkets.Owned> CODEC = RecordCodecBuilder.create(
         i -> i.group(
               Codec.STRING.fieldOf("id").forGetter(RoadTrinkets.Owned::id),
               Codec.STRING.fieldOf("base").forGetter(RoadTrinkets.Owned::base),
               Codec.STRING.fieldOf("rarity").forGetter(RoadTrinkets.Owned::rarity),
               Codec.BOOL.optionalFieldOf("bound", false).forGetter(RoadTrinkets.Owned::bound),
               Codec.STRING.optionalFieldOf("source", "").forGetter(RoadTrinkets.Owned::source)
            )
            .apply(i, RoadTrinkets.Owned::new)
      );
   }

   public record PendingChest(String pool, String quest, long created, String keepsake, int eventLevel) {
      public static final Codec<RoadTrinkets.PendingChest> CODEC = RecordCodecBuilder.create(
         i -> i.group(
               Codec.STRING.fieldOf("pool").forGetter(RoadTrinkets.PendingChest::pool),
               Codec.STRING.fieldOf("quest").forGetter(RoadTrinkets.PendingChest::quest),
               Codec.LONG.fieldOf("created").forGetter(RoadTrinkets.PendingChest::created),
               Codec.STRING.optionalFieldOf("keepsake", "").forGetter(RoadTrinkets.PendingChest::keepsake),
               Codec.INT.optionalFieldOf("event_level", 0).forGetter(RoadTrinkets.PendingChest::eventLevel)
            )
            .apply(i, RoadTrinkets.PendingChest::new)
      );

      public PendingChest(String pool, String quest, long created, String keepsake) {
         this(pool, quest, created, keepsake, 0);
      }
   }

   private record Perk(double seconds, double healthThreshold, Map<String, Double> bonuses) {
   }

   public record Piece(String id, String slot, String tier, String magic, String perk, Map<String, Double> bonuses) {
   }

   public record Source(String id, String progression, List<String> pool, String tier, String slot) {
   }

   public static enum Unwrap {
      OK,
      UNKNOWN,
      BOUND,
      DUPLICATE;
   }
}
