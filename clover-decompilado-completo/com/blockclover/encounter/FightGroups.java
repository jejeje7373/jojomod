package com.blockclover.encounter;

import com.blockclover.combat.Combat;
import com.blockclover.party.Parties;
import com.blockclover.quest.site.DrillProp;
import com.blockclover.quest.site.Spars;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.scaling.PartyLevel;
import com.blockclover.worldevent.EventBattle;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiPredicate;
import java.util.function.Supplier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.TraceableEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.NeoForge;
import org.jspecify.annotations.Nullable;

public final class FightGroups {
   static final Supplier<AttachmentType<FightClaim>> CLAIM = CloverAttachments.ATTACHMENT_TYPES
      .register("fight_claim", () -> AttachmentType.builder(() -> FightClaim.PUBLIC).serialize(FightClaim.CODEC).build());
   private static final ScopedValue<FightGroups.Roster> SPAWNING = ScopedValue.newInstance();
   private static final Map<UUID, Set<Entity>> SITE_ACTORS = new HashMap<>();
   private static final boolean NO_TRACKING_REINDEX = Boolean.parseBoolean(System.getenv("CLOVER_QA_NO_TRACKING_REINDEX"));
   private static int viewers;
   private static int cooks;

   private FightGroups() {
   }

   public static void register() {
      NeoForge.EVENT_BUS.addListener(event -> SITE_ACTORS.clear());
      FightCueOrigin.register();
      SoftWalls.register();
      FightArenas.register();
      FightProtection.register();
   }

   public static <T> T withRoster(UUID owner, Set<UUID> members, Supplier<T> spawn) {
      return (T)ScopedValue.where(SPAWNING, new FightGroups.Roster(owner, members)).call(spawn::get);
   }

   public static Set<UUID> roster(Entity actor) {
      return FightVisibility.claim(actor).members();
   }

   public static void trackingStarted(Entity entity) {
      if (!NO_TRACKING_REINDEX) {
         FightArenas.trackingStarted(entity);
      }
   }

   static void indexSiteActor(Entity actor, FightClaim old, FightClaim next) {
      if (actor instanceof Mob || actor instanceof DrillProp) {
         if (!old.members().equals(next.members())) {
            for (UUID id : old.members()) {
               Set<Entity> list = SITE_ACTORS.get(id);
               if (list != null && list.remove(actor) && list.isEmpty()) {
                  SITE_ACTORS.remove(id);
               }
            }

            for (UUID idx : next.members()) {
               SITE_ACTORS.computeIfAbsent(idx, ignored -> new LinkedHashSet<>()).add(actor);
            }
         }
      }
   }

   public static boolean hasSharedSiteActor(ServerPlayer player, BiPredicate<UUID, Entity> matches) {
      Set<Entity> actors = SITE_ACTORS.get(player.getUUID());
      if (actors == null) {
         return false;
      } else {
         for (Entity actor : actors) {
            UUID host = owner(actor);
            if (host != null
               && !host.equals(player.getUUID())
               && actor.isAlive()
               && !actor.isRemoved()
               && actor.level() == player.level()
               && matches.test(host, actor)) {
               return true;
            }
         }

         return false;
      }
   }

   public static void partyChanged(List<ServerPlayer> affected) {
      for (ServerPlayer member : affected) {
         FightVisibility.updateParty(member);
         PartyLevel.partyChanged(member);
      }
   }

   public static void partyChanged(ServerPlayer player) {
      partyChanged(Parties.members(player));
   }

   public static void claim(Entity npc, ServerPlayer owner) {
      setClaim(npc, owner.getUUID(), false);
   }

   public static void claimBoss(Entity npc, ServerPlayer owner) {
      setClaim(npc, owner.getUUID(), true);
   }

   public static Optional<Vec3> arenaCenter(Entity npc) {
      FightClaim claim = (FightClaim)npc.getExistingDataOrNull(CLAIM);
      return claim == null ? Optional.empty() : claim.arena();
   }

   @Nullable
   public static Vec3 admittedArenaCenter(ServerPlayer player) {
      return FightArenas.admittedCenter(player);
   }

   public static void releaseClaim(Entity npc) {
      if (npc.level() instanceof ServerLevel) {
         FightClaim old = (FightClaim)npc.getExistingDataOrNull(CLAIM);
         if (old != null && !old.owner().isEmpty()) {
            if (Combat.claimOf(npc).owner() == null) {
               npc.removeData(CLAIM);
            } else {
               npc.setData(CLAIM, FightClaim.PUBLIC);
            }

            FightArenas.replace(npc, old, FightClaim.PUBLIC);
            FightTracking.refresh(npc);
         }
      }
   }

