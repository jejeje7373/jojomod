package com.blockclover.worldevent;

import com.blockclover.combat.CloverTaskLock;
import com.blockclover.config.CloverServerConfig;
import com.blockclover.encounter.FightGroups;
import com.blockclover.loot.WorldEventRewards;
import com.blockclover.party.Parties;
import com.blockclover.quest.QuestNoticesPayload;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.QuestState;
import com.blockclover.quest.site.DynamicEncounterDirector;
import com.blockclover.quest.site.HageFieldEncounters;
import com.blockclover.quest.site.Spars;
import com.blockclover.release.ReleaseGate;
import com.blockclover.stats.CloverStats;
import com.blockclover.worldgen.HageWorld;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiPredicate;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerChangedDimensionEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerRespawnEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent.Post;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jspecify.annotations.Nullable;

public final class WorldEvents {
   private static final int MUSTER = 1800;
   static final int ARRIVAL_GRACE = 2400;
   private static final Random RANDOM = new Random();
   private static final boolean AUDIT_CLOCK = Boolean.getBoolean("blockclover.serverAudit") && Boolean.parseBoolean(System.getenv("CLOVER_QA_PUBLIC_EVENTS"));
   private static List<EventSite> grounds;
   @Nullable
   private static EventCalendar calendar;
   @Nullable
   private static WorldEvents.Rally rally;
   private static final List<WorldEventAllyRules.Truce> TRUCES = new ArrayList<>();
   public static volatile BiPredicate<UUID, UUID> clientAllied = (a, b) -> false;

   @Nullable
   static EventSite groundAt(Vec3 center) {
      for (EventSite site : grounds) {
         if (site.center().equals(center)) {
            return site;
         }
      }

      return null;
   }

   private WorldEvents() {
   }

   public static boolean allied(@Nullable Entity a, @Nullable Entity b) {
      UUID pa = Parties.playerOf(a);
      UUID pb = Parties.playerOf(b);
      if (pa != null && pb != null && !pa.equals(pb)) {
         Entity side = a != null ? a : b;
         if (side.level().isClientSide()) {
            return clientAllied.test(pa, pb);
         } else {
            WorldEvents.Rally r = rally;
            return r != null && WorldEventAllyRules.allied(r.resultUntil == 0L, r.enlisted, pa, pb);
         }
      } else {
         return false;
      }
   }

   public static boolean truce(UUID a, UUID b, long now) {
      return WorldEventAllyRules.inTruce(TRUCES, a, b, now);
   }

   public static void register() {
      grounds = EventSite.load();
      EventBattle.register();
      NeoForge.EVENT_BUS.addListener(ServerStartedEvent.class, e -> {
         if (e.getServer().isDedicatedServer()) {
            calendar = (EventCalendar)e.getServer().getDataStorage().computeIfAbsent(EventCalendar.TYPE);
            calendar.start(System.currentTimeMillis(), CloverServerConfig.publicInterval());
         }
      });
      NeoForge.EVENT_BUS.addListener(ServerStoppingEvent.class, e -> {
         reset();
         calendar = null;
         TRUCES.clear();
      });
      NeoForge.EVENT_BUS.addListener(WorldEvents::tick);
      NeoForge.EVENT_BUS.addListener(WorldEvents::commands);
      NeoForge.EVENT_BUS.addListener(PlayerLoggedInEvent.class, e -> sync(e));
      NeoForge.EVENT_BUS.addListener(PlayerRespawnEvent.class, e -> sync(e));
      NeoForge.EVENT_BUS.addListener(PlayerChangedDimensionEvent.class, e -> sync(e));
      NeoForge.EVENT_BUS.addListener(PlayerLoggedOutEvent.class, e -> {
         if (rally != null) {
            rally.sent.remove(e.getEntity().getUUID());
         }
      });
   }

   private static void sync(PlayerEvent e) {
      if (e.getEntity() instanceof ServerPlayer p) {
         if (rally != null && rally.released()) {
            rally.sent.remove(p.getUUID());
            rally.send(p);
            EventAlliesPayload payload = rally.resultUntil == 0L && rally.enlisted.contains(p.getUUID())
               ? new EventAlliesPayload(List.copyOf(rally.enlisted))
               : EventAlliesPayload.CLEAR;
            PacketDistributor.sendToPlayer(p, payload, new CustomPacketPayload[0]);
         } else {
            PacketDistributor.sendToPlayer(p, EventAlliesPayload.CLEAR, new CustomPacketPayload[0]);
         }
      }
   }

