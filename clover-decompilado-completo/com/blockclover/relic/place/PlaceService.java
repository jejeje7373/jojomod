package com.blockclover.relic.place;

import com.blockclover.BlockClover;
import com.blockclover.audio.CloverPlayerSounds;
import com.blockclover.combat.HitFeelSend;
import com.blockclover.combat.HitStun;
import com.blockclover.combat.TellPayload;
import com.blockclover.combat.TellShape;
import com.blockclover.encounter.SoftWallRules;
import com.blockclover.encounter.SoftWalls;
import com.blockclover.magic.CloverCastService;
import com.blockclover.network.LootRevealPayload;
import com.blockclover.quest.QuestNoticesPayload;
import com.blockclover.quest.QuestState;
import com.blockclover.relic.RelicData;
import com.blockclover.relic.RelicRun;
import com.blockclover.relic.RelicRunData;
import com.blockclover.relic.RelicRunService;
import com.blockclover.relic.RelicRuns;
import com.blockclover.relic.RelicService;
import com.blockclover.relic.RelicState;
import com.blockclover.relic.RelicSwitch;
import com.blockclover.relic.net.RelicPartyPayload;
import com.blockclover.relic.reward.ScrollRewards;
import com.blockclover.trade.TradeService;
import com.blockclover.worldgen.HageWorld;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.Map.Entry;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickBlock;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jspecify.annotations.Nullable;

public final class PlaceService {
   private static PlaceRuns runs = PlaceRuns.EMPTY;
   private static final Map<String, UUID> OWNER = new HashMap<>();
   private static final Map<String, Set<UUID>> AFTERGLOW = new HashMap<>();
   private static final Map<String, String> AFTERGLOW_PLACE = new HashMap<>();
   private static final Map<String, Map<UUID, String>> WINNER_NAMES = new HashMap<>();
   private static final Map<String, Set<UUID>> CHOSEN = new HashMap<>();
   private static final Map<String, Map<UUID, List<String>>> OFFERED = new HashMap<>();
   private static final Map<String, Long> LAST = new HashMap<>();
   private static final Map<UUID, Map<BlockPos, BlockState>> SENT = new HashMap<>();
   private static final Set<String> MISSING = new TreeSet<>();

   private PlaceService() {
   }

   public static void register() {
      NeoForge.EVENT_BUS.addListener(e -> use(e));
      NeoForge.EVENT_BUS.addListener(e -> resend(e.getPlayer(), e.getPos().x(), e.getPos().z()));
      NeoForge.EVENT_BUS.addListener(e -> SENT.remove(e.getEntity().getUUID()));
      NeoForge.EVENT_BUS.addListener(e -> SENT.remove(e.getEntity().getUUID()));
      NeoForge.EVENT_BUS.addListener(e -> {
         if (e.getEntity() instanceof ServerPlayer p && e.getInflictedDamage() > 0.0F) {
            cancelLeave(p);
         }
      });
      NeoForge.EVENT_BUS
         .addListener(
            e -> e.getDispatcher()
               .register(
                  (LiteralArgumentBuilder)Commands.literal("clover")
                     .then(Commands.literal("relic").then(Commands.literal("leave").executes(PlaceService::leave)))
               )
         );
   }

   public static Optional<PlaceRun> get(@Nullable String runId) {
      return runId == null ? Optional.empty() : runs.get(runId);
   }

   public static boolean hasActor(@Nullable String runId, UUID actor) {
      return get(runId).filter(r -> r.actors().values().stream().anyMatch(s -> s.contains(actor))).isPresent();
   }

   public static void start(String runId, PlaceDef def, UUID owner) {
      runs = runs.start(runId, def, runId.hashCode());
      OWNER.put(runId, owner);
   }

   public static void won(MinecraftServer server, String runId, String placeId, Set<UUID> winners, Map<UUID, List<String>> offered) {
      get(runId).ifPresent(r -> runs = runs.put(VaultRules.onWin(r)));
      AFTERGLOW.put(runId, Set.copyOf(winners));
      AFTERGLOW_PLACE.put(runId, placeId);
      OFFERED.put(runId, Map.copyOf(offered));
      HashMap<UUID, String> names = new HashMap<>();
      HashSet<UUID> chosen = new HashSet<>();

      for (UUID u : winners) {
         ServerPlayer p = server.getPlayerList().getPlayer(u);
         if (p != null) {
            refreshWalls(p, null);
         }

         names.put(u, p != null ? p.getScoreboardName() : u.toString().substring(0, 8));
         if (!offered.containsKey(u)) {
            chosen.add(u);
         }
      }

      WINNER_NAMES.put(runId, names);
      CHOSEN.put(runId, chosen);
      syncChoiceParty(server, runId);
   }

   public static void onPickTaken(ServerPlayer player, String pickId) {
      int colon = pickId.lastIndexOf(58);
      if (colon > 0) {
         String runId = pickId.substring(0, colon);
         Set<UUID> winners = AFTERGLOW.get(runId);
         if (winners != null && winners.contains(player.getUUID())) {
            CHOSEN.computeIfAbsent(runId, ignored -> new HashSet<>()).add(player.getUUID());
            syncChoiceParty(player.level().getServer(), runId);
         }
      }
   }

