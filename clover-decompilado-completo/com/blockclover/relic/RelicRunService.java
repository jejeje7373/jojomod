package com.blockclover.relic;

import com.blockclover.BlockClover;
import com.blockclover.combat.FighterEvents;
import com.blockclover.combat.FighterKits;
import com.blockclover.encounter.FightGroups;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.party.Parties;
import com.blockclover.release.ReleaseGate;
import com.blockclover.release.ReleaseSyncPayload;
import com.blockclover.relic.net.RelicPartyPayload;
import com.blockclover.relic.net.RelicRefusalPayload;
import com.blockclover.relic.place.PlaceDef;
import com.blockclover.relic.place.PlaceDefs;
import com.blockclover.relic.place.PlaceRun;
import com.blockclover.relic.place.PlaceService;
import com.blockclover.relic.reward.ScrollRewards;
import com.blockclover.worldgen.HageWorld;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.Map.Entry;
import java.util.stream.Collectors;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jspecify.annotations.Nullable;

public final class RelicRunService {
   static final String ACTOR = "blockclover_relic_actor";
   static final String BOSS = "blockclover_relic_boss";
   public static final String BAT = "blockclover_relic_bat";
   static final String RUN = "blockclover_relic_run:";
   private static final int DOOR_EVERY = 5;
   private static final int BOUNDS_EVERY = 20;
   private static final int NOTICE_GAP = 100;
   private static final int GATE_SYNC_GAP = 40;
   private static final Map<UUID, String> RUN_OF = new HashMap<>();
   private static final Map<UUID, Long> NOTICED = new HashMap<>();
   private static final Map<UUID, Long> GATE_SYNCED = new HashMap<>();
   private static final Set<UUID> DOOR_WALLED = new HashSet<>();
   @Nullable
   private static Map<String, Map<String, List<RelicRunService.Wave>>> waves;

   private RelicRunService() {
   }

   public static void register() {
      NeoForge.EVENT_BUS.addListener(e -> tick(e.getServer()));
      NeoForge.EVENT_BUS.addListener(e -> {
         if (e.getEntity() instanceof ServerPlayer p && RelicSwitch.on(p.level().getServer())) {
            died(p);
         }
      });
      NeoForge.EVENT_BUS.addListener(e -> {
         if (e.getEntity() instanceof ServerPlayer p) {
            outOfStrayPlace(p);
            PlaceService.refreshWalls(p, null);
         }
      });
      NeoForge.EVENT_BUS.addListener(e -> {
         if (e.getEntity() instanceof ServerPlayer p) {
            PlaceService.refreshWalls(p, null);
         }
      });
      NeoForge.EVENT_BUS.addListener(e -> {
         if (e.getEntity() instanceof ServerPlayer p) {
            DOOR_WALLED.remove(p.getUUID());
            if (p.level().dimension() != HageWorld.LEVEL && RUN_OF.containsKey(p.getUUID())) {
               left(p);
            } else {
               PlaceService.refreshWalls(p, null);
            }
         }
      });
      NeoForge.EVENT_BUS.addListener(e -> {
         if (e.getPlayer() == null) {
            e.getPlayerList().getPlayers().forEach(p -> PlaceService.refreshWalls(p, null));
         }
      });
      NeoForge.EVENT_BUS
         .addListener(
            e -> {
               if (e.loadedFromDisk()
                  && e.getEntity().entityTags().contains("blockclover_relic_actor")
                  && !PlaceService.hasActor(runOf(e.getEntity()), e.getEntity().getUUID())) {
                  e.setCanceled(true);
               }
            }
         );
      NeoForge.EVENT_BUS.addListener(e -> {
         RUN_OF.clear();
         NOTICED.clear();
         GATE_SYNCED.clear();
         DOOR_WALLED.clear();
         waves = null;
         PlaceService.clear();
      });
      NeoForge.EVENT_BUS.addListener(e -> {
         if (walled(e.getPlayer().getUUID())) {
            e.setCanceled(true);
         }
      });
      NeoForge.EVENT_BUS.addListener(e -> {
         if (e.getEntityLiving() instanceof ServerPlayer p && walled(p.getUUID())) {
            e.setCanceled(true);
         }
      });
      FighterEvents.onDefeated((level, fighter, owner, killer, kit) -> {
         if (fighter.entityTags().contains("blockclover_relic_boss") && RelicSwitch.on(level.getServer())) {
            won(level.getServer(), fighter);
         }
      });
      PlaceService.register();
   }