   public static boolean inEventFight(ServerPlayer p) {
      WorldEvents.Rally r = rally;
      return r != null && r.battle != null && r.resultUntil == 0L && r.enlisted.contains(p.getUUID());
   }

   static boolean eligible(ServerPlayer p) {
      return p.isAlive()
         && !p.isSpectator()
         && !p.isCreative()
         && CloverStats.stats(p).level() >= 2
         && !CloverTaskLock.sceneActive(p)
         && !FightGroups.inPrivateArena(p)
         && !QuestService.dialogueOpen(p)
         && !Spars.hasActive(p)
         && !HageFieldEncounters.hasActive(p)
         && !DynamicEncounterDirector.hasActive(p);
   }

   private static void tick(Post event) {
      MinecraftServer server = event.getServer();
      if (calendar != null && server.isDedicatedServer()) {
         boolean enabled = CloverServerConfig.publicEvents();
         if (!enabled && rally != null) {
            reset();
         }

         if (server.getTickCount() % 20 == 0) {
            if (rally != null && !rally.released()) {
               reset();
            }

            WorldEventAllyRules.prune(TRUCES, System.currentTimeMillis());
            if (!AUDIT_CLOCK) {
               pollCalendar(server, calendar, System.currentTimeMillis(), CloverServerConfig.publicInterval(), CloverServerConfig.publicMinimum(), enabled);
            }
         }

         if (rally != null) {
            rally.tick();
         }
      }
   }

   static void pollCalendar(MinecraftServer server, EventCalendar clock, long now, int interval, int minimum, boolean enabled) {
      if (server.isDedicatedServer()) {
         long occurrence = clock.takeSlot(now, interval);
         if (occurrence != 0L && enabled && rally == null && server.getPlayerList().getPlayerCount() >= minimum) {
            ServerLevel level = server.getLevel(HageWorld.LEVEL);
            if (level != null && !grounds.isEmpty()) {
               startRegional(level, clock.choose(RANDOM), occurrence, 1800);
            }
         }
      }
   }

   @Nullable
   static WorldEvents.Rally startRegional(ServerLevel level, String kind, long occurrence, int countdown) {
      List<EventSite> posts = grounds.stream().filter(p -> p.kinds().contains(kind)).filter(p -> ReleaseGate.released(p.x() + 0.5, p.z() + 0.5)).toList();
      if (posts.isEmpty()) {
         return null;
      } else {
         rally = new WorldEvents.Rally(level, posts, kind, occurrence, countdown);
         rally.survey();
         rally.groups = rally.open.stream().<BlockPos>map(BlockPos::containing).toList();
         rally.broadcast();
         return rally;
      }
   }

   static String auditKind() {
      return rally == null ? "" : rally.kind;
   }

   static int auditActorCount() {
      return rally != null && rally.battle != null ? rally.battle.actors().size() : 0;
   }

   static void clearAuditRally() {
      if (!Boolean.getBoolean("blockclover.serverAudit")) {
         throw new IllegalStateException("QA required");
      } else {
         reset();
      }
   }

   private static void commands(RegisterCommandsEvent e) {
      e.getDispatcher()
         .register(
            (LiteralArgumentBuilder)((LiteralArgumentBuilder)Commands.literal("cloverevent")
                  .then(Commands.literal("join").executes(ctx -> enlist(((CommandSourceStack)ctx.getSource()).getPlayerOrException()))))
               .then(Commands.literal("leave").executes(ctx -> leave(((CommandSourceStack)ctx.getSource()).getPlayerOrException())))
         );
   }

   static int enlist(ServerPlayer p) {
      if (rally != null && rally.resultUntil == 0L && rally.released()) {
         if (!rally.allowCommand(p.getUUID(), rally.level.getGameTime())) {
            return notice(p, "cooldown");
         } else if (!WorldEventAllyRules.canEnlist(true, eligible(p), false)) {
            return notice(p, "ineligible");
         } else if (Parties.inRecentPvp(p.getUUID())) {
            return notice(p, "pvp_combat");
         } else {
            rally.dismissed.remove(p.getUUID());
            boolean added = rally.enlisted.add(p.getUUID());
            rally.send(p);
            if (added) {
               rally.syncAllies();
            }

            return 1;
         }
      } else {
         return notice(p, "unavailable");
      }
   }

