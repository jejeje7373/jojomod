package com.blockclover.stats;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

public record PlayerStats(String race, String cls, String grimoire, int level, long xp, StatPoints trained, List<Integer> gatesCleared) {
   public static final String NO_GRIMOIRE = "none";
   public static final PlayerStats UNROLLED = new PlayerStats("", "", "none", 1, 0L, StatPoints.ZERO, List.of());
   public static final MapCodec<PlayerStats> CODEC = RecordCodecBuilder.mapCodec(
      instance -> instance.group(
            Codec.STRING.optionalFieldOf("race", "").forGetter(PlayerStats::race),
            Codec.STRING.optionalFieldOf("class", "").forGetter(PlayerStats::cls),
            Codec.STRING.optionalFieldOf("grimoire", "none").forGetter(PlayerStats::grimoire),
            Codec.INT.optionalFieldOf("level", 1).forGetter(PlayerStats::level),
            Codec.LONG.optionalFieldOf("xp", 0L).forGetter(PlayerStats::xp),
            StatPoints.CODEC.optionalFieldOf("trained", StatPoints.ZERO).forGetter(PlayerStats::trained),
            Codec.INT.listOf().optionalFieldOf("gates_cleared", List.of()).forGetter(PlayerStats::gatesCleared)
         )
         .apply(instance, PlayerStats::new)
   );
   public static final StreamCodec<RegistryFriendlyByteBuf, PlayerStats> STREAM_CODEC = StreamCodec.of(
      (buf, stats) -> {
         ByteBufCodecs.STRING_UTF8.encode(buf, stats.race);
         ByteBufCodecs.STRING_UTF8.encode(buf, stats.cls);
         ByteBufCodecs.STRING_UTF8.encode(buf, stats.grimoire);
         ByteBufCodecs.VAR_INT.encode(buf, stats.level);
         ByteBufCodecs.VAR_LONG.encode(buf, stats.xp);
         StatPoints.STREAM_CODEC.encode(buf, stats.trained);
         ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list(16)).encode(buf, stats.gatesCleared);
      },
      buf -> new PlayerStats(
         (String)ByteBufCodecs.STRING_UTF8.decode(buf),
         (String)ByteBufCodecs.STRING_UTF8.decode(buf),
         (String)ByteBufCodecs.STRING_UTF8.decode(buf),
         (Integer)ByteBufCodecs.VAR_INT.decode(buf),
         (Long)ByteBufCodecs.VAR_LONG.decode(buf),
         (StatPoints)StatPoints.STREAM_CODEC.decode(buf),
         (List<Integer>)ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list(16)).decode(buf)
      )
   );

   public PlayerStats(String race, String cls, String grimoire, int level, long xp, StatPoints trained, List<Integer> gatesCleared) {
      gatesCleared = List.copyOf(new TreeSet<>(gatesCleared));
      this.race = race;
      this.cls = cls;
      this.grimoire = grimoire;
      this.level = level;
      this.xp = xp;
      this.trained = trained;
      this.gatesCleared = gatesCleared;
   }

   public boolean rolled() {
      return !this.race.isEmpty();
   }

   public int spent() {
      return this.trained.sum();
   }

   public int unspent(StatsTable table) {
      return StatRules.pointsAvailable(table, this.level, StatRules.findClass(StatRules.findRace(table, this.race), this.cls)) - this.spent();
   }

   public boolean gateCleared(int gateLevel) {
      return this.gatesCleared.contains(gateLevel);
   }

   public PlayerStats withRoll(String newRace, String newCls) {
      return new PlayerStats(newRace, newCls, this.grimoire, this.level, this.xp, this.trained, this.gatesCleared);
   }

   public PlayerStats withGrimoire(String newGrimoire) {
      return new PlayerStats(this.race, this.cls, newGrimoire, this.level, this.xp, this.trained, this.gatesCleared);
   }

   public PlayerStats withProgress(int newLevel, long newXp) {
      return new PlayerStats(this.race, this.cls, this.grimoire, newLevel, newXp, this.trained, this.gatesCleared);
   }

   public PlayerStats withTrained(StatPoints newTrained) {
      return new PlayerStats(this.race, this.cls, this.grimoire, this.level, this.xp, newTrained, this.gatesCleared);
   }

   public PlayerStats withGate(int gateLevel, boolean cleared) {
      List<Integer> gates = new ArrayList<>(this.gatesCleared);
      gates.remove(Integer.valueOf(gateLevel));
      if (cleared) {
         gates.add(gateLevel);
      }

      return new PlayerStats(this.race, this.cls, this.grimoire, this.level, this.xp, this.trained, gates);
   }
}