   private static void tick(MinecraftServer server) {
      int t = server.getTickCount();
      if (t % 5 == 0) {
         PlaceDefs places = RelicData.places();
         ServerLevel level = server.getLevel(HageWorld.LEVEL);
         if (places != null && level != null) {
            if (!RelicSwitch.on(server)) {
               sealedDoors(server, level, places, t);
            } else {
               RelicDefs defs = RelicData.defs();
               if (defs != null) {
                  doors(server, level, places, defs, t);
                  if (t % 20 == 0) {
                     bounds(server, places, defs);
                  }

                  PlaceService.check(server, level, places, t);
               }
            }
         }
      }
   }

   private static void sealedDoors(MinecraftServer server, ServerLevel level, PlaceDefs places, int tick) {
      HashSet<UUID> near = new HashSet<>();

      for (PlaceDef def : places.places().values()) {
         sealGate(def, def.door(), level, tick, near);
         def.shortcut().ifPresent(s -> sealGate(def, s, level, tick, near));
      }

      updateRefusals(server, near);
   }

   private static void sealGate(PlaceDef def, PlaceDef.Box gate, ServerLevel level, int tick, Set<UUID> near) {
      AABB box = box(gate);

      for (ServerPlayer p : level.getEntitiesOfClass(ServerPlayer.class, box.inflate(4.0, 1.0, 4.0))) {
         if (p.isAlive() && !p.isSpectator()) {
            UUID id = p.getUUID();
            near.add(id);
            PlaceService.refreshWalls(p, gate);
            boolean insideRoom = insideRefusedGate(p, def, gate);
            if (insideRoom) {
               toEntry(p, def);
            }

            if (insideRoom || box.inflate(1.0, 0.0, 1.0).contains(p.position())) {
               Long last = NOTICED.get(id);
               if (last == null || tick - last >= 100L) {
                  NOTICED.put(id, (long)tick);
                  PlaceService.notice(p, "blocked", "blockclover.relic.door.sealed", 0);
                  PacketDistributor.sendToPlayer(
                     p, new RelicRefusalPayload("door", "SEALED", "blockclover.relic.door.sealed", 0L, def.id()), new CustomPacketPayload[0]
                  );
               }
            }
         }
      }
   }

   private static void doors(MinecraftServer server, ServerLevel level, PlaceDefs places, RelicDefs defs, int tick) {
      HashSet<UUID> near = new HashSet<>();

      for (PlaceDef def : places.places().values()) {
         AABB door = box(def.door());

         for (ServerPlayer p : level.getEntitiesOfClass(ServerPlayer.class, door.inflate(4.0, 1.0, 4.0))) {
            if (p.isAlive() && !p.isSpectator() && !RUN_OF.containsKey(p.getUUID()) && open(p, def)) {
               Long synced = GATE_SYNCED.get(p.getUUID());
               if (synced == null || tick - synced >= 40L) {
                  GATE_SYNCED.put(p.getUUID(), (long)tick);
                  sendGateParty(p, def);
               }

               boolean refused = DOOR_WALLED.contains(p.getUUID());
               if (door.inflate(1.0, 0.0, 1.0).contains(p.position())) {
                  refused = !enter(server, p, def, defs, tick, false);
               }

               if (refused) {
                  near.add(p.getUUID());
                  PlaceService.refreshWalls(p, def.door());
                  if (insideRefusedGate(p, def, def.door())) {
                     toEntry(p, def);
                  }
               }
            }
         }
      }

      updateRefusals(server, near);
   }