   public static void syncChoiceFor(ServerPlayer player) {
      MinecraftServer server = player.level().getServer();

      for (Entry<String, Set<UUID>> e : AFTERGLOW.entrySet()) {
         if (e.getValue().contains(player.getUUID())) {
            sendChoiceParty(server, e.getKey(), player);
            return;
         }
      }
   }

   private static void syncChoiceParty(MinecraftServer server, String runId) {
      Set<UUID> winners = AFTERGLOW.get(runId);
      if (winners != null) {
         for (UUID u : winners) {
            ServerPlayer p = server.getPlayerList().getPlayer(u);
            if (p != null) {
               sendChoiceParty(server, runId, p);
            }
         }
      }
   }

   private static void sendChoiceParty(MinecraftServer server, String runId, ServerPlayer to) {
      Set<UUID> winners = AFTERGLOW.get(runId);
      if (winners != null) {
         String placeId = AFTERGLOW_PLACE.getOrDefault(runId, "");
         Map<UUID, String> names = WINNER_NAMES.getOrDefault(runId, Map.of());
         Set<UUID> chosen = CHOSEN.getOrDefault(runId, Set.of());
         ArrayList<RelicPartyPayload.ChoiceMember> others = new ArrayList<>();

         for (UUID u : winners) {
            if (!u.equals(to.getUUID())) {
               ServerPlayer online = server.getPlayerList().getPlayer(u);
               String name = online != null ? online.getScoreboardName() : names.getOrDefault(u, u.toString().substring(0, 8));
               others.add(new RelicPartyPayload.ChoiceMember(name, chosen.contains(u)));
            }
         }

         PacketDistributor.sendToPlayer(to, RelicPartyPayload.choice(placeId, others), new CustomPacketPayload[0]);
      }
   }

   public static void end(MinecraftServer server, RelicRun run, boolean won) {
      PlaceRun pr = runs.get(run.runId()).orElse(null);
      if (pr != null) {
         discard(server, pr.actors().values());

         for (String room : List.copyOf(pr.actors().keySet())) {
            pr = pr.withActors(room, null);
         }

         runs = runs.put(pr);
         if (won && AFTERGLOW.containsKey(run.runId())) {
            for (UUID id : run.alive()) {
               if (!AFTERGLOW.get(run.runId()).contains(id)) {
                  ServerPlayer p = server.getPlayerList().getPlayer(id);
                  if (p != null) {
                     clearFor(p);
                  }
               }
            }
         } else {
            HashSet<UUID> everyone = new HashSet<>(run.members());
            everyone.addAll(run.dead());
            everyone.addAll(run.away().keySet());
            drop(server, run.runId(), everyone);
         }
      }
   }

   private static void drop(MinecraftServer server, String runId, Set<UUID> players) {
      runs = runs.drop(runId);
      OWNER.remove(runId);
      AFTERGLOW.remove(runId);
      AFTERGLOW_PLACE.remove(runId);
      WINNER_NAMES.remove(runId);
      CHOSEN.remove(runId);
      OFFERED.remove(runId);
      LAST.remove(runId);

      for (UUID id : players) {
         ServerPlayer p = server.getPlayerList().getPlayer(id);
         String current = RelicRunService.runOf(id);
         if (p != null && (current == null || current.equals(runId))) {
            clearFor(p);
         }
      }
   }

   public static void memberOut(ServerPlayer p, String runId) {
      get(runId).ifPresent(r -> runs = runs.put(LeaveRules.cancel(r, p.getUUID())));
      clearFor(p);
   }

   public static void clear() {
      runs = PlaceRuns.EMPTY;
      OWNER.clear();
      AFTERGLOW.clear();
      AFTERGLOW_PLACE.clear();
      WINNER_NAMES.clear();
      CHOSEN.clear();
      OFFERED.clear();
      LAST.clear();
      SENT.clear();
   }

   public static void check(MinecraftServer server, ServerLevel level, PlaceDefs places, long tick) {
      RelicRuns relic = RelicRunData.of(server).runs();

      for (PlaceRun run : List.copyOf(runs.runs().values())) {
         PlaceDef def = places.places().get(run.placeId());
         if (def != null) {
            List<ServerPlayer> here = present(server, level, def, run, relic);
            if (AFTERGLOW.containsKey(run.runId()) && relic.get(run.runId()).isEmpty() && here.isEmpty()) {
               drop(server, run.runId(), AFTERGLOW.get(run.runId()));
            } else {
               long last = LAST.getOrDefault(run.runId(), tick - 5L);
               VaultBoundary boundary = VaultBoundary.of(def);
               PlaceRun next = step(level, def, places.rules(), run, here, last, tick, boundary);
               if (!runs.get(run.runId()).isEmpty()) {
                  here.removeIf(p -> !p.isAlive());
                  publish(places, next, here);
                  LAST.put(run.runId(), tick);
                  overlays(level, def, places.rules(), next, here, tick);
               }
            }
         }
      }
   }