   public static void restoreClaim(Entity npc, UUID owner, boolean boss) {
      withRoster(owner, Set.of(owner), () -> {
         setClaim(npc, owner, boss);
         return null;
      });
   }

   public static void setClaim(Entity npc, UUID owner, boolean boss) {
      if (npc.level() instanceof ServerLevel && !(npc instanceof ServerPlayer)) {
         FightClaim old = (FightClaim)npc.getData(CLAIM);
         boolean same = old.owner().filter(owner::equals).isPresent();
         Optional<Vec3> center = same ? old.arena() : Optional.empty();
         if (boss && center.isEmpty()) {
            center = Optional.of(npc.position());
         }

         Set<UUID> members;
         if (same) {
            members = old.members();
         } else if (SPAWNING.isBound() && SPAWNING.get().owner.equals(owner)) {
            members = SPAWNING.get().members;
         } else {
            members = Set.copyOf(Parties.roster(owner));
         }

         FightClaim next = new FightClaim(Optional.of(owner), center, members);
         if (!next.equals(old)) {
            npc.setData(CLAIM, next);
            if (npc.isAddedToLevel()) {
               FightArenas.replace(npc, old, next);
               FightTracking.refresh(npc);
            }
         }
      }
   }

   public static void setRoster(Entity npc, Set<UUID> members) {
      FightClaim old = (FightClaim)npc.getExistingDataOrNull(CLAIM);
      if (old != null && !old.owner().isEmpty() && !members.isEmpty()) {
         UUID owner = members.contains(old.owner().get()) ? old.owner().get() : Collections.min(members);
         FightClaim next = new FightClaim(Optional.of(owner), old.arena(), members);
         if (!next.equals(old)) {
            npc.setData(CLAIM, next);
            if (npc.isAddedToLevel()) {
               FightArenas.replace(npc, old, next);
               FightTracking.refresh(npc);
            }
         }
      }
   }

   public static void endBoss(Entity npc) {
      FightClaim old = (FightClaim)npc.getExistingDataOrNull(CLAIM);
      if (old != null && !old.arena().isEmpty()) {
         FightClaim next = new FightClaim(old.owner(), Optional.empty(), old.members());
         npc.setData(CLAIM, next);
         FightArenas.replace(npc, old, next);
      }
   }

   @Nullable
   static UUID owner(Entity entity) {
      return FightVisibility.claim(entity).owner();
   }

   private static Entity actor(Entity entity) {
      if (!FightVisibility.claim(entity).followsActor()) {
         return entity;
      } else {
         Entity owner = (Entity)(entity instanceof TraceableEntity t ? t.getOwner() : (entity instanceof OwnableEntity pet ? pet.getOwner() : null));
         return owner == null ? entity : owner;
      }
   }

   static void inheritEffect(Entity entity) {
      if (entity instanceof TraceableEntity traced && !entity.hasData(CLAIM)) {
         Entity source = traced.getOwner();
         if (source != null) {
            inheritClaim(entity, source);
         }
      }
   }

   public static void inheritClaim(Entity target, Entity source) {
      Entity scope = actor(source);
      if (scope instanceof ServerPlayer p && owner(scope) == null) {
         scope = FightVisibility.member(p).blockclover$admittedBoss();
         if (scope == null) {
            return;
         }
      }

      UUID id = owner(scope);
      if (id != null) {
         Set<UUID> members = roster(scope);
         withRoster(id, members, () -> {
            setClaim(target, id, false);
            return null;
         });
      }
   }

   public static boolean isPublic(Entity npc) {
      if (npc.level() instanceof ServerLevel) {
         int kind = FightVisibility.serverKind(npc);
         if (kind != 2) {
            return kind == 0;
         }
      }

      return owner(actor(npc)) == null;
   }

   public static UUID privateBucket(UUID owner) {
      return UUID.nameUUIDFromBytes(("blockclover:fight_group:" + owner).getBytes(StandardCharsets.UTF_8));
   }

   public static Optional<UUID> affiliation(Entity npc, ServerPlayer player) {
      FightVisibility.Claim claim = FightVisibility.claim(actor(npc));
      if (claim.owner() == null) {
         return Optional.ofNullable(FightVisibility.member(player).blockclover$party(player));
      } else {
         return claim.members().size() > 1 && claim.visibleTo(player) ? Optional.of(privateBucket(claim.owner())) : Optional.empty();
      }
   }

