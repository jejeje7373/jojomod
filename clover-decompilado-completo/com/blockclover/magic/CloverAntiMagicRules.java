package com.blockclover.magic;

import com.blockclover.combat.clash.ClashContacts;
import com.blockclover.skill.SkillBuild;
import com.google.gson.Gson;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class CloverAntiMagicRules {
   public static final String RESOURCE = "/data/blockclover/combat/asta_anti_magic.json";
   private static final CloverAntiMagicRules.Kit KIT = load();
   private static final CloverAntiMagicRules.Costs COST = KIT.meter;
   private static final Set<String> HEAVY = KIT.spells
      .values()
      .stream()
      .filter(CloverAntiMagicRules.Spell::heavy)
      .map(CloverAntiMagicRules.Spell::move)
      .collect(Collectors.toUnmodifiableSet());

   private CloverAntiMagicRules() {
   }

   private static CloverAntiMagicRules.Kit load() {
      try {
         CloverAntiMagicRules.Kit var1;
         try (InputStreamReader reader = new InputStreamReader(
               Objects.requireNonNull(
                  CloverAntiMagicRules.class.getResourceAsStream("/data/blockclover/combat/asta_anti_magic.json"),
                  "/data/blockclover/combat/asta_anti_magic.json"
               ),
               StandardCharsets.UTF_8
            )) {
            var1 = (CloverAntiMagicRules.Kit)new Gson().fromJson(reader, CloverAntiMagicRules.Kit.class);
         }

         return var1;
      } catch (IOException var5) {
         throw new UncheckedIOException(var5);
      }
   }

   public static int capacity() {
      return COST.capacity;
   }

   public static int warnAt() {
      return COST.warnAt;
   }

   public static int windowTicks() {
      return KIT.guard.windowTicks;
   }

   public static int inputHoldTicks() {
      return KIT.guard.inputHoldTicks;
   }

   public static int bracedFrame() {
      return KIT.guard.braceFrame;
   }

   public static double frontDegrees() {
      return KIT.guard.frontDegrees;
   }

   public static double guardReach() {
      return -KIT.arena.guardZ;
   }

   public static double returnRange() {
      return KIT.arena.returnRange;
   }

   public static double returnDamage(double direct, @Nullable SkillBuild build) {
      return AstaSkillRules.deflectReturnDamage(direct, KIT.guard.returnFraction, KIT.guard.returnDamageCap, build);
   }

   public static boolean heavy(String move) {
      return HEAVY.contains(move);
   }

   public static int deflectCost(String move) {
      return heavy(move) ? COST.heavyDeflect : COST.deflect;
   }

   public static CloverAntiMagicRules.Ward ward() {
      return KIT.ward;
   }

   public static boolean wardActive(long sinceContact) {
      return KIT.ward != null && sinceContact >= -KIT.ward.beforeTicks() && sinceContact <= KIT.ward.afterTicks();
   }

   public static boolean wardTouches(double yawDeg, Vec3 relPos, double radius) {
      CloverAntiMagicRules.Ward w = KIT.ward;
      if (w == null) {
         return false;
      } else if (!(relPos.y + radius < w.bottom()) && !(relPos.y - radius > w.top())) {
         double flat = Math.hypot(relPos.x, relPos.z);
         double rad = Math.toRadians(yawDeg);
         double fx = -Math.sin(rad);
         double fz = Math.cos(rad);
         if (flat <= 1.0E-6) {
            return true;
         } else {
            double dot = fx * relPos.x + fz * relPos.z;
            if (dot < 0.0) {
               return false;
            } else {
               double angleDeg = Math.toDegrees(Math.acos(Math.max(-1.0, Math.min(1.0, dot / flat))));
               return flat - radius <= w.shell() && angleDeg <= w.shellAngle() * 0.5 ? true : flat - radius <= w.reach() && angleDeg <= w.angle() * 0.5;
            }
         }
      } else {
         return false;
      }
   }

   private record Arena(double returnRange, double guardZ) {
   }

   private record Cast(int entity, String move, long start) {
      Cast(ClashContacts.Key piece) {
         this(piece.entity(), piece.move(), piece.start());
      }
   }

   private record Costs(
      int capacity,
      int warnAt,
      int cut,
      int heavyCut,
      int extraPiece,
      int deflect,
      int heavyDeflect,
      int quietTicks,
      double coolPerSecond,
      int burnoutTicks,
      int recoveredHeat
   ) {
   }

   public record CutCharge(int normalCost, int pieceIndex, boolean heavy) {
      public static final CloverAntiMagicRules.CutCharge NONE = new CloverAntiMagicRules.CutCharge(0, 0, false);
   }

   public static final class Cuts {
      private long swing = Long.MIN_VALUE;
      private final Map<CloverAntiMagicRules.Cast, Integer> casts = new HashMap<>();
      private final Set<ClashContacts.Key> sectors = new HashSet<>();
      private final Map<CloverAntiMagicRules.Cast, CloverAntiMagicRules.Cuts.Contacts> history = new HashMap<>();

      public int cost(long now, long swingStart, ClashContacts.Key piece, boolean zone) {
         return this.charge(now, swingStart, piece, zone).normalCost();
      }

      public CloverAntiMagicRules.CutCharge charge(long now, long swingStart, ClashContacts.Key piece, boolean zone) {
         if (this.swing != swingStart) {
            this.swing = swingStart;
            this.casts.clear();
            this.sectors.clear();
            this.history.values().removeIf(record -> now - record.last > 1200L);
         }

         CloverAntiMagicRules.Cast cast = new CloverAntiMagicRules.Cast(piece);
         CloverAntiMagicRules.Cuts.Contacts contacts = this.history.computeIfAbsent(cast, unused -> new CloverAntiMagicRules.Cuts.Contacts(now));
         contacts.last = now;
         if (zone ? this.sectors.add(piece) : contacts.spentPieces.add(piece.index())) {
            int pieceIndex = this.casts.getOrDefault(cast, 0);
            this.casts.put(cast, pieceIndex + 1);
            boolean heavy = zone || CloverAntiMagicRules.heavy(piece.move());
            if (zone) {
               return new CloverAntiMagicRules.CutCharge(CloverAntiMagicRules.COST.heavyCut, pieceIndex, true);
            } else {
               return pieceIndex > 0
                  ? new CloverAntiMagicRules.CutCharge(CloverAntiMagicRules.COST.extraPiece, pieceIndex, heavy)
                  : new CloverAntiMagicRules.CutCharge(heavy ? CloverAntiMagicRules.COST.heavyCut : CloverAntiMagicRules.COST.cut, 0, heavy);
            }
         } else {
            return CloverAntiMagicRules.CutCharge.NONE;
         }
      }

      public boolean firstMark(ClashContacts.Key piece) {
         CloverAntiMagicRules.Cuts.Contacts contacts = this.history.get(new CloverAntiMagicRules.Cast(piece));
         if (contacts != null && !contacts.marked) {
            contacts.marked = true;
            return true;
         } else {
            return false;
         }
      }

      private static final class Contacts {
         final Set<Integer> spentPieces = new HashSet<>();
         boolean marked;
         long last;

         Contacts(long now) {
            this.last = now;
         }
      }
   }

   private record Guard(int inputHoldTicks, int braceFrame, int windowTicks, double frontDegrees, double returnFraction, double returnDamageCap) {
   }

   private record Kit(
      int tickRate,
      CloverAntiMagicRules.Costs meter,
      CloverAntiMagicRules.Guard guard,
      CloverAntiMagicRules.Ward ward,
      CloverAntiMagicRules.Arena arena,
      Map<String, CloverAntiMagicRules.Spell> spells
   ) {
   }

   public record Meter(double heat, long lastContact, long burnoutUntil, int earlyTicks) {
      public static final CloverAntiMagicRules.Meter EMPTY = new CloverAntiMagicRules.Meter(0.0, 0L, -1L, 0);
      public static final MapCodec<CloverAntiMagicRules.Meter> CODEC = RecordCodecBuilder.mapCodec(
         instance -> instance.group(
               Codec.doubleRange(0.0, CloverAntiMagicRules.COST.capacity).fieldOf("heat").forGetter(CloverAntiMagicRules.Meter::heat),
               Codec.LONG.fieldOf("last_contact").forGetter(CloverAntiMagicRules.Meter::lastContact),
               Codec.LONG.fieldOf("burnout_until").forGetter(CloverAntiMagicRules.Meter::burnoutUntil),
               Codec.INT.optionalFieldOf("early_ticks", 0).forGetter(CloverAntiMagicRules.Meter::earlyTicks)
            )
            .apply(instance, CloverAntiMagicRules.Meter::new)
      );
      public static final StreamCodec<FriendlyByteBuf, CloverAntiMagicRules.Meter> STREAM_CODEC = StreamCodec.of((buf, meter) -> {
         buf.writeDouble(meter.heat);
         buf.writeVarLong(meter.lastContact);
         buf.writeVarLong(Math.max(0L, meter.burnoutUntil - meter.lastContact));
         buf.writeVarInt(meter.earlyTicks);
      }, buf -> {
         double heat = buf.readDouble();
         long last = buf.readVarLong();
         long duration = buf.readVarLong();
         int early = buf.readVarInt();
         return new CloverAntiMagicRules.Meter(heat, last, duration == 0L ? -1L : last + duration, early);
      });

      public Meter(double heat, long lastContact, long burnoutUntil) {
         this(heat, lastContact, burnoutUntil, 0);
      }

      public double heatAt(double now) {
         if (now < this.burnoutUntil) {
            return CloverAntiMagicRules.COST.capacity;
         } else {
            boolean recovered = this.burnoutUntil > this.lastContact;
            double start = recovered ? this.burnoutUntil : this.lastContact + CloverAntiMagicRules.COST.quietTicks - this.earlyTicks;
            double value = recovered ? CloverAntiMagicRules.COST.recoveredHeat : this.heat;
            return Math.max(0.0, value - Math.max(0.0, now - start) * CloverAntiMagicRules.COST.coolPerSecond / CloverAntiMagicRules.KIT.tickRate);
         }
      }

      public double earlyRecoveryGlint(double now) {
         if (this.earlyTicks > 0 && !(now < this.burnoutUntil) && this.burnoutUntil <= this.lastContact && !(this.heat <= 0.0)) {
            double start = this.lastContact + CloverAntiMagicRules.COST.quietTicks - this.earlyTicks;
            return AstaSkillRules.hudK(start, 10.0, now);
         } else {
            return Double.NaN;
         }
      }

      public long burnoutTicks(long now) {
         return Math.max(0L, this.burnoutUntil - now);
      }

      public CloverAntiMagicRules.Meter spend(long now, int amount) {
         return this.spend(now, amount, 0);
      }

      public CloverAntiMagicRules.Meter shed(long now, int amount) {
         if (amount > 0 && this.burnoutTicks(now) <= 0L) {
            double next = AstaSkillRules.shedStrain(this.heatAt(now), amount, false);
            boolean cooling = now >= this.lastContact + CloverAntiMagicRules.COST.quietTicks - this.earlyTicks;
            return new CloverAntiMagicRules.Meter(
               next, cooling ? now - CloverAntiMagicRules.COST.quietTicks : this.lastContact, -1L, cooling ? 0 : this.earlyTicks
            );
         } else {
            return this;
         }
      }

      public CloverAntiMagicRules.Meter spend(long now, int amount, int nextEarlyTicks) {
         if (this.burnoutTicks(now) > 0L) {
            return this;
         } else {
            double next = Math.min((double)CloverAntiMagicRules.COST.capacity, this.heatAt(now) + amount);
            boolean burnout = next >= CloverAntiMagicRules.COST.capacity;
            return new CloverAntiMagicRules.Meter(
               next, now, burnout ? now + CloverAntiMagicRules.COST.burnoutTicks : -1L, burnout ? 0 : Math.max(0, nextEarlyTicks)
            );
         }
      }
   }

   private record Spell(String move, boolean heavy) {
   }

   public record Ward(double reach, double angle, double bottom, double top, double shell, double shellAngle, int beforeTicks, int afterTicks) {
   }
}
