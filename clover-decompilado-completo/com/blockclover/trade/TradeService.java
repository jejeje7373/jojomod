package com.blockclover.trade;

import com.blockclover.BlockClover;
import com.blockclover.combat.CloverTaskLock;
import com.blockclover.economy.Wallet;
import com.blockclover.encounter.FightGroups;
import com.blockclover.farming.CloverFarming;
import com.blockclover.farming.FarmBasket;
import com.blockclover.loot.LootRules;
import com.blockclover.loot.RoadTrinkets;
import com.blockclover.party.Parties;
import com.blockclover.quest.QuestNoticesPayload;
import com.blockclover.quest.QuestState;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.stats.CloverRaceRoll;
import com.blockclover.stats.CloverStats;
import com.blockclover.stats.StatusLabels;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.TriState;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent.Pre;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerRespawnEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.EntityInteract;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickBlock;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickItem;
import net.neoforged.neoforge.event.tick.ServerTickEvent.Post;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jspecify.annotations.Nullable;

public final class TradeService {
   private static final int POLL = 5;
   private static final int SETTLE_SOON = 20;
   private static final int SETTLE_RETRY = 200;
   private static final String SETTLE_LOCK = "settle:";
   private static final Map<UUID, TradeService.Session> trading = new HashMap<>();
   private static final Set<TradeService.Session> sessions = new LinkedHashSet<>();
   private static final Map<UUID, String> committing = new HashMap<>();
   private static final Map<UUID, TradeService.PendingCommit> activeCommits = new HashMap<>();
   private static final ArrayDeque<TradeService.Session> commitQueue = new ArrayDeque<>();
   private static final ConcurrentLinkedQueue<Runnable> mainThreadCallbacks = new ConcurrentLinkedQueue<>();
   private static TradeRequests requests = new TradeRequests();
   private static final Map<UUID, double[]> buckets = new HashMap<>();
   private static final Map<UUID, Long> nearbyAt = new HashMap<>();
   private static final Set<UUID> owed = new HashSet<>();
   @Nullable
   private static TradeJournal journal;
   @Nullable
   private static TradeLog log;
   @Nullable
   private static TradeIo io;
   private static long settleAt = Long.MAX_VALUE;
   private static boolean settling;
   private static long lastCommitTick = Long.MIN_VALUE;
   private static int commitsThisTick;

   private TradeService() {
   }