   private static boolean insideRefusedGate(ServerPlayer p, PlaceDef def, PlaceDef.Box gate) {
      PlaceDef.Box inside = gate.equals(def.door()) ? def.rooms().getFirst().box() : def.bounds();
      boolean alongX = gate.max().x() - gate.min().x() >= gate.max().z() - gate.min().z();
      double depth = alongX
         ? (p.getZ() - gate.centerZ()) * (inside.centerZ() - gate.centerZ())
         : (p.getX() - gate.centerX()) * (inside.centerX() - gate.centerX());
      return depth >= 0.0 && def.rooms().stream().anyMatch(r -> r.box().contains(p.getX(), p.getY(), p.getZ()));
   }

   private static void updateRefusals(MinecraftServer server, Set<UUID> near) {
      for (UUID id : List.copyOf(DOOR_WALLED)) {
         if (!near.contains(id)) {
            ServerPlayer p = server.getPlayerList().getPlayer(id);
            if (p != null) {
               PlaceService.refreshWalls(p, null);
            }
         }
      }

      DOOR_WALLED.clear();
      DOOR_WALLED.addAll(near);
   }

   static void handleEnter(ServerPlayer p, String placeId, boolean enter) {
      MinecraftServer server = p.level().getServer();
      PlaceDefs places = RelicData.places();
      RelicDefs defs = RelicData.defs();
      PlaceDef def = places == null ? null : places.places().get(placeId);
      if (RelicSwitch.on(server) && def != null && defs != null && p.isAlive() && !p.isSpectator() && p.level().dimension() == HageWorld.LEVEL) {
         if (box(def.door()).inflate(8.0, 4.0, 8.0).contains(p.position())) {
            if (!open(p, def)) {
               if (enter) {
                  ReleaseGate.notice(p);
               }
            } else {
               GATE_SYNCED.put(p.getUUID(), (long)server.getTickCount());
               sendGateParty(p, def);
               if (!enter) {
                  sendGateStatus(server, p, def, defs);
               } else {
                  if (enter(server, p, def, defs, server.getTickCount(), true)) {
                     if (!def.bounds().contains(p.getX(), p.getY(), p.getZ())) {
                        ServerLevel level = server.getLevel(HageWorld.LEVEL);
                        if (level != null) {
                           p.teleportTo(level, def.door().centerX(), def.door().min().y(), def.door().centerZ(), Set.of(), p.getYRot(), p.getXRot(), true);
                        }
                     }
                  } else {
                     DOOR_WALLED.add(p.getUUID());
                     PlaceService.refreshWalls(p, def.door());
                     if (insideRefusedGate(p, def, def.door())) {
                        toEntry(p, def);
                     }
                  }
               }
            }
         }
      }
   }

   private static void sendGateParty(ServerPlayer p, PlaceDef def) {
      long nowMs = System.currentTimeMillis();
      ArrayList<RelicPartyPayload.GateMember> others = new ArrayList<>();

      for (ServerPlayer m : Parties.members(p)) {
         if (!m.getUUID().equals(p.getUUID())) {
            CloverGrimoires.Book book = CloverPlayerGrimoire.owned(m);
            RelicState.Lockout lock = RelicService.get(m).lockedOut(def.id(), nowMs).orElse(null);
            others.add(
               new RelicPartyPayload.GateMember(
                  m.getScoreboardName(),
                  book == null ? "" : book.id(),
                  lock == null ? 0L : lock.untilEpochMs(),
                  lock != null && lock.reason() == RelicState.Reason.DEATH
               )
            );
         }
      }

      PacketDistributor.sendToPlayer(p, RelicPartyPayload.gate(def.id(), others), new CustomPacketPayload[0]);
   }

   private static void sendGateStatus(MinecraftServer server, ServerPlayer p, PlaceDef def, RelicDefs defs) {
      long nowMs = System.currentTimeMillis();
      UUID id = p.getUUID();
      RelicRun.Kind kind = def.id().startsWith("hideout_") ? RelicRun.Kind.HIDEOUT : RelicRun.Kind.TOME;
      RelicRunRules.Entry preview = RelicRunRules.enter(
         RelicRunData.of(server).runs(),
         def.id(),
         kind,
         id,
         Parties.roster(id),
         RelicService.get(p).lockedOut(def.id(), nowMs),
         nowMs,
         defs.rules().relogGraceMs(),
         "preview"
      );
      if (!preview.admitted() && preview.door() != RelicRunRules.Door.LOCKED) {
         String key = preview.door() == RelicRunRules.Door.DIED_HERE ? "blockclover.relic.door.died_here" : "blockclover.relic.door.other_run";
         PacketDistributor.sendToPlayer(p, new RelicRefusalPayload("door", preview.door().name(), key, 0L, def.id()), new CustomPacketPayload[0]);
      } else {
         PacketDistributor.sendToPlayer(p, RelicRefusalPayload.clearDoor(def.id()), new CustomPacketPayload[0]);
      }
   }

