package com.blockclover.qa;

import com.blockclover.BlockClover;
import com.blockclover.combat.CloverMimosaCombat;
import com.blockclover.combat.CloverNoelleCombat;
import com.blockclover.combat.Combat;
import com.blockclover.combat.HitStun;
import com.blockclover.combat.Strike;
import com.blockclover.combat.Tells;
import com.blockclover.encounter.FightGroups;
import com.blockclover.loot.RoadTrinkets;
import com.blockclover.loot.WorldEventRewards;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.npc.CloverPerson;
import com.blockclover.quest.site.DrillProp;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.stats.CloverMana;
import com.blockclover.stats.CloverStats;
import com.blockclover.worldevent.EventBattle;
import com.blockclover.worldevent.EventBattleRules;
import com.blockclover.worldevent.WitchFlight;
import com.google.gson.GsonBuilder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ServerboundClientCommandPacket;
import net.minecraft.network.protocol.game.ServerboundClientCommandPacket.Action;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.EntityInteract;
import net.neoforged.neoforge.event.tick.ServerTickEvent.Pre;

final class EventPopulationAudit {
   private static final int[] SIZES = sizes(System.getenv("CLOVER_QA_EVENT_POPULATION_SIZES"));
   private static final int X = 128;
   private static final int Z = 144;
   private final List<Map<String, Object>> matches = new ArrayList<>();
   private final List<Long> worldTimes = new ArrayList<>();
   private final List<Long> battleTimes = new ArrayList<>();
   private final Set<UUID> seen = new HashSet<>();
   private final Set<UUID> spent = new HashSet<>();
   private GroupScalingPeers peers;
   private EventBattle battle;
   private ServerLevel level;
   private Vec3 center;
   private long preTick;
   private long initialBytes;
   private int cohort;
   private int scenario;
   private int age;
   private int maxActive;
   private int elapsed;
   private int casts;
   private int landings;
   private int budget;
   private float supportWound;
   private float supportFloor;
   private float supportRestored;
   private float supportAbsorbed;
   private UUID staggeredWitch;
   private UUID ashVictim;
   private BlockPos ashMark;
   private long ashImpact;
   private boolean staggeredAshLanded;
   private boolean done;

   static int[] sizes(String env) {
      return env != null && !env.isBlank() ? Arrays.stream(env.split(",")).map(String::trim).mapToInt(Integer::parseInt).toArray() : new int[]{2, 10, 50};
   }

