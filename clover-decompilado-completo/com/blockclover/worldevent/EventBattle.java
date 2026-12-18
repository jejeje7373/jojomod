package com.blockclover.worldevent;

import com.blockclover.combat.CloverLotusCombat;
import com.blockclover.combat.CloverTaskLock;
import com.blockclover.combat.Combat;
import com.blockclover.combat.FighterKits;
import com.blockclover.combat.Strike;
import com.blockclover.combat.Tells;
import com.blockclover.encounter.FightGroups;
import com.blockclover.npc.CloverPerson;
import com.blockclover.quest.site.DrillProp;
import com.blockclover.quest.site.QuestSites;
import com.blockclover.quest.site.SiteGround;
import com.blockclover.scaling.PartyLevel;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.Map.Entry;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.EntityInteract;
import org.jspecify.annotations.Nullable;

public final class EventBattle {
   private static final Map<ServerLevel, EventBattle> ACTIVE = new HashMap<>();
   private static final String ACTOR_TAG = "blockclover.world_event";
   private final ServerLevel level;
   private final UUID id;
   private final String kind;
   private final int radius;
   private List<Vec3> open;
   private List<Vec3> ready;
   private List<Vec3> front;
   private Set<Vec3> previous = Set.of();
   private final Set<Vec3> fought = new HashSet<>();
   private final Map<UUID, Vec3> origins = new HashMap<>();
   private final Map<UUID, Integer> unattended = new HashMap<>();
   private final Map<Vec3, Integer> lanes = new HashMap<>();
   private final Map<Vec3, Integer> retryAt = new HashMap<>();
   private final Map<UUID, List<ServerPlayer>> locals = new HashMap<>();
   private final Map<Vec3, List<ServerPlayer>> staffed = new HashMap<>();
   private final Map<Vec3, Integer> groundGroups = new LinkedHashMap<>();
   private final Map<Vec3, Integer> groundRanks = new HashMap<>();
   private final Map<UUID, Integer> groundSlots = new HashMap<>();
   private final Map<Vec3, Integer> blocked = new HashMap<>();
   private int cursor;
   private final boolean raid;
   private List<RaidFormation.Seat> formation = List.of();
   private final Map<UUID, RaidFormation.Seat> seats = new HashMap<>();
   private final Set<Vec3> fallback = new HashSet<>();
   private final EventBattleRules rules;
   private final Map<UUID, Mob> fighters = new LinkedHashMap<>();
   private final List<LivingEntity> fallen = new ArrayList<>();
   private final Map<Integer, DrillProp> props = new HashMap<>();
   private final Set<Integer> collected = new HashSet<>();
   private final Map<UUID, ServerPlayer> joined = new LinkedHashMap<>();
   private final Set<UUID> helpers = new HashSet<>();
   private final Set<UUID> mapHelpers = new HashSet<>();
   private final Map<UUID, Long> wounds = new HashMap<>();
   private final Set<UUID> claimedMap = new HashSet<>();
   private final Map<UUID, Long> lastWard = new HashMap<>();
   private int age;
   private int siteProbe;
   @Nullable
   private UUID finalFighter;
   private int rank = 1;
   private boolean closed;

   public EventBattle(ServerLevel level, UUID id, String kind, Vec3 center) {
      this(level, id, kind, List.of(center));
   }

   EventBattle(ServerLevel level, UUID id, String kind, List<Vec3> posts) {
      this.level = level;
      this.id = id;
      this.kind = kind;
      this.raid = kind.equals("witch_raid");
      this.radius = EventFronts.radius(kind);
      this.open = this.ready = this.front = posts;
      this.rules = new EventBattleRules(kind);
      if (!level.getServer().isDedicatedServer()) {
         throw new IllegalStateException("World events require a dedicated server");
      } else if (ACTIVE.putIfAbsent(level, this) != null) {
         throw new IllegalStateException("World event already active");
      }
   }