   private static int leave(ServerPlayer p) {
      if (rally == null) {
         return notice(p, "unavailable");
      } else if (!rally.allowCommand(p.getUUID(), rally.level.getGameTime())) {
         return notice(p, "cooldown");
      } else if (rally.battle != null && rally.battle.inRecentCombat(p.getUUID())) {
         return notice(p, "leave_combat");
      } else {
         UUID id = p.getUUID();
         boolean wasEnlisted = rally.enlisted.remove(id);
         rally.levels.remove(id);
         rally.helped.remove(id);
         if (rally.battle != null) {
            rally.battle.leave(id);
         }

         if (wasEnlisted && rally.resultUntil == 0L) {
            WorldEventAllyRules.startLeaveTruce(TRUCES, id, rally.enlisted, System.currentTimeMillis());
            PacketDistributor.sendToPlayer(p, EventAlliesPayload.CLEAR, new CustomPacketPayload[0]);
            rally.syncAllies();
         }

         rally.dismissed.add(id);
         rally.sent.remove(id);
         rally.nearby = rally.nearby.stream().filter(other -> !other.getUUID().equals(id)).toList();
         PacketDistributor.sendToPlayer(p, EventDispatch.CLEAR, new CustomPacketPayload[0]);
         notice(p, "left_event");
         return 1;
      }
   }

   private static int notice(ServerPlayer player, String key) {
      PacketDistributor.sendToPlayer(
         player,
         new QuestNoticesPayload(List.of(new QuestState.Notice("said", "worldevent.blockclover." + key, null, null, null, "worldevent.blockclover.key", 0L, 0))),
         new CustomPacketPayload[0]
      );
      return 0;
   }

   private static void reset() {
      if (rally != null) {
         if (rally.resultUntil == 0L) {
            WorldEventAllyRules.startFinishTruce(TRUCES, rally.enlisted, System.currentTimeMillis());
         }

         if (rally.battle != null) {
            rally.battle.close();
         }

         for (ServerPlayer p : rally.level.getServer().getPlayerList().getPlayers()) {
            PacketDistributor.sendToPlayer(p, EventDispatch.CLEAR, new CustomPacketPayload[0]);
            PacketDistributor.sendToPlayer(p, EventAlliesPayload.CLEAR, new CustomPacketPayload[0]);
         }

         rally = null;
      }
   }

   static WorldEvents.Rally auditRally(MinecraftServer server, String kind, long occurrence) {
      if (Boolean.getBoolean("blockclover.serverAudit") && server.isDedicatedServer()) {
         reset();
         ServerLevel level = Objects.requireNonNull(server.getLevel(HageWorld.LEVEL));
         rally = new WorldEvents.Rally(level, List.of(grounds.getFirst()), kind, occurrence, 100);
         rally.broadcast();
         return rally;
      } else {
         throw new IllegalStateException("Dedicated QA world required");
      }
   }

   public static void qaStartRally(MinecraftServer server, String kind, long occurrence, int countdownTicks) {
      if (Boolean.getBoolean("blockclover.serverAudit") && server.isDedicatedServer()) {
         reset();
         ServerLevel level = Objects.requireNonNull(server.getLevel(HageWorld.LEVEL));
         rally = new WorldEvents.Rally(level, List.of(grounds.getFirst()), kind, occurrence, Math.max(100, countdownTicks));
         rally.broadcast();
      } else {
         throw new IllegalStateException("Dedicated QA world required");
      }
   }

   public static void qaClearRally() {
      clearAuditRally();
   }

   static final class Rally {
      final ServerLevel level;
      final EventSite site;
      final List<EventSite> sites;
      final Set<EventSite> surveyed = new HashSet<>();
      final Set<EventSite> blocked = new HashSet<>();
      List<Vec3> open;
      List<Vec3> ready = List.of();
      List<BlockPos> groups;
      final String kind;
      final long occurrence;
      final long musterUntil;
      final Set<UUID> enlisted = new HashSet<>();
      final Set<UUID> dismissed = new HashSet<>();
      final Set<UUID> helped = new HashSet<>();
      final Map<UUID, Integer> levels = new HashMap<>();
      final Map<UUID, EventDispatch> sent = new HashMap<>();
      final Map<UUID, Long> commandWindow = new HashMap<>();
      final Map<UUID, Integer> commandCount = new HashMap<>();
      List<ServerPlayer> nearby = List.of();
      UUID encounterId = UUID.randomUUID();
      @Nullable
      EventBattle battle;
      long resultUntil;
      boolean won;
      String lastPhase = "";