   static void register() {
      EventPopulationAudit audit = new EventPopulationAudit();
      NeoForge.EVENT_BUS
         .addListener(
            Post.class,
            e -> {
               Entity source = e.getSource().getEntity();
               if (source != null
                  && source.getUUID().equals(audit.staggeredWitch)
                  && e.getHealthDamage() > 0.0F
                  && e.getEntity().getUUID().equals(audit.ashVictim)
                  && audit.level.getGameTime() == audit.ashImpact) {
                  audit.staggeredAshLanded = true;
               }
            }
         );
      NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, Pre.class, e -> audit.preTick = System.nanoTime());
      NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, net.neoforged.neoforge.event.tick.ServerTickEvent.Post.class, e -> {
         if (!audit.done) {
            try {
               audit.tick(e.getServer());
            } catch (AssertionError | Exception var3) {
               BlockClover.LOGGER.error("Public event population audit", var3);
               audit.finish(e.getServer(), var3.toString());
            }
         }
      });
   }

   private void join(MinecraftServer server) {
      this.level = server.overworld();
      if (this.cohort == 0) {
         this.level.getGameRules().set(GameRules.NATURAL_HEALTH_REGENERATION, false, server);
         this.level.getGameRules().set(GameRules.SPAWN_MOBS, false, server);
      }

      this.level.getChunk(8, 9);
      int y = this.level.getHeight(Types.MOTION_BLOCKING_NO_LEAVES, 128, 144);
      this.center = new Vec3(128.5, y, 144.5);
      BlockClover.LOGGER.info("Public event QA joining {} peers at {}", SIZES[this.cohort], this.center);
      this.peers = GroupScalingPeers.open(this.level, SIZES[this.cohort]);
      int slot = 0;

      for (ServerPlayer p : this.peers.players()) {
         p.setGameMode(GameType.SURVIVAL);
         CloverStats.setLevel(p, 4);
         this.park(p, slot++, false);
      }

      server.tickRateManager().setTickRate(80.0F);
      this.age = 0;
   }

   private void park(ServerPlayer player, int slot, boolean far) {
      double angle = slot * 2.39996323;
      double distance = far ? 18.0 : 2.0 + slot % 3;
      Vec3 p = this.center.add(Math.cos(angle) * distance, 0.0, Math.sin(angle) * distance);
      player.teleportTo(this.level, p.x, p.y, p.z, Set.of(), 0.0F, 0.0F, true);
      player.hasChangedDimension();
      player.connection.resetPosition();
      player.connection.markClientLoaded();
      this.level.getChunkSource().chunkMap.move(player);
   }

   private void tick(MinecraftServer server) {
      if (this.peers == null) {
         this.join(server);
      } else {
         this.peers.tick();
         List<ServerPlayer> players = this.peers.players();
         if (++this.age > 6000) {
            throw new IllegalStateException(
               "Timed out: " + this.cohort + "/" + this.scenario + " players=" + players.size() + " view=" + (this.battle == null ? null : this.battle.view())
            );
         } else if (this.age >= 100 && this.level.isPositionEntityTicking(BlockPos.containing(this.center))) {
            String kind = switch (this.scenario) {
               case 0, 1 -> "hold_point";
               case 2, 3 -> "witch_raid";
               case 4 -> "herd_break";
               default -> "road_relief";
            };
            boolean witch = kind.equals("witch_raid");
            boolean win = this.scenario % 2 == 0 || this.scenario >= 4;
            if (this.battle == null) {
               BlockClover.LOGGER.info("Public event QA starting {} {} win={}", new Object[]{players.size(), kind, win});
               this.battle = new EventBattle(this.level, new UUID(72848355118149L, this.cohort * 4L + this.scenario), kind, this.center);
               this.elapsed = 0;
               this.maxActive = 0;
               this.casts = 0;
               this.landings = 0;
               this.budget = 0;
               this.supportWound = 0.0F;
               this.supportRestored = 0.0F;
               this.supportAbsorbed = 0.0F;
               this.staggeredWitch = null;
               this.ashVictim = null;
               this.ashMark = null;
               this.staggeredAshLanded = false;
               this.seen.clear();
               this.spent.clear();
               this.worldTimes.clear();
               this.battleTimes.clear();
               this.initialBytes = this.peers.receivedBytes();
            }

            this.elapsed++;
            boolean supportTest = witch && win && players.size() >= 10;
            EventBattleRules.View previous = this.battle.view();

            for (int i = 0; i < players.size(); i++) {
               ServerPlayer p = players.get(i);
               if (p.isDeadOrDying()) {
                  p.connection.handleClientCommand(new ServerboundClientCommandPacket(Action.PERFORM_RESPAWN));
                  ServerPlayer next = p.connection.player;
                  next.removeData(CloverAttachments.HAGE_RESPAWN_PENDING);
                  this.park(next, i, false);
               } else if (this.elapsed == 1 || this.elapsed % 80 == 0) {
                  this.park(p, i, !win && !witch && previous.wave() > 0);
               }

               boolean patientWindow = supportTest && i == 0 && this.elapsed >= 80 && this.elapsed < 155;
               if (!patientWindow && p.isAlive() && p.getHealth() < p.getMaxHealth()) {
                  p.setHealth(p.getMaxHealth());
               }
            }

            players = this.peers.players();
            long start = System.nanoTime();
            this.battle.tick(players);
            this.battleTimes.add(System.nanoTime() - start);
            if (this.battle.view().wave() != previous.wave()) {
               this.budget = this.budget + this.battle.view().goal();
            }

            List<Mob> actors = this.battle.actors();
            if (supportTest && !actors.isEmpty()) {
               this.exerciseSupport(players, actors.getFirst());
            }

            this.maxActive = Math.max(this.maxActive, actors.size());

            for (Mob mob : actors) {
               if (this.seen.add(mob.getUUID())) {
                  int roster = FightGroups.participants(mob).size();
                  if (!FightGroups.isPublic(mob) || (win ? roster != players.size() : roster < 1 || roster > players.size())) {
                     throw new AssertionError("Public fighter roster differs: " + roster + " (expected " + players.size() + ")");
                  }

                  if (mob.shouldBeSaved()) {
                     throw new AssertionError("Event fighter can persist into a restart");
                  }
               }

               if (!win && !witch && previous.wave() > 0) {
                  mob.snapTo(this.center, 0.0F, 0.0F);
               }

               if (mob instanceof CloverPerson person && witch) {
                  if (person.witchCastStart() >= 0L && this.spent.add(person.getUUID())) {
                     this.casts++;
                  }

                  if (win
                     && this.cohort == 0
                     && this.elapsed < 400
                     && this.staggeredWitch == null
                     && EventBattle.hasLaunchedSpell(person)
                     && this.level.getGameTime() - person.witchCastStart() == 8L) {
                     this.staggeredWitch = person.getUUID();
                     this.ashVictim = players.getFirst().getUUID();
                     this.ashMark = person.witchTarget();
                     this.ashImpact = person.witchCastStart() + WitchFlight.ASH_WINDUP;
                     if (!HitStun.stun(person, 20)) {
                        throw new AssertionError("QA rider did not enter hitstun");
                     }

                     if (Tells.left(person) == 0) {
                        throw new AssertionError("Stagger dropped airborne ash tell");
                     }
                  }

                  if ((person.witchLane() & 1) != 0 && person.witchFlightAge(this.level.getGameTime()) >= 300.0 && !person.isNoGravity()) {
                     this.landings++;
                  }
               }
            }

            if (this.ashMark != null && this.level.getGameTime() < this.ashImpact) {
               players.getFirst().teleportTo(this.level, this.ashMark.getX() + 0.5, this.ashMark.getY(), this.ashMark.getZ() + 0.5, Set.of(), 0.0F, 0.0F, true);
            }

            if (witch && !win && !actors.isEmpty() && this.elapsed % 35 == 0) {
               ServerPlayer px = players.get(this.elapsed / 35 % players.size());
               if (px.isAlive()) {
                  px.invulnerableTime = 0;
                  px.hurtServer(this.level, this.level.damageSources().mobAttack((LivingEntity)actors.getFirst()), 1000000.0F);
               }
            }

            if (win && (!witch || this.elapsed > 560) && this.elapsed % 5 == 0) {
               ServerPlayer fighter = players.getFirst();

               for (Mob actor : actors) {
                  if (actor.isAlive()) {
                     Combat.strike(fighter, actor, new Strike(10000.0F, 2, 0.0, Strike.Kind.MOVE, 0.0, fighter.position()));
                  }
               }
            }

            if (kind.equals("road_relief") && this.battle.view().phase().equals("salvage")) {
               ServerPlayer collector = players.getFirst();

               for (DrillProp sack : this.battle.objectives()) {
                  collector.teleportTo(this.level, sack.getX(), sack.getY(), sack.getZ() + 1.0, Set.of(), 0.0F, 0.0F, true);
                  NeoForge.EVENT_BUS.post(new EntityInteract(collector, InteractionHand.MAIN_HAND, sack, Vec3.ZERO));
               }
            }

            this.worldTimes.add(System.nanoTime() - this.preTick);
            if (this.battle.view().finished()) {
               if (this.battle.view().won() != win || this.seen.isEmpty() || this.maxActive > EventBattleRules.liveCap(kind, players.size())) {
                  throw new AssertionError("Unexpected outcome or cap: " + this.battle.view());
               } else if (win
                  && (!this.battle.contributors().contains(players.getFirst().getUUID()) || this.battle.contributors().contains(players.getLast().getUUID()))) {
                  throw new AssertionError("Idle credit or missed fighter");
               } else if (witch && win && (this.casts < 1 || this.landings < 1)) {
                  throw new AssertionError("Missing flight casts or landings");
               } else if (witch && win && this.cohort == 0 && !this.staggeredAshLanded) {
                  throw new AssertionError("Airborne ash collected no hit after stagger");
               } else if (!supportTest
                  || !(this.supportRestored <= 0.0F)
                     && !(this.supportAbsorbed <= 0.0F)
                     && this.battle.contributors().contains(players.get(1).getUUID())
                     && this.battle.contributors().contains(players.get(2).getUUID())) {
                  LinkedHashMap<String, Object> row = new LinkedHashMap<>();
                  row.put("participants", players.size());
                  row.put("kind", kind);
                  row.put("won", win);
                  row.put("wave", this.battle.view().wave());
                  row.put("total_wave_budget", this.budget);
                  row.put("deaths_in_window", this.battle.view().deaths());
                  row.put("breach_seconds", this.battle.view().breach());
                  row.put("distinct_actors", this.seen.size());
                  row.put("peak_live", this.maxActive);
                  row.put("contributors", this.battle.contributors().size());
                  row.put("witches_observed_casting", this.casts);
                  row.put("landed_witch_ticks", this.landings);
                  row.put("sample_ticks", this.worldTimes.size());
                  row.put("server_tick_p50_ms", percentile(this.worldTimes, 0.5));
                  row.put("server_tick_p95_ms", percentile(this.worldTimes, 0.95));
                  row.put("event_director_p95_ms", percentile(this.battleTimes, 0.95));
                  row.put("event_director_peak_ms", percentile(this.battleTimes, 1.0));
                  row.put("received_gameplay_and_tracking_bytes", this.peers.receivedBytes() - this.initialBytes);
                  if (this.staggeredAshLanded) {
                     row.put("airborne_ash_hit_after_caster_stagger", true);
                  }

                  ArrayList<Entity> leftovers = new ArrayList<>();
                  leftovers.addAll(this.battle.actors());
                  leftovers.addAll(this.battle.objectives());
                  this.battle.close();
                  this.battle = null;
                  if (leftovers.stream().anyMatch(px -> !px.isRemoved())) {
                     throw new AssertionError("Temporary actor survived cleanup");
                  } else {
                     if (witch && win) {
                        row.put("synthetic_simultaneous_rewards", rewardBurst(server, players));
                     }

                     row.put("cleanup_passed", true);
                     this.matches.add(row);
                     if (supportTest) {
                        row.put(
                           "support",
                           Map.of(
                              "raid_wound_hp",
                              this.supportWound,
                              "observed_healing_hp",
                              this.supportRestored,
                              "shield_spent_hp",
                              this.supportAbsorbed,
                              "healer_credited",
                              true,
                              "protector_credited",
                              true,
                              "idle_excluded",
                              true
                           )
                        );
                     }

                     BlockClover.LOGGER.info("Public event QA match {}", row);
                     this.age = 99;
                     if (++this.scenario == (this.cohort == 0 ? 6 : 4)) {
                        this.peers.close();
                        this.peers = null;
                        this.scenario = 0;
                        if (++this.cohort == SIZES.length) {
                           this.finish(server, null);
                        }
                     }
                  }
               } else {
                  throw new AssertionError(
                     "Support credit: wound="
                        + this.supportWound
                        + " restored="
                        + this.supportRestored
                        + " absorbed="
                        + this.supportAbsorbed
                        + " helpers="
                        + this.battle.contributors()
                  );
               }
            }
         }
      }
   }

   private void exerciseSupport(List<ServerPlayer> players, Mob enemy) {
      ServerPlayer patient = players.getFirst();
      ServerPlayer healer = players.get(1);
      ServerPlayer protector = players.get(2);
      if (this.elapsed == 80) {
         patient.teleportTo(this.level, this.center.x + 16.0, this.center.y, this.center.z + 1.0, Set.of(), 180.0F, 0.0F, true);
         healer.teleportTo(this.level, this.center.x + 16.0, this.center.y, this.center.z - 2.0, Set.of(), 0.0F, 0.0F, true);
         healer.setYHeadRot(0.0F);
         healer.setYRot(0.0F);
         CloverPlayerGrimoire.bind(healer, CloverGrimoires.book("mimosa"));
         CloverMana.set(healer, CloverMana.max(healer));
         float before = patient.getHealth();
         Combat.strike(enemy, patient, new Strike(8.0F, 2, 0.0, Strike.Kind.MOVE, 0.0, enemy.position()));
         this.supportFloor = patient.getHealth();
         this.supportWound = before - this.supportFloor;
         CloverMimosaCombat.start(healer, "mimosa_healing_flower_touch", this.level.getGameTime(), patient.getEyePosition(), patient::getEyePosition);
      }

      if (this.elapsed > 80 && this.elapsed < 155 && this.battle.contributors().contains(healer.getUUID())) {
         this.supportRestored = Math.max(this.supportRestored, patient.getHealth() - this.supportFloor);
      }

      if (this.elapsed == 160) {
         CloverPlayerGrimoire.bind(protector, CloverGrimoires.book("noelle"));
         CloverMana.set(protector, CloverMana.max(protector));
         CloverNoelleCombat.start(protector, "noelle_water_shield", this.level.getGameTime(), patient);
      }

      if (this.elapsed > 160 && this.supportAbsorbed == 0.0F) {
         float before = CloverNoelleCombat.qaState(patient).shieldPool();
         if (before > 0.0F) {
            Combat.strike(enemy, patient, new Strike(3.0F, 2, 0.0, Strike.Kind.MOVE, 0.0, enemy.position()));
            this.supportAbsorbed = before - CloverNoelleCombat.qaState(patient).shieldPool();
         }
      }
   }

   private static Map<String, Object> rewardBurst(MinecraftServer server, List<ServerPlayer> players) {
      LinkedHashMap<UUID, Integer> levels = new LinkedHashMap<>();

      for (ServerPlayer player : players) {
         levels.put(player.getUUID(), CloverStats.stats(player).level());
      }

      long occurrence = System.currentTimeMillis();
      long start = System.nanoTime();
      WorldEventRewards.award(server, occurrence, "witch_raid", levels);
      long elapsedNanos = System.nanoTime() - start;
      String token = Long.toString(occurrence);

      for (ServerPlayer player : players) {
         if (!RoadTrinkets.of(player).chests().containsKey(token)) {
            throw new AssertionError("Missing burst reward");
         }
      }

      return Map.of("recipients", levels.size(), "delivery_ms", elapsedNanos / 1000000.0);
   }

   private static double percentile(List<Long> values, double fraction) {
      List<Long> sorted = values.stream().sorted().toList();
      return Math.round(sorted.get((int)Math.ceil(sorted.size() * fraction) - 1).longValue() / 1000.0) / 1000.0;
   }

   private void finish(MinecraftServer server, String failure) {
      this.done = true;
      if (this.battle != null) {
         this.battle.close();
      }

      if (this.peers != null) {
         this.peers.close();
      }

      LinkedHashMap<String, Object> report = new LinkedHashMap<>();
      report.put("status", failure == null ? "passed" : "failed");
      report.put("dedicated", server.isDedicatedServer());
      report.put("method", "Loopback ServerPlayers with real tracking; scripted damage, casualty and movement inputs. Tick times include test input.");
      report.put("matches", this.matches);
      if (failure != null) {
         report.put("failure", failure);
      }

      try {
         Files.writeString(Path.of(System.getProperty("blockclover.serverAuditOutput")), new GsonBuilder().setPrettyPrinting().create().toJson(report));
         BlockClover.LOGGER.info("Public event population evidence {}", new GsonBuilder().create().toJson(report));
      } catch (Exception var8) {
         throw new IllegalStateException(var8);
      } finally {
         server.halt(false);
      }
   }
}