   public static void register() {
      NeoForge.EVENT_BUS.addListener(EventBattle::damaged);
      NeoForge.EVENT_BUS.addListener(EventBattle::died);
      NeoForge.EVENT_BUS.addListener(EventBattle::clicked);
      NeoForge.EVENT_BUS.addListener(EventBattle::rejectOrphan);
      NeoForge.EVENT_BUS.addListener(ignored -> {
         for (EventBattle battle : List.copyOf(ACTIVE.values())) {
            battle.close();
         }
      });
   }

   private static void rejectOrphan(EntityJoinLevelEvent event) {
      if (event.loadedFromDisk() && event.getLevel() instanceof ServerLevel level) {
         Entity entity = event.getEntity();
         if (entity.entityTags().contains("blockclover.world_event")) {
            EventBattle active = ACTIVE.get(level);
            if (active == null || !active.fighters.containsKey(entity.getUUID())) {
               event.setCanceled(true);
               entity.discard();
            }
         }
      }
   }

   public EventBattleRules.View view() {
      return this.rules.view();
   }

   public Set<UUID> contributors() {
      HashSet<UUID> result = new HashSet<>(this.helpers);

      for (UUID id : this.mapHelpers) {
         if (this.joined.containsKey(id)) {
            result.add(id);
         }
      }

      return Set.copyOf(result);
   }

   public void leave(UUID player) {
      this.joined.remove(player);
      this.helpers.remove(player);
      this.mapHelpers.remove(player);
   }

   public boolean inRecentCombat(UUID player) {
      return !this.closed && !this.rules.finished() && this.wounds.getOrDefault(player, -1000L) + 200L >= this.level.getGameTime();
   }

   public List<Mob> actors() {
      return List.copyOf(this.fighters.values());
   }

   public List<DrillProp> objectives() {
      return List.copyOf(this.props.values());
   }

   void posts(List<Vec3> available, List<Vec3> loaded) {
      this.open = available;
      this.ready = loaded;
      this.front = EventFronts.nextWave(this.open, this.previous);
   }

   boolean available(Vec3 post) {
      return this.ready.contains(post);
   }

   List<Vec3> route(Vec3 home) {
      return RaidFormation.patrolStops(home, this.open, this.formation);
   }

   boolean nearFlight(Vec3 at) {
      if (!this.kind.equals("witch_raid")) {
         return false;
      } else {
         for (Mob mob : this.fighters.values()) {
            if (mob.distanceToSqr(at) <= 1024.0 && mob instanceof CloverPerson p && p.brain() instanceof WitchRaiderBrain brain && brain.inTransit()) {
               return true;
            }
         }

         return false;
      }
   }

   List<Vec3> markers() {
      if (this.rules.view().phase().equals("salvage")) {
         List<Vec3> drops = EventFronts.sacks(this.open);
         ArrayList<Vec3> markers = new ArrayList<>();

         for (int i = 0; i < drops.size(); i++) {
            if (!this.collected.contains(i) && !markers.contains(drops.get(i))) {
               markers.add(drops.get(i));
            }
         }

         return markers;
      } else {
         if (this.raid && !this.formation.isEmpty()) {
            LinkedHashSet<Vec3> groups = new LinkedHashSet<>();
            int local = 0;

            for (RaidFormation.Seat seat : this.seats.values()) {
               if (!seat.overhead()) {
                  groups.add(seat.home());
                  local++;
               }
            }

            if (local < this.rules.remaining()) {
               for (RaidFormation.Seat seatx : this.formation) {
                  if (!seatx.overhead()) {
                     groups.add(seatx.home());
                  }
               }
            }

            if (!groups.isEmpty()) {
               return List.copyOf(groups);
            }
         }

         if (!this.raid && this.rules.fighting() && !this.groundGroups.isEmpty() && this.fighters.size() < this.rules.remaining()) {
            LinkedHashSet<Vec3> groups = new LinkedHashSet<>(this.groundGroups.keySet());
            groups.addAll(this.origins.values());
            return List.copyOf(groups);
         } else {
            return !this.fighters.isEmpty()
                  && this.fighters.size() >= Math.min(this.rules.remaining(), EventBattleRules.liveCap(this.kind, this.joined.size()))
               ? this.fighters.values().stream().map(this::post).distinct().toList()
               : this.front;
         }
      }
   }