      Rally(ServerLevel level, List<EventSite> sites, String kind, long occurrence, int countdown) {
         this.level = level;
         this.sites = sites;
         this.site = sites.getFirst();
         this.open = sites.stream().map(EventSite::center).toList();
         this.groups = this.open.stream().<BlockPos>map(BlockPos::containing).toList();
         this.kind = kind;
         this.occurrence = occurrence;
         this.musterUntil = level.getGameTime() + countdown;
      }

      boolean allowCommand(UUID id, long now) {
         Long start = this.commandWindow.get(id);
         if (start != null && now >= start && now - start < 100L) {
            int next = this.commandCount.getOrDefault(id, 0) + 1;
            if (next > 3) {
               return false;
            } else {
               this.commandCount.put(id, next);
               return true;
            }
         } else {
            this.commandWindow.put(id, now);
            this.commandCount.put(id, 1);
            return true;
         }
      }

      boolean released() {
         for (EventSite post : this.sites) {
            if (!ReleaseGate.released(post.x() + 0.5, post.z() + 0.5)) {
               return false;
            }
         }

         return true;
      }

      void survey() {
         ArrayList<Vec3> active = new ArrayList<>();

         for (EventSite post : this.sites) {
            if (!post.loaded(this.level)) {
               this.surveyed.remove(post);
            } else {
               if (this.surveyed.add(post) || this.level.getGameTime() % 400L == 0L) {
                  if (post.safe(this.level)) {
                     this.blocked.remove(post);
                  } else {
                     this.blocked.add(post);
                  }
               }

               if (!this.blocked.contains(post)) {
                  active.add(post.center());
               }
            }
         }

         this.ready = List.copyOf(active);
         this.open = this.sites.stream().filter(p -> !this.blocked.contains(p)).map(EventSite::center).toList();
      }

      void pollPlayers() {
         ArrayList<ServerPlayer> result = new ArrayList<>();

         for (UUID id : this.enlisted) {
            ServerPlayer p = this.level.getServer().getPlayerList().getPlayer(id);
            if (p != null
               && p.level() == this.level
               && (EventFronts.within(this.ready, p.position(), EventFronts.radius(this.kind)) || this.battle != null && this.battle.nearFlight(p.position()))
               && WorldEvents.eligible(p)) {
               result.add(p);
               this.levels.put(id, CloverStats.stats(p).level());
            }
         }

         this.nearby = List.copyOf(result);
      }

      void finish(boolean success) {
         this.won = success;
         if (this.battle != null) {
            if (success) {
               HashMap<UUID, Integer> grants = new HashMap<>();

               for (UUID id : this.battle.contributors()) {
                  if (this.levels.containsKey(id)) {
                     grants.put(id, this.levels.get(id));
                  }
               }

               WorldEventRewards.award(this.level.getServer(), this.occurrence, this.kind, grants);
               this.helped.addAll(grants.keySet());
            }

            this.battle.close();
            this.battle = null;
         }

         WorldEventAllyRules.startFinishTruce(WorldEvents.TRUCES, this.enlisted, System.currentTimeMillis());
         this.resultUntil = this.level.getGameTime() + 160L;
         this.clearAllies();
         this.broadcast();
      }

      void syncAllies() {
         EventAlliesPayload payload = this.resultUntil == 0L ? new EventAlliesPayload(List.copyOf(this.enlisted)) : EventAlliesPayload.CLEAR;
         PlayerList players = this.level.getServer().getPlayerList();

         for (UUID id : this.enlisted) {
            ServerPlayer p = players.getPlayer(id);
            if (p != null) {
               PacketDistributor.sendToPlayer(p, payload, new CustomPacketPayload[0]);
            }
         }
      }

      void clearAllies() {
         PlayerList players = this.level.getServer().getPlayerList();

         for (UUID id : this.enlisted) {
            ServerPlayer p = players.getPlayer(id);
            if (p != null) {
               PacketDistributor.sendToPlayer(p, EventAlliesPayload.CLEAR, new CustomPacketPayload[0]);
            }
         }
      }