   public static void register() {
      NeoForge.EVENT_BUS.addListener(e -> {
         Path folder = e.getServer().getWorldPath(LevelResource.ROOT).resolve("blockclover").resolve("trades");
         journal = new TradeJournal(folder.resolve("journal.json"));
         log = new TradeLog(folder);
         io = new TradeIo();
         if (!journal.pending().isEmpty()) {
            BlockClover.LOGGER.warn("{} unfinished trades are in the journal; each finishes as its players log in", journal.pending().size());
         }
      });
      NeoForge.EVENT_BUS.addListener(e -> stopping(e.getServer()));
      NeoForge.EVENT_BUS.addListener(e -> stopped());
      NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, PlayerLoggedInEvent.class, e -> {
         if (e.getEntity() instanceof ServerPlayer p) {
            loggedIn(p);
         }
      });
      NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, PlayerRespawnEvent.class, e -> {
         if (e.getEntity() instanceof ServerPlayer p) {
            respawned(p);
         }
      });
      NeoForge.EVENT_BUS.addListener(e -> {
         if (e.getEntity() instanceof ServerPlayer p) {
            loggedOut(p);
         }
      });
      NeoForge.EVENT_BUS.addListener(TradeService::tick);
      NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, Pre.class, e -> {
         if (e.getPlayer() instanceof ServerPlayer p && isCommitting(p.getUUID())) {
            e.setCanPickup(TriState.FALSE);
         }
      });
      NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, RightClickItem.class, e -> {
         if (e.getEntity() instanceof ServerPlayer p && isCommitting(p.getUUID())) {
            e.setCanceled(true);
         }
      });
      NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, RightClickBlock.class, e -> {
         if (e.getEntity() instanceof ServerPlayer p && isCommitting(p.getUUID())) {
            e.setCanceled(true);
         }
      });
      NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, EntityInteract.class, e -> {
         if (e.getEntity() instanceof ServerPlayer p && isCommitting(p.getUUID())) {
            e.setCanceled(true);
         }
      });
   }

   public static boolean isCommitting(UUID player) {
      return !committing.isEmpty() && committing.containsKey(player);
   }

   public static boolean hasPendingCommits() {
      return !committing.isEmpty() || !activeCommits.isEmpty() || !commitQueue.isEmpty() || !mainThreadCallbacks.isEmpty() || settling;
   }

   public static void blocked(MinecraftServer server, UUID by, UUID target) {
      dropBetween(server, by, target);
      TradeService.Session s = trading.get(by);
      if (s != null && s.involves(target) && !s.committing) {
         cancel(s, "cancel", server.getPlayerList().getPlayer(by));
      }
   }

   private static void stopping(MinecraftServer server) {
      for (TradeService.Session s : List.copyOf(sessions)) {
         if (!s.committing) {
            cancel(s, "server", null);
         }
      }

      commitQueue.clear();

      for (TradeService.PendingCommit pc : new ArrayList<>(new LinkedHashSet<>(activeCommits.values()))) {
         pc.stage.compareAndSet(TradeService.CommitStage.PREPARING, TradeService.CommitStage.ABORTED);
      }

      if (io != null) {
         io.drain();
      }

      drainCallbacks();

      for (TradeService.Session sx : List.copyOf(sessions)) {
         cancel(sx, "server", null);
      }

      if (io != null) {
         io.drain();
      }

      drainCallbacks();
      committing.clear();
      activeCommits.clear();
   }

   private static void stopped() {
      if (log != null) {
         log.close();
      }

      if (io != null) {
         io.close();
      }

      TradeIo.clearCoordination();
      trading.clear();
      sessions.clear();
      committing.clear();
      activeCommits.clear();
      commitQueue.clear();
      mainThreadCallbacks.clear();
      requests = new TradeRequests();
      buckets.clear();
      nearbyAt.clear();
      owed.clear();
      journal = null;
      log = null;
      io = null;
      settleAt = Long.MAX_VALUE;
      settling = false;
      lastCommitTick = Long.MIN_VALUE;
      commitsThisTick = 0;
   }

   private static void loggedIn(ServerPlayer p) {
      MinecraftServer server = p.level().getServer();
      if (journal != null) {
         if (TradeCommit.replay(p.getUUID(), journal, new TradeService.MemoryVault(server))) {
            BlockClover.LOGGER.info("Finished an interrupted trade for {}", p.getPlainTextName());
         }

         if (!journal.pending().isEmpty()) {
            settleAt = Math.min(settleAt, (long)(server.getTickCount() + 20));
         }

         if (!state(p).owed().isEmpty()) {
            owed.add(p.getUUID());
         }
      }
   }

   private static void respawned(ServerPlayer p) {
      MinecraftServer server = p.level().getServer();
      if (journal != null) {
         boolean replayed = TradeCommit.replay(p.getUUID(), journal, new TradeService.MemoryVault(server));
         if (replayed || !journal.pending().isEmpty()) {
            CloverFarming.basketChanged(p);
         }

         if (!journal.pending().isEmpty()) {
            settleAt = Math.min(settleAt, (long)(server.getTickCount() + 20));
         }

         if (!state(p).owed().isEmpty()) {
            owed.add(p.getUUID());
         }
      }
   }

   private static void loggedOut(ServerPlayer p) {
      MinecraftServer server = p.level().getServer();
      UUID id = p.getUUID();
      TradeService.PendingCommit pc = activeCommits.get(id);
      if (pc != null) {
         String tradeId = pc.deal.id();
         if (pc.stage.compareAndSet(TradeService.CommitStage.PREPARING, TradeService.CommitStage.ABORTED)) {
            pc.applied = true;
            activeCommits.remove(pc.session.a.getUUID(), pc);
            activeCommits.remove(pc.session.b.getUUID(), pc);
            pc.session.committing = false;
            if (pc.prepared.isDone()) {
               committing.remove(pc.session.a.getUUID(), tradeId);
               committing.remove(pc.session.b.getUUID(), tradeId);
            }

            requests.recordAbortThrottle(id, server.getTickCount());
            cancel(pc.session, "disconnect", p);
         } else {
            boolean ok = awaitPrepared(pc);
            if (ok) {
               try {
                  applyDealToOnline(p, pc.deal);
               } catch (RuntimeException var7) {
                  BlockClover.LOGGER.error("Trade {} apply failed for disconnecting {}; login will replay", new Object[]{tradeId, p.getPlainTextName(), var7});
               }

               if (!pc.applied) {
                  onPrepared(server, pc, true, id);
               }
            } else if (pc.prepared.isDone() && !pc.applied) {
               pc.applied = true;
               activeCommits.remove(pc.session.a.getUUID(), pc);
               activeCommits.remove(pc.session.b.getUUID(), pc);
               pc.session.committing = false;
               committing.remove(pc.session.a.getUUID(), tradeId);
               committing.remove(pc.session.b.getUUID(), tradeId);
               cancel(pc.session, "disconnect", p);
            } else {
               BlockClover.LOGGER.warn("Trade {} still finalizing journal while {} disconnects; deferring to callback", tradeId, p.getPlainTextName());
            }
         }
      }

      String lock = committing.get(id);
      if (lock != null && lock.startsWith("settle:")) {
         committing.remove(id, lock);
      }

      TradeService.Session s = trading.get(id);
      if (s != null && !s.committing) {
         cancel(s, "disconnect", p);
      }

      dropRequests(p);
      buckets.remove(id);
      nearbyAt.remove(id);
      owed.remove(id);
      if (journal != null && !journal.pending().isEmpty()) {
         settleAt = Math.min(settleAt, (long)(server.getTickCount() + 20));
      }
   }

   private static boolean awaitPrepared(TradeService.PendingCommit pc) {
      try {
         return pc.prepared.get(5L, TimeUnit.SECONDS);
      } catch (Exception var2) {
         BlockClover.LOGGER.error("Trade {} timed out awaiting journal write during disconnect", pc.deal.id(), var2);
         return journal != null && journal.ids().contains(pc.deal.id());
      }
   }

   private static void drainCallbacks() {
      Runnable cb;
      while ((cb = mainThreadCallbacks.poll()) != null) {
         try {
            cb.run();
         } catch (RuntimeException var2) {
            BlockClover.LOGGER.error("Trade main-thread callback failed", var2);
         }
      }
   }

   private static void tick(Post e) {
      MinecraftServer server = e.getServer();
      long now = server.getTickCount();
      drainCallbacks();
      if (now != lastCommitTick) {
         lastCommitTick = now;
         commitsThisTick = 0;
      }

      while (!commitQueue.isEmpty() && commitsThisTick < 1) {
         TradeService.Session q = commitQueue.poll();
         q.queued = false;
         if (sessions.contains(q) && !q.committing && TradeRules.canCommit(q.state) && check(q, now) && TradeRules.canCommit(q.state)) {
            startCommit(q, now);
         }
      }

      if (!sessions.isEmpty()) {
         for (TradeService.Session s : List.copyOf(sessions)) {
            if (!s.committing && Math.floorMod(now + s.state.id().hashCode(), 5) == 0) {
               check(s, now);
            }
         }
      }

      if (now % 20L == 0L && !requests.isEmpty()) {
         for (TradeRequests.Request r : requests.prune(now)) {
            notice(server, r.from(), "expired", name(server, r.to()));
            sync(server, r.from());
            if (!r.hidden()) {
               sync(server, r.to());
            }
         }
      }

      if (now % 1200L == 0L) {
         requests.forget(now);
         if (!settling) {
            TradeIo.pruneEpochs(id -> server.getPlayerList().getPlayer(id) != null || committing.containsKey(id) || activeCommits.containsKey(id));
         }
      }

      if (now % 20L == 0L && !owed.isEmpty()) {
         owed.removeIf(id -> deliver(server.getPlayerList().getPlayer(id)));
      }

      if (now >= settleAt && journal != null && io != null && !settling) {
         settleAt = Long.MAX_VALUE;
         startSettle(server, now);
      }
   }

   private static void startSettle(MinecraftServer server, long now) {
      TradeJournal j = journal;
      TradeIo worker = io;
      if (j != null && worker != null && !settling) {
         List<TradeDeal> pending = j.pending();
         if (!pending.isEmpty()) {
            settling = true;
            TradeService.MemoryVault vault = new TradeService.MemoryVault(server);
            Map<UUID, TradeIo.Snapshot> snaps = new HashMap<>();
            Set<UUID> participants = new LinkedHashSet<>();

            for (TradeDeal deal : pending) {
               participants.add(deal.a().player());
               participants.add(deal.b().player());
            }

            boolean deferred = false;

            for (UUID id : participants) {
               ServerPlayer p = server.getPlayerList().getPlayer(id);
               if (p != null && !p.hasDisconnected()) {
                  String lock = committing.get(id);
                  boolean settleLocked = lock != null && lock.startsWith("settle:");
                  if (lock != null && !settleLocked) {
                     deferred = true;
                  } else {
                     boolean replayed;
                     try {
                        replayed = TradeCommit.replay(id, j, vault);
                        if (settleLocked) {
                           committing.remove(id, lock);
                        }
                     } catch (RuntimeException var18) {
                        BlockClover.LOGGER.error("Trade settle replay failed for {}; retrying", id, var18);
                        deferred = true;
                        continue;
                     }

                     if (replayed) {
                        CloverFarming.basketChanged(p);
                        if (!state(p).owed().isEmpty()) {
                           owed.add(id);
                        }
                     }

                     if (!p.isRemoved() && !p.isDeadOrDying()) {
                        try {
                           snaps.put(id, TradeIo.capture(p, holder(p)));
                        } catch (RuntimeException var17) {
                           BlockClover.LOGGER.error("Trade settle capture failed for {}; retrying", id, var17);
                           deferred = true;
                        }
                     } else {
                        deferred = true;
                     }
                  }
               }
            }

            Path playerDir = server.getPlayerList().getPlayerIo().getPlayerDir().toPath();
            boolean hasDeferred = deferred;
            worker.execute(() -> {
               boolean done = false;

               try {
                  done = TradeCommit.settleDisk(j, (idx, tradeId) -> {
                     if (TradeIo.savedHas(playerDir, idx, tradeId)) {
                        return true;
                     } else {
                        TradeIo.Snapshot snap = snaps.get(idx);
                        return snap != null && TradeIo.saveSnapshot(playerDir, idx, snap.tag(), snap.epoch(), h -> h.state().applied().contains(tradeId));
                     }
                  }, snaps::containsKey);
               } catch (Exception var11x) {
                  BlockClover.LOGGER.error("Trade settle failed; will retry", var11x);
               } finally {
                  boolean needsRetry = !done || hasDeferred;
                  mainThreadCallbacks.add(() -> {
                     settling = false;
                     if (needsRetry && journal != null && !journal.pending().isEmpty()) {
                        settleAt = Math.min(settleAt, (long)(server.getTickCount() + 200));
                     }
                  });
               }
            });
         }
      }
   }

   private static boolean deliver(@Nullable ServerPlayer p) {
      if (p == null || p.hasDisconnected()) {
         return true;
      } else if (!p.isRemoved() && p.isAlive() && !isCommitting(p.getUUID())) {
         TradeDeal.Holder was = holder(p);
         TradeDeal.Holder next = TradeDeal.deliver(was);
         if (next != was) {
            put(p, next);
            CloverFarming.basketChanged(p);
            notice(p.level().getServer(), p.getUUID(), "delivered", "");
         }

         return next.state().owed().isEmpty();
      } else {
         return false;
      }
   }

   public static void handle(TradePayloads.ActionPayload msg, IPayloadContext ctx) {
      if (ctx.player() instanceof ServerPlayer p) {
         receive(p, msg);
      }
   }

   public static void receive(ServerPlayer p, TradePayloads.ActionPayload msg) {
      if (journal != null && !p.isRemoved() && !p.hasDisconnected()) {
         long now = p.level().getServer().getTickCount();
         if (msg.action() >= 0 && msg.action() < TradePayloads.Action.values().length && spend(p.getUUID(), now)) {
            TradePayloads.Action action = TradePayloads.Action.values()[msg.action()];
            if (isCommitting(p.getUUID())) {
               if (action != TradePayloads.Action.NEARBY) {
                  error(p, "finishing");
                  sync(p);
               }
            } else {
               switch (action) {
                  case NEARBY:
                     nearby(p, now);
                     break;
                  case REQUEST:
                     request(p, msg.target(), now);
                     break;
                  case WITHDRAW:
                     TradeRequests.Request r = requests.withdraw(p.getUUID());
                     if (r != null && !r.hidden()) {
                        sync(p.level().getServer(), r.to());
                     }

                     sync(p);
                     break;
                  case ACCEPT_REQUEST:
                     acceptRequest(p, msg.target(), now);
                     break;
                  case DENY_REQUEST:
                     if (requests.take(msg.target(), p.getUUID(), now)) {
                        notice(p.level().getServer(), msg.target(), "denied", name(p));
                        sync(p.level().getServer(), msg.target());
                     }

                     sync(p);
                     break;
                  default:
                     tradeAction(p, action, msg, now);
               }
            }
         }
      }
   }

   private static boolean spend(UUID id, long now) {
      double[] b = buckets.computeIfAbsent(id, k -> new double[]{20.0, now});
      b[0] = Math.min(20.0, b[0] + (now - b[1]) * 10.0 / 20.0);
      b[1] = now;
      if (b[0] < 1.0) {
         return false;
      } else {
         b[0]--;
         return true;
      }
   }

   @Nullable
   private static String unable(ServerPlayer p) {
      if (p.hasDisconnected() || p.isRemoved()) {
         return "disconnect";
      } else if (!p.isAlive()) {
         return "death";
      } else if (CloverStats.recentCombat(p) || FightGroups.inPrivateArena(p)) {
         return "combat";
      } else if (CloverTaskLock.sceneActive(p)) {
         return "cutscene";
      } else {
         return !CloverTaskLock.active(p) && !CloverRaceRoll.held(p) && !p.isSpectator() ? null : "task";
      }
   }

   private static boolean inReach(ServerPlayer p, ServerPlayer o, boolean running) {
      int reach = TradeRules.reach(Parties.together(p, o), running);
      return p.level() == o.level() && p.distanceToSqr(o) <= (double)reach * reach;
   }

   public static List<TradePayloads.NearbyRow> nearbyRows(ServerPlayer p) {
      long now = p.level().getServer().getTickCount();
      List<TradePayloads.NearbyRow> rows = new ArrayList<>();

      for (ServerPlayer o : p.level().players()) {
         if (o != p && !o.isSpectator() && FightGroups.canReceive(p, o) && inReach(p, o, false)) {
            rows.add(
               new TradePayloads.NearbyRow(
                  o.getUUID(),
                  name(o),
                  StatusLabels.id(o),
                  Math.round(p.distanceTo(o)),
                  Parties.together(p, o),
                  unable(o) == null && !trading.containsKey(o.getUUID()) && !isCommitting(o.getUUID()) && requests.commitRefusal(o.getUUID(), now) == null
               )
            );
         }
      }

      rows.sort(Comparator.comparingInt(TradePayloads.NearbyRow::distance).thenComparing(TradePayloads.NearbyRow::name));
      return List.copyOf(rows.subList(0, Math.min(rows.size(), 128)));
   }

   private static void nearby(ServerPlayer p, long now) {
      Long last = nearbyAt.get(p.getUUID());
      if (last == null || now - last >= 20L) {
         nearbyAt.put(p.getUUID(), now);
         PacketDistributor.sendToPlayer(p, new TradePayloads.NearbyPayload(nearbyRows(p)), new CustomPacketPayload[0]);
      }
   }

   @Nullable
   public static String requestRefusal(ServerPlayer p, UUID target) {
      MinecraftServer server = p.level().getServer();
      long now = server.getTickCount();
      if (p.getUUID().equals(target)) {
         return "self";
      } else {
         return Parties.isBlocked(p.getUUID(), target) ? "blocked" : cannotStart(p, server.getPlayerList().getPlayer(target), now);
      }
   }

   @Nullable
   private static String cannotStart(ServerPlayer p, @Nullable ServerPlayer o, long now) {
      if (journal == null || journal.broken() || io == null) {
         return "closed";
      } else if (isCommitting(p.getUUID())) {
         return "finishing";
      } else if (trading.containsKey(p.getUUID())) {
         return "already_trading";
      } else {
         String mine = unable(p);
         if (mine != null) {
            return "you_" + mine;
         } else {
            String myRate = requests.commitRefusal(p.getUUID(), now);
            if (myRate != null) {
               return myRate;
            } else if (o != null && !o.isSpectator() && FightGroups.canReceive(p, o) && inReach(p, o, false)) {
               return unable(o) == null && !trading.containsKey(o.getUUID()) && !isCommitting(o.getUUID()) && requests.commitRefusal(o.getUUID(), now) == null
                  ? null
                  : "not_free";
            } else {
               return "too_far";
            }
         }
      }
   }

   private static void request(ServerPlayer p, UUID target, long now) {
      MinecraftServer server = p.level().getServer();
      ServerPlayer o = server.getPlayerList().getPlayer(target);
      String no = p.getUUID().equals(target) ? "self" : (Parties.isBlocked(p.getUUID(), target) ? "blocked" : cannotStart(p, o, now));
      if (no == null) {
         no = requests.ask(p.getUUID(), target, Parties.isBlocked(target, p.getUUID()), now);
      }

      if (no != null) {
         error(p, no);
         sync(p);
      } else {
         notice(server, p.getUUID(), "asked", name(o));
         sync(p);
         if (!requests.outgoing(p.getUUID()).hidden()) {
            notice(server, target, "asks_you", name(p));
            sync(o);
         }
      }
   }

   private static void acceptRequest(ServerPlayer p, UUID from, long now) {
      MinecraftServer server = p.level().getServer();
      if (!Parties.isBlocked(p.getUUID(), from) && !Parties.isBlocked(from, p.getUUID())) {
         ServerPlayer o = server.getPlayerList().getPlayer(from);
         String no = cannotStart(p, o, now);
         if (no == null && !requests.take(from, p.getUUID(), now)) {
            no = "no_request";
         }

         if (no != null) {
            error(p, no);
            sync(p);
         } else {
            dropRequests(p);
            dropRequests(o);
            TradeService.Session s = new TradeService.Session(
               TradeRules.newTrade(UUID.randomUUID().toString(), o.getStringUUID(), p.getStringUUID()), o, p, now
            );
            trading.put(o.getUUID(), s);
            trading.put(p.getUUID(), s);
            sessions.add(s);
            notice(server, from, "started", name(p));
            sync(s);
         }
      } else {
         dropBetween(server, from, p.getUUID());
         error(p, "no_request");
         sync(p);
      }
   }

   private static void dropRequests(ServerPlayer p) {
      MinecraftServer server = p.level().getServer();

      for (TradeRequests.Request r : requests.drop(p.getUUID())) {
         UUID other = r.from().equals(p.getUUID()) ? r.to() : r.from();
         if (!r.hidden() || other.equals(r.from())) {
            sync(server, other);
         }
      }
   }

   private static void dropBetween(MinecraftServer server, UUID a, UUID b) {
      for (TradeRequests.Request r : requests.dropBetween(a, b)) {
         sync(server, r.from());
         if (!r.hidden()) {
            sync(server, r.to());
         }
      }
   }

   static int foodAmount(long amount) {
      if (amount < 0L) {
         return -1;
      } else {
         return amount > 2147483647L ? Integer.MAX_VALUE : (int)amount;
      }
   }

   private static void tradeAction(ServerPlayer p, TradePayloads.Action action, TradePayloads.ActionPayload msg, long now) {
      TradeService.Session s = trading.get(p.getUUID());
      if (s == null || !s.state.id().equals(msg.target().toString())) {
         sync(p);
      } else if (s.committing) {
         error(p, "finishing");
         sync(p);
      } else if (action == TradePayloads.Action.CANCEL || action == TradePayloads.Action.CLOSE_MENU) {
         cancel(s, action == TradePayloads.Action.CANCEL ? "cancel" : "menu", p);
      } else if (check(s, now)) {
         int side = s.side(p);
         TradeRules.State was = s.state;

         TradeRules.Result r = switch (action) {
            case ADD_TRINKET -> TradeRules.addTrinket(was, side, msg.version(), msg.item(), holdings(p), now);
            case REMOVE_TRINKET -> TradeRules.removeTrinket(was, side, msg.version(), msg.item(), now);
            case SET_FOOD -> TradeRules.setFood(was, side, msg.version(), msg.item(), foodAmount(msg.amount()), holdings(p), now);
            case SET_YULE -> TradeRules.setYule(was, side, msg.version(), msg.amount(), holdings(p), now);
            case LOCK -> lock(s, side, msg.version(), now);
            case UNLOCK -> TradeRules.unlock(was, side, msg.version());
            case ACCEPT -> TradeRules.accept(was, side, msg.version());
            default -> new TradeRules.Result(was, null);
         };
         if (r.error() != null) {
            error(p, r.error().equals("not_tradeable") ? notTradeable(p, msg.item()) : r.error());
            sync(p);
         } else {
            if (r.state() != was) {
               s.lastActivity = now;
               if (!TradeRules.canCommit(r.state())) {
                  s.queued = false;
               }

               switch (action) {
                  case LOCK:
                  case ACCEPT:
                     s.undone[side] = TradePayloads.Undone.NOTHING;
                     break;
                  case UNLOCK:
                     s.undo(r.state(), side, "unlocked");
                     break;
                  default:
                     s.undo(r.state(), side, "changed");
               }

               s.state = r.state();
            }

            if (TradeRules.canCommit(s.state)) {
               enqueueCommit(s, now);
            } else {
               sync(s);
            }
         }
      }
   }

   private static TradeRules.Result lock(TradeService.Session s, int side, int version, long now) {
      TradeRules.Result r = TradeRules.lock(s.state, side, version, now);
      if (r.error() == null && r.state().confirm()) {
         TradeDeal deal = deal(s);
         String no = cannotReceive(deal, s.player(side));
         if (no != null) {
            return new TradeRules.Result(s.state, no);
         } else {
            no = cannotReceive(deal, s.player(1 - side));
            return no != null ? new TradeRules.Result(s.state, "their_" + no) : r;
         }
      } else {
         return r;
      }
   }

   private static String notTradeable(ServerPlayer p, String id) {
      RoadTrinkets.Collection c = RoadTrinkets.of(p);
      return c.piece(id) == null ? "not_owned" : (c.worn().containsValue(id) ? "worn" : "bound");
   }

   private static boolean check(TradeService.Session s, long now) {
      MinecraftServer server = s.level.getServer();

      for (int i = 0; i < 2; i++) {
         ServerPlayer p = s.player(i);
         String no = server.getPlayerList().getPlayer(p.getUUID()) != p ? "death" : (p.level() != s.level ? "dimension" : unable(p));
         if (no != null) {
            cancel(s, no, p);
            return false;
         }
      }

      if (!FightGroups.canReceive(s.a, s.b) || !inReach(s.a, s.b, true)) {
         cancel(s, "range", null);
         return false;
      } else if (now - s.lastActivity >= 3600L) {
         cancel(s, "idle", null);
         return false;
      } else {
         if (reconcile(s, now)) {
            if (!TradeRules.canCommit(s.state)) {
               s.queued = false;
            }

            sync(s);
         }

         return true;
      }
   }

   private static boolean reconcile(TradeService.Session s, long now) {
      TradeRules.State was = s.state;

      for (int i = 0; i < 2; i++) {
         ServerPlayer p = s.player(i);
         Object trinkets = RoadTrinkets.of(p);
         Object basket = p.getData(CloverAttachments.FARM_BASKET);
         long yule = Wallet.yule(p);
         if (s.seen[i * 2] != trinkets || s.seen[i * 2 + 1] != basket || s.seenYule[i] != yule) {
            s.seen[i * 2] = trinkets;
            s.seen[i * 2 + 1] = basket;
            s.seenYule[i] = yule;
            TradeRules.State next = TradeRules.reconcile(s.state, i, holdings(p), now);
            if (next != s.state) {
               s.undo(next, i, "changed");
            }
         }
      }

      return s.state != was;
   }

   private static void end(TradeService.Session s) {
      s.queued = false;
      s.committing = false;
      sessions.remove(s);
      trading.remove(s.a.getUUID(), s);
      trading.remove(s.b.getUUID(), s);
   }

   private static void cancel(TradeService.Session s, String why, @Nullable ServerPlayer by) {
      end(s);
      BlockClover.LOGGER.debug("Trade {} between {} and {} cancelled: {}", new Object[]{s.state.id(), name(s.a), name(s.b), why});

      for (int i = 0; i < 2; i++) {
         ServerPlayer p = s.player(i);
         String key = by == null ? "cancel." + why : (p == by ? "cancel.you_" + why : "cancel.they_" + why);
         ServerPlayer now = s.level.getServer().getPlayerList().getPlayer(p.getUUID());
         if (now != null && !now.hasDisconnected()) {
            String other = name(s.player(1 - i));
            PacketDistributor.sendToPlayer(
               now,
               new TradePayloads.NoticePayload(
                  "cancel",
                  "blockclover.trade." + key,
                  other,
                  why,
                  by == null ? TradePayloads.Who.NOBODY : (p == by ? TradePayloads.Who.YOU : TradePayloads.Who.PARTNER),
                  List.of(),
                  List.of()
               ),
               new CustomPacketPayload[0]
            );
            toast(now, key, other);
            sync(now);
         }
      }
   }

   private static TradeDeal deal(TradeService.Session s) {
      return new TradeDeal(s.state.id(), System.currentTimeMillis(), half(s.a, s.state.a()), half(s.b, s.state.b()));
   }

   private static TradeDeal.Half half(ServerPlayer p, TradeRules.Side side) {
      return new TradeDeal.Half(p.getUUID(), name(p), pieces(p, side), side.food());
   }

   private static List<RoadTrinkets.Owned> pieces(ServerPlayer p, TradeRules.Side side) {
      RoadTrinkets.Collection c = RoadTrinkets.of(p);
      return side.trinkets().stream().map(c::piece).filter(Objects::nonNull).toList();
   }

   @Nullable
   private static String cannotReceive(TradeDeal deal, ServerPlayer p) {
      if (roomShort(deal, p) > 0) {
         return "no_room";
      } else {
         RoadTrinkets.Collection c = RoadTrinkets.of(p);
         return deal.receives(p.getUUID()).stream().anyMatch(o -> c.piece(o.id()) != null) ? "duplicate" : null;
      }
   }

   private static int roomShort(TradeDeal deal, ServerPlayer p) {
      FarmBasket after = deal.afterGiving(p.getUUID(), (FarmBasket)p.getData(CloverAttachments.FARM_BASKET));
      return deal.withoutRoom(p.getUUID(), CloverFarming.withHarvestSpace(p, after));
   }

   private static void enqueueCommit(TradeService.Session s, long now) {
      if (!s.committing && !s.queued) {
         if (now != lastCommitTick) {
            lastCommitTick = now;
            commitsThisTick = 0;
         }

         if (commitsThisTick < 1) {
            startCommit(s, now);
         } else {
            s.queued = true;
            commitQueue.add(s);
            sync(s);
         }
      }
   }

   private static void startCommit(TradeService.Session s, long now) {
      MinecraftServer server = s.level.getServer();
      String rateA = requests.commitRefusal(s.a.getUUID(), now);
      String rateB = requests.commitRefusal(s.b.getUUID(), now);
      if (rateA == null && rateB == null) {
         TradeDeal deal = deal(s);
         boolean whole = deal.a().trinkets().size() == s.state.a().trinkets().size() && deal.b().trinkets().size() == s.state.b().trinkets().size();
         String noA = cannotReceive(deal, s.a);
         String noB = cannotReceive(deal, s.b);
         if (whole && noA == null && noB == null && s.state.a().yule() == 0L && s.state.b().yule() == 0L && journal != null && !journal.broken() && io != null) {
            commitsThisTick++;
            s.committing = true;
            UUID aId = s.a.getUUID();
            UUID bId = s.b.getUUID();
            String tradeId = deal.id();
            committing.put(aId, tradeId);
            committing.put(bId, tradeId);
            TradeIo.Snapshot preA = TradeIo.capture(s.a, holder(s.a));
            TradeIo.Snapshot preB = TradeIo.capture(s.b, holder(s.b));
            TradeService.PendingCommit pc = new TradeService.PendingCommit(s, deal, preA, preB);
            activeCommits.put(aId, pc);
            activeCommits.put(bId, pc);
            Path playerDir = server.getPlayerList().getPlayerIo().getPlayerDir().toPath();
            TradeJournal j = journal;
            TradeIo worker = io;
            worker.execute(
               () -> {
                  boolean ok = false;

                  try {
                     if (pc.stage.get() != TradeService.CommitStage.PREPARING) {
                        return;
                     }

                     boolean savedA = TradeIo.saveSnapshot(
                        playerDir, aId, preA.tag(), preA.epoch(), h -> h.equals(preA.expected()), () -> pc.stage.get() == TradeService.CommitStage.PREPARING
                     );
                     if (!savedA || pc.stage.get() != TradeService.CommitStage.PREPARING) {
                        return;
                     }

                     boolean savedB = TradeIo.saveSnapshot(
                        playerDir, bId, preB.tag(), preB.epoch(), h -> h.equals(preB.expected()), () -> pc.stage.get() == TradeService.CommitStage.PREPARING
                     );
                     if (!savedB) {
                        return;
                     }

                     if (pc.stage.compareAndSet(TradeService.CommitStage.PREPARING, TradeService.CommitStage.JOURNAL_WRITING)) {
                        ok = j.add(deal);
                        pc.stage.set(ok ? TradeService.CommitStage.JOURNALED : TradeService.CommitStage.ABORTED);
                        return;
                     }
                  } catch (Exception var18x) {
                     BlockClover.LOGGER.error("Trade {} prepare failed", tradeId, var18x);
                     ok = j.ids().contains(tradeId);
                     pc.stage.set(ok ? TradeService.CommitStage.JOURNALED : TradeService.CommitStage.ABORTED);
                     return;
                  } finally {
                     boolean journaled = ok;
                     pc.prepared.complete(journaled);
                     mainThreadCallbacks.add(() -> {
                        if (pc.applied && !journaled) {
                           committing.remove(aId, tradeId);
                           committing.remove(bId, tradeId);
                        }

                        onPrepared(server, pc, journaled, null);
                     });
                  }
               }
            );
         } else {
            reopenWithErrors(s, now, noA, noB, "save_failed");
         }
      } else {
         reopenWithErrors(s, now, rateA, rateB, "save_failed");
      }
   }

   private static void onPrepared(MinecraftServer server, TradeService.PendingCommit pc, boolean ok, @Nullable UUID leavingPlayer) {
      if (!pc.applied) {
         pc.applied = true;
         TradeService.Session s = pc.session;
         UUID aId = s.a.getUUID();
         UUID bId = s.b.getUUID();
         String tradeId = pc.deal.id();
         activeCommits.remove(aId, pc);
         activeCommits.remove(bId, pc);
         long now = server.getTickCount();
         if (journal == null) {
            committing.remove(aId, tradeId);
            committing.remove(bId, tradeId);
         } else {
            boolean inJournal = ok || journal.ids().contains(tradeId);
            if (!inJournal) {
               s.committing = false;
               committing.remove(aId, tradeId);
               committing.remove(bId, tradeId);
               if (sessions.contains(s)) {
                  ServerPlayer onlineA = server.getPlayerList().getPlayer(aId);
                  ServerPlayer onlineB = server.getPlayerList().getPlayer(bId);
                  if (onlineA == null || onlineA.hasDisconnected()) {
                     cancel(s, "disconnect", s.a);
                  } else if (onlineB != null && !onlineB.hasDisconnected()) {
                     BlockClover.LOGGER.error("Trade {} between {} and {} refused: the world could not be saved", new Object[]{tradeId, name(s.a), name(s.b)});
                     reopenWithErrors(s, now, null, null, "save_failed");
                  } else {
                     cancel(s, "disconnect", s.b);
                  }
               }
            } else {
               requests.recordCommit(aId, bId, now);
               end(s);
               ServerPlayer curA = aId.equals(leavingPlayer) ? null : server.getPlayerList().getPlayer(aId);
               ServerPlayer curB = bId.equals(leavingPlayer) ? null : server.getPlayerList().getPlayer(bId);
               if (curA != null && curA.hasDisconnected()) {
                  curA = null;
               }

               if (curB != null && curB.hasDisconnected()) {
                  curB = null;
               }

               boolean appliedA = true;
               boolean appliedB = true;
               if (curA != null) {
                  try {
                     applyDealToOnline(curA, pc.deal);
                  } catch (RuntimeException var26) {
                     appliedA = false;
                     BlockClover.LOGGER.error("Trade {} apply failed for {}; locking until settle", new Object[]{tradeId, name(s.a), var26});
                     committing.put(aId, "settle:" + tradeId);
                  }
               }

               if (curB != null) {
                  try {
                     applyDealToOnline(curB, pc.deal);
                  } catch (RuntimeException var25) {
                     appliedB = false;
                     BlockClover.LOGGER.error("Trade {} apply failed for {}; locking until settle", new Object[]{tradeId, name(s.b), var25});
                     committing.put(bId, "settle:" + tradeId);
                  }
               }

               TradeIo.Snapshot postA = null;
               TradeIo.Snapshot postB = null;
               if (appliedA && curA != null && !curA.isRemoved() && !curA.isDeadOrDying()) {
                  try {
                     postA = TradeIo.capture(curA, holder(curA));
                  } catch (RuntimeException var24) {
                     BlockClover.LOGGER.error("Trade {} post-capture failed for {}; settle will flush", new Object[]{tradeId, name(s.a), var24});
                  }
               }

               if (appliedB && curB != null && !curB.isRemoved() && !curB.isDeadOrDying()) {
                  try {
                     postB = TradeIo.capture(curB, holder(curB));
                  } catch (RuntimeException var23) {
                     BlockClover.LOGGER.error("Trade {} post-capture failed for {}; settle will flush", new Object[]{tradeId, name(s.b), var23});
                  }
               }

               if (log != null) {
                  log.write(pc.deal);
               }

               if (appliedA) {
                  notifyDone(curA, name(s.b), pc.deal);
               } else {
                  notifySettlingOne(curA, name(s.b));
               }

               if (appliedB) {
                  notifyDone(curB, name(s.a), pc.deal);
               } else {
                  notifySettlingOne(curB, name(s.a));
               }

               boolean retryFast = !appliedA || !appliedB;
               if (retryFast) {
                  settleAt = Math.min(settleAt, now + 1L);
               }

               TradeJournal j = journal;
               TradeIo worker = io;
               if (j != null && worker != null) {
                  Path playerDir = server.getPlayerList().getPlayerIo().getPlayerDir().toPath();
                  TradeIo.Snapshot snapA = postA;
                  TradeIo.Snapshot snapB = postB;
                  worker.execute(
                     () -> {
                        boolean settled = false;

                        try {
                           settled = TradeCommit.finish(
                              pc.deal, j, () -> saveOrVerifyPost(playerDir, aId, snapA, tradeId), () -> saveOrVerifyPost(playerDir, bId, snapB, tradeId)
                           );
                        } catch (Exception var16x) {
                           BlockClover.LOGGER.error("Trade {} post-save failed; will retry via settle", tradeId, var16x);
                        } finally {
                           boolean okFinish = settled;
                           mainThreadCallbacks.add(() -> {
                              committing.remove(aId, tradeId);
                              committing.remove(bId, tradeId);
                              if (!okFinish && journal != null && !journal.pending().isEmpty()) {
                                 settleAt = Math.min(settleAt, (long)(server.getTickCount() + (retryFast ? 1 : 200)));
                              }
                           });
                        }
                     }
                  );
               } else {
                  committing.remove(aId, tradeId);
                  committing.remove(bId, tradeId);
               }
            }
         }
      }
   }

   private static boolean saveOrVerifyPost(Path playerDir, UUID id, @Nullable TradeIo.Snapshot snap, String tradeId) {
      return snap != null
         ? TradeIo.saveSnapshot(playerDir, id, snap.tag(), snap.epoch(), h -> h.state().applied().contains(tradeId))
         : TradeIo.savedHas(playerDir, id, tradeId);
   }

   private static void applyDealToOnline(ServerPlayer p, TradeDeal deal) {
      if (journal != null) {
         TradeDeal.Holder was = holder(p);
         TradeDeal.Holder next = deal.apply(p.getUUID(), was, journal.ids());
         if (next != was) {
            put(p, next);
            if (!next.state().owed().isEmpty()) {
               owed.add(p.getUUID());
            }
         }
      }
   }

   private static void notifyDone(@Nullable ServerPlayer p, String other, TradeDeal deal) {
      if (p != null && !p.hasDisconnected() && !p.isRemoved()) {
         if (!deal.a().food().isEmpty() || !deal.b().food().isEmpty()) {
            CloverFarming.basketChanged(p);
         }

         PacketDistributor.sendToPlayer(
            p,
            new TradePayloads.NoticePayload(
               "done",
               "blockclover.trade.done",
               other,
               "",
               TradePayloads.Who.NOBODY,
               deal.receives(p.getUUID()).stream().map(TradeService::shown).toList(),
               deal.receivesFood(p.getUUID())
            ),
            new CustomPacketPayload[0]
         );
         toast(p, "done", other);
         sync(p);
      }
   }

   private static void notifySettlingOne(@Nullable ServerPlayer p, String other) {
      if (p != null && !p.hasDisconnected() && !p.isRemoved()) {
         PacketDistributor.sendToPlayer(
            p,
            new TradePayloads.NoticePayload("notice", "blockclover.trade.settling", other, "settling", TradePayloads.Who.NOBODY, List.of(), List.of()),
            new CustomPacketPayload[0]
         );
         toast(p, "settling", other);
         sync(p);
      }
   }

   private static void reopenWithErrors(TradeService.Session s, long now, @Nullable String noA, @Nullable String noB, String fallback) {
      String what = !"no_room".equals(noA) && !"no_room".equals(noB) ? (noA != null ? noA : (noB != null ? noB : fallback)) : "no_room";
      s.undo(TradeRules.reopen(s.state, now), noA == null && noB == null ? -1 : (noA != null ? 0 : 1), what);
      if (noA != null && noB != null) {
         s.undone[1] = new TradePayloads.Undone(what, TradePayloads.Who.YOU, s.undone[1].acceptCleared());
      }

      error(s.a, noA != null ? noA : (noB != null ? "their_" + noB : fallback));
      error(s.b, noB != null ? noB : (noA != null ? "their_" + noA : fallback));
      sync(s);
   }

   private static TradeRules.Holdings holdings(ServerPlayer p) {
      RoadTrinkets.Collection c = RoadTrinkets.of(p);
      LootRules.Data d = LootRules.data();
      Set<String> trinkets = new HashSet<>();

      for (RoadTrinkets.Owned o : c.pieces()) {
         LootRules.Base base = LootRules.findBase(d, o.base());
         if (base != null
            && !base.isBound()
            && !o.bound()
            && LootRules.rarityOrder(d, o.rarity()) >= 0
            && !o.id().isEmpty()
            && o.id().length() <= 64
            && !c.worn().containsValue(o.id())) {
            trinkets.add(o.id());
         }
      }

      FarmBasket basket = (FarmBasket)p.getData(CloverAttachments.FARM_BASKET);
      Map<String, Integer> food = new HashMap<>();
      if (basket.schema() == 1) {
         for (FarmBasket.Slot slot : basket.slots()) {
            food.merge(slot.item(), slot.count(), Integer::sum);
         }
      }

      return new TradeRules.Holdings(trinkets, food, Wallet.yule(p));
   }

   public static TradeState state(ServerPlayer p) {
      return (TradeState)p.getData(CloverAttachments.TRADE_STATE);
   }

   private static TradeDeal.Holder holder(ServerPlayer p) {
      return new TradeDeal.Holder(RoadTrinkets.of(p), (FarmBasket)p.getData(CloverAttachments.FARM_BASKET), state(p));
   }

   private static void put(ServerPlayer p, TradeDeal.Holder next) {
      if (RoadTrinkets.of(p) != next.trinkets()) {
         p.setData(CloverAttachments.ROAD_TRINKETS, next.trinkets());
      }

      CloverFarming.setTradedBasket(p, next.basket());
      p.setData(CloverAttachments.TRADE_STATE, next.state());
   }

   private static void sync(TradeService.Session s) {
      sync(s.a);
      sync(s.b);
   }

   private static void sync(MinecraftServer server, UUID id) {
      ServerPlayer p = server.getPlayerList().getPlayer(id);
      if (p != null) {
         sync(p);
      }
   }

   private static void sync(ServerPlayer p) {
      PacketDistributor.sendToPlayer(p, view(p), new CustomPacketPayload[0]);
   }

   public static TradePayloads.StatePayload view(ServerPlayer p) {
      MinecraftServer server = p.level().getServer();
      long now = server.getTickCount();
      List<TradePayloads.RequestView> rows = new ArrayList<>();
      TradeRequests.Request out = requests.outgoing(p.getUUID());
      if (out != null) {
         rows.add(view(server, out, false, now));
      }

      for (TradeRequests.Request r : requests.incoming(p.getUUID())) {
         if (rows.size() < 32) {
            rows.add(view(server, r, true, now));
         }
      }

      TradeService.Session s = trading.get(p.getUUID());
      Optional<TradePayloads.TradeView> trade = Optional.empty();
      if (s != null) {
         int side = s.side(p);
         trade = Optional.of(
            new TradePayloads.TradeView(
               UUID.fromString(s.state.id()),
               s.state.version(),
               s.state.confirm(),
               (int)Math.max(0L, s.state.cooldownUntil() - now),
               view(s, side),
               view(s, 1 - side),
               s.undone[side],
               roomShort(deal(s), p)
            )
         );
      }

      return new TradePayloads.StatePayload(rows, requests.waitTicks(p.getUUID(), now), trade);
   }

   private static TradePayloads.RequestView view(MinecraftServer server, TradeRequests.Request r, boolean incoming, long now) {
      UUID other = incoming ? r.from() : r.to();
      ServerPlayer o = server.getPlayerList().getPlayer(other);
      return new TradePayloads.RequestView(
         other,
         name(server, other),
         o == null ? "" : StatusLabels.id(o),
         o != null && Parties.together(o, server.getPlayerList().getPlayer(incoming ? r.to() : r.from())),
         incoming,
         (int)Math.max(0L, r.expires() - now)
      );
   }

   private static TradePayloads.SideView view(TradeService.Session s, int i) {
      TradeRules.Side side = s.state.side(i);
      ServerPlayer p = s.player(i);
      return new TradePayloads.SideView(
         p.getUUID(),
         name(p),
         pieces(p, side).stream().map(TradeService::shown).toList(),
         side.food(),
         side.yule(),
         (side.locked() ? 1 : 0) | (side.accepted() ? 2 : 0),
         side.changed()
      );
   }

   private static RoadTrinkets.Owned shown(RoadTrinkets.Owned o) {
      return o.source().length() <= 128 ? o : new RoadTrinkets.Owned(o.id(), o.base(), o.rarity(), o.bound(), "");
   }

   private static String name(ServerPlayer p) {
      String n = p.getGameProfile().name();
      return n.length() > 16 ? n.substring(0, 16) : n;
   }

   private static String name(MinecraftServer server, UUID id) {
      ServerPlayer p = server.getPlayerList().getPlayer(id);
      return p == null ? "" : name(p);
   }

   private static void error(ServerPlayer p, String why) {
      BlockClover.LOGGER.debug("Trade: {} refused: {}", name(p), why);
      PacketDistributor.sendToPlayer(
         p,
         new TradePayloads.NoticePayload("error", "blockclover.trade.error." + why, "", "", TradePayloads.Who.NOBODY, List.of(), List.of()),
         new CustomPacketPayload[0]
      );
   }

   private static void notice(MinecraftServer server, UUID id, String what, String name) {
      ServerPlayer p = server.getPlayerList().getPlayer(id);
      if (p != null && !p.hasDisconnected()) {
         PacketDistributor.sendToPlayer(
            p,
            new TradePayloads.NoticePayload("notice", "blockclover.trade." + what, name, "", TradePayloads.Who.NOBODY, List.of(), List.of()),
            new CustomPacketPayload[0]
         );
         toast(p, what, name);
      }
   }

   private static void toast(ServerPlayer p, String what, String name) {
      PacketDistributor.sendToPlayer(
         p,
         new QuestNoticesPayload(List.of(new QuestState.Notice("trade", "blockclover.trade." + what, null, null, null, name, 0L, 0))),
         new CustomPacketPayload[0]
      );
   }

   private static enum CommitStage {
      PREPARING,
      JOURNAL_WRITING,
      JOURNALED,
      ABORTED;
   }

   private record MemoryVault(MinecraftServer server) implements TradeCommit.Vault {
      private ServerPlayer player(UUID id) {
         return Objects.requireNonNull(this.server.getPlayerList().getPlayer(id));
      }

      @Override
      public TradeDeal.Holder get(UUID id) {
         return TradeService.holder(this.player(id));
      }

      @Override
      public void set(UUID id, TradeDeal.Holder next) {
         TradeService.put(this.player(id), next);
      }

      @Override
      public boolean online(UUID id) {
         return this.server.getPlayerList().getPlayer(id) != null;
      }

      @Override
      public boolean save(UUID id) {
         throw new UnsupportedOperationException("Player saves run off-thread via TradeIo");
      }

      @Override
      public boolean savedHas(UUID id, String trade) {
         throw new UnsupportedOperationException("Disk checks run off-thread via TradeIo");
      }
   }

   private static final class PendingCommit {
      final TradeService.Session session;
      final TradeDeal deal;
      final TradeIo.Snapshot preA;
      final TradeIo.Snapshot preB;
      final AtomicReference<TradeService.CommitStage> stage = new AtomicReference<>(TradeService.CommitStage.PREPARING);
      final CompletableFuture<Boolean> prepared = new CompletableFuture<>();
      boolean applied;

      PendingCommit(TradeService.Session session, TradeDeal deal, TradeIo.Snapshot preA, TradeIo.Snapshot preB) {
         this.session = session;
         this.deal = deal;
         this.preA = preA;
         this.preB = preB;
      }
   }

   private static final class Session {
      TradeRules.State state;
      final ServerPlayer a;
      final ServerPlayer b;
      final ServerLevel level;
      long lastActivity;
      boolean queued;
      boolean committing;
      final Object[] seen = new Object[4];
      final long[] seenYule = new long[]{Long.MIN_VALUE, Long.MIN_VALUE};
      final TradePayloads.Undone[] undone = new TradePayloads.Undone[]{TradePayloads.Undone.NOTHING, TradePayloads.Undone.NOTHING};

      void undo(TradeRules.State next, int side, String what) {
         for (int i = 0; i < 2; i++) {
            boolean cleared = side != i && this.undone[i].acceptCleared() || this.state.side(i).accepted() && !next.side(i).accepted();
            this.undone[i] = new TradePayloads.Undone(
               what, side < 0 ? TradePayloads.Who.NOBODY : (side == i ? TradePayloads.Who.YOU : TradePayloads.Who.PARTNER), cleared
            );
         }

         this.state = next;
      }

      Session(TradeRules.State state, ServerPlayer a, ServerPlayer b, long now) {
         this.state = state;
         this.a = a;
         this.b = b;
         this.level = a.level();
         this.lastActivity = now;
      }

      ServerPlayer player(int side) {
         return side == 0 ? this.a : this.b;
      }

      int side(ServerPlayer p) {
         return p.getUUID().equals(this.a.getUUID()) ? 0 : 1;
      }

      boolean involves(UUID id) {
         return this.a.getUUID().equals(id) || this.b.getUUID().equals(id);
      }
   }
}