   private Vec3 post(Mob mob) {
      return mob instanceof CloverPerson p && p.brain() instanceof WitchRaiderBrain flight ? flight.currentPost() : this.origins.get(mob.getUUID());
   }

   boolean canCast(CloverPerson caster) {
      Vec3 home = this.origins.get(caster.getUUID());
      if (home == null) {
         return false;
      } else {
         int casting = 0;

         for (Mob other : this.fighters.values()) {
            if (other != caster
               && home.equals(this.origins.get(other.getUUID()))
               && other instanceof CloverPerson p
               && p.brain() instanceof WitchRaiderBrain brain
               && brain.casting()) {
               if (++casting >= 2) {
                  return false;
               }
            }
         }

         return true;
      }
   }

   public void tick(List<ServerPlayer> eligibleLocal) {
      int tick = this.age++;
      if (!this.closed && !this.rules.finished()) {
         if (tick % 20 != 0) {
            if (this.raid && tick % 5 == 0 && this.rules.fighting()) {
               this.deployRaid();
            }

            if (!this.raid && tick % 4 == 0 && this.rules.fighting()) {
               this.deployGround();
            }
         } else {
            this.joined.clear();
            this.staffed.clear();
            this.groundGroups.clear();

            for (ServerPlayer player : eligibleLocal) {
               if (this.present(player)) {
                  this.joined.put(player.getUUID(), player);
                  if (!this.ready.isEmpty()) {
                     Vec3 nearest = EventFronts.nearest(this.ready, player.position());
                     if (player.distanceToSqr(nearest) <= this.radius * this.radius) {
                        this.staffed.computeIfAbsent(nearest, k -> new ArrayList<>()).add(player);
                     }
                  }
               }
            }

            this.fallen.removeIf(Entity::isRemoved);
            this.locals.clear();

            for (Mob mob : this.fighters.values()) {
               ArrayList<ServerPlayer> players = new ArrayList<>();

               for (ServerPlayer p : this.joined.values()) {
                  if (p.distanceToSqr(mob) <= 3136.0) {
                     players.add(p);
                  }
               }

               this.locals.put(mob.getUUID(), players);
            }

            this.fighters.values().removeIf(mob -> {
               WitchRaiderBrain flightx = mob instanceof CloverPerson px && px.brain() instanceof WitchRaiderBrain brain ? brain : null;
               boolean flying = flightx != null && flightx.inTransit();
               Vec3 homex = this.post(mob);
               boolean present = mob.isAlive() && !mob.isRemoved() && this.level.isPositionEntityTicking(mob.blockPosition());
               boolean within = flying || this.available(homex) && mob.distanceToSqr(homex) <= 1936.0;
               if (!this.attended(this.origins.get(mob.getUUID())) && !this.attended(homex) && this.locals.get(mob.getUUID()).isEmpty()) {
                  this.unattended.merge(mob.getUUID(), 1, Integer::sum);
               } else {
                  this.unattended.remove(mob.getUUID());
               }

               if (present && within && (flightx == null || !flightx.missedLanding()) && this.unattended.getOrDefault(mob.getUUID(), 0) < 15) {
                  return false;
               } else {
                  if (mob.getUUID().equals(this.finalFighter)) {
                     this.finalFighter = null;
                  }

                  this.forget(mob);
                  if (!mob.isRemoved()) {
                     Tells.drop(mob);
                     FighterKits.yieldFight(mob);
                     mob.discard();
                  }

                  return true;
               }
            });
            int wave = this.rules.view().wave();
            int defenders = 0;
            boolean breach = false;

            for (Vec3 home : this.front) {
               if (this.attended(home)) {
                  boolean guarded = this.joined.values().stream().anyMatch(px -> this.atPoint(px.position(), home));
                  if (guarded) {
                     defenders++;
                  } else if (this.fighters.values().stream().anyMatch(m -> this.atPoint(m.position(), home))) {
                     breach = true;
                  }
               }
            }

            int demand = this.raid ? 0 : this.staffed.values().stream().mapToInt(px -> GroundFormation.size(px.size())).sum();
            this.rules.second(this.joined.size(), breach ? 0 : defenders, breach ? 1 : 0, demand);
            if (!this.joined.isEmpty() && !this.rules.finished()) {
               if (this.rules.view().wave() != wave) {
                  this.previous = Set.copyOf(this.fought);
                  this.fought.clear();
                  this.front = EventFronts.nextWave(this.open, this.previous);
                  this.finalFighter = null;
                  this.groundRanks.clear();
                  if (this.raid) {
                     this.rank = this.rankFor(this.joined.values());
                  }
               }

               this.updateObjectives();
               if (this.raid) {
                  this.formation = RaidFormation.plan(this.front, this.staffed.keySet(), this.rules.view().wave());
                  if (this.rules.fighting()) {
                     this.deployRaid();
                  }
               } else if (this.rules.fighting()) {
                  List<Vec3> posts = this.front.stream().filter(this::attended).toList();
                  int[] sizes = GroundFormation.allocate(
                     posts.stream().mapToInt(px -> this.staffed.get(px).size()).toArray(), this.rules.view().wave(), this.rules.view().progress()
                  );

                  for (int i = 0; i < sizes.length; i++) {
                     if (sizes[i] > 0) {
                        this.groundGroups.put(posts.get(i), sizes[i]);
                     }
                  }

                  this.deployGround();
               }

               for (Mob fighter : this.fighters.values()) {
                  if (!(fighter instanceof CloverPerson person && person.brain() instanceof WitchRaiderBrain flight && !flight.grounded())) {
                     Vec3 homex = this.post(fighter);
                     if (!FighterKits.isEngaged(fighter) && !this.atPoint(fighter.position(), homex)) {
                        fighter.getNavigation().moveTo(homex.x, homex.y, homex.z, 1.0);
                     }
                  }
               }
            } else {
               this.formation = List.of();
            }
         }
      }
   }