   public static boolean togetherAt(Entity npc, ServerPlayer a, ServerPlayer b) {
      FightVisibility.Claim claim = FightVisibility.claim(actor(npc));
      return claim.owner() == null ? FightVisibility.sameParty(a, b) : claim.visibleTo(a) && claim.visibleTo(b);
   }

   public static List<ServerPlayer> membersAt(Entity npc, ServerPlayer participant) {
      FightVisibility.Claim claim = FightVisibility.claim(actor(npc));
      if (claim.owner() == null) {
         return Parties.members(participant);
      } else {
         return !claim.visibleTo(participant)
            ? List.of()
            : claim.members().stream().<ServerPlayer>map(participant.level().getServer().getPlayerList()::getPlayer).filter(Objects::nonNull).toList();
      }
   }

   public static boolean ownedBy(Entity npc, ServerPlayer player) {
      return player.getUUID().equals(owner(npc));
   }

   public static boolean canInteract(Entity a, Entity b) {
      return sharesScope(a, b, true);
   }

   private static boolean excludedArenaOpponent(Entity player, Entity other) {
      if (!(player instanceof ServerPlayer p && other instanceof LivingEntity && !(other instanceof ServerPlayer))) {
         return false;
      } else {
         return other instanceof Mob mob && Spars.trialExcludes(p, mob) ? true : FightArenas.admitted(p) && owner(other) == null;
      }
   }

   private static boolean sharesScope(Entity a, Entity b, boolean combat) {
      if (a == b) {
         return true;
      } else if (a.level() != b.level()) {
         return false;
      } else if (!(a.level() instanceof ServerLevel level)) {
         return true;
      } else {
         a = actor(a);
         b = actor(b);
         if (!combat || !excludedArenaOpponent(a, b) && !excludedArenaOpponent(b, a)) {
            if (combat && a instanceof ServerPlayer p && b instanceof ServerPlayer q && (FightVisibility.cooking(p) || FightVisibility.cooking(q))) {
               return false;
            } else if (!(a instanceof ServerPlayer p && !insideBoss(p, b)) && !(b instanceof ServerPlayer q && !insideBoss(q, a))) {
               UUID left = owner(a);
               UUID right = owner(b);
               if (left == null && right == null) {
                  return !(a instanceof ServerPlayer px && b instanceof ServerPlayer qx && FightVisibility.ghostPair(px, qx));
               } else if (left == null) {
                  return a instanceof ServerPlayer px && FightVisibility.claim(b).visibleTo(px);
               } else if (right == null) {
                  return b instanceof ServerPlayer px && FightVisibility.claim(a).visibleTo(px);
               } else {
                  return !(a instanceof ServerPlayer px && !FightVisibility.claim(b).visibleTo(px))
                        && !(b instanceof ServerPlayer qx && !FightVisibility.claim(a).visibleTo(qx))
                     ? roster(a).equals(roster(b))
                     : false;
               }
            } else {
               return false;
            }
         } else {
            return false;
         }
      }
   }

   public static boolean shouldGhost(ServerPlayer viewer, Entity source) {
      return source instanceof ServerPlayer player
         && viewer != player
         && viewer.level() == player.level()
         && !FightVisibility.cooking(viewer)
         && (viewers == 0 || !FightVisibility.scene(viewer) && !FightVisibility.scene(player))
         && (
            FightVisibility.ghostPair(viewer, player)
               || FightVisibility.cooking(player) && !FightVisibility.cooking(viewer) && fightView(viewer, player) == FightGroups.PlayerView.FULL
         );
   }

   public static void setCooking(ServerPlayer player, boolean cooking) {
      FightVisibility.MemberFields member = FightVisibility.member(player);
      if (member.blockclover$cooking() != cooking) {
         member.blockclover$setCooking(cooking);
         cooks += cooking ? 1 : -1;
         FightTracking.refresh(player);
      }
   }

   public static void setScene(ServerPlayer player, boolean scene) {
      FightVisibility.MemberFields member = FightVisibility.member(player);
      if (member.blockclover$scene() != scene) {
         member.blockclover$setScene(scene);
         viewers += scene ? 1 : -1;
         FightTracking.refresh(player);
      }
   }

   static void resetCooks() {
      cooks = 0;
      viewers = 0;
   }

   public static FightGroups.PlayerView playerView(ServerPlayer viewer, ServerPlayer subject) {
      if (viewer == subject) {
         return FightGroups.PlayerView.FULL;
      } else if (viewer.level() != subject.level()) {
         return FightGroups.PlayerView.HIDDEN;
      } else if (FightVisibility.cooking(viewer)) {
         return FightGroups.PlayerView.HIDDEN;
      } else if (viewers <= 0 || !FightVisibility.scene(viewer) && !FightVisibility.scene(subject)) {
         FightGroups.PlayerView fight = fightView(viewer, subject);
         return fight == FightGroups.PlayerView.FULL && FightVisibility.cooking(subject) ? FightGroups.PlayerView.GHOST : fight;
      } else {
         return FightGroups.PlayerView.HIDDEN;
      }
   }