   private static boolean open(ServerPlayer p, PlaceDef def) {
      ReleaseSyncPayload view = ReleaseGate.view(p);
      return view.stage() == Integer.MAX_VALUE || def.released(view.areas());
   }

   private static boolean enter(MinecraftServer server, ServerPlayer p, PlaceDef def, RelicDefs defs, int tick, boolean immediate) {
      long nowMs = System.currentTimeMillis();
      RelicRunData data = RelicRunData.of(server);
      UUID id = p.getUUID();
      RelicRun.Kind kind = def.id().startsWith("hideout_") ? RelicRun.Kind.HIDEOUT : RelicRun.Kind.TOME;
      RelicRunRules.Entry entry = RelicRunRules.enter(
         data.runs(),
         def.id(),
         kind,
         id,
         Parties.roster(id),
         RelicService.get(p).lockedOut(def.id(), nowMs),
         nowMs,
         defs.rules().relogGraceMs(),
         def.id() + "-" + UUID.randomUUID()
      );
      data.set(server, entry.runs());
      if (entry.admitted()) {
         RUN_OF.put(id, entry.runId());
         if (PlaceService.get(entry.runId()).isEmpty()) {
            PlaceService.start(entry.runId(), def, id);
         }

         DOOR_WALLED.remove(id);
         PlaceService.refreshWalls(p, null);
         if (entry.door() == RelicRunRules.Door.JOINED || entry.door() == RelicRunRules.Door.REJOINED) {
            roster(server, entry.runId());
         }

         if (entry.door() != RelicRunRules.Door.ALREADY_INSIDE) {
            BlockClover.LOGGER.info("Relics: {} {} run {}", new Object[]{p.getScoreboardName(), entry.door(), entry.runId()});
         }

         PacketDistributor.sendToPlayer(p, RelicRefusalPayload.clearDoor(def.id()), new CustomPacketPayload[0]);
         return true;
      } else {
         Long last = NOTICED.get(id);
         if (immediate || last == null || tick - last >= 100L) {
            NOTICED.put(id, (long)tick);
            int mins = entry.door() == RelicRunRules.Door.LOCKED ? (int)Math.max(1L, (entry.remainingMs() + 59999L) / 60000L) : 0;

            String key = switch (entry.door()) {
               case LOCKED -> "blockclover.relic.door.locked";
               case DIED_HERE -> "blockclover.relic.door.died_here";
               default -> "blockclover.relic.door.other_run";
            };
            PlaceService.notice(p, "blocked", key, mins);
            PacketDistributor.sendToPlayer(
               p,
               new RelicRefusalPayload("door", entry.door().name(), key, entry.door() == RelicRunRules.Door.LOCKED ? entry.remainingMs() : 0L, def.id()),
               new CustomPacketPayload[0]
            );
         }

         return false;
      }
   }

   private static void bounds(MinecraftServer server, PlaceDefs places, RelicDefs defs) {
      for (Entry<UUID, String> e : List.copyOf(RUN_OF.entrySet())) {
         ServerPlayer p = server.getPlayerList().getPlayer(e.getKey());
         if (p == null) {
            RUN_OF.remove(e.getKey());
         } else {
            PlaceDef def = PlaceService.get(e.getValue()).map(r -> places.places().get(r.placeId())).orElse(null);
            if (def == null || p.level().dimension() != HageWorld.LEVEL || !def.bounds().contains(p.getX(), p.getY(), p.getZ()) || !open(p, def)) {
               left(p);
            }
         }
      }

      RelicRunData data = RelicRunData.of(server);
      if (!data.runs().runs().isEmpty()) {
         RelicRunRules.Expiry expiry = RelicRunRules.expire(data.runs(), System.currentTimeMillis(), defs.rules().relogGraceMs());
         data.set(server, expiry.runs());
         expiry.failed().forEach(r -> end(server, r, false));
         expiry.won().forEach(r -> end(server, r, true));
      }
   }