   private void forget(Mob mob) {
      this.groundSlots.remove(mob.getUUID());
      this.seats.remove(mob.getUUID());
      this.origins.remove(mob.getUUID());
      this.unattended.remove(mob.getUUID());
      this.locals.remove(mob.getUUID());
   }

   private boolean attended(Vec3 home) {
      return this.staffed.containsKey(home);
   }

   private boolean inArea(Vec3 at) {
      return EventFronts.within(this.ready, at, this.radius) || this.nearFlight(at);
   }

   private boolean present(ServerPlayer player) {
      return player.level() == this.level
         && WorldEvents.eligible(player)
         && !player.isCreative()
         && !player.isRemoved()
         && !CloverTaskLock.sceneActive(player)
         && this.inArea(player.position());
   }

   private boolean eligible(Entity entity) {
      return !this.rules.finished() && entity instanceof ServerPlayer player && this.joined.containsKey(player.getUUID()) && this.present(player);
   }

   private boolean atPoint(Vec3 at, Vec3 home) {
      return Math.abs(at.y - home.y) <= 4.0 && at.subtract(home).horizontalDistanceSqr() <= 49.0;
   }

   private boolean visible(LivingEntity from, LivingEntity to) {
      BlockPos a = from.blockPosition();
      BlockPos b = to.blockPosition();
      return this.level.hasChunksAt(Math.min(a.getX(), b.getX()), Math.min(a.getZ(), b.getZ()), Math.max(a.getX(), b.getX()), Math.max(a.getZ(), b.getZ()))
         && from.hasLineOfSight(to);
   }

   @Nullable
   ServerPlayer target(int sequence, LivingEntity caster) {
      List<ServerPlayer> volunteers = this.volunteers(caster)
         .stream()
         .filter(p -> p.distanceToSqr(caster) <= 784.0 && this.visible(caster, p) && Combat.canHarm(caster, p) && CloverLotusCombat.canTarget(caster, p))
         .toList();
      return volunteers.isEmpty() ? null : volunteers.get(Math.floorMod(sequence, volunteers.size()));
   }