   private static FightGroups.PlayerView fightView(ServerPlayer viewer, ServerPlayer subject) {
      if (FightVisibility.serverClaim(viewer) == FightVisibility.PUBLIC && FightVisibility.serverClaim(subject) == FightVisibility.PUBLIC) {
         return FightVisibility.ghostPair(viewer, subject) ? FightGroups.PlayerView.GHOST : FightGroups.PlayerView.FULL;
      } else if (sharesScope(viewer, subject, false)) {
         return FightGroups.PlayerView.FULL;
      } else {
         return FightVisibility.ghostPair(viewer, subject) ? FightGroups.PlayerView.GHOST : FightGroups.PlayerView.HIDDEN;
      }
   }

   public static boolean canTrack(ServerPlayer viewer, Entity source) {
      if (source instanceof ServerPlayer peer) {
         return playerView(viewer, peer) == FightGroups.PlayerView.FULL;
      } else if (viewer.level() != source.level()) {
         return false;
      } else if (cooks > 0
         && (FightVisibility.cooking(viewer) || source instanceof TraceableEntity || source instanceof OwnableEntity)
         && actor(source) instanceof ServerPlayer owner
         && owner != viewer
         && (FightVisibility.cooking(viewer) || FightVisibility.cooking(owner))) {
         return false;
      } else if (viewers > 0
         && (source instanceof TraceableEntity || source instanceof OwnableEntity)
         && actor(source) instanceof ServerPlayer owner
         && owner != viewer
         && (FightVisibility.scene(viewer) || FightVisibility.scene(owner))) {
         return false;
      } else if (FightVisibility.excludes(source, viewer)) {
         return false;
      } else {
         FightVisibility.Claim subject = FightVisibility.serverClaim(source);
         if (!subject.followsActor()) {
            if (!subject.visibleTo(viewer)) {
               return false;
            }

            if (FightVisibility.serverClaim(viewer) == FightVisibility.PUBLIC) {
               return insideBoss(viewer, source, subject.center());
            }
         }

         return sharesScope(viewer, source, false);
      }
   }

   public static boolean alliedInArena(ServerPlayer a, ServerPlayer b) {
      return a.level() == b.level() && (inPrivateArena(a) || inPrivateArena(b)) && !shouldGhost(a, b);
   }

   public static boolean inPrivateArena(ServerPlayer player) {
      return FightArenas.admitted(player);
   }

   public static boolean canReceive(ServerPlayer viewer, Entity source) {
      return sharesScope(viewer, source, false);
   }

   public static List<ServerPlayer> participants(Entity npc) {
      if (npc.level() instanceof ServerLevel level) {
         List<ServerPlayer> volunteers = EventBattle.localParticipants(npc);
         if (volunteers != null) {
            return volunteers;
         } else {
            UUID id = owner(npc);
            return id == null
               ? level.getEntitiesOfClass(ServerPlayer.class, npc.getBoundingBox().inflate(48.0), p -> present(npc, p))
               : roster(npc).stream().<ServerPlayer>map(level.getServer().getPlayerList()::getPlayer).filter(p -> p != null && present(npc, p)).toList();
         }
      } else {
         return List.of();
      }
   }

   private static boolean present(Entity npc, ServerPlayer player) {
      return player.level() == npc.level() && player.isAlive() && !player.isSpectator() && npc.distanceToSqr(player) <= 2304.0 && insideBoss(player, npc);
   }

   private static boolean insideBoss(ServerPlayer player, Entity actor) {
      return insideBoss(player, actor, FightVisibility.serverClaim(actor).center());
   }

   private static boolean insideBoss(ServerPlayer player, Entity actor, @Nullable Vec3 center) {
      if (center == null) {
         return true;
      } else if (player.isAlive() && !player.isSpectator()) {
         double dx = player.getX() - center.x;
         double dy = player.getY() - center.y;
         double dz = player.getZ() - center.z;
         return ArenaRules.inside(dx, dy, dz, false) ? true : ArenaRules.inside(dx, dy, dz, true) && FightArenas.admitted(player, actor);
      } else {
         return false;
      }
   }

   public static enum PlayerView {
      FULL,
      GHOST,
      HIDDEN;
   }

   private record Roster(UUID owner, Set<UUID> members) {
   }
}