   public static void left(ServerPlayer p) {
      String runId = RUN_OF.remove(p.getUUID());
      RelicSpells.onRunEntitiesDropped(List.of(p.getUUID()));
      RelicRunData data = RelicRunData.of(p.level().getServer());
      data.set(p.level().getServer(), RelicRunRules.left(data.runs(), p.getUUID(), System.currentTimeMillis()));
      if (runId != null) {
         PlaceService.memberOut(p, runId);
      }
   }

   static void endFailedByRelog(MinecraftServer server, RelicRuns before, RelicRuns after) {
      for (RelicRun r : after.runs().values()) {
         RelicRun was = before.runs().get(r.runId());
         if (!r.running() && was != null && was.running()) {
            end(server, r, false);
         }
      }
   }

   static void forget(UUID id) {
      RUN_OF.remove(id);
      DOOR_WALLED.remove(id);
      NOTICED.remove(id);
      GATE_SYNCED.remove(id);
   }

   private static void end(MinecraftServer server, RelicRun run, boolean won) {
      Set<UUID> runEntities = new HashSet<>(run.alive());
      runEntities.addAll(run.away().keySet());
      runEntities.addAll(run.members());
      PlaceService.get(run.runId()).ifPresent(pr -> pr.actors().values().forEach(runEntities::addAll));
      RelicSpells.onRunEntitiesDropped(runEntities);
      RUN_OF.values().removeIf(run.runId()::equals);
      PlaceService.end(server, run, won);
      BlockClover.LOGGER.info("Relics: run {} in {} ended ({})", new Object[]{run.runId(), run.dungeonId(), won ? "won" : "failed"});
   }

   private static void died(ServerPlayer p) {
      RelicDefs defs = RelicData.defs();
      MinecraftServer server = p.level().getServer();
      RelicRunData data = RelicRunData.of(server);
      Optional<RelicRun> mine = data.runs().of(p.getUUID());
      if (defs != null && !mine.isEmpty()) {
         long nowMs = System.currentTimeMillis();
         RelicRunRules.Death death = RelicRunRules.died(data.runs(), p.getUUID(), defs.rules(), nowMs);
         data.set(server, death.runs());
         if (death.lockoutUntil() > 0L) {
            RelicService.set(p, RelicService.get(p).lockout(mine.get().dungeonId(), death.lockoutUntil(), RelicState.Reason.DEATH));
         }

         RUN_OF.remove(p.getUUID());
         RelicSpells.onRunEntitiesDropped(List.of(p.getUUID()));
         PlaceService.memberOut(p, mine.get().runId());
         if (death.failed() != null) {
            end(server, death.failed(), false);
         } else {
            roster(server, mine.get().runId());
         }
      }
   }

   private static void won(MinecraftServer server, Mob boss) {
      RelicDefs defs = RelicData.defs();
      String runId = runOf(boss);
      RelicRunData data = RelicRunData.of(server);
      RelicRun run = runId == null ? null : data.runs().get(runId).orElse(null);
      if (defs != null && run != null && run.running()) {
         Set<UUID> at = FighterEvents.defeatParticipants(boss).stream().<UUID>map(Entity::getUUID).filter(run.alive()::contains).collect(Collectors.toSet());
         PlayerList players = server.getPlayerList();
         RelicRunRules.Win win = RelicRunRules.won(
            data.runs(),
            runId,
            defs.rules(),
            System.currentTimeMillis(),
            u -> {
               ServerPlayer px = players.getPlayer(u);
               return px != null && at.contains(u)
                  ? RelicRunRules.offer(ScrollRewards.rewardPool(defs, run), RelicService.get(px), defs.rules().pickOfferCount())
                  : List.of();
            }
         );
         data.set(server, win.runs(), at);
         HashMap<UUID, List<String>> offered = new HashMap<>();

         for (RelicRunRules.Award award : win.awards()) {
            if (at.contains(award.player()) && award.pick() != null) {
               offered.put(award.player(), award.pick().options());
            }
         }

         PlaceService.won(server, runId, run.dungeonId(), at, offered);

         for (RelicRunRules.Award awardx : win.awards()) {
            ServerPlayer p = players.getPlayer(awardx.player());
            if (p != null && at.contains(awardx.player())) {
               RelicService.set(p, RelicRunRules.award(RelicService.get(p), run.dungeonId(), awardx));
            }
         }

         BlockClover.LOGGER.info("Relics: run {} won by {}", runId, at.size());
      }
   }