   public static boolean interruptCast(LivingEntity caster) {
      if (caster instanceof CloverPerson person && person.brain() instanceof WitchRaiderBrain flight && flight.casting() && !flight.launched()) {
         flight.interrupt();
         return true;
      } else {
         return false;
      }
   }

   public static boolean hasLaunchedSpell(LivingEntity caster) {
      return caster instanceof CloverPerson person && person.brain() instanceof WitchRaiderBrain flight && flight.launched();
   }

   List<ServerPlayer> volunteers(Entity caster) {
      return this.locals.getOrDefault(caster.getUUID(), List.of()).stream().filter(p -> p.distanceToSqr(caster) <= 2304.0 && this.eligible(p)).toList();
   }

   private int rankFor(Collection<ServerPlayer> group) {
      List<Integer> levels = group.stream().map(PartyLevel::effective).sorted().toList();
      return Math.clamp((long)(levels.get((levels.size() - 1) / 2) + (levels.size() >= 10 ? 1 : 0) + (this.rules.view().wave() - 1) / 2), 1, 20);
   }

   private void deployGround() {
      if (!this.groundGroups.isEmpty() && this.fighters.size() < Math.min(this.rules.remaining(), 10)) {
         this.retryAt.values().removeIf(at -> at <= this.age);
         HashMap<Vec3, Integer> counts = new HashMap<>();

         for (Vec3 home : this.origins.values()) {
            counts.merge(home, 1, Integer::sum);
         }

         List<Vec3> covered = this.groundGroups
            .keySet()
            .stream()
            .filter(this::available)
            .filter(p -> !this.retryAt.containsKey(p) && counts.getOrDefault(p, 0) < this.groundGroups.get(p))
            .toList();
         if (!covered.isEmpty()) {
            Vec3 center = EventFronts.deploy(covered, counts, this.cursor++);
            int occupied = 0;

            for (Entry<UUID, Integer> entry : this.groundSlots.entrySet()) {
               if (center.equals(this.origins.get(entry.getKey()))) {
                  occupied |= 1 << entry.getValue();
               }
            }

            int slot = Integer.numberOfTrailingZeros(~occupied);
            EventSite site = WorldEvents.groundAt(center);
            int tries = this.blocked.getOrDefault(center, 0);
            int bearing = site == null ? 0 : site.bearing();
            GroundFormation.Offset offset = GroundFormation.approach(bearing + 137 * tries, slot, site != null && site.narrow());
            Vec3 raw = center.add(offset.x(), 0.0, offset.z());
            if (this.spawn(center, null, slot, raw, (float)Math.toDegrees(Math.atan2(offset.x(), -offset.z())))) {
               this.blocked.remove(center);
            } else {
               this.blocked.merge(center, 1, Integer::sum);
               this.retryAt.put(center, this.age + 12);
            }
         }
      }
   }

   private void deployRaid() {
      this.retryAt.values().removeIf(at -> at <= this.age);
      RaidFormation.Seat seat = RaidFormation.next(this.formation, this.seats.values(), this.rules.remaining(), this.retryAt.keySet());
      if (seat != null) {
         Vec3 center = seat.home();
         double angle = Math.floorMod(this.id.hashCode() + this.siteProbe++ * 137, 360) * Math.PI / 180.0;
         Vec3 raw = !this.fallback.remove(center)
            ? WitchRoute.approach(center, seat.slot(), seat.overhead())
            : center.add(Math.cos(angle) * 14.0, 0.0, Math.sin(angle) * 14.0);
         if (!this.available(center) || !this.spawn(center, seat, -1, raw, (float)Math.toDegrees(-angle))) {
            this.fallback.add(center);
            this.retryAt.put(center, this.age + 15);
         }
      }
   }