      void tick() {
         long now = this.level.getGameTime();
         if (this.resultUntil != 0L) {
            if (now >= this.resultUntil) {
               WorldEvents.reset();
            }
         } else {
            boolean second = now % 20L == 0L;
            if (second) {
               this.survey();
               if (this.open.isEmpty()) {
                  this.finish(false);
                  return;
               }

               this.pollPlayers();
            }

            if (this.battle == null && now >= this.musterUntil && second) {
               if (now >= this.musterUntil + 2400L) {
                  if (this.enlisted.isEmpty()) {
                     WorldEvents.reset();
                  } else {
                     this.finish(false);
                  }

                  return;
               }

               if (!this.nearby.isEmpty()) {
                  this.battle = new EventBattle(this.level, this.encounterId, this.kind, this.open);
               }
            }

            if (this.battle != null) {
               if (second) {
                  this.battle.posts(this.open, this.ready);
               }

               this.battle.tick(this.nearby);
               if (second && this.battle.view().finished()) {
                  this.finish(this.battle.view().won());
                  return;
               }
            }

            if (second) {
               List<Vec3> markers = this.battle == null ? this.open : this.battle.markers();
               this.groups = markers.stream().filter(pos -> ReleaseGate.released(pos.x, pos.z)).<BlockPos>map(BlockPos::containing).toList();
               String phase = this.phase();

               for (ServerPlayer p : this.level.getServer().getPlayerList().getPlayers()) {
                  UUID id = p.getUUID();
                  if (!this.dismissed.contains(id)) {
                     EventDispatch previous = this.sent.get(id);
                     if (!phase.equals(this.lastPhase)
                        || this.enlisted.contains(id)
                        || previous == null
                        || !previous.groups().equals(this.groups)
                        || !previous.member().equals(this.member(p))
                        || !previous.site().equals(this.nearest(p).id())) {
                        this.send(p);
                     }
                  }
               }

               this.lastPhase = phase;
            }
         }
      }

      String phase() {
         if (this.resultUntil != 0L) {
            return this.won ? "complete" : "failed";
         } else if (this.battle != null) {
            return this.battle.view().phase();
         } else {
            return this.level.getGameTime() < this.musterUntil ? "muster" : "waiting";
         }
      }

      void broadcast() {
         for (ServerPlayer p : this.level.getServer().getPlayerList().getPlayers()) {
            this.send(p);
         }
      }

      String member(ServerPlayer p) {
         UUID id = p.getUUID();
         if (this.helped.contains(id)) {
            return "helped";
         } else if (!p.isAlive()) {
            return "recover";
         } else if (p.isCreative() || p.isSpectator()) {
            return "mode";
         } else if (this.enlisted.contains(id)) {
            return WorldEvents.eligible(p) ? "joined" : "locked";
         } else if (CloverStats.stats(p).level() < 2) {
            return "level";
         } else if (Parties.inRecentPvp(id)) {
            return "locked";
         } else {
            return WorldEvents.eligible(p) ? "invite" : "locked";
         }
      }

      private EventSite nearest(ServerPlayer p) {
         EventSite best = null;

         for (EventSite post : this.sites) {
            if (this.groups.contains(BlockPos.containing(post.center())) && (best == null || p.distanceToSqr(post.center()) < p.distanceToSqr(best.center()))) {
               best = post;
            }
         }

         return best == null ? this.site : best;
      }

      void send(ServerPlayer p) {
         UUID id = p.getUUID();
         if (!this.dismissed.contains(id)) {
            EventBattleRules.View v = this.battle == null ? null : this.battle.view();
            long now = this.level.getGameTime();
            long end = this.resultUntil != 0L
               ? this.resultUntil
               : (v == null ? (now < this.musterUntil ? this.musterUntil : this.musterUntil + 2400L) : now - now % 20L + v.secondsLeft() * 20L);
            EventSite local = this.nearest(p);
            EventDispatch msg = new EventDispatch(
               this.kind,
               this.phase(),
               local.id(),
               BlockPos.containing(local.center()),
               end,
               v == null ? 0 : v.progress(),
               v == null ? 0 : v.goal(),
               v == null ? 0 : v.deaths(),
               v == null ? 0 : v.limit(),
               v == null ? 0 : v.wave(),
               v == null ? 0 : v.waves(),
               v == null ? 0 : v.breach(),
               this.member(p),
               this.groups
            );
            if (!msg.equals(this.sent.put(id, msg))) {
               PacketDistributor.sendToPlayer(p, msg, new CustomPacketPayload[0]);
            }
         }
      }
   }
}