   private static List<ServerPlayer> present(MinecraftServer server, ServerLevel level, PlaceDef def, PlaceRun run, RelicRuns relic) {
      Set<UUID> ids = relic.get(run.runId()).filter(RelicRun::running).map(RelicRun::alive).orElse(AFTERGLOW.getOrDefault(run.runId(), Set.of()));
      ArrayList<ServerPlayer> out = new ArrayList<>();

      for (UUID id : ids) {
         ServerPlayer p = server.getPlayerList().getPlayer(id);
         if (p != null) {
            String current = RelicRunService.runOf(id);
            if (current == null || current.equals(run.runId())) {
               if (p.isAlive() && p.level() == level && def.bounds().contains(p.getX(), p.getY(), p.getZ())) {
                  out.add(p);
               } else if (current == null && run.won() && SENT.containsKey(id)) {
                  clearFor(p);
               }
            }
         }
      }

      return out;
   }

   private static PlaceRun step(
      ServerLevel level, PlaceDef def, PlaceRulesData rules, PlaceRun run, List<ServerPlayer> here, long last, long tick, @Nullable VaultBoundary boundary
   ) {
      for (ServerPlayer p : here) {
         if (LeaveRules.channeling(run, p.getUUID()) && CloverCastService.casting(p) != null) {
            run = LeaveRules.cancel(run, p.getUUID());
            notice(p, "blocked", "blockclover.relic.leave.cancelled", 0);
         }
      }

      LeaveRules.Done done = LeaveRules.tick(rules, run, tick);
      run = done.run();

      for (UUID id : done.left()) {
         ServerPlayer px = level.getServer().getPlayerList().getPlayer(id);
         if (px != null) {
            RelicRunService.toEntry(px, def);
            RelicRunService.left(px);
         }
      }

      if (!done.left().isEmpty()) {
         here.removeIf(px -> done.left().contains(px.getUUID()));
      }

      UUID owner = OWNER.get(run.runId());

      for (PlaceDef.Room room : def.rooms()) {
         String idx = room.id();
         boolean inside = boundary != null && "rotunda".equals(idx)
            ? here.stream().anyMatch(px -> boundary.inside(px.position()))
            : here.stream().anyMatch(px -> room.box().contains(px.getX(), px.getY(), px.getZ()));
         if (room.boss()) {
            if (inside && !run.won() && !run.actors().containsKey(idx)) {
               run = run.withActors(idx, RelicRunService.spawn(level, def, idx, run, owner));
            }
         } else {
            if (RoomRules.phase(run, idx) == RoomRules.Phase.DORMANT) {
               for (ServerPlayer px : here) {
                  if (room.trigger().isPresent() && tripped(room, room.trigger().get(), px.getX(), px.getY(), px.getZ())) {
                     run = RoomRules.trip(def, run, idx, tick).run();
                     break;
                  }
               }
            }

            if (RoomRules.phase(run, idx) == RoomRules.Phase.FIGHTING) {
               if (!run.actors().containsKey(idx) && tick >= RoomRules.spawnAt(def, rules, run, idx)) {
                  run = run.withActors(idx, RelicRunService.spawn(level, def, idx, run, owner));
               }

               int alive = 0;

               for (UUID a : run.actors().getOrDefault(idx, Set.of())) {
                  Entity e = level.getEntity(a);
                  if (e != null && e.isAlive()) {
                     alive++;
                  }
               }

               RoomRules.Update upd = RoomRules.update(def, rules, run, idx, inside, alive, tick);
               run = upd.run();
               if (upd.event() == RoomRules.Event.RESET) {
                  discard(level.getServer(), List.of(run.actors().getOrDefault(idx, Set.of())));
               }

               if (upd.event() == RoomRules.Event.RESET || upd.event() == RoomRules.Event.CLEARED) {
                  run = run.withActors(idx, null);
               }
            }
         }
      }

      run = glyphs(level, def, rules, run, here, tick);
      PillarRules.Settle settle = PillarRules.settle(def, run, tick);
      run = settle.run();
      if (settle.opened()) {
         def.pillars().ifPresent(ps -> sound(here, ps.door(), SoundEvents.BEACON_ACTIVATE, 1.0F, 1.2F));
      }

      ovens(level, def, rules, run, here, last, tick);
      return picks(def, rules, run, here);
   }

   private static boolean tripped(PlaceDef.Room room, PlaceDef.Trigger trigger, double x, double y, double z) {
      if (trigger.trips(x, y, z)) {
         return true;
      } else if (!trigger.line().isEmpty() && room.box().contains(x, y, z)) {
         PlaceDef.Box line = trigger.line().get();
         int dx = line.max().x() - line.min().x();
         int dz = line.max().z() - line.min().z();
         if (dx >= dz) {
            return room.box().centerZ() < line.centerZ() ? z < line.max().z() + 1 : z >= line.min().z();
         } else {
            return room.box().centerX() < line.centerX() ? x < line.max().x() + 1 : x >= line.min().x();
         }
      } else {
         return false;
      }
   }

