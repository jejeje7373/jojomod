package com.blockclover.combat;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import org.jspecify.annotations.Nullable;

public record FighterClaim(
   String kit, int level, Optional<UUID> ownerId, boolean spar, boolean over, String role, Optional<UUID> escortId, boolean killXp, String groupId
) {
   public static final FighterClaim NONE = new FighterClaim("", 0, Optional.empty(), false, false);
   public static final MapCodec<FighterClaim> CODEC = RecordCodecBuilder.mapCodec(
      i -> i.group(
            Codec.STRING.optionalFieldOf("kit", "").forGetter(FighterClaim::kit),
            Codec.INT.optionalFieldOf("level", 0).forGetter(FighterClaim::level),
            UUIDUtil.CODEC.optionalFieldOf("owner").forGetter(FighterClaim::ownerId),
            Codec.BOOL.optionalFieldOf("spar", false).forGetter(FighterClaim::spar),
            Codec.BOOL.optionalFieldOf("over", false).forGetter(FighterClaim::over),
            Codec.STRING.optionalFieldOf("role", "").forGetter(FighterClaim::role),
            UUIDUtil.CODEC.optionalFieldOf("escort").forGetter(FighterClaim::escortId),
            Codec.BOOL.optionalFieldOf("kill_xp", true).forGetter(FighterClaim::killXp),
            Codec.STRING.optionalFieldOf("group", "").forGetter(FighterClaim::groupId)
         )
         .apply(i, FighterClaim::new)
   );

   public FighterClaim(String kit, int level, Optional<UUID> ownerId, boolean spar, boolean over) {
      this(kit, level, ownerId, spar, over, "", Optional.empty(), true, "");
   }

   public FighterClaim(String kit, int level, Optional<UUID> ownerId, boolean spar, boolean over, String role, Optional<UUID> escortId, boolean killXp) {
      this(kit, level, ownerId, spar, over, role, escortId, killXp, "");
   }

   @Nullable
   public UUID owner() {
      return this.ownerId.orElse(null);
   }

   public boolean present() {
      return !this.kit.isEmpty();
   }

   FighterClaim ended() {
      return new FighterClaim(this.kit, this.level, this.ownerId, this.spar, true, this.role, this.escortId, this.killXp, this.groupId);
   }

   FighterClaim withGroup(@Nullable String nextGroupId) {
      return new FighterClaim(
         this.kit, this.level, this.ownerId, this.spar, this.over, this.role, this.escortId, this.killXp, nextGroupId == null ? "" : nextGroupId.trim()
      );
   }
}