   static boolean canRejoin(ServerPlayer p, RelicRuns runs) {
      RelicRun run = runs.of(p.getUUID()).orElse(null);
      if (run == null) {
         return true;
      } else {
         PlaceDefs places = RelicData.places();
         PlaceDef def = places == null ? null : places.places().get(run.dungeonId());
         return def != null && open(p, def);
      }
   }

   static void toEntrance(ServerPlayer p) {
      PlaceDefs places = RelicData.places();
      RelicRun run = RelicRunData.of(p.level().getServer()).runs().of(p.getUUID()).orElse(null);
      PlaceDef def = places != null && run != null ? places.places().get(run.dungeonId()) : null;
      if (def != null && open(p, def)) {
         toEntry(p, def);
         RUN_OF.put(p.getUUID(), run.runId());
         if (PlaceService.get(run.runId()).isEmpty()) {
            PlaceService.start(run.runId(), def, p.getUUID());
         }
      }
   }

   private static void outOfStrayPlace(ServerPlayer p) {
      PlaceDefs places = RelicData.places();
      if (places != null && !p.isSpectator() && !RUN_OF.containsKey(p.getUUID()) && p.level().dimension() == HageWorld.LEVEL) {
         for (PlaceDef def : places.places().values()) {
            if ((!box(def.door()).contains(p.position()) || insideRefusedGate(p, def, def.door()))
               && def.rooms().stream().anyMatch(r -> r.box().contains(p.getX(), p.getY(), p.getZ()))) {
               toEntry(p, def);
               return;
            }
         }
      }
   }

   public static void toEntry(ServerPlayer p, PlaceDef def) {
      ServerLevel level = p.level().getServer().getLevel(HageWorld.LEVEL);
      if (level != null) {
         PlaceDef.Pos e = def.entry();
         if (ReleaseGate.allows(p, e.x() + 0.5, e.z() + 0.5)) {
            p.teleportTo(level, e.x() + 0.5, e.y(), e.z() + 0.5, Set.of(), p.getYRot(), p.getXRot(), true);
         }
      }
   }

   private static void roster(MinecraftServer server, String runId) {
      RelicRun run = RelicRunData.of(server).runs().get(runId).orElse(null);
      ServerLevel level = server.getLevel(HageWorld.LEVEL);
      if (run != null && level != null) {
         HashSet<UUID> roster = new HashSet<>(run.alive());
         roster.addAll(run.away().keySet());
         if (!roster.isEmpty()) {
            PlaceService.get(runId).ifPresent(pr -> pr.actors().values().forEach(ids -> ids.forEach(id -> {
               Entity e = level.getEntity(id);
               if (e != null) {
                  FightGroups.setRoster(e, roster);
               }
            })));
         }
      }
   }