   private static PlaceRun glyphs(ServerLevel level, PlaceDef def, PlaceRulesData rules, PlaceRun run, List<ServerPlayer> here, long tick) {
      if (def.glyphs().isEmpty()) {
         return run;
      } else {
         PlaceDef.Glyphs g = def.glyphs().get();

         for (ServerPlayer p : here) {
            Optional<GlyphRules.Tile> tile = GlyphRules.tileAt(def, p.getX(), p.getY(), p.getZ());
            if (!tile.isEmpty()) {
               GlyphRules.Step step = GlyphRules.step(def, rules, run, tile.get(), tick);
               run = step.run();
               step.bolt()
                  .ifPresent(
                     bx -> {
                        double zx = g.origin().z() - bx.row() + 0.5;
                        double yx = g.origin().y() + 1;
                        Vec3 west = new Vec3(g.origin().x(), yx, zx);
                        Vec3 east = new Vec3(g.origin().x() + g.cols(), yx, zx);
                        warn(
                           level,
                           here,
                           -1 - bx.row() * 2 - (bx.east() ? 1 : 0),
                           bx.east() ? TellShape.line(east, west, 0.5) : TellShape.line(west, east, 0.5),
                           rules.glyph().glyphWarnTicks()
                        );
                     }
                  );
            }
         }

         GlyphRules.Fire fire = GlyphRules.fire(def, run, tick);

         for (GlyphRules.Bolt b : fire.due()) {
            double z = g.origin().z() - b.row() + 0.5;
            double y = g.origin().y() + 1;
            Vec3 from = new Vec3(b.east() ? g.origin().x() + g.cols() : g.origin().x(), y, z);
            int sourceId = -1 - b.row() * 2 - (b.east() ? 1 : 0);

            for (ServerPlayer px : here) {
               if (GlyphRules.inLane(def, b, px.getX(), px.getY(), px.getZ())) {
                  hurt(level, px, rules.glyph().glyphBoltDamage(), "relic_glyph_bolt", from, sourceId);
               }
            }
         }

         return fire.run();
      }
   }

   private static void ovens(ServerLevel level, PlaceDef def, PlaceRulesData rules, PlaceRun run, List<ServerPlayer> here, long last, long tick) {
      if (!def.ovens().isEmpty()) {
         Optional<OvenRules.Flare> now = OvenRules.flare(def, rules, run, tick);
         now.filter(f -> f.phase() == OvenRules.Phase.WARN && f.since() > last)
            .ifPresent(
               f -> {
                  PlaceDef.Oven o = def.ovens().get().list().get(f.oven());
                  Vec3 mouth = new Vec3(o.mouth().x() + 0.5, o.mouth().y(), o.mouth().z() + 0.5);
                  int left = (int)(rules.oven().ovenWarnTicks() - (tick - f.since()));
                  warn(
                     level,
                     here,
                     -100 - f.oven(),
                     TellShape.cone(mouth, (float)o.yaw(), rules.oven().ovenConeBlocks(), rules.oven().ovenConeDegrees() / 2.0),
                     left
                  );
               }
            );
         Optional<OvenRules.Flare> burn = now.filter(f -> f.phase() == OvenRules.Phase.BURN)
            .or(() -> OvenRules.flare(def, rules, run, last + 1L).filter(f -> f.phase() == OvenRules.Phase.BURN));
         burn.ifPresent(f -> {
            int n = OvenRules.damageNow(rules, f, last, tick);
            PlaceDef.Oven o = def.ovens().get().list().get(f.oven());
            Vec3 mouth = new Vec3(o.mouth().x() + 0.5, o.mouth().y() + 1.0, o.mouth().z() + 0.5);
            if (n > 0) {
               for (ServerPlayer p : here) {
                  if (OvenRules.hits(o, rules, p.getX(), p.getY(), p.getZ())) {
                     hurt(level, p, n * rules.oven().ovenDamage(), "relic_oven_flame", mouth, -100 - f.oven());
                  }
               }
            }
         });
      }
   }

   private static PlaceRun picks(PlaceDef def, PlaceRulesData rules, PlaceRun run, List<ServerPlayer> here) {
      if (!run.won()) {
         return run;
      } else {
         Map<UUID, List<String>> offered = OFFERED.getOrDefault(run.runId(), Map.of());

         for (ServerPlayer p : here) {
            List<String> options = offered.get(p.getUUID());
            if (options != null && !run.chosen().containsKey(p.getUUID())) {
               RelicState state = RelicService.get(p);
               String pickId = run.runId() + ":" + p.getUUID();
               if (!state.picks().stream().anyMatch(k -> k.pickId().equals(pickId))) {
                  String tome = options.stream().filter(state::owns).findFirst().orElse(null);
                  PlaceDef.Box relief = tome == null ? null : def.vowWall().map(w -> w.reliefs().get(tome)).orElse(null);
                  if (relief != null) {
                     double d = Math.sqrt(p.distanceToSqr(relief.centerX(), (relief.min().y() + relief.max().y() + 1) / 2.0, relief.centerZ()));
                     run = VaultRules.onPick(def, rules, run, p.getUUID(), tome, d).run();
                  }
               }
            }
         }

         return run;
      }
   }

