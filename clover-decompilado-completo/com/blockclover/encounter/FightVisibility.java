package com.blockclover.encounter;

import com.blockclover.combat.Combat;
import com.blockclover.party.Parties;
import java.util.Set;
import java.util.UUID;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.TraceableEntity;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class FightVisibility {
   public static final int OPEN = 0;
   public static final int ROSTER = 1;
   public static final int FOLLOWS = 2;
   static final FightVisibility.Claim PUBLIC = new FightVisibility.Claim(null, null, false, Set.of());
   private static final FightVisibility.Claim FOLLOW_ACTOR = new FightVisibility.Claim(null, null, true, Set.of());

   private FightVisibility() {
   }

   public static FightVisibility.Claim readClaim(Entity entity) {
      FightClaim explicit = (FightClaim)entity.getExistingDataOrNull(FightGroups.CLAIM);
      UUID owner = explicit == null ? Combat.claimOf(entity).owner() : explicit.owner().orElse(null);
      Vec3 center = explicit == null ? null : explicit.arena().orElse(null);
      boolean follows = explicit == null && (entity instanceof TraceableEntity || entity instanceof OwnableEntity);
      if (owner == null && center == null) {
         return follows ? FOLLOW_ACTOR : PUBLIC;
      } else {
         return new FightVisibility.Claim(owner, center, follows, explicit == null ? Set.of(owner) : explicit.members());
      }
   }

   static FightVisibility.Claim claim(Entity entity) {
      return entity.level() instanceof ServerLevel ? serverClaim(entity) : readClaim(entity);
   }

   static FightVisibility.Claim serverClaim(Entity entity) {
      return ((FightVisibility.ClaimField)entity).blockclover$claim(entity);
   }

   static boolean excludes(Entity source, ServerPlayer viewer) {
      long mask = ((FightVisibility.ClaimField)source).blockclover$rosterMask(source);
      return (mask & member(viewer).blockclover$rosterBit(viewer.getUUID())) == 0L;
   }

   static int serverKind(Entity entity) {
      return ((FightVisibility.ClaimField)entity).blockclover$claimKind(entity);
   }

   static FightVisibility.MemberFields member(ServerPlayer player) {
      return (FightVisibility.MemberFields)player;
   }

   static void updateParty(ServerPlayer player) {
      member(player).blockclover$setParty(Parties.partyId(player).orElse(null));
   }

   static boolean sameParty(ServerPlayer a, ServerPlayer b) {
      if (a.getUUID().equals(b.getUUID())) {
         return true;
      } else {
         UUID party = member(a).blockclover$party(a);
         return party != null && party.equals(member(b).blockclover$party(b));
      }
   }

   static boolean cooking(ServerPlayer player) {
      return member(player).blockclover$cooking();
   }

   static boolean scene(ServerPlayer player) {
      return member(player).blockclover$scene();
   }

   static boolean ghostPair(ServerPlayer viewer, ServerPlayer peer) {
      FightVisibility.MemberFields a = member(viewer);
      FightVisibility.MemberFields b = member(peer);
      if (a.blockclover$admittedBoss() == b.blockclover$admittedBoss()) {
         return false;
      } else {
         FightVisibility.Audience left = a.blockclover$audience();
         FightVisibility.Audience right = b.blockclover$audience();
         return left != null && !left.includes(peer) || right != null && !right.includes(viewer);
      }
   }

   public static final class Audience {
      private final Set<UUID> members;
      private final long mask;

      Audience(Set<UUID> members) {
         this.members = Set.copyOf(members);
         long bits = 0L;

         for (UUID id : members) {
            bits |= bit(id);
         }

         this.mask = bits;
      }

      public static long bit(UUID id) {
         return 1L << id.hashCode();
      }

      boolean includes(ServerPlayer player) {
         UUID id = player.getUUID();
         return this.includes(id, FightVisibility.member(player).blockclover$rosterBit(id));
      }

      boolean includes(UUID id, long bit) {
         return (this.mask & bit) != 0L && this.members.contains(id);
      }
   }

   public static final class Claim {
      @Nullable
      private final UUID owner;
      @Nullable
      private final Vec3 center;
      private final boolean followsActor;
      private final FightVisibility.Audience audience;

      private Claim(@Nullable UUID owner, @Nullable Vec3 center, boolean followsActor, Set<UUID> members) {
         this.owner = owner;
         this.center = center;
         this.followsActor = followsActor;
         this.audience = new FightVisibility.Audience(members);
      }

      @Nullable
      UUID owner() {
         return this.owner;
      }

      @Nullable
      Vec3 center() {
         return this.center;
      }

      boolean followsActor() {
         return this.followsActor;
      }

      Set<UUID> members() {
         return this.audience.members;
      }

      FightVisibility.Audience audience() {
         return this.audience;
      }

      boolean visibleTo(ServerPlayer viewer) {
         return this.owner == null || this.audience.includes(viewer);
      }

      public int kind() {
         return this.followsActor ? 2 : (this.owner == null ? 0 : 1);
      }

      public long rosterMask() {
         return this.kind() == 1 ? this.audience.mask : -1L;
      }
   }

   public interface ClaimField {
      FightVisibility.Claim blockclover$claim(Entity var1);

      int blockclover$claimKind(Entity var1);

      long blockclover$rosterMask(Entity var1);

      void blockclover$invalidateClaim();
   }

   public interface MemberFields {
      long blockclover$rosterBit(UUID var1);

      @Nullable
      UUID blockclover$party(ServerPlayer var1);

      void blockclover$setParty(@Nullable UUID var1);

      @Nullable
      Entity blockclover$admittedBoss();

      @Nullable
      FightVisibility.Audience blockclover$audience();

      @Nullable
      Set<Entity> blockclover$overlappingBosses();

      void blockclover$setAdmission(@Nullable Entity var1, @Nullable FightVisibility.Audience var2, @Nullable Set<Entity> var3);

      boolean blockclover$cooking();

      void blockclover$setCooking(boolean var1);

      boolean blockclover$scene();

      void blockclover$setScene(boolean var1);
   }
}
