package com.blockclover.relic;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;

public record RelicRun(
   String runId,
   String dungeonId,
   RelicRun.Kind kind,
   Set<UUID> members,
   Set<UUID> alive,
   Map<UUID, Long> away,
   Set<UUID> dead,
   long startedEpochMs,
   RelicRun.State state
) {
   private static final Codec<Set<UUID>> UUIDS = UUIDUtil.CODEC.listOf().xmap(Set::copyOf, List::copyOf);
   public static final Codec<RelicRun> CODEC = RecordCodecBuilder.create(
      i -> i.group(
            Codec.STRING.fieldOf("id").forGetter(RelicRun::runId),
            Codec.STRING.fieldOf("dungeon").forGetter(RelicRun::dungeonId),
            RelicCodecs.enumCodec(RelicRun.Kind.class).fieldOf("kind").forGetter(RelicRun::kind),
            UUIDS.optionalFieldOf("members", Set.of()).forGetter(RelicRun::members),
            UUIDS.optionalFieldOf("alive", Set.of()).forGetter(RelicRun::alive),
            Codec.unboundedMap(UUIDUtil.STRING_CODEC, Codec.LONG).optionalFieldOf("away", Map.of()).forGetter(RelicRun::away),
            UUIDS.optionalFieldOf("dead", Set.of()).forGetter(RelicRun::dead),
            Codec.LONG.fieldOf("started").forGetter(RelicRun::startedEpochMs),
            RelicCodecs.enumCodec(RelicRun.State.class).fieldOf("state").forGetter(RelicRun::state)
         )
         .apply(i, RelicRun::new)
   );

   public RelicRun(
      String runId,
      String dungeonId,
      RelicRun.Kind kind,
      Set<UUID> members,
      Set<UUID> alive,
      Map<UUID, Long> away,
      Set<UUID> dead,
      long startedEpochMs,
      RelicRun.State state
   ) {
      members = Set.copyOf(members);
      alive = Set.copyOf(alive);
      away = Map.copyOf(away);
      dead = Set.copyOf(dead);
      this.runId = runId;
      this.dungeonId = dungeonId;
      this.kind = kind;
      this.members = members;
      this.alive = alive;
      this.away = away;
      this.dead = dead;
      this.startedEpochMs = startedEpochMs;
      this.state = state;
   }

   public boolean running() {
      return this.state == RelicRun.State.RUNNING;
   }

   RelicRun with(Set<UUID> members, Set<UUID> alive, Map<UUID, Long> away, Set<UUID> dead, RelicRun.State state) {
      return new RelicRun(this.runId, this.dungeonId, this.kind, members, alive, away, dead, this.startedEpochMs, state);
   }

   public static enum Kind {
      TOME,
      HIDEOUT;
   }

   public static enum State {
      RUNNING,
      WON,
      FAILED;
   }
}