   private static void use(RightClickBlock e) {
      if (e.getEntity() instanceof ServerPlayer p && e.getHand() == InteractionHand.MAIN_HAND && RelicSwitch.on(p.level().getServer())) {
         String runId = RelicRunService.runOf(p.getUUID());
         PlaceRun run = get(runId).orElse(null);
         PlaceDefs places = RelicData.places();
         PlaceDef def = run != null && places != null ? places.places().get(run.placeId()) : null;
         if (def != null) {
            PlaceRulesData rules = places.rules();
            PlaceDef.Pos at = new PlaceDef.Pos(e.getPos().getX(), e.getPos().getY(), e.getPos().getZ());
            long tick = p.level().getServer().getTickCount();
            List<ServerPlayer> here = present(p.level().getServer(), p.level(), def, run, RelicRunData.of(p.level().getServer()).runs());
            PlaceRun next = use(p, def, rules, run, at, tick, here);
            if (next != null) {
               publish(places, next, here);
               e.setCanceled(true);
               e.setCancellationResult(InteractionResult.SUCCESS);
            }
         }
      }
   }

   @Nullable
   private static PlaceRun use(ServerPlayer p, PlaceDef def, PlaceRulesData rules, PlaceRun run, PlaceDef.Pos at, long tick, List<ServerPlayer> here) {
      if (def.pillars().isPresent()) {
         PlaceDef.Pillars ps = def.pillars().get();

         for (PlaceDef.Pillar pl : ps.list()) {
            if (pl.pos().equals(at)) {
               PillarRules.Turn turn = PillarRules.turn(rules, run, pl.id(), tick);
               if (turn.turned()) {
                  sound(here, at, SoundEvents.GRINDSTONE_USE, 1.0F, 0.6F);
               }

               return turn.run();
            }
         }

         if (ps.door().equals(at)) {
            PillarRules.Door door = PillarRules.useDoor(def, rules, run, tick);
            if (door.use() == PillarRules.DoorUse.CHIME || door.use() == PillarRules.DoorUse.HINT) {
               sound(here, at, SoundEvents.AMETHYST_BLOCK_CHIME, 1.0F, 0.5F);
            }

            if (door.use() == PillarRules.DoorUse.HINT) {
               notice(p, "blocked", "blockclover.relic.vault.mural_hint", 0);
            }

            return door.run();
         }
      }

      if (def.shelf().filter(at::equals).isPresent()) {
         if (SecretRules.slides(def, run)) {
            sound(here, at, SoundEvents.GRINDSTONE_USE, 1.0F, 0.5F);
         }

         return SecretRules.useShelf(def, run);
      } else if (def.chest().filter(at::equals).isPresent()) {
         if (p.isAlive() && !p.isSpectator() && !TradeService.isCommitting(p.getUUID())) {
            SecretRules.Claim claim = SecretRules.claim(def, rules, run, RelicService.get(p), System.currentTimeMillis());
            if (claim.granted()) {
               RelicService.set(p, claim.state());
               ScrollRewards.SecretRoll roll = ScrollRewards.secretChest(p, def.id());
               CloverPlayerSounds.playTo(p, new Vec3(at.x() + 0.5, at.y() + 0.5, at.z() + 0.5), SoundEvents.CHEST_OPEN, SoundSource.BLOCKS, 0.8F, 1.0F);
               if (roll != null && !roll.pieces().isEmpty()) {
                  PacketDistributor.sendToPlayer(
                     p, LootRevealPayload.of(false, roll.pool(), roll.source(), roll.pieces(), roll.reveal()), new CustomPacketPayload[0]
                  );
               } else {
                  notice(p, "item", "blockclover.relic.secret.claimed", 0);
               }
            } else if (claim.remainingMs() > 0L) {
               notice(p, "blocked", "blockclover.relic.secret.emptied", (int)Math.max(1L, (claim.remainingMs() + 59999L) / 60000L));
            }

            return run;
         } else {
            return run;
         }
      } else {
         if (def.ropes().isPresent()) {
            for (PlaceDef.Rope rope : def.ropes().get().list()) {
               if (rope.cell().equals(at)) {
                  RopeRules.Rung rung = RopeRules.ring(def, rules, run, rope.id(), tick);
                  if (rung.ring() != RopeRules.Ring.RESTING) {
                     sound(here, rope.bell(), SoundEvents.BELL_BLOCK, 2.0F, 1.0F);
                  }

                  if (rung.ring() == RopeRules.Ring.GROUND) {
                     ServerLevel level = p.level();

                     for (UUID a : run.actors().getOrDefault(def.ropes().get().room(), Set.of())) {
                        if (level.getEntity(a) instanceof LivingEntity bat
                           && bat.entityTags().contains("blockclover_relic_bat")
                           && RopeRules.grounds(rope, rules, bat.getX(), bat.getY(), bat.getZ())) {
                           HitStun.stun(bat, (int)(rung.groundUntil() - tick));
                        }
                     }
                  }

                  return rung.run();
               }
            }
         }

         return null;
      }
   }