   private boolean spawn(Vec3 center, @Nullable RaidFormation.Seat seat, int slot, Vec3 raw, float yaw) {
      if (!this.level.isPositionEntityTicking(BlockPos.containing(raw))) {
         return false;
      } else {
         List<ServerPlayer> party = this.staffed.get(center);
         int levelRank = this.raid ? this.rank : this.groundRanks.computeIfAbsent(center, k -> this.rankFor(party));
         int kitSlot = this.raid ? 0 : this.rules.groundKitSlot(slot, this.fighters.size(), this.finalFighter != null);
         String kit = this.rules.kit(kitSlot, levelRank);
         ServerPlayer target = party.stream()
            .filter(p -> this.joined.containsKey(p.getUUID()) && p.distanceToSqr(center) <= this.radius * this.radius && this.present(p))
            .min(Comparator.comparingDouble(p -> p.distanceToSqr(raw)))
            .orElse(null);
         if (target == null) {
            return false;
         } else {
            Vec3 ground = SiteGround.nearReachable(this.level, raw, 2, FighterKits.dimensions(kit), center, target.position());
            if (ground == null || !this.level.isPositionEntityTicking(BlockPos.containing(ground))) {
               return false;
            } else if (!this.raid && this.fighters.values().stream().anyMatch(m -> m.distanceToSqr(ground) < 2.25)) {
               return false;
            } else {
               Component name = this.raid ? Component.translatable("worldevent.blockclover.actor.witch") : null;
               Mob mob = FighterKits.spawnEncounter(
                  this.level, kit, levelRank, ground, yaw, null, this.raid ? "world_event_witch" : "world_event", name, false, null
               );
               if (mob == null) {
                  return false;
               } else if (FightGroups.isPublic(mob) && (!this.raid || mob instanceof CloverPerson)) {
                  mob.addTag("blockclover.world_event");
                  this.fighters.put(mob.getUUID(), mob);
                  this.origins.put(mob.getUUID(), center);
                  this.locals.put(mob.getUUID(), this.joined.values().stream().filter(p -> p.distanceToSqr(mob) <= 3136.0).toList());
                  if (!this.raid && kitSlot == this.rules.view().goal() - 1) {
                     this.finalFighter = mob.getUUID();
                  }

                  FighterKits.setGroup(mob, "world_event_" + this.id);
                  FighterKits.setHome(mob, center);
                  if (seat != null && mob instanceof CloverPerson person) {
                     this.seats.put(mob.getUUID(), seat);
                     int ordinal = this.lanes.merge(center, 1, Integer::sum) - 1;
                     int lane = 2 * Math.floorMod(this.id.hashCode() + this.open.indexOf(center) * 17 + ordinal, 1024) + (seat.thread() ? 1 : 0);
                     WitchRaiderBrain.attach(this, person, center, lane, seat.slot(), seat.overhead());
                  } else {
                     this.groundSlots.put(mob.getUUID(), slot);
                     if (mob.distanceToSqr(target) <= 1024.0 && this.visible(mob, target)) {
                        FighterKits.engage(mob, target);
                     }
                  }

                  return true;
               } else {
                  mob.discard();
                  return false;
               }
            }
         }
      }
   }

   private void updateObjectives() {
      boolean salvage = this.rules.view().phase().equals("salvage");
      if (salvage || this.kind.equals("witch_raid") || this.kind.equals("hold_point")) {
         List<Vec3> posts = salvage ? EventFronts.sacks(this.open) : this.front;
         this.props.entrySet().removeIf(entry -> {
            int slotx = entry.getKey();
            DrillProp prop = entry.getValue();
            if (slotx < posts.size() && this.available(posts.get(slotx)) && !prop.isRemoved() && prop.distanceToSqr(posts.get(slotx)) < 81.0) {
               return false;
            } else {
               prop.discard();
               return true;
            }
         });

         for (int slot = 0; slot < posts.size(); slot++) {
            Vec3 home = posts.get(slot);
            if (this.available(home) && !this.props.containsKey(slot) && !this.collected.contains(slot)) {
               if (salvage) {
                  double angle = slot * Math.PI * 2.0 / 3.0;
                  Vec3 at = this.open.size() < 3 ? home.add(Math.cos(angle) * 4.0, 0.0, Math.sin(angle) * 4.0) : home;
                  this.ensureProp(slot, DrillProp.Kind.GRAIN_SACK, at, home, EventPropMark.GRAIN_SACK);
               } else {
                  this.ensureProp(slot, DrillProp.Kind.SCOUT_MAP, home, home, this.raid ? EventPropMark.WARD_MAP : EventPropMark.FIELD_MAP);
               }
            }
         }
      }
   }

