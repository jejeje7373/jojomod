package com.blockclover.encounter;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.world.phys.Vec3;

public record FightClaim(Optional<UUID> owner, Optional<Vec3> arena, Set<UUID> members) {
   public static final FightClaim PUBLIC = new FightClaim(Optional.empty(), Optional.empty());
   public static final MapCodec<FightClaim> CODEC = RecordCodecBuilder.mapCodec(
      i -> i.group(
            UUIDUtil.CODEC.optionalFieldOf("owner").forGetter(FightClaim::owner),
            Vec3.CODEC.optionalFieldOf("arena").forGetter(FightClaim::arena),
            UUIDUtil.CODEC.listOf().xmap(Set::copyOf, List::copyOf).optionalFieldOf("members", Set.of()).forGetter(FightClaim::members)
         )
         .apply(i, FightClaim::new)
   );

   public FightClaim(Optional<UUID> owner, Optional<Vec3> arena, Set<UUID> members) {
      if (owner.isEmpty()) {
         members = Set.of();
         arena = Optional.empty();
      } else if (!members.contains(owner.get())) {
         HashSet<UUID> complete = new HashSet<>(members);
         complete.add(owner.get());
         members = Set.copyOf(complete);
      } else {
         members = Set.copyOf(members);
      }

      this.owner = owner;
      this.arena = arena;
      this.members = members;
   }

   public FightClaim(Optional<UUID> owner, Optional<Vec3> arena) {
      this(owner, arena, Set.of());
   }
}