   public static boolean useAt(ServerPlayer p, BlockPos pos) {
      PlaceRun run = get(RelicRunService.runOf(p.getUUID())).orElse(null);
      PlaceDefs places = RelicData.places();
      PlaceDef def = run != null && places != null ? places.places().get(run.placeId()) : null;
      if (def == null) {
         return false;
      } else {
         List<ServerPlayer> here = present(p.level().getServer(), p.level(), def, run, RelicRunData.of(p.level().getServer()).runs());
         PlaceRun next = use(p, def, places.rules(), run, new PlaceDef.Pos(pos.getX(), pos.getY(), pos.getZ()), p.level().getServer().getTickCount(), here);
         if (next != null) {
            publish(places, next, here);
         }

         return next != null;
      }
   }

   public static void qaFight(String runId, String roomId, Set<UUID> actors, long tick) {
      PlaceDefs places = RelicData.places();
      PlaceDef def = places == null ? null : get(runId).map(r -> places.places().get(r.placeId())).orElse(null);
      if (def != null) {
         runs = runs.put(RoomRules.trip(def, runs.get(runId).orElseThrow(), roomId, tick).run().withActors(roomId, actors));
      }
   }

   private static int leave(CommandContext<CommandSourceStack> ctx) {
      if (((CommandSourceStack)ctx.getSource()).getEntity() instanceof ServerPlayer p && RelicSwitch.on(p.level().getServer())) {
         PlaceRun run = get(RelicRunService.runOf(p.getUUID())).orElse(null);
         if (run == null) {
            return 0;
         } else {
            runs = runs.put(LeaveRules.start(run, p.getUUID(), p.level().getServer().getTickCount()));
            notice(p, "blocked", "blockclover.relic.leave.started", 0);
            return 1;
         }
      } else {
         return 0;
      }
   }

   private static void cancelLeave(ServerPlayer p) {
      PlaceRun run = get(RelicRunService.runOf(p.getUUID())).orElse(null);
      if (run != null && LeaveRules.channeling(run, p.getUUID())) {
         runs = runs.put(LeaveRules.cancel(run, p.getUUID()));
         notice(p, "blocked", "blockclover.relic.leave.cancelled", 0);
      }
   }

   private static void overlays(ServerLevel level, PlaceDef def, PlaceRulesData rules, PlaceRun run, List<ServerPlayer> here, long tick) {
      Map<BlockPos, BlockState> shared = states(level, def, PlaceOverlay.of(def, rules, run, tick));

      for (ServerPlayer p : here) {
         HashMap<BlockPos, BlockState> want = new HashMap<>(shared);
         want.putAll(states(level, def, PlaceOverlay.picker(def, run, p.getUUID())));
         Map<BlockPos, BlockState> had = SENT.getOrDefault(p.getUUID(), Map.of());
         want.forEach((pos, s) -> {
            if (!s.equals(had.get(pos))) {
               p.connection.send(new ClientboundBlockUpdatePacket(pos, s));
            }
         });
         had.keySet()
            .stream()
            .filter(pos -> !want.containsKey(pos) && level.isLoaded(pos))
            .forEach(pos -> p.connection.send(new ClientboundBlockUpdatePacket(pos, level.getBlockState(pos))));
         SENT.put(p.getUUID(), want);
      }
   }

   private static Map<BlockPos, BlockState> states(ServerLevel level, PlaceDef def, List<PlaceOverlay.Mark> marks) {
      HashMap<BlockPos, BlockState> out = new HashMap<>();

      for (PlaceOverlay.Mark m : marks) {
         BlockPos pos = new BlockPos(m.pos().x(), m.pos().y(), m.pos().z());
         if (level.isLoaded(pos)) {
            BlockState world = level.getBlockState(pos);
            BlockState s = overlay(def, m, world);
            if (s != null && !s.equals(world)) {
               out.put(pos, s);
            }
         }
      }

      return out;
   }

   @Nullable
   private static BlockState overlay(PlaceDef def, PlaceOverlay.Mark m, BlockState world) {
      String k = m.key();
      if (k.startsWith("pillar_")) {
         String face = k.substring(k.lastIndexOf(95) + 1);
         return block("tome_vow_obelisk", world, Map.of("section", face.equals("shield") ? "0" : (face.equals("wall") ? "1" : "2")));
      } else {
         return switch (k) {
            case "wake_rune_lit" -> block("tome_wake_rune_lit", world, Map.of());
            case "glyph_lit" -> block("tome_glyph_tile_lit", world, Map.of("section", "0"));
            case "shelf_open" -> block("tome_loose_shelf", world, Map.of("section", "1"));
            case "lectern_lit" -> world.isAir() ? null : block("tome_altar_pedestal_lit", world, Map.of());
            case "oven_glow" -> block("tome_kiln_oven_active", world, Map.of("section", "0"));
            case "vow_wall_awake" -> swap(def, world);
            case "vow_relief_chosen" -> {
               Entry<String, PlaceDef.Box> relief = def.vowWall()
                  .flatMap(
                     w -> w.reliefs()
                        .entrySet()
                        .stream()
                        .filter(r -> r.getValue().contains(m.pos().x() + 0.5, m.pos().y() + 0.5, m.pos().z() + 0.5))
                        .findFirst()
                  )
                  .orElse(null);
               if (relief == null) {
                  yield null;
               } else {
                  PlaceDef.Box b = relief.getValue();
                  boolean centre = m.pos()
                     .equals(new PlaceDef.Pos((b.min().x() + b.max().x()) / 2, (b.min().y() + b.max().y()) / 2, (b.min().z() + b.max().z()) / 2));
                  String face = relief.getKey().equals("tome_reversal") ? "0" : (relief.getKey().equals("tome_confinement") ? "1" : "2");
                  yield block("tome_vow_relief_lit", world, Map.of("section", centre ? face : "3"));
               }
            }
            default -> null;
         };
      }
   }