   private void ensureProp(int slot, DrillProp.Kind type, Vec3 at, Vec3 home, EventPropMark mark) {
      if (this.level.isPositionEntityTicking(BlockPos.containing(at))) {
         Vec3 ground = SiteGround.nearReachable(this.level, at, 2, ((EntityType)QuestSites.PROPS.get(type).get()).getDimensions(), home, null);
         if (ground != null && this.level.isPositionEntityTicking(BlockPos.containing(ground))) {
            DrillProp prop = new DrillProp((EntityType<? extends DrillProp>)QuestSites.PROPS.get(type).get(), this.level);
            prop.snapTo(ground.x, ground.y, ground.z, 0.0F, 0.0F);
            prop.setEventMark(mark);
            if (this.level.addFreshEntity(prop)) {
               this.props.put(slot, prop);
            }
         }
      }
   }

   public static boolean allows(@Nullable Entity attacker, LivingEntity victim) {
      if (!(victim.level() instanceof ServerLevel level)) {
         return true;
      } else {
         EventBattle var5 = ACTIVE.get(level);
         if (attacker instanceof Mob mob && mob.entityTags().contains("blockclover.world_event")) {
            return var5 != null && var5.fighters.containsKey(mob.getUUID()) && var5.eligible(victim);
         } else if (var5 == null) {
            return true;
         } else {
            return var5.fighters.containsKey(victim.getUUID()) && attacker != null ? var5.eligible(attacker) : true;
         }
      }
   }

   @Nullable
   public static List<ServerPlayer> localParticipants(Entity mob) {
      if (!(mob.level() instanceof ServerLevel level)) {
         return null;
      } else {
         EventBattle b = ACTIVE.get(level);
         return b != null && b.fighters.containsKey(mob.getUUID()) ? b.volunteers(mob) : null;
      }
   }

   private static void damaged(Post event) {
      if (event.getEntity().level() instanceof ServerLevel level && !(event.getHealthDamage() <= 0.0F)) {
         EventBattle b = ACTIVE.get(level);
         Entity by = event.getSource().getEntity();
         if (b != null && by != null) {
            if (b.fighters.containsKey(event.getEntity().getUUID()) && b.eligible(by)) {
               b.helpers.add(by.getUUID());
            }

            if (b.fighters.containsKey(by.getUUID()) && b.eligible(event.getEntity())) {
               b.wounds.put(event.getEntity().getUUID(), level.getGameTime());
            }
         }
      }
   }

   private static void died(LivingDeathEvent event) {
      if (event.getEntity().level() instanceof ServerLevel level) {
         EventBattle b = ACTIVE.get(level);
         if (b != null) {
            LivingEntity victim = event.getEntity();
            Mob mob = b.fighters.remove(victim.getUUID());
            if (mob != null) {
               b.fought.add(b.post(mob));
               b.forget(mob);
               b.fallen.add(victim);
               Entity by = event.getSource().getEntity();
               if (by != null && b.eligible(by)) {
                  b.helpers.add(by.getUUID());
               }

               Tells.drop(victim);
               b.rules.defeat();
            } else if (victim instanceof ServerPlayer && b.joined.containsKey(victim.getUUID()) && b.inArea(victim.position())) {
               Entity by = event.getSource().getEntity();
               boolean eventKill = by != null && b.fighters.containsKey(by.getUUID()) || b.inRecentCombat(victim.getUUID());
               if (eventKill) {
                  b.rules.casualty(victim.getUUID());
               }
            }
         }
      }
   }