   public static Set<UUID> spawn(ServerLevel level, PlaceDef def, String roomId, PlaceRun run, UUID owner) {
      List<RelicRunService.Wave> rows = waves().getOrDefault(def.id(), Map.of()).getOrDefault(roomId, List.of());
      RelicRun relic = RelicRunData.of(level.getServer()).runs().get(run.runId()).orElse(null);
      if (!rows.isEmpty() && relic != null) {
         HashSet<UUID> roster = new HashSet<>(relic.alive());
         roster.addAll(relic.away().keySet());
         HashSet<UUID> ids = new HashSet<>();

         for (RelicRunService.Wave w : rows) {
            for (int i = 0; i < w.count(); i++) {
               double a = i * Math.PI * 2.0 / Math.max(1, w.count());
               double r = w.count() > 1 ? 1.5 : 0.0;
               Vec3 at = w.anchor().add(Math.cos(a) * r, 0.0, Math.sin(a) * r);
               Mob m = FightGroups.withRoster(owner, Set.copyOf(roster), () -> {
                  Mob mob = FighterKits.spawnEncounter(level, w.kit(), w.level(), at, 180.0F, owner, "", (Component)null, true, null);
                  if (mob != null && w.boss()) {
                     FightGroups.setClaim(mob, owner, true);
                  }

                  return mob;
               });
               if (m == null) {
                  BlockClover.LOGGER.warn("Relics: kit {} for {}/{} did not spawn", new Object[]{w.kit(), def.id(), roomId});
               } else {
                  m.addTag("blockclover_relic_actor");
                  m.addTag("blockclover_relic_run:" + run.runId());
                  if (w.boss()) {
                     m.addTag("blockclover_relic_boss");
                  }

                  if (w.kit().contains("bat")) {
                     m.addTag("blockclover_relic_bat");
                  }

                  ids.add(m.getUUID());
               }
            }
         }

         return ids;
      } else {
         return Set.of();
      }
   }

   @Nullable
   static String runOf(Entity actor) {
      for (String tag : actor.entityTags()) {
         if (tag.startsWith("blockclover_relic_run:")) {
            return tag.substring("blockclover_relic_run:".length());
         }
      }

      return null;
   }

   private static boolean walled(UUID player) {
      return RUN_OF.containsKey(player) || DOOR_WALLED.contains(player);
   }

   @Nullable
   public static String runOf(UUID player) {
      return RUN_OF.get(player);
   }

   private static Map<String, Map<String, List<RelicRunService.Wave>>> waves() {
      if (waves != null) {
         return waves;
      } else {
         HashMap<String, Map<String, List<RelicRunService.Wave>>> out = new HashMap<>();

         try (InputStream in = RelicRunService.class.getResourceAsStream("/data/blockclover/relic/waves.json")) {
            if (in == null) {
               BlockClover.LOGGER.warn("Relics: data/blockclover/relic/waves.json is missing; dungeon rooms spawn nothing and clear at once");
            } else {
               JsonObject root = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();

               for (Entry<String, JsonElement> place : root.entrySet()) {
                  HashMap<String, List<RelicRunService.Wave>> rooms = new HashMap<>();

                  for (Entry<String, JsonElement> room : place.getValue().getAsJsonObject().entrySet()) {
                     ArrayList<RelicRunService.Wave> list = new ArrayList<>();

                     for (JsonElement el : room.getValue().getAsJsonArray()) {
                        JsonObject o = el.getAsJsonObject();
                        JsonArray a = o.getAsJsonArray("anchor");
                        list.add(
                           new RelicRunService.Wave(
                              o.get("kit").getAsString(),
                              o.has("count") ? o.get("count").getAsInt() : 1,
                              new Vec3(a.get(0).getAsInt() + 0.5, a.get(1).getAsInt(), a.get(2).getAsInt() + 0.5),
                              o.has("boss") && o.get("boss").getAsBoolean(),
                              o.has("level") ? o.get("level").getAsInt() : 10
                           )
                        );
                     }

                     rooms.put(room.getKey(), List.copyOf(list));
                  }

                  out.put(place.getKey(), Map.copyOf(rooms));
               }
            }
         } catch (Exception var15) {
            BlockClover.LOGGER.warn("Relics: waves.json could not be read ({}); dungeon rooms spawn nothing", var15.toString());
            out.clear();
         }

         waves = Map.copyOf(out);
         return waves;
      }
   }

   static AABB box(PlaceDef.Box b) {
      return new AABB(b.min().x(), b.min().y(), b.min().z(), b.max().x() + 1, b.max().y() + 1, b.max().z() + 1);
   }

   record Wave(String kit, int count, Vec3 anchor, boolean boss, int level) {
   }
}