   @Nullable
   private static BlockState swap(PlaceDef def, BlockState world) {
      for (Entry<String, String> e : def.vowWall().map(PlaceDef.VowWall::swap).orElse(Map.of()).entrySet()) {
         String from = e.getKey();
         String id = from.contains("[") ? from.substring(0, from.indexOf(91)) : from;
         if (BuiltInRegistries.BLOCK.getKey(world.getBlock()).toString().equals(id)
            && props(from).entrySet().stream().allMatch(p -> value(world, p.getKey()).equals(p.getValue()))) {
            String to = e.getValue();
            String toId = to.contains("[") ? to.substring(0, to.indexOf(91)) : to;
            return block(toId.substring(toId.indexOf(58) + 1), world, props(to));
         }
      }

      return null;
   }

   private static Map<String, String> props(String spec) {
      HashMap<String, String> out = new HashMap<>();
      int i = spec.indexOf(91);
      if (i < 0) {
         return out;
      } else {
         for (String kv : spec.substring(i + 1, spec.length() - 1).split(",")) {
            String[] p = kv.split("=");
            if (p.length == 2) {
               out.put(p[0].trim(), p[1].trim());
            }
         }

         return out;
      }
   }

   @Nullable
   private static BlockState block(String id, BlockState world, Map<String, String> set) {
      Block b = (Block)BuiltInRegistries.BLOCK.getOptional(BlockClover.id(id)).orElse(null);
      if (b == null) {
         if (MISSING.add(id)) {
            BlockClover.LOGGER.warn("Relics: overlay block blockclover:{} is not registered (builds port); its overlay is skipped", id);
         }

         return null;
      } else {
         BlockState s = b.defaultBlockState();

         for (Property<?> p : world.getProperties()) {
            s = with(s, p.getName(), value(world, p.getName()));
         }

         for (Entry<String, String> e : set.entrySet()) {
            s = with(s, e.getKey(), e.getValue());
         }

         return s;
      }
   }

   private static String value(BlockState s, String name) {
      Property<?> p = s.getBlock().getStateDefinition().getProperty(name);
      return p == null ? "" : name(s, p);
   }

   private static <T extends Comparable<T>> String name(BlockState s, Property<T> p) {
      return p.getName(s.getValue(p));
   }

   private static BlockState with(BlockState s, String name, String value) {
      Property<?> p = s.getBlock().getStateDefinition().getProperty(name);
      return p == null ? s : set(s, p, value);
   }

   private static <T extends Comparable<T>> BlockState set(BlockState s, Property<T> p, String value) {
      return p.getValue(value).map(v -> (BlockState)s.setValue(p, v)).orElse(s);
   }

   private static void resend(ServerPlayer p, int cx, int cz) {
      Map<BlockPos, BlockState> sent = SENT.get(p.getUUID());
      if (sent != null) {
         sent.forEach((pos, s) -> {
            if (pos.getX() >> 4 == cx && pos.getZ() >> 4 == cz) {
               p.connection.send(new ClientboundBlockUpdatePacket(pos, s));
            }
         });
      }
   }

   private static void clearFor(ServerPlayer p) {
      Map<BlockPos, BlockState> sent = SENT.remove(p.getUUID());
      if (sent != null) {
         ServerLevel var3 = p.level();
         if (var3 instanceof ServerLevel && var3.dimension() == HageWorld.LEVEL) {
            sent.keySet().stream().filter(var3::isLoaded).forEach(pos -> p.connection.send(new ClientboundBlockUpdatePacket(pos, var3.getBlockState(pos))));
         }
      }

      refreshWalls(p, null);
      if (RelicSwitch.on(p.level().getServer())) {
         PacketDistributor.sendToPlayer(p, RelicPartyPayload.clearChoice(), new CustomPacketPayload[0]);
      }
   }

   public static void refreshWalls(ServerPlayer p, @Nullable PlaceDef.Box refused) {
      PlaceDefs places = RelicData.places();
      if (p.level().dimension() == HageWorld.LEVEL && places != null) {
         boolean enabled = RelicSwitch.on(p.level().getServer());
         PlaceRun run = enabled ? get(RelicRunService.runOf(p.getUUID())).orElse(null) : null;
         SoftWalls.apply(p, wallsFor(places, run, refused, enabled));
      } else {
         SoftWalls.apply(p, List.of());
      }
   }

   private static void publish(PlaceDefs places, PlaceRun run, List<ServerPlayer> here) {
      runs = runs.put(run);
      if (!here.isEmpty()) {
         List<SoftWallRules.Wall> walls = wallsFor(places, run, null, true);

         for (ServerPlayer p : here) {
            SoftWalls.apply(p, walls);
         }
      }
   }