   public static void supported(@Nullable LivingEntity helper, LivingEntity target, @Nullable Entity attacker, double amount) {
      if (helper != null && helper != target && target.level() instanceof ServerLevel level && !(amount <= 0.0)) {
         EventBattle b = ACTIVE.get(level);
         if (b != null && b.eligible(helper) && b.eligible(target)) {
            boolean contributed = attacker == null
               ? b.wounds.getOrDefault(target.getUUID(), -1000L) + 300L >= level.getGameTime()
               : b.fighters.containsKey(attacker.getUUID());
            if (contributed) {
               b.helpers.add(helper.getUUID());
            }
         }
      }
   }

   private static void clicked(EntityInteract event) {
      if (event.getEntity() instanceof ServerPlayer player && event.getTarget() instanceof DrillProp prop) {
         EventBattle b = ACTIVE.get(player.level());
         if (b != null && b.props.containsValue(prop)) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
            if (!b.rules.view().finished()
               && event.getHand() == InteractionHand.MAIN_HAND
               && b.eligible(player)
               && !(player.distanceToSqr(prop) > 25.0)
               && player.hasLineOfSight(prop)) {
               boolean earned = false;
               if (b.kind.equals("road_relief") && b.rules.view().phase().equals("salvage")) {
                  int slot = b.props.entrySet().stream().filter(e -> e.getValue() == prop).findFirst().orElseThrow().getKey();
                  if (b.collected.add(slot)) {
                     b.props.remove(slot);
                     prop.discard();
                     b.rules.rescueSack();
                     earned = true;
                  }
               } else {
                  if (b.kind.equals("hold_point") && b.rules.view().phase().equals("capture")) {
                     if (b.claimedMap.add(player.getUUID())) {
                        b.rules.chartPoint();
                        b.mapHelpers.add(player.getUUID());
                        b.level.playSound(null, prop.blockPosition(), SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.7F, 0.85F);
                     }

                     return;
                  }

                  if (b.kind.equals("witch_raid") && b.lastWard.getOrDefault(player.getUUID(), -1000L) + 60L <= b.level.getGameTime()) {
                     Mob witch = b.fighters
                        .values()
                        .stream()
                        .filter(
                           m -> m instanceof CloverPerson personx
                              && personx.brain() instanceof WitchRaiderBrain flightx
                              && flightx.casting()
                              && personx.distanceToSqr(player) <= 576.0
                              && b.visible(player, personx)
                        )
                        .min(Comparator.comparingDouble(player::distanceToSqr))
                        .orElse(null);
                     if (witch instanceof CloverPerson person && person.brain() instanceof WitchRaiderBrain flight) {
                        flight.interrupt();
                        b.lastWard.put(player.getUUID(), b.level.getGameTime());
                        Combat.strike(
                           player, person, new Strike(Math.max(1.0F, person.getMaxHealth() * 0.12F), 2, 0.0, Strike.Kind.MOVE, 0.0, player.position())
                        );
                        earned = true;
                     }
                  }
               }

               if (earned) {
                  b.helpers.add(player.getUUID());
                  b.level.playSound(null, prop.blockPosition(), SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.7F, 0.85F);
               }
            }
         }
      }
   }

   public void close() {
      if (!this.closed) {
         this.closed = true;

         for (Mob mob : this.fighters.values()) {
            Tells.drop(mob);
            FighterKits.yieldFight(mob);
            mob.discard();
         }

         for (DrillProp prop : this.props.values()) {
            prop.discard();
         }

         for (LivingEntity mob : this.fallen) {
            if (!mob.isRemoved()) {
               mob.discard();
            }
         }

         this.fallen.clear();
         this.fighters.clear();
         this.props.clear();
         this.joined.clear();
         this.origins.clear();
         this.locals.clear();
         this.seats.clear();
         this.groundSlots.clear();
         this.staffed.clear();
         this.groundGroups.clear();
         ACTIVE.remove(this.level, this);
      }
   }
}