   private static List<SoftWallRules.Wall> wallsFor(PlaceDefs places, @Nullable PlaceRun run, @Nullable PlaceDef.Box refused, boolean enabled) {
      ArrayList<SoftWallRules.Wall> out = new ArrayList<>();

      for (PlaceDef def : places.places().values()) {
         if (run != null && def.id().equals(run.placeId())) {
            addRunWalls(out, def, run, VaultBoundary.of(def));
         } else {
            PlaceDef.Box first = def.rooms().getFirst().box();
            out.add(wall(def.door(), first.centerX(), first.centerZ(), false, true, def.door().equals(refused)));
            def.shortcut().ifPresent(b -> out.add(wall(b, def.bounds().centerX(), def.bounds().centerZ(), false, enabled, b.equals(refused))));
         }
      }

      return List.copyOf(out);
   }

   private static void addRunWalls(List<SoftWallRules.Wall> out, PlaceDef def, PlaceRun run, @Nullable VaultBoundary boundary) {
      for (PlaceDef.Room room : def.rooms()) {
         for (PlaceDef.Gate g : room.gates()) {
            boolean in = RoomRules.mayPass(room, run, g, true);
            boolean out2 = RoomRules.mayPass(room, run, g, false);
            if (boundary != null && boundary.door().equals(g.box())) {
               if (in && out2 && boundary.active(run)) {
                  out.add(boundary.seal());
                  out.add(boundary.backing());
                  continue;
               }

               out.addAll(boundary.wings(out2));
            }

            if (!in || !out2) {
               out.add(wall(g.box(), room.box().centerX(), room.box().centerZ(), in, out2));
            }
         }
      }

      def.shelfGate()
         .filter(b -> !run.shelfOpen())
         .ifPresent(
            b -> def.shelf()
               .flatMap(s -> def.rooms().stream().filter(r -> r.box().contains(s.x() + 0.5, s.y() + 0.5, s.z() + 0.5)).findFirst())
               .ifPresent(r -> out.add(wall(b, r.box().centerX(), r.box().centerZ(), true, false)))
         );
      def.shortcut().ifPresent(b -> {
         boolean inx = VaultRules.mayPassShortcut(run, true);
         boolean out2x = VaultRules.mayPassShortcut(run, false);
         if (!inx || !out2x) {
            out.add(wall(b, def.bounds().centerX(), def.bounds().centerZ(), inx, out2x));
         }
      });
   }

   public static SoftWallRules.Wall wall(PlaceDef.Box gate, double cx, double cz, boolean mayIn, boolean mayOut) {
      return wall(gate, cx, cz, mayIn, mayOut, true);
   }

   private static SoftWallRules.Wall wall(PlaceDef.Box gate, double cx, double cz, boolean mayIn, boolean mayOut, boolean visible) {
      int dx = gate.max().x() - gate.min().x();
      int dz = gate.max().z() - gate.min().z();
      double fx = gate.centerX();
      double fz = gate.centerZ();
      boolean alongX = dx >= dz;
      float yaw = alongX ? (fz >= cz ? 0.0F : (float) Math.PI) : (float)(fx >= cx ? Math.PI / 2 : -Math.PI / 2);
      return new SoftWallRules.Wall(new Vec3(fx, gate.min().y(), fz), yaw, (alongX ? dx : dz) + 1, mayIn, mayOut, gate.max().y() - gate.min().y() + 1, visible);
   }

   private static void warn(ServerLevel level, List<ServerPlayer> to, int id, TellShape shape, int ticks) {
      TellPayload payload = new TellPayload(id, shape, level.getGameTime(), ticks);

      for (ServerPlayer p : to) {
         PacketDistributor.sendToPlayer(p, payload, new CustomPacketPayload[0]);
      }
   }

   private static void hurt(ServerLevel level, ServerPlayer p, float amount, String feelMove, Vec3 from, int sourceId) {
      if (p.hurtServer(level, level.damageSources().magic(), amount)) {
         HitFeelSend.hazard(level, p, feelMove, from, sourceId);
      }
   }

   private static void sound(List<ServerPlayer> to, PlaceDef.Pos at, SoundEvent sound, float volume, float pitch) {
      Vec3 v = new Vec3(at.x() + 0.5, at.y() + 0.5, at.z() + 0.5);

      for (ServerPlayer p : to) {
         CloverPlayerSounds.playTo(p, v, sound, SoundSource.BLOCKS, volume, pitch);
      }
   }

   public static void notice(ServerPlayer p, String kind, String key, int level) {
      PacketDistributor.sendToPlayer(
         p, new QuestNoticesPayload(List.of(new QuestState.Notice(kind, key, null, null, null, null, 0L, level))), new CustomPacketPayload[0]
      );
   }

   private static void discard(MinecraftServer server, Collection<Set<UUID>> actors) {
      ServerLevel level = server.getLevel(HageWorld.LEVEL);
      if (level != null) {
         for (Set<UUID> ids : actors) {
            for (UUID id : ids) {
               Entity e = level.getEntity(id);
               if (e != null) {
                  e.discard();
               }
            }
         }
      }
   }
}
